package com.medj.ai_bank_statement_analyzer.enrichment.application;

import com.medj.ai_bank_statement_analyzer.enrichment.EnrichmentApi;
import com.medj.ai_bank_statement_analyzer.enrichment.domain.DescriptorNormalizer;
import com.medj.ai_bank_statement_analyzer.enrichment.domain.NormalizedDescriptor;
import com.medj.ai_bank_statement_analyzer.ledger.CategorizationUpdate;
import com.medj.ai_bank_statement_analyzer.ledger.LedgerApi;
import com.medj.ai_bank_statement_analyzer.ledger.TransactionForCategorization;
import com.medj.ai_bank_statement_analyzer.rules.RulesApi;
import com.medj.ai_bank_statement_analyzer.shared.identity.UserId;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Service;

@Service
class EnrichmentService implements EnrichmentApi {

    private final LedgerApi ledger;
    private final RulesApi rules;
    private final DescriptorNormalizer normalizer = new DescriptorNormalizer();

    EnrichmentService(LedgerApi ledger, RulesApi rules) {
        this.ledger = ledger;
        this.rules = rules;
    }

    @Override
    public CategorizationSummary categorize(UserId owner, List<Long> transactionIds) {
        List<TransactionForCategorization> transactions =
                ledger.findForCategorization(owner, transactionIds);
        RuleStage ruleStage = new RuleStage(rules.matcherFor(owner));
        List<CategorizationUpdate> updates = new ArrayList<>();

        for (TransactionForCategorization transaction : transactions) {
            NormalizedDescriptor descriptor =
                    normalizer.normalize(transaction.originalDescription());
            // The kNN and LLM stages will be added here, for what the rules could not decide.
            ruleStage.decide(transaction, descriptor).ifPresent(updates::add);
        }
        ledger.saveCategorizations(owner, updates);
        return new CategorizationSummary(
                transactions.size(), updates.size(), transactions.size() - updates.size());
    }
}

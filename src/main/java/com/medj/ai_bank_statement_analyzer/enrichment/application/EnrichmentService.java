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
import java.util.Optional;
import org.springframework.stereotype.Service;

@Service
class EnrichmentService implements EnrichmentApi {

    private final LedgerApi ledger;
    private final RulesApi rules;
    private final KnnStage knnStage;
    private final KnnProperties knnProperties;
    private final DescriptorNormalizer normalizer = new DescriptorNormalizer();

    EnrichmentService(
            LedgerApi ledger, RulesApi rules, KnnStage knnStage, KnnProperties knnProperties) {
        this.ledger = ledger;
        this.rules = rules;
        this.knnStage = knnStage;
        this.knnProperties = knnProperties;
    }

    @Override
    public CategorizationSummary categorize(UserId owner, List<Long> transactionIds) {
        List<TransactionForCategorization> transactions =
                ledger.findForCategorization(owner, transactionIds);
        RuleStage ruleStage = new RuleStage(rules.matcherFor(owner));
        KnnStage.Session knn = knnProperties.enabled() ? knnStage.openSession(owner) : null;
        List<CategorizationUpdate> updates = new ArrayList<>();

        for (TransactionForCategorization transaction : transactions) {
            NormalizedDescriptor descriptor =
                    normalizer.normalize(transaction.originalDescription());
            Optional<CategorizationUpdate> decision = ruleStage.decide(transaction, descriptor);
            if (decision.isEmpty() && knn != null) {
                decision = knn.decide(transaction, descriptor);
            }
            // LLM stage will be added here, for what the rules and kNN could not decide.
            decision.ifPresent(updates::add);
        }
        ledger.saveCategorizations(owner, updates);
        return new CategorizationSummary(
                transactions.size(), updates.size(), transactions.size() - updates.size());
    }
}

package com.medj.ai_bank_statement_analyzer.enrichment.application;

import com.medj.ai_bank_statement_analyzer.enrichment.EnrichmentApi;
import com.medj.ai_bank_statement_analyzer.enrichment.domain.DescriptorNormalizer;
import com.medj.ai_bank_statement_analyzer.enrichment.domain.KnnNeighbor;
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

/**
 * Runs the categorization pipeline: rules, then kNN, then the language model. The first stage to
 * decide wins.
 */
@Service
class EnrichmentService implements EnrichmentApi {

    private final LedgerApi ledger;
    private final RulesApi rules;
    private final KnnStage knnStage;
    private final KnnProperties knnProperties;
    private final LlmStage llmStage;
    private final LlmProperties llmProperties;
    private final DescriptorNormalizer normalizer = new DescriptorNormalizer();

    EnrichmentService(
            LedgerApi ledger,
            RulesApi rules,
            KnnStage knnStage,
            KnnProperties knnProperties,
            LlmStage llmStage,
            LlmProperties llmProperties) {
        this.ledger = ledger;
        this.rules = rules;
        this.knnStage = knnStage;
        this.knnProperties = knnProperties;
        this.llmStage = llmStage;
        this.llmProperties = llmProperties;
    }

    @Override
    public CategorizationSummary categorize(UserId owner, List<Long> transactionIds) {
        List<TransactionForCategorization> transactions =
                ledger.findForCategorization(owner, transactionIds);
        RuleStage ruleStage = new RuleStage(rules.matcherFor(owner));
        KnnStage.Session knn = knnProperties.enabled() ? knnStage.openSession(owner) : null;
        LlmStage.Session llm = llmProperties.enabled() ? llmStage.openSession() : null;
        List<CategorizationUpdate> updates = new ArrayList<>();

        for (TransactionForCategorization transaction : transactions) {
            NormalizedDescriptor descriptor =
                    normalizer.normalize(transaction.originalDescription());
            Optional<CategorizationUpdate> decision = ruleStage.decide(transaction, descriptor);
            if (decision.isEmpty() && knn != null) {
                decision = knn.decide(transaction, descriptor);
            }
            if (decision.isEmpty() && llm != null) {
                List<KnnNeighbor> neighbors =
                        knn == null ? List.of() : knn.neighbors(descriptor.key());
                decision = llm.decide(transaction, descriptor, neighbors);
            }
            decision.ifPresent(updates::add);
        }
        ledger.saveCategorizations(owner, updates);
        return new CategorizationSummary(
                transactions.size(), updates.size(), transactions.size() - updates.size());
    }
}

package com.medj.ai_bank_statement_analyzer.enrichment.application;

import com.medj.ai_bank_statement_analyzer.enrichment.PipelineProbe;
import com.medj.ai_bank_statement_analyzer.enrichment.domain.DescriptorNormalizer;
import com.medj.ai_bank_statement_analyzer.enrichment.domain.KnnNeighbor;
import com.medj.ai_bank_statement_analyzer.enrichment.domain.NormalizedDescriptor;
import com.medj.ai_bank_statement_analyzer.ledger.CategorizationUpdate;
import com.medj.ai_bank_statement_analyzer.ledger.TransactionForCategorization;
import com.medj.ai_bank_statement_analyzer.rules.RulesApi;
import com.medj.ai_bank_statement_analyzer.shared.identity.UserId;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Component;

/**
 * The categorization pipeline: rules, then kNN, then the language model. The first stage to decide
 * wins.
 *
 * <p>Imports and evaluation both use this class, so what is measured is what runs in production.
 */
@Component
class CategorizationPipeline {

    /**
     * What the pipeline decided about one transaction.
     *
     * @param update the categorization, or empty if no stage decided
     * @param stage the deciding stage (RULE, KNN or LLM), or NONE
     * @param reachedLlm true if the language model stage was run for this transaction
     */
    record Result(Optional<CategorizationUpdate> update, String stage, boolean reachedLlm) {}

    private final RulesApi rules;
    private final KnnStage knnStage;
    private final LlmStage llmStage;
    private final DescriptorNormalizer normalizer = new DescriptorNormalizer();

    CategorizationPipeline(RulesApi rules, KnnStage knnStage, LlmStage llmStage) {
        this.rules = rules;
        this.knnStage = knnStage;
        this.llmStage = llmStage;
    }

    /**
     * Opens a run for one batch of transactions. Stages remember repeated descriptions and switch
     * themselves off when their service fails, so use one run per batch.
     *
     * @param owner the user whose rules and examples apply
     * @param stages the stages to run
     * @return a new run
     */
    Run open(UserId owner, PipelineProbe.Stages stages) {
        RuleStage ruleStage = stages.rules() ? new RuleStage(rules.matcherFor(owner)) : null;
        KnnStage.Session knn = stages.knn() ? knnStage.openSession(owner) : null;
        LlmStage.Session llm = stages.llm() ? llmStage.openSession() : null;
        return new Run(ruleStage, knn, llm);
    }

    /** State of the pipeline during one batch. */
    final class Run {

        private final RuleStage ruleStage;
        private final KnnStage.Session knn;
        private final LlmStage.Session llm;

        private Run(RuleStage ruleStage, KnnStage.Session knn, LlmStage.Session llm) {
            this.ruleStage = ruleStage;
            this.knn = knn;
            this.llm = llm;
        }

        /**
         * Classifies one transaction.
         *
         * @param transaction the transaction
         * @return what the pipeline decided
         */
        Result classify(TransactionForCategorization transaction) {
            NormalizedDescriptor descriptor =
                    normalizer.normalize(transaction.originalDescription());
            Optional<CategorizationUpdate> decision = Optional.empty();
            if (ruleStage != null) {
                decision = ruleStage.decide(transaction, descriptor);
            }
            if (decision.isEmpty() && knn != null) {
                decision = knn.decide(transaction, descriptor);
            }
            boolean reachedLlm = false;
            if (decision.isEmpty() && llm != null) {
                reachedLlm = true;
                List<KnnNeighbor> neighbors =
                        knn == null ? List.of() : knn.neighbors(descriptor.key());
                decision = llm.decide(transaction, descriptor, neighbors);
            }
            String stage = decision.map(update -> update.source().name()).orElse("NONE");
            return new Result(decision, stage, reachedLlm);
        }

        /**
         * Tells whether a stage failed during this run.
         *
         * @return true if the embedding model or the language model was unavailable
         */
        boolean degraded() {
            return (knn != null && knn.unavailable()) || (llm != null && llm.unavailable());
        }
    }
}

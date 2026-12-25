package com.medj.ai_bank_statement_analyzer.enrichment.application;

import com.medj.ai_bank_statement_analyzer.enrichment.application.port.out.CategorizationPrompt;
import com.medj.ai_bank_statement_analyzer.enrichment.application.port.out.CategorizerPort;
import com.medj.ai_bank_statement_analyzer.enrichment.domain.KnnNeighbor;
import com.medj.ai_bank_statement_analyzer.enrichment.domain.LlmConfidence;
import com.medj.ai_bank_statement_analyzer.enrichment.domain.NormalizedDescriptor;
import com.medj.ai_bank_statement_analyzer.ledger.CategorizationSource;
import com.medj.ai_bank_statement_analyzer.ledger.CategorizationUpdate;
import com.medj.ai_bank_statement_analyzer.ledger.TransactionForCategorization;
import com.medj.ai_bank_statement_analyzer.shared.taxonomy.Category;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.Semaphore;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Stage 6 of the pipeline: ask the local language model about what rules and kNN could not decide.
 *
 * <p>The answer is always stored as a categorization, but only an answer corroborated by the
 * examples shown to the model skips the review queue.
 */
@Component
class LlmStage {

    private static final Logger log = LoggerFactory.getLogger(LlmStage.class);

    private final CategorizerPort categorizer;
    private final CategorizationPromptBuilder prompts;
    private final LlmProperties properties;
    private final Semaphore permits;

    LlmStage(
            CategorizerPort categorizer,
            CategorizationPromptBuilder prompts,
            LlmProperties properties) {
        this.categorizer = categorizer;
        this.prompts = prompts;
        this.properties = properties;
        // A CPU can serve one prompt at a time. Concurrent batches queue here instead of
        // overloading it.
        this.permits = new Semaphore(Math.max(1, properties.maxConcurrent()), true);
    }

    /**
     * Opens a session for one batch of transactions.
     *
     * @return a new session
     */
    Session openSession() {
        return new Session();
    }

    /**
     * Chooses the examples shown to the model: the closest ones above the similarity floor, the
     * closest kept for last, because models pay most attention to the latest turns.
     *
     * @param neighbors the neighbors found by the kNN search
     * @param count the maximum number of examples, 0 for none
     * @param minSimilarity neighbors less similar than this are dropped
     * @return the examples in the order they should be shown
     */
    static List<KnnNeighbor> selectExamples(
            List<KnnNeighbor> neighbors, int count, double minSimilarity) {
        List<KnnNeighbor> chosen =
                neighbors.stream()
                        .filter(neighbor -> neighbor.similarity() >= minSimilarity)
                        .sorted(Comparator.comparingDouble(KnnNeighbor::similarity).reversed())
                        .limit(Math.max(0, count))
                        .collect(Collectors.toCollection(ArrayList::new));
        Collections.reverse(chosen);
        return List.copyOf(chosen);
    }

    /** State of the stage during one batch. */
    final class Session {

        private final Map<String, Category> answers = new HashMap<>();
        private boolean unavailable;

        private Session() {}

        /**
         * Asks the model about a transaction.
         *
         * @param transaction the transaction
         * @param descriptor its normalized description and payment channel
         * @param neighbors the closest labeled examples, as found by the kNN stage (may be empty)
         * @return a categorization, or empty if the model could not be reached
         */
        Optional<CategorizationUpdate> decide(
                TransactionForCategorization transaction,
                NormalizedDescriptor descriptor,
                List<KnnNeighbor> neighbors) {
            String key = descriptor.key();
            if (unavailable || key.isBlank()) {
                return Optional.empty();
            }
            boolean moneyIn = transaction.amount().signum() > 0;
            List<KnnNeighbor> examples =
                    selectExamples(
                            neighbors,
                            properties.fewShotCount(),
                            properties.fewShotMinSimilarity());

            String cacheKey = key + '|' + descriptor.channel() + '|' + moneyIn;
            Category answer = answers.get(cacheKey);
            if (answer == null) {
                answer = ask(prompts.build(key, descriptor.channel(), moneyIn, examples));
                if (answer == null) {
                    return Optional.empty();
                }
                answers.put(cacheKey, answer);
            }
            return Optional.of(toUpdate(transaction, answer, moneyIn, examples));
        }

        private Category ask(CategorizationPrompt prompt) {
            try {
                permits.acquire();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                unavailable = true;
                return null;
            }
            try {
                return categorizer.classify(prompt);
            } catch (RuntimeException e) {
                unavailable = true;
                log.warn("The LLM stage is disabled for the rest of this batch: {}", e.toString());
                return null;
            } finally {
                permits.release();
            }
        }

        private CategorizationUpdate toUpdate(
                TransactionForCategorization transaction,
                Category answer,
                boolean moneyIn,
                List<KnnNeighbor> examples) {
            Category category = answer;
            double confidence;
            boolean needsReview;
            if (answer == Category.INCOME && !moneyIn) {
                // Impossible answer: money going out is never income. Keep the transaction for a
                // human.
                category = Category.OTHER;
                confidence = 0.0;
                needsReview = true;
            } else {
                confidence = LlmConfidence.score(answer, examples);
                needsReview =
                        answer == Category.OTHER || confidence < properties.autoAcceptConfidence();
            }
            return new CategorizationUpdate(
                    transaction.id(),
                    category,
                    null,
                    BigDecimal.valueOf(confidence).setScale(3, RoundingMode.HALF_UP),
                    CategorizationSource.LLM,
                    needsReview,
                    properties.model(),
                    properties.promptVersion());
        }
    }
}

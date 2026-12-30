package com.medj.ai_bank_statement_analyzer.enrichment;

import com.medj.ai_bank_statement_analyzer.shared.identity.UserId;
import com.medj.ai_bank_statement_analyzer.shared.taxonomy.Category;
import java.math.BigDecimal;
import java.util.Map;
import java.util.Optional;

/**
 * Runs the categorization pipeline on a description without saving anything.
 *
 * <p>The evaluation module uses it to measure the pipeline. It goes through exactly the same code as the
 * categorization of imported transactions.
 */
public interface PipelineProbe {

    /**
     * Which stages run. The LLM receives retrieved examples only if the kNN stage runs.
     *
     * @param rules the user's exact rules and the global rules
     * @param knn the nearest labeled examples
     * @param llm the language model
     */
    record Stages(boolean rules, boolean knn, boolean llm) {}

    /**
     * What is classified.
     *
     * @param rawDescription the description as printed on the statement
     * @param amount the signed amount, negative for a debit
     */
    record Input(String rawDescription, BigDecimal amount) {}

    /**
     * What the pipeline decided.
     *
     * @param category the category, or null if no stage could decide
     * @param stage the stage that decided: RULE, KNN, LLM, or NONE
     * @param needsReview true if a human has to look at it (always true when unresolved)
     * @param reachedLlm true if rules and kNN did not decide and the language model stage was run
     * @param degraded true if a stage failed (embedding model or language model unavailable), which makes
     *     the outcome unreliable
     * @param latencyMillis time spent classifying, in milliseconds
     */
    record Outcome(
            Category category,
            String stage,
            boolean needsReview,
            boolean reachedLlm,
            boolean degraded,
            long latencyMillis) {}

    /**
     * Classifies one description.
     *
     * @param user the user whose rules and examples apply
     * @param stages the stages to run
     * @param input the description and amount
     * @return the outcome
     */
    Outcome probe(UserId user, Stages stages, Input input);

    /**
     * Checks that the shared examples in the database are exactly those of {@code seed.jsonl}.
     *
     * @return a description of the difference, or empty if they match
     */
    //Optional<String> checkSharedExamples();

    /**
     * The settings that influence the results, for the report: models, prompt version, thresholds.
     *
     * @return settings in a stable order
     */
    Map<String, String> settings();
}
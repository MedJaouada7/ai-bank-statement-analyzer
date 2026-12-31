package com.medj.ai_bank_statement_analyzer.evaluation.domain;

import com.medj.ai_bank_statement_analyzer.shared.taxonomy.Category;

/**
 * What the pipeline did with one item.
 *
 * @param item the item
 * @param predicted the category chosen, or null if no stage decided
 * @param stage the deciding stage (RULE, KNN, LLM) or NONE
 * @param needsReview true if a human has to look at it
 * @param reachedLlm true if the language model stage was run
 * @param latencyMillis time spent classifying
 * @param seenMerchant true if the item's merchant group appears in the seed set
 */
public record ItemResult(
        EvalItem item,
        Category predicted,
        String stage,
        boolean needsReview,
        boolean reachedLlm,
        long latencyMillis,
        boolean seenMerchant) {

    /** True if the predicted category is the expected one. An unresolved item is wrong. */
    public boolean correct() {
        return predicted == item.expected();
    }

    /** True if a stage chose a category, whether or not it needs review. */
    public boolean answered() {
        return predicted != null;
    }

    /** True if a category was chosen and no human has to look at it. */
    public boolean autoAccepted() {
        return answered() && !needsReview;
    }
}

package com.medj.ai_bank_statement_analyzer.evaluation.domain;

import com.medj.ai_bank_statement_analyzer.shared.taxonomy.Category;

/**
 * Precision and recall of one category.
 *
 * @param category the category
 * @param support how many items really have this category
 * @param predicted how many items were given this category
 * @param truePositives how many items were given this category and really have it
 */
public record ClassMetrics(Category category, int support, int predicted, int truePositives) {

    /** Of the items given this category, the share that really have it. 0 if none was given. */
    public double precision() {
        return predicted == 0 ? 0 : (double) truePositives / predicted;
    }

    /**
     * Of the items that really have this category, the share that was found. Unresolved items count
     * as missed.
     */
    public double recall() {
        return support == 0 ? 0 : (double) truePositives / support;
    }

    /** The harmonic mean of precision and recall. */
    public double f1() {
        double p = precision();
        double r = recall();
        return p + r == 0 ? 0 : 2 * p * r / (p + r);
    }
}

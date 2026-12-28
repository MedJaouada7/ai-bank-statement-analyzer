package com.medj.ai_bank_statement_analyzer.enrichment.domain;

import com.medj.ai_bank_statement_analyzer.shared.taxonomy.Category;
import java.util.List;

/**
 * Scores an answer of the language model by how well the labeled examples shown to it agree.
 *
 * <p>A small local model cannot report a reliable confidence, so the score comes from
 * corroboration: without agreeing examples an answer is only a suggestion.
 */
public final class LlmConfidence {

    /** Score of an answer that no example supports. */
    public static final double BASE = 0.50;

    /** Added when every example agrees with the answer. */
    public static final double SUPPORT_WEIGHT = 0.30;

    /** Upper limit for the answer {@code OTHER}, which always means "unclear". */
    public static final double OTHER_CAP = 0.40;

    private LlmConfidence() {}

    /**
     * Computes the score of an answer.
     *
     * @param answer the category chosen by the model
     * @param examples the labeled examples that were shown to the model
     * @return a value between {@link #BASE} and {@code BASE + SUPPORT_WEIGHT}, or at most {@link
     *     #OTHER_CAP} for {@code OTHER}
     */
    public static double score(Category answer, List<KnnNeighbor> examples) {
        double total = 0;
        double agreeing = 0;
        for (KnnNeighbor example : examples) {
            total += example.similarity();
            if (example.category() == answer) {
                agreeing += example.similarity();
            }
        }
        double support = total == 0 ? 0 : agreeing / total;
        double score = BASE + SUPPORT_WEIGHT * support;
        if (answer == Category.OTHER) {
            score = Math.min(score, OTHER_CAP);
        }
        return Math.min(1.0, score);
    }

    /**
     * Counts the examples that support an answer.
     *
     * @param answer the category chosen by the model
     * @param examples the labeled examples that were shown to the model
     * @return how many of the examples have the same category as the answer
     */
    public static int agreeingCount(Category answer, List<KnnNeighbor> examples) {
        return (int) examples.stream().filter(example -> example.category() == answer).count();
    }
}

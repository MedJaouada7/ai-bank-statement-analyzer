package com.medj.ai_bank_statement_analyzer.evaluation.domain;

import com.medj.ai_bank_statement_analyzer.shared.taxonomy.Category;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Computes the metrics of a list of results. Pure arithmetic, no framework. */
public final class MetricsCalculator {

    /** Index of the "unresolved" column in the confusion matrix. */
    public static final int UNRESOLVED = Category.values().length;

    private MetricsCalculator() {}

    /**
     * Computes all metrics.
     *
     * @param results one result per item
     * @return the metrics
     */
    public static Metrics compute(List<ItemResult> results) {
        int categories = Category.values().length;
        int correct = 0;
        int answered = 0;
        int autoAccepted = 0;
        int autoAcceptedCorrect = 0;
        int reachedLlm = 0;
        int seen = 0;
        int seenCorrect = 0;
        int unseen = 0;
        int unseenCorrect = 0;
        int[] support = new int[categories];
        int[] predicted = new int[categories];
        int[] truePositives = new int[categories];
        Map<String, int[]> stages = new TreeMap<>();
        Map<String, int[]> tags = new TreeMap<>();
        List<Long> latencies = new ArrayList<>();

        for (ItemResult result : results) {
            boolean ok = result.correct();
            if (ok) {
                correct++;
            }
            if (result.answered()) {
                answered++;
                predicted[result.predicted().ordinal()]++;
                if (ok) {
                    truePositives[result.predicted().ordinal()]++;
                }
                tally(stages, result.stage(), ok);
            }
            if (result.autoAccepted()) {
                autoAccepted++;
                if (ok) {
                    autoAcceptedCorrect++;
                }
            }
            if (result.reachedLlm()) {
                reachedLlm++;
            }
            if (result.seenMerchant()) {
                seen++;
                if (ok) {
                    seenCorrect++;
                }
            } else {
                unseen++;
                if (ok) {
                    unseenCorrect++;
                }
            }
            support[result.item().expected().ordinal()]++;
            result.item().tags().forEach(tag -> tally(tags, tag, ok));
            latencies.add(result.latencyMillis());
        }

        List<ClassMetrics> classes = new ArrayList<>();
        double f1Sum = 0;
        int classesWithSupport = 0;
        for (Category category : Category.values()) {
            int i = category.ordinal();
            if (support[i] == 0 && predicted[i] == 0) {
                continue;
            }
            ClassMetrics metrics =
                    new ClassMetrics(category, support[i], predicted[i], truePositives[i]);
            classes.add(metrics);
            if (support[i] > 0) {
                f1Sum += metrics.f1();
                classesWithSupport++;
            }
        }

        Collections.sort(latencies);
        return new Metrics(
                new Rate(correct, results.size()),
                new Rate(correct, answered),
                new Rate(answered, results.size()),
                new Rate(autoAccepted, results.size()),
                new Rate(autoAcceptedCorrect, autoAccepted),
                new Rate(reachedLlm, results.size()),
                new Rate(seenCorrect, seen),
                new Rate(unseenCorrect, unseen),
                classesWithSupport == 0 ? 0 : f1Sum / classesWithSupport,
                List.copyOf(classes),
                rates(stages),
                rates(tags),
                percentile(latencies, 0.50),
                percentile(latencies, 0.95));
    }

    /**
     * Builds the confusion matrix. Rows are the expected categories, columns the predicted ones,
     * and the last column ({@link #UNRESOLVED}) counts items that got no category.
     *
     * @param results one result per item
     * @return a matrix of size categories by categories plus one
     */
    public static int[][] confusion(List<ItemResult> results) {
        int categories = Category.values().length;
        int[][] matrix = new int[categories][categories + 1];
        for (ItemResult result : results) {
            int column = result.answered() ? result.predicted().ordinal() : UNRESOLVED;
            matrix[result.item().expected().ordinal()][column]++;
        }
        return matrix;
    }

    private static void tally(Map<String, int[]> counts, String key, boolean ok) {
        int[] count = counts.computeIfAbsent(key, k -> new int[2]); // {total, correct}
        count[0]++;
        if (ok) {
            count[1]++;
        }
    }

    private static Map<String, Rate> rates(Map<String, int[]> counts) {
        Map<String, Rate> rates = new LinkedHashMap<>();
        counts.forEach((key, count) -> rates.put(key, new Rate(count[1], count[0])));
        return rates;
    }

    /** Nearest-rank percentile of a sorted list. */
    private static long percentile(List<Long> sorted, double p) {
        if (sorted.isEmpty()) {
            return 0;
        }
        int rank = (int) Math.ceil(p * sorted.size());
        return sorted.get(Math.max(1, rank) - 1);
    }
}

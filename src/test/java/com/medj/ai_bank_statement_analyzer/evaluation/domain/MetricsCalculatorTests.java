package com.medj.ai_bank_statement_analyzer.evaluation.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import com.medj.ai_bank_statement_analyzer.shared.taxonomy.Category;
import java.math.BigDecimal;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class MetricsCalculatorTests {

    private static ItemResult result(
            String id,
            Category expected,
            Category predicted,
            String stage,
            boolean needsReview,
            boolean reachedLlm,
            boolean seen,
            long latency,
            String... tags) {
        EvalItem item =
                new EvalItem(
                        id,
                        Split.VALIDATION,
                        "G" + id,
                        "raw " + id,
                        BigDecimal.valueOf(-1),
                        expected,
                        Set.of(tags));
        return new ItemResult(item, predicted, stage, needsReview, reachedLlm, latency, seen);
    }

    /*
     * 1 DINING    -> DINING     RULE  auto    seen    10 ms
     * 2 DINING    -> GROCERIES  LLM   review  seen    20 ms  injection
     * 3 GROCERIES -> GROCERIES  KNN   auto    seen    30 ms
     * 4 GROCERIES -> unresolved NONE  review  unseen  40 ms
     * 5 FUEL      -> DINING     LLM   auto    unseen  50 ms   (wrong and auto-accepted)
     * 6 FUEL      -> FUEL       LLM   auto    unseen 100 ms  injection
     * Items 2, 4, 5 and 6 reached the LLM stage.
     */
    private static final List<ItemResult> RESULTS =
            List.of(
                    result("1", Category.DINING, Category.DINING, "RULE", false, false, true, 10),
                    result(
                            "2",
                            Category.DINING,
                            Category.GROCERIES,
                            "LLM",
                            true,
                            true,
                            true,
                            20,
                            "injection"),
                    result(
                            "3",
                            Category.GROCERIES,
                            Category.GROCERIES,
                            "KNN",
                            false,
                            false,
                            true,
                            30),
                    result("4", Category.GROCERIES, null, "NONE", true, true, false, 40),
                    result("5", Category.FUEL, Category.DINING, "LLM", false, true, false, 50),
                    result(
                            "6",
                            Category.FUEL,
                            Category.FUEL,
                            "LLM",
                            false,
                            true,
                            false,
                            100,
                            "injection"));

    @Test
    void theHeadlineRatesCountUnresolvedItemsAsWrong() {
        Metrics metrics = MetricsCalculator.compute(RESULTS);

        assertThat(metrics.accuracy()).isEqualTo(new Rate(3, 6));
        assertThat(metrics.accuracyOnAnswered()).isEqualTo(new Rate(3, 5));
        assertThat(metrics.coverage()).isEqualTo(new Rate(5, 6));
        assertThat(metrics.autoAcceptCoverage()).isEqualTo(new Rate(4, 6));
        assertThat(metrics.autoAcceptPrecision()).isEqualTo(new Rate(3, 4));
        assertThat(metrics.llmReach()).isEqualTo(new Rate(4, 6));
    }

    @Test
    void seenAndUnseenMerchantsAreSeparated() {
        Metrics metrics = MetricsCalculator.compute(RESULTS);

        assertThat(metrics.seenAccuracy()).isEqualTo(new Rate(2, 3));
        assertThat(metrics.unseenAccuracy()).isEqualTo(new Rate(1, 3));
    }

    @Test
    void stagesAndTagsAreReportedSeparately() {
        Metrics metrics = MetricsCalculator.compute(RESULTS);

        assertThat(metrics.byStage())
                .containsEntry("RULE", new Rate(1, 1))
                .containsEntry("KNN", new Rate(1, 1))
                .containsEntry("LLM", new Rate(1, 3))
                .doesNotContainKey("NONE");
        assertThat(metrics.byTag()).containsEntry("injection", new Rate(1, 2));
    }

    @Test
    void classMetricsAndMacroF1MatchTheHandComputedValues() {
        Metrics metrics = MetricsCalculator.compute(RESULTS);

        ClassMetrics fuel =
                metrics.classes().stream()
                        .filter(c -> c.category() == Category.FUEL)
                        .findFirst()
                        .orElseThrow();
        assertThat(fuel.precision()).isCloseTo(1.0, within(1e-9));
        assertThat(fuel.recall()).isCloseTo(0.5, within(1e-9));
        assertThat(fuel.f1()).isCloseTo(2.0 / 3.0, within(1e-9));
        // DINING 0.5, GROCERIES 0.5, FUEL 0.6667 -> mean 0.5556
        assertThat(metrics.macroF1()).isCloseTo(0.5556, within(1e-3));
        assertThat(metrics.classes())
                .extracting(ClassMetrics::category)
                .containsExactly(Category.GROCERIES, Category.DINING, Category.FUEL);
    }

    @Test
    void latencyPercentilesUseTheNearestRank() {
        Metrics metrics = MetricsCalculator.compute(RESULTS);

        assertThat(metrics.latencyP50()).isEqualTo(30); // rank ceil(0.5 * 6) = 3
        assertThat(metrics.latencyP95()).isEqualTo(100); // rank ceil(0.95 * 6) = 6
    }

    @Test
    void theConfusionMatrixHasRowsForExpectedAndAColumnForUnresolved() {
        int[][] matrix = MetricsCalculator.confusion(RESULTS);

        assertThat(matrix[Category.DINING.ordinal()][Category.DINING.ordinal()]).isEqualTo(1);
        assertThat(matrix[Category.DINING.ordinal()][Category.GROCERIES.ordinal()]).isEqualTo(1);
        assertThat(matrix[Category.GROCERIES.ordinal()][Category.GROCERIES.ordinal()]).isEqualTo(1);
        assertThat(matrix[Category.GROCERIES.ordinal()][MetricsCalculator.UNRESOLVED]).isEqualTo(1);
        assertThat(matrix[Category.FUEL.ordinal()][Category.DINING.ordinal()]).isEqualTo(1);
        assertThat(matrix[Category.FUEL.ordinal()][Category.FUEL.ordinal()]).isEqualTo(1);
    }

    @Test
    void noResultsGiveZerosAndNoDivisionByZero() {
        Metrics metrics = MetricsCalculator.compute(List.of());

        assertThat(metrics.accuracy().value()).isZero();
        assertThat(metrics.macroF1()).isZero();
        assertThat(metrics.latencyP50()).isZero();
    }
}

package com.medj.ai_bank_statement_analyzer.enrichment.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import com.medj.ai_bank_statement_analyzer.shared.taxonomy.Category;
import java.util.List;
import org.junit.jupiter.api.Test;

class KnnVoterTests {

    private static final KnnParameters PARAMETERS = new KnnParameters(5, 0.80, 0.60);

    private static KnnNeighbor neighbor(Category category, String merchant, double similarity) {
        return new KnnNeighbor("example", category, merchant, similarity);
    }

    @Test
    void closeNeighborsThatAgreeAreAccepted() {
        KnnDecision decision =
                KnnVoter.decide(
                                List.of(
                                        neighbor(Category.DINING, "Starbucks", 0.91),
                                        neighbor(Category.DINING, "McDonald's", 0.86),
                                        neighbor(Category.GROCERIES, "Carrefour", 0.52)),
                                PARAMETERS)
                        .orElseThrow();

        assertThat(decision.category()).isEqualTo(Category.DINING);
        assertThat(decision.merchantName()).isEqualTo("Starbucks");
        assertThat(decision.agreement()).isCloseTo(1.0, within(1e-9));
        assertThat(decision.confidence()).isCloseTo(0.91, within(1e-9));
    }

    @Test
    void farNeighborsDoNotVote() {
        KnnDecision decision =
                KnnVoter.decide(
                                List.of(
                                        neighbor(Category.SHOPPING, "Amazon", 0.95),
                                        neighbor(Category.DINING, "Starbucks", 0.55),
                                        neighbor(Category.GROCERIES, "Carrefour", 0.50)),
                                PARAMETERS)
                        .orElseThrow();

        assertThat(decision.category()).isEqualTo(Category.SHOPPING);
    }

    @Test
    void closeNeighborsThatDisagreeAreRejected() {
        assertThat(
                        KnnVoter.decide(
                                List.of(
                                        neighbor(Category.DINING, "A", 0.90),
                                        neighbor(Category.GROCERIES, "B", 0.88)),
                                PARAMETERS))
                .isEmpty();
    }

    @Test
    void nothingCloseEnoughMeansNoDecision() {
        assertThat(KnnVoter.decide(List.of(neighbor(Category.DINING, "A", 0.70)), PARAMETERS))
                .isEmpty();
        assertThat(KnnVoter.decide(List.of(), PARAMETERS)).isEmpty();
    }

    @Test
    void aMajorityOfCloseNeighborsCanOutvoteTheClosestOne() {
        KnnDecision decision =
                KnnVoter.decide(
                                List.of(
                                        neighbor(Category.SHOPPING, "A", 0.95),
                                        neighbor(Category.DINING, "B", 0.82),
                                        neighbor(Category.DINING, "C", 0.81)),
                                PARAMETERS)
                        .orElseThrow();

        assertThat(decision.category()).isEqualTo(Category.DINING);
    }

    @Test
    void onlyTheKClosestNeighborsAreConsidered() {
        List<KnnNeighbor> neighbors =
                List.of(
                        neighbor(Category.SHOPPING, "A", 0.95),
                        neighbor(Category.SHOPPING, "B", 0.94),
                        neighbor(Category.DINING, "C", 0.93),
                        neighbor(Category.DINING, "D", 0.92),
                        neighbor(Category.DINING, "E", 0.91));

        assertThat(
                        KnnVoter.decide(neighbors, new KnnParameters(2, 0.80, 0.60))
                                .orElseThrow()
                                .category())
                .isEqualTo(Category.SHOPPING);
        assertThat(
                        KnnVoter.decide(neighbors, new KnnParameters(5, 0.80, 0.50))
                                .orElseThrow()
                                .category())
                .isEqualTo(Category.DINING);
    }

    @Test
    void roundingNoiseAboveOneIsClamped() {
        KnnDecision decision =
                KnnVoter.decide(List.of(neighbor(Category.FUEL, "Total", 1.0000001)), PARAMETERS)
                        .orElseThrow();

        assertThat(decision.confidence()).isLessThanOrEqualTo(1.0);
    }
}

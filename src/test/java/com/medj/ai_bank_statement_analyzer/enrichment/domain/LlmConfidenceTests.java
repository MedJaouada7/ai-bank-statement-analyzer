package com.medj.ai_bank_statement_analyzer.enrichment.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import com.medj.ai_bank_statement_analyzer.shared.taxonomy.Category;
import java.util.List;
import org.junit.jupiter.api.Test;

class LlmConfidenceTests {

    private static KnnNeighbor example(Category category, double similarity) {
        return new KnnNeighbor("example", category, null, similarity);
    }

    @Test
    void anAnswerWithoutExamplesGetsTheBaseScore() {
        assertThat(LlmConfidence.score(Category.DINING, List.of())).isCloseTo(0.50, within(1e-9));
    }

    @Test
    void examplesThatAllAgreeGiveTheMaximumScore() {
        List<KnnNeighbor> examples =
                List.of(example(Category.DINING, 0.9), example(Category.DINING, 0.8));

        assertThat(LlmConfidence.score(Category.DINING, examples)).isCloseTo(0.80, within(1e-9));
    }

    @Test
    void halfOfTheWeightedVoteGivesHalfOfTheBonus() {
        List<KnnNeighbor> examples =
                List.of(example(Category.DINING, 0.9), example(Category.GROCERIES, 0.9));

        assertThat(LlmConfidence.score(Category.DINING, examples)).isCloseTo(0.65, within(1e-9));
    }

    @Test
    void anAnswerThatContradictsTheExamplesStaysAtTheBase() {
        assertThat(LlmConfidence.score(Category.DINING, List.of(example(Category.GROCERIES, 0.9))))
                .isCloseTo(0.50, within(1e-9));
    }

    @Test
    void otherIsCappedEvenWhenTheExamplesAgree() {
        assertThat(LlmConfidence.score(Category.OTHER, List.of(example(Category.OTHER, 0.9))))
                .isCloseTo(0.40, within(1e-9));
    }

    @Test
    void countsTheExamplesThatAgreeWithTheAnswer() {
        List<KnnNeighbor> examples =
                List.of(
                        example(Category.DINING, 0.9),
                        example(Category.DINING, 0.8),
                        example(Category.GROCERIES, 0.9));

        assertThat(LlmConfidence.agreeingCount(Category.DINING, examples)).isEqualTo(2);
        assertThat(LlmConfidence.agreeingCount(Category.FUEL, examples)).isZero();
    }
}

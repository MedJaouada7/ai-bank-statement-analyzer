package com.medj.ai_bank_statement_analyzer.evaluation.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import org.junit.jupiter.api.Test;

class RateTests {

    @Test
    void theValueIsTheProportion() {
        assertThat(new Rate(17, 19).value()).isCloseTo(0.8947, within(1e-3));
        assertThat(new Rate(0, 0).value()).isZero();
    }

    @Test
    void theIntervalMatchesTheKnownWilsonValues() {
        Rate rate = new Rate(17, 19);

        assertThat(rate.low()).isCloseTo(0.686, within(0.005));
        assertThat(rate.high()).isCloseTo(0.971, within(0.005));
    }

    @Test
    void theIntervalStaysInsideZeroAndOneAndIsWideForFewItems() {
        assertThat(new Rate(0, 10).low()).isZero();
        assertThat(new Rate(10, 10).high()).isLessThanOrEqualTo(1.0);
        assertThat(new Rate(5, 10).high() - new Rate(5, 10).low())
                .isGreaterThan(new Rate(500, 1000).high() - new Rate(500, 1000).low());
    }
}

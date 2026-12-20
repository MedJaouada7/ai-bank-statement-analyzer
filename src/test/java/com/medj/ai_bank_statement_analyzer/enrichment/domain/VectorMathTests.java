package com.medj.ai_bank_statement_analyzer.enrichment.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import org.junit.jupiter.api.Test;

class VectorMathTests {

    @Test
    void identicalDirectionIsOneEvenWhenTheLengthDiffers() {
        assertThat(VectorMath.cosine(new float[] {1, 2, 3}, new float[] {2, 4, 6}))
                .isCloseTo(1.0, within(1e-9));
    }

    @Test
    void perpendicularVectorsAreZeroAndOppositeVectorsAreMinusOne() {
        assertThat(VectorMath.cosine(new float[] {1, 0}, new float[] {0, 1}))
                .isCloseTo(0.0, within(1e-9));
        assertThat(VectorMath.cosine(new float[] {1, 0}, new float[] {-1, 0}))
                .isCloseTo(-1.0, within(1e-9));
    }

    @Test
    void aZeroVectorHasNoDirection() {
        assertThat(VectorMath.cosine(new float[] {0, 0}, new float[] {1, 1})).isZero();
    }

    @Test
    void differentDimensionsAreRejected() {
        assertThatThrownBy(() -> VectorMath.cosine(new float[] {1}, new float[] {1, 2}))
                .isInstanceOf(IllegalArgumentException.class);
    }
}

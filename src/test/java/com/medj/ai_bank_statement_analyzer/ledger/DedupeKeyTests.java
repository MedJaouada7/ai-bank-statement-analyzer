package com.medj.ai_bank_statement_analyzer.ledger;

import static org.assertj.core.api.Assertions.assertThat;

import com.medj.ai_bank_statement_analyzer.ledger.domain.DedupeKey;
import java.math.BigDecimal;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class DedupeKeyTests {

    private static final LocalDate DATE = LocalDate.of(2025, 10, 14);
    private static final BigDecimal AMOUNT = new BigDecimal("-42.30");
    private static final String CONTENT = DedupeKey.contentKey(DATE, AMOUNT, "CARREFOUR MARKET");

    // ---- contentKey ----

    @Test
    void contentKeyIgnoresCaseAndWhitespace() {
        String lower = DedupeKey.contentKey(DATE, AMOUNT, "carrefour market");
        String upper = DedupeKey.contentKey(DATE, AMOUNT, "CARREFOUR MARKET");
        String spaced = DedupeKey.contentKey(DATE, AMOUNT, "  Carrefour   Market ");

        assertThat(lower).isEqualTo(upper);
        assertThat(spaced).isEqualTo(upper);
    }

    @Test
    void contentKeyIgnoresTheScaleOfTheAmount() {
        assertThat(DedupeKey.contentKey(DATE, new BigDecimal("-42.3"), "X"))
                .isEqualTo(DedupeKey.contentKey(DATE, new BigDecimal("-42.30"), "X"));
        assertThat(DedupeKey.contentKey(DATE, new BigDecimal("100"), "X"))
                .isEqualTo(DedupeKey.contentKey(DATE, new BigDecimal("100.00"), "X"));
        assertThat(DedupeKey.contentKey(DATE, BigDecimal.ZERO, "X"))
                .isEqualTo(DedupeKey.contentKey(DATE, new BigDecimal("0.00"), "X"));
    }

    @Test
    void contentKeyKeepsDifferentTransactionsApart() {
        assertThat(DedupeKey.contentKey(DATE.plusDays(1), AMOUNT, "CARREFOUR MARKET"))
                .isNotEqualTo(CONTENT);
        assertThat(DedupeKey.contentKey(DATE, new BigDecimal("-42.31"), "CARREFOUR MARKET"))
                .isNotEqualTo(CONTENT);
        // a refund of the same amount is not a duplicate of the purchase
        assertThat(DedupeKey.contentKey(DATE, AMOUNT.negate(), "CARREFOUR MARKET"))
                .isNotEqualTo(CONTENT);
        assertThat(DedupeKey.contentKey(DATE, AMOUNT, "CARREFOUR CITY")).isNotEqualTo(CONTENT);
    }

    // ---- hash ----

    @Test
    void hashIsStable() {
        String first = DedupeKey.hash(1L, CONTENT, 1);
        String second = DedupeKey.hash(1L, CONTENT, 1);

        assertThat(second).isEqualTo(first);
        assertThat(first).matches("[0-9a-f]{64}");
    }

    @Test
    void hashDiffersWhenTheOccurrenceDiffers() {
        assertThat(DedupeKey.hash(1L, CONTENT, 1)).isNotEqualTo(DedupeKey.hash(1L, CONTENT, 2));
    }

    @Test
    void hashDiffersWhenTheAccountDiffers() {
        assertThat(DedupeKey.hash(1L, CONTENT, 1)).isNotEqualTo(DedupeKey.hash(2L, CONTENT, 1));
    }

    @Test
    void hashSchemeHasNotChanged() {
        // Pinned value: SHA-256 of "1|2025-10-14|-42.3|CARREFOUR MARKET|1".
        // If this fails, the dedupe scheme changed. Keys already stored in the database would no
        // longer
        // match, and re-importing an old statement would create duplicates. Change it only together
        // with
        // a data migration.
        assertThat(DedupeKey.hash(1L, CONTENT, 1))
                .isEqualTo("3dbec36efd276b3308c396517f1954ec1c8b08a32328351f5fefb0d6110f2cfd");
    }
}

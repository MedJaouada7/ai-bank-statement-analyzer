package com.medj.ai_bank_statement_analyzer.ingestion;

import static org.assertj.core.api.Assertions.assertThat;

import com.medj.ai_bank_statement_analyzer.ingestion.domain.ParsedStatement;
import com.medj.ai_bank_statement_analyzer.ingestion.domain.ParsedTransaction;
import com.medj.ai_bank_statement_analyzer.ingestion.domain.Reconciler;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Covers the reconciliation rules: opening balance plus movements must equal the closing balance,
 * and printed totals, when the statement has them, must match the extracted rows.
 */
class ReconcilerTests {

    // Opening 1000.00, movements -42.30 + 2100.00 - 57.70 = 2000.00, so closing is 3000.00.
    // Extracted debits are 100.00 and extracted credits are 2100.00.
    private static final List<ParsedTransaction> TRANSACTIONS =
            List.of(
                    new ParsedTransaction(
                            LocalDate.of(2025, 10, 1),
                            new BigDecimal("-42.30"),
                            "CARREFOUR MARKET"),
                    new ParsedTransaction(
                            LocalDate.of(2025, 10, 2),
                            new BigDecimal("2100.00"),
                            "SALAIRE ACME SAS"),
                    new ParsedTransaction(
                            LocalDate.of(2025, 10, 3), new BigDecimal("-57.70"), "SNCF INTERNET"));

    private static ParsedStatement statement(
            String closing, String printedDebits, String printedCredits) {
        return new ParsedStatement(
                LocalDate.of(2025, 10, 1),
                LocalDate.of(2025, 10, 31),
                new BigDecimal("1000.00"),
                new BigDecimal(closing),
                printedDebits == null ? null : new BigDecimal(printedDebits),
                printedCredits == null ? null : new BigDecimal(printedCredits),
                TRANSACTIONS,
                List.of());
    }

    @Test
    void matchingStatementIsVerified() {
        Reconciler.Result result = Reconciler.reconcile(statement("3000.00", "100.00", "2100.00"));

        assertThat(result.verified()).isTrue();
        assertThat(result.difference()).isEqualByComparingTo("0");
    }

    @Test
    void wrongClosingBalanceIsAMismatchWithTheRightDifference() {
        Reconciler.Result result = Reconciler.reconcile(statement("3010.00", "100.00", "2100.00"));

        assertThat(result.verified()).isFalse();
        assertThat(result.difference()).isEqualByComparingTo("10.00");
    }

    @Test
    void printedDebitTotalOffByOneCentIsAMismatchEvenWhenBalancesMatch() {
        Reconciler.Result result = Reconciler.reconcile(statement("3000.00", "100.01", "2100.00"));

        assertThat(result.verified()).isFalse();
        assertThat(result.difference()).isEqualByComparingTo("-0.01");
    }

    @Test
    void printedCreditTotalOffByOneCentIsAMismatchEvenWhenBalancesMatch() {
        Reconciler.Result result = Reconciler.reconcile(statement("3000.00", "100.00", "2100.01"));

        assertThat(result.verified()).isFalse();
        assertThat(result.difference()).isEqualByComparingTo("-0.01");
    }

    @Test
    void statementWithoutPrintedTotalsReconcilesOnBalancesAlone() {
        Reconciler.Result result = Reconciler.reconcile(statement("3000.00", null, null));

        assertThat(result.verified()).isTrue();
        assertThat(result.difference()).isEqualByComparingTo("0");
    }
}

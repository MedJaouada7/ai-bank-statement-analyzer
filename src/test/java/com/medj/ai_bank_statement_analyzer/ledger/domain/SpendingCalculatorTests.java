package com.medj.ai_bank_statement_analyzer.ledger.domain;

import static org.assertj.core.api.Assertions.assertThat;

import com.medj.ai_bank_statement_analyzer.ledger.SpendingApi.CategoryChange;
import com.medj.ai_bank_statement_analyzer.ledger.SpendingApi.CategoryTotal;
import com.medj.ai_bank_statement_analyzer.ledger.SpendingApi.MerchantTotal;
import com.medj.ai_bank_statement_analyzer.ledger.SpendingApi.MonthTotal;
import com.medj.ai_bank_statement_analyzer.ledger.SpendingApi.PeriodComparison;
import com.medj.ai_bank_statement_analyzer.ledger.SpendingApi.SpendingSummary;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class SpendingCalculatorTests {

    private static SpendingRow row(String date, String amount, String category, String merchant) {
        return new SpendingRow(LocalDate.parse(date), new BigDecimal(amount), category, merchant);
    }

    private static final List<SpendingRow> OCTOBER =
            List.of(
                    row("2025-10-01", "-42.30", "GROCERIES", "Carrefour"),
                    row("2025-10-05", "-10.00", "GROCERIES", "Carrefour"),
                    row("2025-10-06", "-5.00", null, "ZARA FRANCE"),
                    row("2025-10-28", "2100.00", "INCOME", "Salary"),
                    row("2025-11-02", "20.00", null, "REFUND SHOP"));

    @Test
    void totalsSeparateSpendingFromIncome() {
        SpendingSummary summary = SpendingCalculator.summarize(OCTOBER, null, null);

        assertThat(summary.totalSpent()).isEqualByComparingTo("57.30");
        assertThat(summary.totalReceived()).isEqualByComparingTo("2120.00");
        assertThat(summary.transactionCount()).isEqualTo(5);
        assertThat(summary.uncategorizedCount()).isEqualTo(2);
    }

    @Test
    void categoriesAreSortedAndAddUpToTheTotalSpent() {
        SpendingSummary summary = SpendingCalculator.summarize(OCTOBER, null, null);

        assertThat(summary.byCategory())
                .extracting(CategoryTotal::category)
                .containsExactly("GROCERIES", "UNCATEGORIZED");
        assertThat(summary.byCategory().get(0).total()).isEqualByComparingTo("52.30");
        assertThat(summary.byCategory().get(0).count()).isEqualTo(2);
        BigDecimal sum =
                summary.byCategory().stream()
                        .map(CategoryTotal::total)
                        .reduce(BigDecimal.ZERO, BigDecimal::add);
        assertThat(sum).isEqualByComparingTo(summary.totalSpent());
    }

    @Test
    void merchantsAreGroupedAndRanked() {
        SpendingSummary summary = SpendingCalculator.summarize(OCTOBER, null, null);

        assertThat(summary.topMerchants())
                .extracting(MerchantTotal::merchant)
                .containsExactly("Carrefour", "ZARA FRANCE");
        assertThat(summary.topMerchants().get(0).total()).isEqualByComparingTo("52.30");
    }

    @Test
    void monthsAreOrderedAndKeepSpentAndReceivedApart() {
        SpendingSummary summary = SpendingCalculator.summarize(OCTOBER, null, null);

        assertThat(summary.byMonth())
                .extracting(MonthTotal::month)
                .containsExactly("2025-10", "2025-11");
        assertThat(summary.byMonth().get(0).spent()).isEqualByComparingTo("57.30");
        assertThat(summary.byMonth().get(0).received()).isEqualByComparingTo("2100.00");
        assertThat(summary.byMonth().get(1).received()).isEqualByComparingTo("20.00");
    }

    @Test
    void anEmptyPeriodGivesZerosAndEmptyLists() {
        SpendingSummary summary = SpendingCalculator.summarize(List.of(), null, null);

        assertThat(summary.totalSpent()).isEqualByComparingTo("0");
        assertThat(summary.byCategory()).isEmpty();
        assertThat(summary.byMonth()).isEmpty();
    }

    @Test
    void comparisonOrdersChangesByTheirSize() {
        SpendingSummary a = SpendingCalculator.summarize(OCTOBER, null, null);
        SpendingSummary b =
                SpendingCalculator.summarize(
                        List.of(
                                row("2025-11-03", "-30.00", "GROCERIES", "Lidl"),
                                row("2025-11-09", "-12.00", "DINING", "Pizza")),
                        null,
                        null);

        PeriodComparison comparison = SpendingCalculator.compare(a, b);

        assertThat(comparison.changes())
                .extracting(CategoryChange::category)
                .containsExactly("GROCERIES", "DINING", "UNCATEGORIZED");
        assertThat(comparison.changes().get(0).difference()).isEqualByComparingTo("-22.30");
    }
}

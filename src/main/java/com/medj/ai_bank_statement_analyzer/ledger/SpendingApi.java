package com.medj.ai_bank_statement_analyzer.ledger;

import com.medj.ai_bank_statement_analyzer.shared.identity.UserId;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Exposes spending analysis operations for a user's bank account.
 *
 * <p>Provides aggregated spending summaries and comparisons between two periods, including
 * breakdowns by category, merchant, and month.
 */
public interface SpendingApi {

    /**
     * Generates a spending summary for the specified account and date range.
     *
     * <p>Transactions are aggregated to calculate total spending, total income, category totals,
     * top merchants, and monthly totals.
     *
     * @param owner the user who owns the account
     * @param accountId the identifier of the account to analyze
     * @param from the inclusive start date, or {@code null} for no lower bound
     * @param to the inclusive end date, or {@code null} for no upper bound
     * @return the aggregated spending summary
     * @throws com.medj.ai_bank_statement_analyzer.shared.error.NotFoundException if the account
     *     does not exist or does not belong to the specified user
     * @throws com.medj.ai_bank_statement_analyzer.shared.error.BusinessRuleException if both dates
     *     are provided and {@code from} is after {@code to}
     */
    SpendingSummary summarize(UserId owner, long accountId, LocalDate from, LocalDate to);

    /**
     * Compares spending across two periods for the specified account.
     *
     * <p>Returns the individual summary for each period together with the spending difference for
     * every category present in either period.
     *
     * @param owner the user who owns the account
     * @param accountId the identifier of the account to analyze
     * @param fromA the inclusive start date of period A, or {@code null} for no lower bound
     * @param toA the inclusive end date of period A, or {@code null} for no upper bound
     * @param fromB the inclusive start date of period B, or {@code null} for no lower bound
     * @param toB the inclusive end date of period B, or {@code null} for no upper bound
     * @return the summaries of both periods and the spending changes by category
     * @throws com.medj.ai_bank_statement_analyzer.shared.error.NotFoundException if the account
     *     does not exist or does not belong to the specified user
     * @throws com.medj.ai_bank_statement_analyzer.shared.error.BusinessRuleException if either
     *     period has a start date after its end date
     */
    PeriodComparison compare(
            UserId owner,
            long accountId,
            LocalDate fromA,
            LocalDate toA,
            LocalDate fromB,
            LocalDate toB);

    /**
     * Represents the aggregated spending for a single category.
     *
     * @param category the category name; {@code UNCATEGORIZED} for transactions without a
     *     categorization
     * @param total the sum of the transaction amounts in this category
     * @param count the number of transactions included in the total
     */
    /** category is UNCATEGORIZED for transactions without a categorization. */
    record CategoryTotal(String category, BigDecimal total, int count) {}

    /**
     * Represents the aggregated spending associated with a merchant.
     *
     * @param merchant the merchant name
     * @param total the total amount spent at this merchant
     * @param count the number of transactions associated with this merchant
     */
    record MerchantTotal(String merchant, BigDecimal total, int count) {}

    /**
     * Represents the spending and income totals for a calendar month.
     *
     * @param month the month represented as a {@link java.time.YearMonth} string (yyyy-MM)
     * @param spent the total amount debited during the month
     * @param received the total amount credited during the month
     */
    record MonthTotal(String month, BigDecimal spent, BigDecimal received) {}

    /**
     * Contains the aggregated financial activity for a specified period.
     *
     * @param from the requested start date, or {@code null} if no lower bound was specified
     * @param to the requested end date, or {@code null} if no upper bound was specified
     * @param totalSpent the sum of debit transaction amounts, expressed as a positive value
     * @param totalReceived the sum of credit transaction amounts
     * @param transactionCount the total number of transactions included in the summary
     * @param uncategorizedCount the number of transactions without an assigned category
     * @param byCategory spending totals grouped by category, ordered by amount descending
     * @param topMerchants the ten merchants with the highest spending, ordered by amount descending
     * @param byMonth spending and income totals grouped by calendar month, in chronological order
     */
    record SpendingSummary(
            LocalDate from,
            LocalDate to,
            BigDecimal totalSpent, // the sum of debits
            BigDecimal totalReceived, // the sum of credits
            int transactionCount,
            int uncategorizedCount,
            List<CategoryTotal> byCategory,
            List<MerchantTotal> topMerchants,
            List<MonthTotal> byMonth) {}

    /**
     * Represents the change in spending for a category between two periods.
     *
     * @param category the category being compared
     * @param periodA the total spending in period A
     * @param periodB the total spending in period B
     * @param difference the change in spending, calculated as {@code periodB - periodA}
     */
    record CategoryChange(
            String category, BigDecimal periodA, BigDecimal periodB, BigDecimal difference) {}

    /**
     * Contains two spending summaries and the differences between their category totals.
     *
     * @param periodA the spending summary for the first period
     * @param periodB the spending summary for the second period
     * @param changes the category spending differences between the two periods, ordered by absolute
     *     difference descending
     */
    record PeriodComparison(
            SpendingSummary periodA, SpendingSummary periodB, List<CategoryChange> changes) {}
}

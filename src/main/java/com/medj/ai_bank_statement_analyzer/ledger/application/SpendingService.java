package com.medj.ai_bank_statement_analyzer.ledger.application;

import com.medj.ai_bank_statement_analyzer.ledger.SpendingApi;
import com.medj.ai_bank_statement_analyzer.ledger.application.port.out.LedgerStorePort;
import com.medj.ai_bank_statement_analyzer.ledger.domain.SpendingCalculator;
import com.medj.ai_bank_statement_analyzer.shared.error.BusinessRuleException;
import com.medj.ai_bank_statement_analyzer.shared.error.NotFoundException;
import com.medj.ai_bank_statement_analyzer.shared.identity.UserId;
import java.time.LocalDate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Service responsible for orchestrating spending analysis operations.
 *
 * <p>Validates account ownership and requested date ranges, retrieves the required spending data
 * through {@link LedgerStorePort}, and delegates the aggregation and comparison calculations to
 * {@link SpendingCalculator}.
 */
@Service
class SpendingService implements SpendingApi {

    /** Fallback lower date bound used when no start date is specified. */
    private static final LocalDate EARLIEST = LocalDate.of(1900, 1, 1);

    /** Fallback upper date bound used when no end date is specified. */
    private static final LocalDate LATEST = LocalDate.of(2999, 12, 31);

    private final LedgerStorePort store;

    SpendingService(LedgerStorePort store) {
        this.store = store;
    }

    /**
     * {@inheritDoc}
     *
     * <p>First verifies that the requested account belongs to the specified user. Then validates
     * the date range, retrieves the corresponding spending rows, and delegates the aggregation to
     * {@link SpendingCalculator}.
     *
     * <p>When a date boundary is {@code null}, a fallback date is used for the persistence query
     * while the original {@code null} value is preserved in the resulting summary.
     */
    @Override
    @Transactional(readOnly = true)
    public SpendingSummary summarize(UserId owner, long accountId, LocalDate from, LocalDate to) {
        store.findAccount(owner, accountId)
                .orElseThrow(
                        () -> new NotFoundException("Account %d not found".formatted(accountId)));
        if (from != null && to != null && from.isAfter(to)) {
            throw new BusinessRuleException("'from' must not be after 'to'");
        }
        return SpendingCalculator.summarize(
                store.findSpendingRows(
                        accountId, from == null ? EARLIEST : from, to == null ? LATEST : to),
                from,
                to);
    }

    /**
     * {@inheritDoc}
     *
     * <p>Generates an individual summary for each period and delegates the category-level
     * comparison to {@link SpendingCalculator}.
     */
    @Override
    @Transactional(readOnly = true)
    public PeriodComparison compare(
            UserId owner,
            long accountId,
            LocalDate fromA,
            LocalDate toA,
            LocalDate fromB,
            LocalDate toB) {
        return SpendingCalculator.compare(
                summarize(owner, accountId, fromA, toA), summarize(owner, accountId, fromB, toB));
    }
}

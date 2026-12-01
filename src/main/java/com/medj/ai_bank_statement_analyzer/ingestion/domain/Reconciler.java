package com.medj.ai_bank_statement_analyzer.ingestion.domain;

import java.math.BigDecimal;

/** Handles the reconciliation logic for bank statements. */
public final class Reconciler {

    public record Result(boolean verified, BigDecimal difference) {}

    private Reconciler() {}

    /**
     * Opening + sum of amounts must equal closing. When the statement prints totals, they must
     * match too.
     */
    public static Result reconcile(ParsedStatement s) {
        BigDecimal sum =
                s.transactions().stream()
                        .map(ParsedTransaction::amount)
                        .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal difference = s.closingBalance().subtract(s.openingBalance().add(sum));
        if (difference.signum() != 0) {
            return new Result(false, difference);
        }
        BigDecimal debits =
                s.transactions().stream()
                        .map(ParsedTransaction::amount)
                        .filter(a -> a.signum() < 0)
                        .reduce(BigDecimal.ZERO, BigDecimal::add)
                        .negate();
        BigDecimal credits =
                s.transactions().stream()
                        .map(ParsedTransaction::amount)
                        .filter(a -> a.signum() > 0)
                        .reduce(BigDecimal.ZERO, BigDecimal::add);
        if (s.printedTotalDebits() != null && s.printedTotalDebits().compareTo(debits) != 0) {
            return new Result(false, debits.subtract(s.printedTotalDebits()));
        }
        if (s.printedTotalCredits() != null && s.printedTotalCredits().compareTo(credits) != 0) {
            return new Result(false, credits.subtract(s.printedTotalCredits()));
        }
        return new Result(true, BigDecimal.ZERO);
    }
}

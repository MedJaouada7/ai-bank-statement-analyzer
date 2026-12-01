package com.medj.ai_bank_statement_analyzer.ingestion.domain;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Represents a parsed bank statement with its details and transactions. */
public record ParsedStatement(
        LocalDate periodStart,
        LocalDate periodEnd,
        BigDecimal openingBalance,
        BigDecimal closingBalance,
        BigDecimal printedTotalDebits,
        BigDecimal printedTotalCredits, // nullable
        List<ParsedTransaction> transactions,
        List<ParseIssue> issues) {}

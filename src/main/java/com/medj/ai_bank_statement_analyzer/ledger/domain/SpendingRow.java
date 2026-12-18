package com.medj.ai_bank_statement_analyzer.ledger.domain;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * @param category the assigned category, or {@code null} if the transaction has no categorization
 */
public record SpendingRow(LocalDate date, BigDecimal amount, String category, String merchant) {}

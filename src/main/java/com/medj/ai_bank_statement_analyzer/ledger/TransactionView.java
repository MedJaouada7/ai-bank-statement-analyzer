package com.medj.ai_bank_statement_analyzer.ledger;

import java.math.BigDecimal;
import java.time.LocalDate;

public record TransactionView(
        long id,
        LocalDate date,
        String originalDescription,
        String normalizedDescription,
        BigDecimal amount,
        String currency) {}

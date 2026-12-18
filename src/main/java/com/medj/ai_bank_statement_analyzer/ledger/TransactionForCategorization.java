package com.medj.ai_bank_statement_analyzer.ledger;

import java.math.BigDecimal;

public record TransactionForCategorization(
        long id,
        String originalDescription,
        String normalizedDescription,
        BigDecimal amount,
        String mccCode) {}

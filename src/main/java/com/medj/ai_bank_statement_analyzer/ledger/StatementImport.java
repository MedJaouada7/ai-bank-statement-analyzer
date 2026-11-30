package com.medj.ai_bank_statement_analyzer.ledger;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record StatementImport(
        String fileName,
        String fileHash,
        LocalDate periodStart,
        LocalDate periodEnd,
        BigDecimal openingBalance,
        BigDecimal closingBalance,
        String reconciliationStatus,
        List<NewTransaction> transactions) {}

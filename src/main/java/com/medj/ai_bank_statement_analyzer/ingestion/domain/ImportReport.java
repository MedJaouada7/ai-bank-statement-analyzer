package com.medj.ai_bank_statement_analyzer.ingestion.domain;

import java.math.BigDecimal;
import java.util.List;

public record ImportReport(
        Long statementId,
        String status,
        String reconciliationStatus,
        BigDecimal difference,
        int imported,
        int duplicates,
        int rejected,
        List<ParseIssue> issues) {}

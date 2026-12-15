package com.medj.ai_bank_statement_analyzer.ledger;

import com.medj.ai_bank_statement_analyzer.shared.taxonomy.Category;
import java.math.BigDecimal;

public record CategorizationUpdate(
        long transactionId,
        Category category,
        String merchantName,
        BigDecimal confidence,
        CategorizationSource source,
        boolean needsReview,
        String model,
        String promptVersion) {}

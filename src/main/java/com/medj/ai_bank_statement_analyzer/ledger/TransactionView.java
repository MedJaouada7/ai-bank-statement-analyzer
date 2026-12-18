package com.medj.ai_bank_statement_analyzer.ledger;

import com.medj.ai_bank_statement_analyzer.shared.taxonomy.Category;
import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * @param category the assigned category, or {@code null} if the transaction has no categorization
 * @param merchantName the assigned merchant name, or {@code null} if the transaction has no
 *     categorization
 * @param source the categorization source, or {@code null} if the transaction has no categorization
 */
public record TransactionView(
        long id,
        LocalDate date,
        String originalDescription,
        String normalizedDescription,
        BigDecimal amount,
        String currency,
        Category category,
        String merchantName,
        CategorizationSource source,
        boolean needsReview) {}

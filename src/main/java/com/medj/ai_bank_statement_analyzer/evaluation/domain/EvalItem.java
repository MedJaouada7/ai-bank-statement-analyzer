package com.medj.ai_bank_statement_analyzer.evaluation.domain;

import com.medj.ai_bank_statement_analyzer.shared.taxonomy.Category;
import java.math.BigDecimal;
import java.util.Set;

/**
 * One labeled item of the dataset.
 *
 * @param id unique identifier
 * @param split the part of the dataset it belongs to
 * @param group the merchant group, which identifies the brand
 * @param rawDescription the description as printed on a statement
 * @param amount the signed amount, negative for a debit
 * @param expected the correct category
 * @param tags optional labels such as {@code injection} or {@code ambiguous}
 */
public record EvalItem(
        String id,
        Split split,
        String group,
        String rawDescription,
        BigDecimal amount,
        Category expected,
        Set<String> tags) {}

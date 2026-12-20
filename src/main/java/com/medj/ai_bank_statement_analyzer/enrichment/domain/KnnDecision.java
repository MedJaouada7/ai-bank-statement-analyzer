package com.medj.ai_bank_statement_analyzer.enrichment.domain;

import com.medj.ai_bank_statement_analyzer.shared.taxonomy.Category;

/**
 * Represents the category selected by the similarity-based voting process.
 *
 * @param category the winning category
 * @param merchantName the merchant name of the best matching neighbor in the winning category
 * @param similarity the similarity score of that neighbor
 * @param agreement the proportion of votes supporting the winning category
 * @param confidence the resulting confidence score
 */
public record KnnDecision(
        Category category,
        String merchantName,
        double similarity,
        double agreement,
        double confidence) {}

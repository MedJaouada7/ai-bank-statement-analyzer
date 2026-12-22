package com.medj.ai_bank_statement_analyzer.enrichment.domain;

import com.medj.ai_bank_statement_analyzer.shared.taxonomy.Category;

/**
 * Represents a labeled transaction example retrieved through similarity search.
 *
 * @param text the text (description) associated with the example
 * @param category the assigned transaction category
 * @param merchantName the associated merchant name
 * @param similarity the similarity score of the example (1.0 for identical vectors)
 */
public record KnnNeighbor(String text, Category category, String merchantName, double similarity) {}

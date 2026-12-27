package com.medj.ai_bank_statement_analyzer.enrichment.application.port.out;

import com.medj.ai_bank_statement_analyzer.shared.taxonomy.Category;
import java.util.List;
import java.util.Set;

/**
 * A framework-neutral prompt for the categorization model.
 *
 * @param system the instructions, including the definitions of the allowed categories
 * @param examples solved examples, shown as earlier turns of the conversation
 * @param question the transaction to classify
 * @param allowedCategories the only categories the answer may have, used to build the response
 *     schema
 */
public record CategorizationPrompt(
        String system, List<Example> examples, String question, Set<Category> allowedCategories) {

    /**
     * One solved example.
     *
     * @param question the example transaction, formatted like the real question
     * @param answer the expected answer as JSON
     */
    public record Example(String question, String answer) {}
}

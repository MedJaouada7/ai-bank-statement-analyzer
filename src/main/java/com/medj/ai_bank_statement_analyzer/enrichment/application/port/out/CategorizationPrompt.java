package com.medj.ai_bank_statement_analyzer.enrichment.application.port.out;

import java.util.List;

/**
 * A framework-neutral prompt for the categorization model.
 *
 * @param system the instructions, including the category definitions
 * @param examples solved examples, shown as earlier turns of the conversation
 * @param question the transaction to classify
 */
public record CategorizationPrompt(String system, List<Example> examples, String question) {

    /**
     * One solved example.
     *
     * @param question the example transaction, formatted like the real question
     * @param answer the expected answer as JSON
     */
    public record Example(String question, String answer) {}
}

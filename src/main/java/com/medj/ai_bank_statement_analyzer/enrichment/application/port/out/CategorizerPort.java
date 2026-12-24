package com.medj.ai_bank_statement_analyzer.enrichment.application.port.out;

import com.medj.ai_bank_statement_analyzer.shared.taxonomy.Category;

/** Asks a language model to choose one category for a transaction. */
public interface CategorizerPort {

    /**
     * Classifies a transaction.
     *
     * @param prompt the complete prompt
     * @return the category chosen by the model, always a valid {@link Category}
     * @throws RuntimeException if the model cannot be reached or does not answer
     */
    Category classify(CategorizationPrompt prompt);
}

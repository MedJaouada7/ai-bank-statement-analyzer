package com.medj.ai_bank_statement_analyzer.enrichment.application.port.out;

public interface EmbeddingPort {

    /** Embeds an already normalized description. */
    float[] embed(String normalizedDescription);

    /** Identifies the model, because vectors from different models cannot be compared. */
    String modelName();
}

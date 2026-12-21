package com.medj.ai_bank_statement_analyzer.enrichment.adapter.out.llm;

import com.medj.ai_bank_statement_analyzer.enrichment.application.KnnProperties;
import com.medj.ai_bank_statement_analyzer.enrichment.application.port.out.EmbeddingPort;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.stereotype.Component;

/**
 * Adapts Spring AI's embedding model to the application's embedding port.
 *
 * <p>Applies the configured input prefix and validates the resulting vector dimensions.
 */
@Component
class SpringAiEmbedding implements EmbeddingPort {

    static final int DIMENSIONS = 768; // nomic-embed-text; must match the vector(768) column

    private final EmbeddingModel model;
    private final KnnProperties properties;

    SpringAiEmbedding(EmbeddingModel model, KnnProperties properties) {
        this.model = model;
        this.properties = properties;
    }

    @Override
    public float[] embed(String normalizedDescription) {
        String prefix = properties.embeddingPrefix();
        String input =
                prefix == null || prefix.isBlank()
                        ? normalizedDescription
                        : prefix + " " + normalizedDescription;
        float[] vector = model.embed(input);
        if (vector.length != DIMENSIONS) {
            throw new IllegalStateException(
                    "Expected %d dimensions but the embedding model returned %d"
                            .formatted(DIMENSIONS, vector.length));
        }
        return vector;
    }

    @Override
    public String modelName() {
        return properties.embeddingModel();
    }
}

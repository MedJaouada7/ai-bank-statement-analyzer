package com.medj.ai_bank_statement_analyzer.enrichment.application;

import com.medj.ai_bank_statement_analyzer.enrichment.application.port.out.EmbeddingPort;
import com.medj.ai_bank_statement_analyzer.enrichment.application.port.out.ExampleStorePort;
import com.medj.ai_bank_statement_analyzer.shared.identity.UserId;
import com.medj.ai_bank_statement_analyzer.shared.taxonomy.Category;
import org.springframework.stereotype.Service;

/**
 * Stores a user's decision as a labeled example, so that similar descriptions find it in the kNN
 * search.
 */
@Service
public class CorrectionLearner {

    private final EmbeddingPort embedding;
    private final ExampleStorePort store;
    private final KnnProperties properties;

    CorrectionLearner(EmbeddingPort embedding, ExampleStorePort store, KnnProperties properties) {
        this.embedding = embedding;
        this.store = store;
        this.properties = properties;
    }

    /**
     * Adds or updates the user's example for a description. Does nothing when the kNN stage is
     * disabled or the description is blank.
     *
     * @param owner the user who decided
     * @param normalizedDescription the normalized description
     * @param category the chosen category
     * @param merchantName the merchant name, or null
     * @throws RuntimeException if the embedding model cannot be reached
     */
    public void learn(
            UserId owner, String normalizedDescription, Category category, String merchantName) {
        if (!properties.enabled() || normalizedDescription.isBlank()) {
            return;
        }
        store.upsert(
                owner.value(),
                category,
                merchantName,
                normalizedDescription,
                embedding.embed(normalizedDescription),
                embedding.modelName());
    }
}

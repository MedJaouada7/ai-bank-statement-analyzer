package com.medj.ai_bank_statement_analyzer.enrichment.application.port.out;

import com.medj.ai_bank_statement_analyzer.enrichment.domain.KnnNeighbor;
import com.medj.ai_bank_statement_analyzer.shared.identity.UserId;
import com.medj.ai_bank_statement_analyzer.shared.taxonomy.Category;
import java.util.List;
import java.util.Map;
import java.util.Set;

public interface ExampleStorePort {

    /**
     * Returns the normalized descriptions of the shared (seed) examples already stored for this
     * embedding model.
     */
    Set<String> sharedExampleKeys(String embeddingModel);

    /**
     * Stores an example. An existing example with the same text (normalizedDescription) is updated.
     */
    void upsert(
            Long userId,
            Category category,
            String merchantName,
            String normalizedDescription,
            float[] embedding,
            String embeddingModel);

    /**
     * Returns the k closest examples among the shared ones and this user's own, by cosine
     * similarity.
     */
    List<KnnNeighbor> nearest(UserId user, float[] embedding, String embeddingModel, int k);

    /** The shared (seed) examples stored for this embedding model, by normalized description. */
    Map<String, Category> sharedExamples(String embeddingModel);
}

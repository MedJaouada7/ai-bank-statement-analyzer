package com.medj.ai_bank_statement_analyzer.enrichment.adapter.out.persistence;

import com.medj.ai_bank_statement_analyzer.enrichment.application.port.out.ExampleStorePort;
import com.medj.ai_bank_statement_analyzer.enrichment.domain.KnnNeighbor;
import com.medj.ai_bank_statement_analyzer.shared.identity.UserId;
import com.medj.ai_bank_statement_analyzer.shared.taxonomy.Category;
import java.sql.Types;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * PostgreSQL implementation of the labeled example store using pgvector.
 *
 * <p>Supports storing labeled examples and retrieving the nearest examples using cosine similarity,
 * including shared and user-specific examples.
 */
@Repository
class PgVectorExampleStore implements ExampleStorePort {

    private final JdbcClient jdbc;

    PgVectorExampleStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Set<String> sharedExampleKeys(String embeddingModel) {
        return new HashSet<>(
                jdbc.sql(
                                """
                        SELECT normalized_description FROM labeled_example
                        WHERE user_id IS NULL AND embedding_model = :model
                        """)
                        .param("model", embeddingModel)
                        .query(String.class)
                        .list());
    }

    @Override
    public void upsert(
            Long userId,
            Category category,
            String merchantName,
            String normalizedDescription,
            float[] embedding,
            String embeddingModel) {
        jdbc.sql(
                        """
                        INSERT INTO labeled_example
                            (user_id, category, merchant_name, normalized_description, embedding, embedding_model)
                        VALUES (:user, CAST(:category AS category_code), :merchant, :text,
                                CAST(:embedding AS vector), :model)
                        ON CONFLICT ON CONSTRAINT uq_labeled_example
                        DO UPDATE SET category = EXCLUDED.category, merchant_name = EXCLUDED.merchant_name,
                                      embedding = EXCLUDED.embedding
                        """)
                .param("user", userId, Types.BIGINT)
                .param("category", category.name())
                .param("merchant", merchantName, Types.VARCHAR)
                .param("text", normalizedDescription)
                .param("embedding", VectorLiteral.of(embedding))
                .param("model", embeddingModel)
                .update();
    }

    @Override
    public List<KnnNeighbor> nearest(UserId user, float[] embedding, String embeddingModel, int k) {
        // <=> is pgvector's cosine distance, so similarity = 1 - distance. The ORDER BY lets the
        // HNSW index help.
        return jdbc.sql(
                        """
                        SELECT normalized_description, category, merchant_name,
                               1 - (embedding <=> CAST(:query AS vector)) AS similarity
                        FROM labeled_example
                        WHERE embedding_model = :model AND (user_id IS NULL OR user_id = :user)
                        ORDER BY embedding <=> CAST(:query AS vector)
                        LIMIT :k
                        """)
                .param("query", VectorLiteral.of(embedding))
                .param("model", embeddingModel)
                .param("user", user.value())
                .param("k", k)
                .query(
                        (rs, rowNumber) ->
                                new KnnNeighbor(
                                        rs.getString("normalized_description"),
                                        Category.valueOf(rs.getString("category")),
                                        rs.getString("merchant_name"),
                                        rs.getDouble("similarity")))
                .list();
    }

    @Override
    public Map<String, Category> sharedExamples(String embeddingModel) {
        Map<String, Category> examples = new HashMap<>();
        jdbc.sql(
                        """
                        SELECT normalized_description, category FROM labeled_example
                        WHERE user_id IS NULL AND embedding_model = :model
                        """)
                .param("model", embeddingModel)
                .query(
                        (rs, rowNumber) -> {
                            examples.put(
                                    rs.getString("normalized_description"),
                                    Category.valueOf(rs.getString("category")));
                            return rowNumber;
                        })
                .list();
        return examples;
    }
}

package com.medj.ai_bank_statement_analyzer.enrichment.application;

import com.medj.ai_bank_statement_analyzer.enrichment.application.port.out.EmbeddingPort;
import com.medj.ai_bank_statement_analyzer.enrichment.application.port.out.ExampleStorePort;
import com.medj.ai_bank_statement_analyzer.enrichment.domain.KnnDecision;
import com.medj.ai_bank_statement_analyzer.enrichment.domain.KnnNeighbor;
import com.medj.ai_bank_statement_analyzer.enrichment.domain.KnnVoter;
import com.medj.ai_bank_statement_analyzer.enrichment.domain.NormalizedDescriptor;
import com.medj.ai_bank_statement_analyzer.ledger.CategorizationSource;
import com.medj.ai_bank_statement_analyzer.ledger.CategorizationUpdate;
import com.medj.ai_bank_statement_analyzer.ledger.TransactionForCategorization;
import com.medj.ai_bank_statement_analyzer.shared.identity.UserId;
import com.medj.ai_bank_statement_analyzer.shared.taxonomy.Category;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/** Stage 5 of the pipeline: classify by the labeled examples closest to the description. */
@Component
class KnnStage {

    private static final Logger log = LoggerFactory.getLogger(KnnStage.class);

    private final EmbeddingPort embedding;
    private final ExampleStorePort store;
    private final KnnProperties properties;

    KnnStage(EmbeddingPort embedding, ExampleStorePort store, KnnProperties properties) {
        this.embedding = embedding;
        this.store = store;
        this.properties = properties;
    }

    /**
     * Opens a session for one batch. It remembers the answer for repeated descriptions and stops
     * asking when the embedding service fails.
     *
     * @param owner the user whose own examples may be used
     * @return a new session
     */
    Session openSession(UserId owner) {
        return new Session(owner);
    }

    /** The neighbors found for a description and the vote taken on them. */
    private record Lookup(List<KnnNeighbor> neighbors, Optional<KnnDecision> decision) {
        static final Lookup NONE = new Lookup(List.of(), Optional.empty());
    }

    /** State of the stage during one batch. */
    final class Session {

        private final UserId owner;
        private final Map<String, Lookup> cache = new HashMap<>();
        private boolean unavailable;

        private Session(UserId owner) {
            this.owner = owner;
        }

        /**
         * Categorizes a transaction when its closest examples agree.
         *
         * @param transaction the transaction
         * @param descriptor its normalized description
         * @return a categorization, or empty when the examples are not close or not unanimous
         *     enough
         */
        Optional<CategorizationUpdate> decide(
                TransactionForCategorization transaction, NormalizedDescriptor descriptor) {
            String key = descriptor.key();
            if (unavailable || key.isBlank()) {
                return Optional.empty();
            }
            return lookup(key)
                    .decision()
                    .filter(
                            found ->
                                    !(found.category() == Category.INCOME
                                            && transaction.amount().signum() <= 0))
                    .map(
                            found ->
                                    new CategorizationUpdate(
                                            transaction.id(),
                                            found.category(),
                                            found.merchantName(),
                                            BigDecimal.valueOf(found.confidence())
                                                    .setScale(3, RoundingMode.HALF_UP),
                                            CategorizationSource.KNN,
                                            false,
                                            embedding.modelName(),
                                            null));
        }

        /**
         * Returns the closest examples found for a description, whether or not the vote accepted
         * them.
         *
         * @param key the normalized description
         * @return the neighbors, or an empty list if the description was not looked up or the stage
         *     failed
         */
        List<KnnNeighbor> neighbors(String key) {
            Lookup found = cache.get(key);
            return found == null ? List.of() : found.neighbors();
        }

        private Lookup lookup(String key) {
            Lookup cached = cache.get(key);
            if (cached != null) {
                return cached;
            }
            Lookup result;
            try {
                float[] vector = embedding.embed(key);
                List<KnnNeighbor> neighbors =
                        store.nearest(owner, vector, embedding.modelName(), properties.k());
                result = new Lookup(neighbors, KnnVoter.decide(neighbors, properties.parameters()));
            } catch (RuntimeException e) {
                unavailable = true;
                log.warn("The kNN stage is disabled for the rest of this batch: {}", e.toString());
                result = Lookup.NONE;
            }
            cache.put(key, result);
            return result;
        }

        /**
         * Tells whether the embedding service failed during this batch.
         *
         * @return true if the stage switched itself off
         */
        boolean unavailable() {
            return unavailable;
        }
    }
}

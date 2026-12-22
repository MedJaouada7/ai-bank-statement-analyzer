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
     * One session per batch: it remembers answers for repeated descriptions and stops if the
     * embedding service fails.
     */
    Session openSession(UserId owner) {
        return new Session(owner);
    }

    final class Session {

        private final UserId owner;
        private final Map<String, Optional<KnnDecision>> cache = new HashMap<>();
        private boolean unavailable;

        private Session(UserId owner) {
            this.owner = owner;
        }

        /**
         * Decides the category for a transaction based on its description using kNN similarity
         * search
         */
        Optional<CategorizationUpdate> decide(
                TransactionForCategorization transaction, NormalizedDescriptor descriptor) {
            String key = descriptor.key();
            if (unavailable || key.isBlank()) {
                return Optional.empty();
            }
            Optional<KnnDecision> decision = cache.get(key);
            if (decision == null) {
                decision = lookup(key);
                cache.put(key, decision);
            }
            return decision.filter(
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

        private Optional<KnnDecision> lookup(String key) {
            try {
                float[] vector = embedding.embed(key);
                List<KnnNeighbor> neighbors =
                        store.nearest(owner, vector, embedding.modelName(), properties.k());
                return KnnVoter.decide(neighbors, properties.parameters());
            } catch (RuntimeException e) {
                unavailable = true;
                log.warn("The kNN stage is disabled for the rest of this batch: {}", e.toString());
                return Optional.empty();
            }
        }
    }
}

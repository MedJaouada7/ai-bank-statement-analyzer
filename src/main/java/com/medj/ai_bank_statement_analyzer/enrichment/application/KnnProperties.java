package com.medj.ai_bank_statement_analyzer.enrichment.application;

import com.medj.ai_bank_statement_analyzer.enrichment.domain.KnnParameters;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Binds KNN categorization settings from application configuration.
 */
@ConfigurationProperties(prefix = "app.categorization.knn")
public record KnnProperties(
        @DefaultValue("true") boolean enabled,
        @DefaultValue("5") int k,
        @DefaultValue("0.80") double minSimilarity,
        @DefaultValue("0.60") double minAgreement,
        @DefaultValue("nomic-embed-text:v1.5") String embeddingModel,
        @DefaultValue("classification:") String embeddingPrefix) {

    /**
     * Creates the domain parameters required by the KNN voting algorithm.
     *
     * @return the KNN voting parameters
     */
    public KnnParameters parameters() {
        return new KnnParameters(k, minSimilarity, minAgreement);
    }
}
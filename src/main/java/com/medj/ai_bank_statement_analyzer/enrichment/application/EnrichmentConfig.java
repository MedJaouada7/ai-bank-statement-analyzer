package com.medj.ai_bank_statement_analyzer.enrichment.application;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * Configures the enrichment module's Spring application context.
 */
@Configuration
@EnableConfigurationProperties(KnnProperties.class)
class EnrichmentConfig {}
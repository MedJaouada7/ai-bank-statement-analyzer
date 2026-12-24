package com.medj.ai_bank_statement_analyzer.enrichment.application;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/** Registers the configuration properties of the enrichment module. */
@Configuration
@EnableConfigurationProperties({KnnProperties.class, LlmProperties.class})
class EnrichmentConfig {}

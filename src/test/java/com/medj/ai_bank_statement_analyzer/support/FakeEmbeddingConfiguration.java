package com.medj.ai_bank_statement_analyzer.support;

import com.medj.ai_bank_statement_analyzer.enrichment.application.port.out.EmbeddingPort;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

@TestConfiguration(proxyBeanMethods = false)
public class FakeEmbeddingConfiguration {

    @Bean
    @Primary
    EmbeddingPort hashingEmbedding() {
        return new HashingEmbedding();
    }
}

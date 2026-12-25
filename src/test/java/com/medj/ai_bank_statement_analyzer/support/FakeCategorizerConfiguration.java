package com.medj.ai_bank_statement_analyzer.support;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

/** Replaces the Ollama categorizer with a scripted fake in integration tests. */
@TestConfiguration(proxyBeanMethods = false)
public class FakeCategorizerConfiguration {

    @Bean
    @Primary
    ScriptedCategorizer scriptedCategorizer() {
        return new ScriptedCategorizer();
    }
}

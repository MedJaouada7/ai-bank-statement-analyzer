package com.medj.ai_bank_statement_analyzer.support;

import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

/**
 * Base class of integration tests: PostgreSQL with pgvector, a hashing embedding and a scripted
 * language model.
 */
@SpringBootTest
@ActiveProfiles("test")
@Import({
    PostgresTestcontainersConfiguration.class,
    FakeEmbeddingConfiguration.class,
    FakeCategorizerConfiguration.class
})
public abstract class AbstractIntegrationTest {}

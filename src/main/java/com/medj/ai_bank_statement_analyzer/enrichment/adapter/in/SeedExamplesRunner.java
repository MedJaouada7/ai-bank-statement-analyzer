package com.medj.ai_bank_statement_analyzer.enrichment.adapter.in;

import com.medj.ai_bank_statement_analyzer.enrichment.application.SeedExampleService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

@Component
@Order(10)
class SeedExamplesRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(SeedExamplesRunner.class);

    private final SeedExampleService seedExamples;

    SeedExamplesRunner(SeedExampleService seedExamples) {
        this.seedExamples = seedExamples;
    }

    @Override
    public void run(ApplicationArguments args) {
        try {
            seedExamples.loadMissing();
        } catch (RuntimeException e) {
            // The application must start without Ollama. The next start retries the missing
            // examples.
            log.warn(
                    "Seed examples could not be loaded ({}). The kNN stage has no examples until they are.",
                    e.getMessage());
        }
    }
}

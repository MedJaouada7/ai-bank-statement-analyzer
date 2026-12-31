package com.medj.ai_bank_statement_analyzer.enrichment.application;

import com.medj.ai_bank_statement_analyzer.enrichment.PipelineProbe;
import com.medj.ai_bank_statement_analyzer.enrichment.domain.DescriptorNormalizer;
import com.medj.ai_bank_statement_analyzer.ledger.CategorizationUpdate;
import com.medj.ai_bank_statement_analyzer.ledger.TransactionForCategorization;
import com.medj.ai_bank_statement_analyzer.shared.identity.UserId;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Service;

@Service
class ProbeService implements PipelineProbe {

    private final CategorizationPipeline pipeline;
    private final SeedExampleService seedExamples;
    private final KnnProperties knn;
    private final LlmProperties llm;

    ProbeService(
            CategorizationPipeline pipeline,
            SeedExampleService seedExamples,
            KnnProperties knn,
            LlmProperties llm) {
        this.pipeline = pipeline;
        this.seedExamples = seedExamples;
        this.knn = knn;
        this.llm = llm;
    }

    @Override
    public Outcome probe(UserId user, Stages stages, Input input) {
        TransactionForCategorization transaction =
                new TransactionForCategorization(
                        0, input.rawDescription(), "", input.amount(), null);
        // A fresh run per description: no answer is reused from an earlier item, so latency is
        // comparable.
        CategorizationPipeline.Run run = pipeline.open(user, stages);
        long start = System.nanoTime();
        CategorizationPipeline.Result result = run.classify(transaction);
        long millis = (System.nanoTime() - start) / 1_000_000;

        CategorizationUpdate update = result.update().orElse(null);
        return new Outcome(
                update == null ? null : update.category(),
                result.stage(),
                update == null || update.needsReview(),
                result.reachedLlm(),
                run.degraded(),
                millis);
    }

    @Override
    public Optional<String> checkSharedExamples() {
        return seedExamples.verifyStored();
    }

    @Override
    public Map<String, String> settings() {
        Map<String, String> settings = new LinkedHashMap<>();
        settings.put("normalizer version", String.valueOf(DescriptorNormalizer.VERSION));
        settings.put("embedding model", knn.embeddingModel());
        settings.put("embedding prefix", knn.embeddingPrefix());
        settings.put("kNN k", String.valueOf(knn.k()));
        settings.put("kNN min similarity", String.valueOf(knn.minSimilarity()));
        settings.put("kNN min agreement", String.valueOf(knn.minAgreement()));
        settings.put("chat model", llm.model());
        settings.put("prompt version", llm.promptVersion());
        settings.put("temperature", String.valueOf(llm.temperature()));
        settings.put("seed", String.valueOf(llm.seed()));
        settings.put("examples shown", String.valueOf(llm.fewShotCount()));
        settings.put("example min similarity", String.valueOf(llm.fewShotMinSimilarity()));
        settings.put("auto-accept confidence", String.valueOf(llm.autoAcceptConfidence()));
        settings.put("auto-accept min examples", String.valueOf(llm.autoAcceptMinExamples()));
        return settings;
    }
}

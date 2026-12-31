package com.medj.ai_bank_statement_analyzer.enrichment.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.medj.ai_bank_statement_analyzer.enrichment.PipelineProbe.Stages;
import com.medj.ai_bank_statement_analyzer.enrichment.application.port.out.CategorizerPort;
import com.medj.ai_bank_statement_analyzer.enrichment.application.port.out.EmbeddingPort;
import com.medj.ai_bank_statement_analyzer.enrichment.application.port.out.ExampleStorePort;
import com.medj.ai_bank_statement_analyzer.enrichment.domain.KnnNeighbor;
import com.medj.ai_bank_statement_analyzer.ledger.TransactionForCategorization;
import com.medj.ai_bank_statement_analyzer.rules.RuleMatch;
import com.medj.ai_bank_statement_analyzer.rules.RulesApi;
import com.medj.ai_bank_statement_analyzer.shared.identity.UserId;
import com.medj.ai_bank_statement_analyzer.shared.taxonomy.Category;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class CategorizationPipelineTests {

    private final RulesApi rules = mock(RulesApi.class);
    private final CategorizerPort categorizer = mock(CategorizerPort.class);
    private final EmbeddingPort embedding = mock(EmbeddingPort.class);
    private final ExampleStorePort store = mock(ExampleStorePort.class);
    private final CategorizationPipeline pipeline =
            new CategorizationPipeline(
                    rules,
                    new KnnStage(embedding, store, new KnnProperties(true, 5, 0.80, 0.60, "m", "")),
                    new LlmStage(
                            categorizer,
                            new CategorizationPromptBuilder(
                                    "{{categories}}", new TaxonomyDefinitions()),
                            new LlmProperties(
                                    true,
                                    "test-model",
                                    "categorization-v1",
                                    0.0,
                                    42,
                                    2048,
                                    40,
                                    "10m",
                                    2,
                                    0.65,
                                    0.75,
                                    2,
                                    1)));
    private final UserId owner = new UserId(1);

    private static TransactionForCategorization transaction() {
        return new TransactionForCategorization(
                0, "CARTE X4521 14/10 SOME SHOP", "", new BigDecimal("-10.00"), null);
    }

    @Test
    void withoutAnyStageNothingIsDecidedAndNothingIsCalled() {
        CategorizationPipeline.Result result =
                pipeline.open(owner, new Stages(false, false, false)).classify(transaction());

        assertThat(result.update()).isEmpty();
        assertThat(result.stage()).isEqualTo("NONE");
        assertThat(result.reachedLlm()).isFalse();
        verifyNoInteractions(rules, categorizer, embedding);
    }

    @Test
    void aRuleDecisionStopsThePipelineBeforeTheOtherStages() {
        when(rules.matcherFor(owner))
                .thenReturn(
                        input -> Optional.of(new RuleMatch(1, Category.FEES, "Bank fee", false)));

        CategorizationPipeline.Result result =
                pipeline.open(owner, new Stages(true, true, true)).classify(transaction());

        assertThat(result.stage()).isEqualTo("RULE");
        assertThat(result.reachedLlm()).isFalse();
        verifyNoInteractions(categorizer, embedding);
    }

    @Test
    void closeNeighborsDecideBeforeTheLanguageModel() {
        when(rules.matcherFor(owner)).thenReturn(input -> Optional.empty());
        when(embedding.modelName()).thenReturn("m");
        when(embedding.embed(anyString())).thenReturn(new float[] {1f});
        when(store.nearest(any(), any(), anyString(), anyInt()))
                .thenReturn(
                        List.of(
                                new KnnNeighbor("SOME SHOP", Category.SHOPPING, "Shop", 0.95),
                                new KnnNeighbor("SOME SHOP 2", Category.SHOPPING, "Shop", 0.90)));

        CategorizationPipeline.Result result =
                pipeline.open(owner, new Stages(true, true, true)).classify(transaction());

        assertThat(result.stage()).isEqualTo("KNN");
        assertThat(result.reachedLlm()).isFalse();
        verifyNoInteractions(categorizer);
    }

    @Test
    void theLanguageModelRunsAloneWhenOnlyItIsEnabled() {
        when(categorizer.classify(any())).thenReturn(Category.SHOPPING);

        CategorizationPipeline.Run run = pipeline.open(owner, new Stages(false, false, true));
        CategorizationPipeline.Result result = run.classify(transaction());

        assertThat(result.stage()).isEqualTo("LLM");
        assertThat(result.reachedLlm()).isTrue();
        assertThat(run.degraded()).isFalse();
        verifyNoInteractions(rules, embedding);
    }

    @Test
    void aFailingLanguageModelMakesTheRunDegraded() {
        when(categorizer.classify(any())).thenThrow(new IllegalStateException("Ollama is down"));

        CategorizationPipeline.Run run = pipeline.open(owner, new Stages(false, false, true));
        CategorizationPipeline.Result result = run.classify(transaction());

        assertThat(result.update()).isEmpty();
        assertThat(result.stage()).isEqualTo("NONE");
        assertThat(run.degraded()).isTrue();
    }
}

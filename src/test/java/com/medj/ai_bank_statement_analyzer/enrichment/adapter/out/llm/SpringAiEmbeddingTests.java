package com.medj.ai_bank_statement_analyzer.enrichment.adapter.out.llm;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.medj.ai_bank_statement_analyzer.enrichment.application.KnnProperties;
import org.junit.jupiter.api.Test;
import org.springframework.ai.embedding.EmbeddingModel;

class SpringAiEmbeddingTests {

    private final EmbeddingModel model = mock(EmbeddingModel.class);

    private SpringAiEmbedding adapter(String prefix) {
        return new SpringAiEmbedding(
                model, new KnnProperties(true, 5, 0.8, 0.6, "nomic-embed-text:v1.5", prefix));
    }

    @Test
    void addsThePrefixAndAspace() {
        float[] vector = new float[SpringAiEmbedding.DIMENSIONS];
        when(model.embed("classification: BLUE BOTTLE")).thenReturn(vector);

        assertThat(adapter("classification:").embed("BLUE BOTTLE")).isSameAs(vector);
    }

    @Test
    void aBlankPrefixSendsTheTextUnchanged() {
        float[] vector = new float[SpringAiEmbedding.DIMENSIONS];
        when(model.embed("BLUE BOTTLE")).thenReturn(vector);

        assertThat(adapter("").embed("BLUE BOTTLE")).isSameAs(vector);
    }

    @Test
    void aWrongDimensionIsRejectedBeforeItReachesTheDatabase() {
        when(model.embed("classification: X")).thenReturn(new float[10]);

        assertThatThrownBy(() -> adapter("classification:").embed("X"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("768");
    }

    @Test
    void exposesTheConfiguredModelName() {
        assertThat(adapter("").modelName()).isEqualTo("nomic-embed-text:v1.5");
    }
}

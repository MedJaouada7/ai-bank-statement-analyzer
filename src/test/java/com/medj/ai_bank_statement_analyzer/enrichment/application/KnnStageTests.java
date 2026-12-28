package com.medj.ai_bank_statement_analyzer.enrichment.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.medj.ai_bank_statement_analyzer.enrichment.application.port.out.EmbeddingPort;
import com.medj.ai_bank_statement_analyzer.enrichment.application.port.out.ExampleStorePort;
import com.medj.ai_bank_statement_analyzer.enrichment.domain.KnnNeighbor;
import com.medj.ai_bank_statement_analyzer.enrichment.domain.NormalizedDescriptor;
import com.medj.ai_bank_statement_analyzer.enrichment.domain.PaymentChannel;
import com.medj.ai_bank_statement_analyzer.ledger.CategorizationSource;
import com.medj.ai_bank_statement_analyzer.ledger.CategorizationUpdate;
import com.medj.ai_bank_statement_analyzer.ledger.TransactionForCategorization;
import com.medj.ai_bank_statement_analyzer.shared.identity.UserId;
import com.medj.ai_bank_statement_analyzer.shared.taxonomy.Category;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class KnnStageTests {

    private final EmbeddingPort embedding = mock(EmbeddingPort.class);
    private final ExampleStorePort store = mock(ExampleStorePort.class);
    private final KnnProperties properties =
            new KnnProperties(true, 5, 0.80, 0.60, "test-model", "");
    private final KnnStage stage = new KnnStage(embedding, store, properties);
    private final UserId owner = new UserId(1);

    @BeforeEach
    void modelName() {
        when(embedding.modelName()).thenReturn("test-model");
    }

    private static TransactionForCategorization transaction(long id, String amount) {
        return new TransactionForCategorization(id, "raw", "key", new BigDecimal(amount), null);
    }

    private static NormalizedDescriptor descriptor(String key) {
        return new NormalizedDescriptor("raw", key, PaymentChannel.CARD);
    }

    private static KnnNeighbor neighbor(Category category, double similarity) {
        return new KnnNeighbor("example", category, "Merchant", similarity);
    }

    private void neighborsAre(KnnNeighbor... neighbors) {
        when(embedding.embed(anyString())).thenReturn(new float[] {1f});
        when(store.nearest(eq(owner), any(), eq("test-model"), anyInt()))
                .thenReturn(List.of(neighbors));
    }

    @Test
    void aConfidentNeighborhoodBecomesAKnnCategorization() {
        neighborsAre(neighbor(Category.DINING, 0.95), neighbor(Category.DINING, 0.90));

        CategorizationUpdate update =
                stage.openSession(owner)
                        .decide(transaction(1, "-20.00"), descriptor("ZEN GARDEN BISTRO"))
                        .orElseThrow();

        assertThat(update.category()).isEqualTo(Category.DINING);
        assertThat(update.source()).isEqualTo(CategorizationSource.KNN);
        assertThat(update.needsReview()).isFalse();
        assertThat(update.model()).isEqualTo("test-model");
        assertThat(update.confidence()).isEqualByComparingTo("0.950");
    }

    @Test
    void theSameDescriptionIsEmbeddedOnceInABatch() {
        neighborsAre(neighbor(Category.DINING, 0.95));
        KnnStage.Session session = stage.openSession(owner);

        session.decide(transaction(1, "-5.00"), descriptor("STARBUCKS"));
        session.decide(transaction(2, "-6.00"), descriptor("STARBUCKS"));

        verify(embedding, times(1)).embed("STARBUCKS");
    }

    @Test
    void anEmbeddingFailureDisablesTheStageForTheRestOfTheBatch() {
        when(embedding.embed(anyString())).thenThrow(new IllegalStateException("Ollama is down"));
        KnnStage.Session session = stage.openSession(owner);

        Optional<CategorizationUpdate> first =
                session.decide(transaction(1, "-1.00"), descriptor("AAA"));
        Optional<CategorizationUpdate> second =
                session.decide(transaction(2, "-1.00"), descriptor("BBB"));

        assertThat(first).isEmpty();
        assertThat(second).isEmpty();
        verify(embedding, times(1)).embed(anyString());
    }

    @Test
    void anIncomeSuggestionIsIgnoredForADebit() {
        neighborsAre(neighbor(Category.INCOME, 0.95));
        KnnStage.Session session = stage.openSession(owner);

        assertThat(session.decide(transaction(1, "-5.00"), descriptor("ACME PAYROLL"))).isEmpty();
        assertThat(session.decide(transaction(2, "1500.00"), descriptor("ACME PAYROLL")))
                .isPresent();
    }

    @Test
    void blankDescriptionsAreSkipped() {
        assertThat(stage.openSession(owner).decide(transaction(1, "-1.00"), descriptor("")))
                .isEmpty();

        verifyNoInteractions(embedding);
    }

    @Test
    void theNeighborsAreExposedEvenWhenTheVoteIsRejected() {
        neighborsAre(neighbor(Category.DINING, 0.90), neighbor(Category.GROCERIES, 0.88));
        KnnStage.Session session = stage.openSession(owner);

        Optional<CategorizationUpdate> decision =
                session.decide(transaction(1, "-5.00"), descriptor("AMBIGUOUS"));

        assertThat(decision).isEmpty();
        assertThat(session.neighbors("AMBIGUOUS")).hasSize(2);
        assertThat(session.neighbors("NEVER LOOKED UP")).isEmpty();
    }
}

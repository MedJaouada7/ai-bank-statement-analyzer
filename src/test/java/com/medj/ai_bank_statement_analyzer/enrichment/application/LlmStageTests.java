package com.medj.ai_bank_statement_analyzer.enrichment.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.medj.ai_bank_statement_analyzer.enrichment.application.port.out.CategorizationPrompt;
import com.medj.ai_bank_statement_analyzer.enrichment.application.port.out.CategorizerPort;
import com.medj.ai_bank_statement_analyzer.enrichment.domain.KnnNeighbor;
import com.medj.ai_bank_statement_analyzer.enrichment.domain.NormalizedDescriptor;
import com.medj.ai_bank_statement_analyzer.enrichment.domain.PaymentChannel;
import com.medj.ai_bank_statement_analyzer.ledger.CategorizationSource;
import com.medj.ai_bank_statement_analyzer.ledger.CategorizationUpdate;
import com.medj.ai_bank_statement_analyzer.ledger.TransactionForCategorization;
import com.medj.ai_bank_statement_analyzer.shared.taxonomy.Category;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class LlmStageTests {

    private static final String TEMPLATE = "Categories:\n{{categories}}\nReply with JSON only.";

    private final CategorizerPort categorizer = mock(CategorizerPort.class);
    private final LlmProperties properties =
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
                    1);
    private final LlmStage stage =
            new LlmStage(
                    categorizer,
                    new CategorizationPromptBuilder(TEMPLATE, new TaxonomyDefinitions()),
                    properties);

    private static TransactionForCategorization transaction(long id, String amount) {
        return new TransactionForCategorization(id, "raw", "key", new BigDecimal(amount), null);
    }

    private static NormalizedDescriptor descriptor(String key, PaymentChannel channel) {
        return new NormalizedDescriptor("raw", key, channel);
    }

    private static KnnNeighbor neighbor(Category category, double similarity) {
        return new KnnNeighbor("example", category, null, similarity);
    }

    private void modelAnswers(Category category) {
        when(categorizer.classify(any())).thenReturn(category);
    }

    @Test
    void anAnswerBackedByAgreeingExamplesIsNotSentToReview() {
        modelAnswers(Category.DINING);
        List<KnnNeighbor> neighbors =
                List.of(neighbor(Category.DINING, 0.90), neighbor(Category.DINING, 0.80));

        CategorizationUpdate update =
                stage.openSession()
                        .decide(
                                transaction(1, "-20.00"),
                                descriptor("ZEN GARDEN BISTRO", PaymentChannel.CARD),
                                neighbors)
                        .orElseThrow();

        assertThat(update.category()).isEqualTo(Category.DINING);
        assertThat(update.source()).isEqualTo(CategorizationSource.LLM);
        assertThat(update.needsReview()).isFalse();
        assertThat(update.confidence()).isEqualByComparingTo("0.800");
        assertThat(update.model()).isEqualTo("test-model");
        assertThat(update.promptVersion()).isEqualTo("categorization-v1");
    }

    @Test
    void anAnswerWithoutExamplesIsASuggestionForReview() {
        modelAnswers(Category.SUBSCRIPTIONS);

        CategorizationUpdate update =
                stage.openSession()
                        .decide(
                                transaction(1, "-10.99"),
                                descriptor("SPOTIFY AB", PaymentChannel.CARD),
                                List.of())
                        .orElseThrow();

        assertThat(update.category()).isEqualTo(Category.SUBSCRIPTIONS);
        assertThat(update.needsReview()).isTrue();
        assertThat(update.confidence()).isEqualByComparingTo("0.500");
    }

    @Test
    void anAnswerThatContradictsTheExamplesGoesToReview() {
        modelAnswers(Category.DINING);

        CategorizationUpdate update =
                stage.openSession()
                        .decide(
                                transaction(1, "-20.00"),
                                descriptor("X", PaymentChannel.CARD),
                                List.of(neighbor(Category.GROCERIES, 0.90)))
                        .orElseThrow();

        assertThat(update.needsReview()).isTrue();
    }

    @Test
    void otherIsAlwaysReviewed() {
        modelAnswers(Category.OTHER);

        CategorizationUpdate update =
                stage.openSession()
                        .decide(
                                transaction(1, "-20.00"),
                                descriptor("X", PaymentChannel.CARD),
                                List.of(neighbor(Category.OTHER, 0.90)))
                        .orElseThrow();

        assertThat(update.category()).isEqualTo(Category.OTHER);
        assertThat(update.needsReview()).isTrue();
    }

    @Test
    void anIncomeAnswerForADebitIsReplacedByOtherAndFlagged() {
        modelAnswers(Category.INCOME);

        CategorizationUpdate update =
                stage.openSession()
                        .decide(
                                transaction(1, "-5.00"),
                                descriptor("X", PaymentChannel.CARD),
                                List.of())
                        .orElseThrow();

        assertThat(update.category()).isEqualTo(Category.OTHER);
        assertThat(update.needsReview()).isTrue();
        assertThat(update.confidence()).isEqualByComparingTo("0.000");
    }

    @Test
    void anIncomeAnswerForACreditIsKept() {
        modelAnswers(Category.INCOME);

        CategorizationUpdate update =
                stage.openSession()
                        .decide(
                                transaction(1, "1500.00"),
                                descriptor("ACME", PaymentChannel.SEPA_TRANSFER),
                                List.of())
                        .orElseThrow();

        assertThat(update.category()).isEqualTo(Category.INCOME);
    }

    @Test
    void onlyTheClosestExamplesAboveTheFloorAreShownWithTheClosestLast() {
        List<KnnNeighbor> chosen =
                LlmStage.selectExamples(
                        List.of(
                                neighbor(Category.DINING, 0.95),
                                neighbor(Category.DINING, 0.70),
                                neighbor(Category.DINING, 0.90),
                                neighbor(Category.DINING, 0.50)),
                        2,
                        0.65);

        assertThat(chosen).extracting(KnnNeighbor::similarity).containsExactly(0.90, 0.95);
        assertThat(LlmStage.selectExamples(List.of(neighbor(Category.DINING, 0.95)), 0, 0.65))
                .isEmpty();
    }

    @Test
    void theModelIsAskedOnceForTheSameDescriptionChannelAndDirection() {
        modelAnswers(Category.DINING);
        LlmStage.Session session = stage.openSession();

        session.decide(
                transaction(1, "-5.00"), descriptor("STARBUCKS", PaymentChannel.CARD), List.of());
        session.decide(
                transaction(2, "-6.00"), descriptor("STARBUCKS", PaymentChannel.CARD), List.of());

        verify(categorizer, times(1)).classify(any());
    }

    @Test
    void aFailureDisablesTheStageForTheRestOfTheBatch() {
        when(categorizer.classify(any())).thenThrow(new IllegalStateException("Ollama is down"));
        LlmStage.Session session = stage.openSession();

        Optional<CategorizationUpdate> first =
                session.decide(
                        transaction(1, "-1.00"), descriptor("AAA", PaymentChannel.CARD), List.of());
        Optional<CategorizationUpdate> second =
                session.decide(
                        transaction(2, "-1.00"), descriptor("BBB", PaymentChannel.CARD), List.of());

        assertThat(first).isEmpty();
        assertThat(second).isEmpty();
        verify(categorizer, times(1)).classify(any());
    }

    @Test
    void theDescriptionIsHandedOverAsAQuotedValueWithChannelAndDirection() {
        modelAnswers(Category.OTHER);
        ArgumentCaptor<CategorizationPrompt> prompt =
                ArgumentCaptor.forClass(CategorizationPrompt.class);

        stage.openSession()
                .decide(
                        transaction(1, "-5.00"),
                        descriptor("A\"B", PaymentChannel.SEPA_DEBIT),
                        List.of());

        verify(categorizer).classify(prompt.capture());
        assertThat(prompt.getValue().question())
                .isEqualTo("Payment channel: SEPA_DEBIT\nMoney: out\nDescription: \"A\\\"B\"");
    }

    @Test
    void blankDescriptionsAreSkipped() {
        assertThat(
                        stage.openSession()
                                .decide(
                                        transaction(1, "-1.00"),
                                        descriptor("", PaymentChannel.CARD),
                                        List.of()))
                .isEmpty();

        verifyNoInteractions(categorizer);
    }
}

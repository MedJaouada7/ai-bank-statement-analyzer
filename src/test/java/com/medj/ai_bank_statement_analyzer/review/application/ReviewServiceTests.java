package com.medj.ai_bank_statement_analyzer.review.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.medj.ai_bank_statement_analyzer.ledger.LedgerApi;
import com.medj.ai_bank_statement_analyzer.ledger.TransactionView;
import com.medj.ai_bank_statement_analyzer.shared.events.CategoryCorrected;
import com.medj.ai_bank_statement_analyzer.shared.identity.UserId;
import com.medj.ai_bank_statement_analyzer.shared.taxonomy.Category;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;

class ReviewServiceTests {

    private final LedgerApi ledger = mock(LedgerApi.class);
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    private final ReviewService service = new ReviewService(ledger, events);
    private final UserId owner = new UserId(1);

    @Test
    void publishesWhatWasDecidedWithATrimmedMerchantName() {
        when(ledger.correctCategory(owner, 7, Category.DINING, "Zen Garden"))
                .thenReturn("ZEN GARDEN BISTRO");

        service.correct(owner, 7, Category.DINING, "  Zen Garden ");

        verify(events)
                .publishEvent(
                        new CategoryCorrected(
                                owner, "ZEN GARDEN BISTRO", Category.DINING, "Zen Garden"));
    }

    @Test
    void aBlankMerchantNameBecomesNoMerchant() {
        when(ledger.correctCategory(owner, 7, Category.DINING, null)).thenReturn("X");

        service.correct(owner, 7, Category.DINING, "   ");

        verify(events).publishEvent(new CategoryCorrected(owner, "X", Category.DINING, null));
    }

    @Test
    void theQueueComesFromTheLedger() {
        List<TransactionView> queue = List.of();
        when(ledger.listToReview(owner, 3, 50)).thenReturn(queue);

        assertThat(service.queue(owner, 3, 50)).isSameAs(queue);
    }
}

package com.medj.ai_bank_statement_analyzer.review.application;

import com.medj.ai_bank_statement_analyzer.ledger.LedgerApi;
import com.medj.ai_bank_statement_analyzer.ledger.TransactionView;
import com.medj.ai_bank_statement_analyzer.review.ReviewApi;
import com.medj.ai_bank_statement_analyzer.shared.events.CategoryCorrected;
import com.medj.ai_bank_statement_analyzer.shared.identity.UserId;
import com.medj.ai_bank_statement_analyzer.shared.taxonomy.Category;
import java.util.List;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class ReviewService implements ReviewApi {

    private final LedgerApi ledger;
    private final ApplicationEventPublisher events;

    ReviewService(LedgerApi ledger, ApplicationEventPublisher events) {
        this.ledger = ledger;
        this.events = events;
    }

    @Override
    @Transactional(readOnly = true)
    public List<TransactionView> queue(UserId owner, long accountId, int limit) {
        return ledger.listToReview(owner, accountId, limit);
    }

    /** Must run in a transaction: listeners of the event only fire after it commits. */
    @Override
    @Transactional
    public void correct(UserId owner, long transactionId, Category category, String merchantName) {
        String merchant =
                merchantName == null || merchantName.isBlank() ? null : merchantName.strip();
        String normalizedDescription =
                ledger.correctCategory(owner, transactionId, category, merchant);
        events.publishEvent(
                new CategoryCorrected(owner, normalizedDescription, category, merchant));
    }
}

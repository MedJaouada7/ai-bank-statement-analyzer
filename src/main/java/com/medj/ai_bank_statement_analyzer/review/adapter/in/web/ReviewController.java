package com.medj.ai_bank_statement_analyzer.review.adapter.in.web;

import com.medj.ai_bank_statement_analyzer.governance.CurrentUser;
import com.medj.ai_bank_statement_analyzer.ledger.TransactionView;
import com.medj.ai_bank_statement_analyzer.review.ReviewApi;
import com.medj.ai_bank_statement_analyzer.shared.taxonomy.Category;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
class ReviewController {

    /**
     * The user's decision about a transaction.
     *
     * @param category the chosen category
     * @param merchantName an optional merchant name
     */
    record CorrectionRequest(@NotNull Category category, @Size(max = 100) String merchantName) {}

    private final ReviewApi review;
    private final CurrentUser currentUser;

    ReviewController(ReviewApi review, CurrentUser currentUser) {
        this.review = review;
        this.currentUser = currentUser;
    }

    /** The transactions that need a human review, biggest amounts first. */
    @GetMapping("/accounts/{accountId}/review")
    List<TransactionView> queue(
            @PathVariable long accountId, @RequestParam(defaultValue = "50") int limit) {
        return review.queue(currentUser.id(), accountId, limit);
    }

    /** Confirms a suggestion or corrects a category. */
    @PutMapping("/transactions/{transactionId}/category")
    ResponseEntity<Void> correct(
            @PathVariable long transactionId, @Valid @RequestBody CorrectionRequest request) {
        review.correct(currentUser.id(), transactionId, request.category(), request.merchantName());
        return ResponseEntity.noContent().build();
    }
}

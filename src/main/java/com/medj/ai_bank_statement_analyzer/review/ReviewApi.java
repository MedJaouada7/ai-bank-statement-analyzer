package com.medj.ai_bank_statement_analyzer.review;

import com.medj.ai_bank_statement_analyzer.ledger.TransactionView;
import com.medj.ai_bank_statement_analyzer.shared.identity.UserId;
import com.medj.ai_bank_statement_analyzer.shared.taxonomy.Category;
import java.util.List;

/** Published API of the review module */
public interface ReviewApi {

    /**
     * Lists the transactions that need a human review, biggest amounts first.
     *
     * @param owner the signed-in user
     * @param accountId the account
     * @param limit maximum number of rows
     * @return the transactions without a category or with a suggestion flagged for review
     */
    List<TransactionView> queue(UserId owner, long accountId, int limit);

    /**
     * Records the user's decision. The same call confirms a suggestion or corrects a wrong
     * category.
     *
     * @param owner the signed-in user
     * @param transactionId the transaction
     * @param category the chosen category
     * @param merchantName the merchant name, or null or blank for none
     */
    void correct(UserId owner, long transactionId, Category category, String merchantName);
}

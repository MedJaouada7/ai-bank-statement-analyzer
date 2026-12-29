package com.medj.ai_bank_statement_analyzer.ledger;

import com.medj.ai_bank_statement_analyzer.shared.identity.UserId;
import com.medj.ai_bank_statement_analyzer.shared.taxonomy.Category;
import java.util.List;
import java.util.Optional;

/** Published API of the ledger module. */
public interface LedgerApi {
    AccountView createAccount(UserId owner, String bankName, String currency);

    List<AccountView> listAccounts(UserId owner);

    AccountView getAccount(UserId owner, long accountId); // NotFoundException if not the owner's

    Optional<StatementView> findStatementByHash(UserId owner, long accountId, String fileHash);

    long recordFailedStatement(
            UserId owner,
            long accountId,
            String fileName,
            String fileHash,
            String reconciliationStatus,
            int rejectedCount);

    StatementImportResult importStatement(UserId owner, long accountId, StatementImport statement);

    List<TransactionView> listTransactions(UserId owner, long accountId, int limit);

    List<TransactionForCategorization> findForCategorization(
            UserId owner, List<Long> transactionIds);

    /**
     * Saves categorizations. Never overwrites a MANUAL categorization. Updates for transactions of
     * another user are ignored.
     */
    void saveCategorizations(UserId owner, List<CategorizationUpdate> updates);

    /**
     * Lists the transactions that need a human review : those without a categorization and those
     * whose categorization is flagged for review.
     *
     * @param owner the signed-in user
     * @param accountId the account
     * @param limit maximum number of rows, capped at 200
     * @return the transactions, biggest amounts first
     */
    List<TransactionView> listToReview(UserId owner, long accountId, int limit);

    /**
     * Records the category chosen by the user. The transaction becomes {@code MANUAL}. The user's
     * other transactions with the same normalized description follow it, except those the user set
     * manually.
     *
     * @param owner the signed-in user
     * @param transactionId the transaction the user decided about
     * @param category the chosen category
     * @param merchantName the merchant name, or null
     * @return the normalized description of the transaction
     * @throws com.medj.ai_bank_statement_analyzer.shared.error.NotFoundException if the transaction
     *     is not the user's
     */
    String correctCategory(
            UserId owner, long transactionId, Category category, String merchantName);
}

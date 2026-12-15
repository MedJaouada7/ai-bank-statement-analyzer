package com.medj.ai_bank_statement_analyzer.ledger;

import com.medj.ai_bank_statement_analyzer.shared.identity.UserId;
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
}

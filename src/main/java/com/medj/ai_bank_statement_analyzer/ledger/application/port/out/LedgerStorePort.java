package com.medj.ai_bank_statement_analyzer.ledger.application.port.out;

import com.medj.ai_bank_statement_analyzer.ledger.AccountView;
import com.medj.ai_bank_statement_analyzer.ledger.CategorizationUpdate;
import com.medj.ai_bank_statement_analyzer.ledger.NewTransaction;
import com.medj.ai_bank_statement_analyzer.ledger.StatementImport;
import com.medj.ai_bank_statement_analyzer.ledger.StatementView;
import com.medj.ai_bank_statement_analyzer.ledger.TransactionForCategorization;
import com.medj.ai_bank_statement_analyzer.ledger.TransactionView;
import com.medj.ai_bank_statement_analyzer.ledger.domain.SpendingRow;
import com.medj.ai_bank_statement_analyzer.shared.identity.UserId;
import com.medj.ai_bank_statement_analyzer.shared.taxonomy.Category;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface LedgerStorePort {
    AccountView insertAccount(UserId owner, String bankName, String currency);

    Optional<AccountView> findAccount(UserId owner, long id);

    List<AccountView> findAccounts(UserId owner);

    Optional<StatementView> findStatementByHash(long accountId, String fileHash);

    long insertStatement(long accountId, StatementImport statement); // status COMPLETED

    long insertFailedStatement(
            long accountId,
            String fileName,
            String fileHash,
            String reconciliationStatus,
            int rejectedCount);

    void updateStatementCounts(long statementId, int imported, int duplicates);

    Optional<Long> insertTransaction(
            long accountId,
            long statementId,
            String currency,
            NewTransaction t,
            String normalized,
            int normalizerVersion,
            String dedupeKey); // empty = duplicate

    List<TransactionView> findTransactions(long accountId, int limit);

    List<TransactionForCategorization> findForCategorization(UserId owner, List<Long> ids);

    int upsertCategorization(UserId owner, CategorizationUpdate update); // 0 when ignored

    List<SpendingRow> findSpendingRows(long accountId, LocalDate from, LocalDate to);

    List<TransactionView> findToReview(long accountId, int limit);

    void applyManualCategory(
            UserId owner, long transactionId, Category category, String merchantName);
}

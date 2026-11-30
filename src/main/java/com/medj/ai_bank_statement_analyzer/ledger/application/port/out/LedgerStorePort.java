package com.medj.ai_bank_statement_analyzer.ledger.application.port.out;

import com.medj.ai_bank_statement_analyzer.ledger.AccountView;
import com.medj.ai_bank_statement_analyzer.ledger.NewTransaction;
import com.medj.ai_bank_statement_analyzer.ledger.StatementImport;
import com.medj.ai_bank_statement_analyzer.ledger.StatementView;
import com.medj.ai_bank_statement_analyzer.ledger.TransactionView;
import com.medj.ai_bank_statement_analyzer.shared.identity.UserId;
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
}

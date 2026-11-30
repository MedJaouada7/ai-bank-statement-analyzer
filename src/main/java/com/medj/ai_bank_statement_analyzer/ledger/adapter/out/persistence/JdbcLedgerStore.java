package com.medj.ai_bank_statement_analyzer.ledger.adapter.out.persistence;

import com.medj.ai_bank_statement_analyzer.ledger.AccountView;
import com.medj.ai_bank_statement_analyzer.ledger.NewTransaction;
import com.medj.ai_bank_statement_analyzer.ledger.StatementImport;
import com.medj.ai_bank_statement_analyzer.ledger.StatementView;
import com.medj.ai_bank_statement_analyzer.ledger.TransactionView;
import com.medj.ai_bank_statement_analyzer.ledger.application.port.out.LedgerStorePort;
import com.medj.ai_bank_statement_analyzer.shared.identity.UserId;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcLedgerStore implements LedgerStorePort {

    private final JdbcClient jdbc;

    JdbcLedgerStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    private static AccountView account(ResultSet rs, int n) throws SQLException {
        return new AccountView(
                rs.getLong("id"), rs.getString("bank_name"), rs.getString("currency"));
    }

    @Override
    public AccountView insertAccount(UserId owner, String bankName, String currency) {
        long id =
                jdbc.sql(
                                "INSERT INTO bank_account (user_id, bank_name, currency) VALUES (:u, :b, :c) RETURNING id")
                        .param("u", owner.value())
                        .param("b", bankName)
                        .param("c", currency)
                        .query(Long.class)
                        .single();
        return new AccountView(id, bankName, currency);
    }

    @Override
    public Optional<AccountView> findAccount(UserId owner, long id) {
        return jdbc.sql(
                        "SELECT id, bank_name, currency FROM bank_account WHERE id = :id AND user_id = :u")
                .param("id", id)
                .param("u", owner.value())
                .query(JdbcLedgerStore::account)
                .optional();
    }

    @Override
    public List<AccountView> findAccounts(UserId owner) {
        return jdbc.sql(
                        "SELECT id, bank_name, currency FROM bank_account WHERE user_id = :u ORDER BY id")
                .param("u", owner.value())
                .query(JdbcLedgerStore::account)
                .list();
    }

    @Override
    public Optional<StatementView> findStatementByHash(long accountId, String fileHash) {
        return jdbc.sql(
                        "SELECT id, status FROM bank_statement WHERE bank_account_id = :a AND file_hash = :h AND status <> 'FAILED'")
                .param("a", accountId)
                .param("h", fileHash)
                .query((rs, n) -> new StatementView(rs.getLong("id"), rs.getString("status")))
                .optional();
    }

    @Override
    public long insertStatement(long accountId, StatementImport s) {
        return jdbc.sql(
                        """
                INSERT INTO bank_statement (bank_account_id, file_name, file_hash, period_start, period_end,
                                            opening_balance, closing_balance, reconciliation_status, status)
                VALUES (:a, :name, :hash, :ps, :pe, :ob, :cb, :rs, 'COMPLETED') RETURNING id
                """)
                .param("a", accountId)
                .param("name", s.fileName())
                .param("hash", s.fileHash())
                .param("ps", s.periodStart())
                .param("pe", s.periodEnd())
                .param("ob", s.openingBalance())
                .param("cb", s.closingBalance())
                .param("rs", s.reconciliationStatus())
                .query(Long.class)
                .single();
    }

    @Override
    public long insertFailedStatement(
            long accountId,
            String fileName,
            String fileHash,
            String reconciliationStatus,
            int rejectedCount) {
        return jdbc.sql(
                        """
                INSERT INTO bank_statement (bank_account_id, file_name, file_hash, reconciliation_status, status, rejected_count)
                VALUES (:a, :name, :hash, :rs, 'FAILED', :rejected) RETURNING id
                """)
                .param("a", accountId)
                .param("name", fileName)
                .param("hash", fileHash)
                .param("rs", reconciliationStatus, Types.VARCHAR)
                .param("rejected", rejectedCount)
                .query(Long.class)
                .single();
    }

    @Override
    public void updateStatementCounts(long statementId, int imported, int duplicates) {
        jdbc.sql(
                        "UPDATE bank_statement SET imported_count = :i, duplicate_count = :d WHERE id = :id")
                .param("i", imported)
                .param("d", duplicates)
                .param("id", statementId)
                .update();
    }

    @Override
    public Optional<Long> insertTransaction(
            long accountId,
            long statementId,
            String currency,
            NewTransaction t,
            String normalized,
            int normalizerVersion,
            String dedupeKey) {
        return jdbc.sql(
                        """
                INSERT INTO bank_transaction (bank_account_id, statement_id, transaction_date, original_description,
                        normalized_description, normalizer_version, amount, currency, dedupe_key)
                VALUES (:a, :s, :date, :orig, :norm, :ver, :amount, :cur, :key)
                ON CONFLICT (bank_account_id, dedupe_key) DO NOTHING
                RETURNING id
                """)
                .param("a", accountId)
                .param("s", statementId)
                .param("date", t.date())
                .param("orig", t.description())
                .param("norm", normalized)
                .param("ver", normalizerVersion)
                .param("amount", t.amount())
                .param("cur", currency)
                .param("key", dedupeKey)
                .query(Long.class)
                .optional();
    }

    @Override
    public List<TransactionView> findTransactions(long accountId, int limit) {
        return jdbc.sql(
                        """
                SELECT id, transaction_date, original_description, normalized_description, amount, currency
                FROM bank_transaction WHERE bank_account_id = :a ORDER BY transaction_date, id LIMIT :limit
                """)
                .param("a", accountId)
                .param("limit", limit)
                .query(
                        (rs, n) ->
                                new TransactionView(
                                        rs.getLong("id"),
                                        rs.getObject("transaction_date", LocalDate.class),
                                        rs.getString("original_description"),
                                        rs.getString("normalized_description"),
                                        rs.getBigDecimal("amount"),
                                        rs.getString("currency")))
                .list();
    }
}

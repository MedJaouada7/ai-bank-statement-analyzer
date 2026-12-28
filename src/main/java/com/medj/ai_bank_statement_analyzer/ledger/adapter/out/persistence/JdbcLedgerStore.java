package com.medj.ai_bank_statement_analyzer.ledger.adapter.out.persistence;

import com.medj.ai_bank_statement_analyzer.ledger.AccountView;
import com.medj.ai_bank_statement_analyzer.ledger.CategorizationSource;
import com.medj.ai_bank_statement_analyzer.ledger.CategorizationUpdate;
import com.medj.ai_bank_statement_analyzer.ledger.NewTransaction;
import com.medj.ai_bank_statement_analyzer.ledger.StatementImport;
import com.medj.ai_bank_statement_analyzer.ledger.StatementView;
import com.medj.ai_bank_statement_analyzer.ledger.TransactionForCategorization;
import com.medj.ai_bank_statement_analyzer.ledger.TransactionView;
import com.medj.ai_bank_statement_analyzer.ledger.application.port.out.LedgerStorePort;
import com.medj.ai_bank_statement_analyzer.ledger.domain.SpendingRow;
import com.medj.ai_bank_statement_analyzer.shared.identity.UserId;
import com.medj.ai_bank_statement_analyzer.shared.taxonomy.Category;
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

    private static TransactionView toTransactionView(ResultSet rs, int rowNumber)
            throws SQLException {
        return new TransactionView(
                rs.getLong("id"),
                rs.getObject("transaction_date", LocalDate.class),
                rs.getString("original_description"),
                rs.getString("normalized_description"),
                rs.getBigDecimal("amount"),
                rs.getString("currency"),
                rs.getString("category") == null
                        ? null
                        : Category.valueOf(rs.getString("category")),
                rs.getString("merchant_name"),
                rs.getString("source") == null
                        ? null
                        : CategorizationSource.valueOf(rs.getString("source")),
                rs.getBoolean("needs_review"));
    }

    @Override
    public List<TransactionView> findTransactions(long accountId, int limit) {
        return jdbc.sql(
                        """
                        SELECT t.id, t.transaction_date, t.original_description, t.normalized_description,
                               t.amount, t.currency, c.category, c.merchant_name, c.source,
                               COALESCE(c.needs_review, FALSE) AS needs_review
                        FROM bank_transaction t
                        LEFT JOIN transaction_categorization c ON c.bank_transaction_id = t.id
                        WHERE t.bank_account_id = :a
                        ORDER BY t.transaction_date, t.id
                        LIMIT :limit
                        """)
                .param("a", accountId)
                .param("limit", limit)
                .query(JdbcLedgerStore::toTransactionView)
                .list();
    }

    @Override
    public List<TransactionView> findToReview(long accountId, int limit) {
        return jdbc.sql(
                        """
                        SELECT t.id, t.transaction_date, t.original_description, t.normalized_description,
                               t.amount, t.currency, c.category, c.merchant_name, c.source,
                               COALESCE(c.needs_review, FALSE) AS needs_review
                        FROM bank_transaction t
                        LEFT JOIN transaction_categorization c ON c.bank_transaction_id = t.id
                        WHERE t.bank_account_id = :a AND (c.id IS NULL OR c.needs_review)
                        ORDER BY abs(t.amount) DESC, t.id
                        LIMIT :limit
                        """)
                .param("a", accountId)
                .param("limit", limit)
                .query(JdbcLedgerStore::toTransactionView)
                .list();
    }

    @Override
    public void applyManualCategory(
            UserId owner, long transactionId, Category category, String merchantName) {
        // The chosen transaction becomes MANUAL. The user's other transactions with the same
        // description follow
        // it as RULE, unless the user set them manually. Blank descriptions never propagate.
        jdbc.sql(
                        """
                        INSERT INTO transaction_categorization
                            (bank_transaction_id, category, merchant_name, confidence_score, source, needs_review)
                        SELECT t.id, CAST(:category AS category_code), :merchant, 1,
                               CASE WHEN t.id = :id THEN 'MANUAL' ELSE 'RULE' END, FALSE
                        FROM bank_transaction t
                        JOIN bank_account a ON a.id = t.bank_account_id
                        WHERE a.user_id = :user
                          AND (t.id = :id
                               OR (t.normalized_description <> ''
                                   AND t.normalized_description =
                                       (SELECT normalized_description FROM bank_transaction WHERE id = :id)))
                        ON CONFLICT (bank_transaction_id) DO UPDATE SET
                            category = EXCLUDED.category, merchant_name = EXCLUDED.merchant_name,
                            confidence_score = 1, source = EXCLUDED.source, needs_review = FALSE,
                            model = NULL, prompt_version = NULL, updated_at = now()
                        WHERE transaction_categorization.source <> 'MANUAL'
                           OR transaction_categorization.bank_transaction_id = :id
                        """)
                .param("category", category.name())
                .param("merchant", merchantName, Types.VARCHAR)
                .param("id", transactionId)
                .param("user", owner.value())
                .update();
    }

    @Override
    public List<TransactionForCategorization> findForCategorization(UserId owner, List<Long> ids) {
        if (ids.isEmpty()) {
            return List.of();
        }
        return jdbc.sql(
                        """
                        SELECT t.id, t.original_description, t.normalized_description, t.amount, t.mcc_code
                        FROM bank_transaction t
                        JOIN bank_account a ON a.id = t.bank_account_id
                        WHERE a.user_id = :user AND t.id IN (:ids)
                        ORDER BY t.id
                        """)
                .param("user", owner.value())
                .param("ids", ids)
                .query(
                        (rs, n) ->
                                new TransactionForCategorization(
                                        rs.getLong("id"),
                                        rs.getString("original_description"),
                                        rs.getString("normalized_description"),
                                        rs.getBigDecimal("amount"),
                                        rs.getString("mcc_code")))
                .list();
    }

    @Override
    public int upsertCategorization(UserId owner, CategorizationUpdate u) {
        return jdbc.sql(
                        """
                        INSERT INTO transaction_categorization
                            (bank_transaction_id, category, merchant_name, confidence_score, source,
                             needs_review, model, prompt_version)
                        SELECT t.id, CAST(:category AS category_code), :merchant, :confidence, :source,
                               :review, :model, :prompt
                        FROM bank_transaction t
                        JOIN bank_account a ON a.id = t.bank_account_id
                        WHERE t.id = :id AND a.user_id = :user
                        ON CONFLICT (bank_transaction_id) DO UPDATE SET
                            category = EXCLUDED.category, merchant_name = EXCLUDED.merchant_name,
                            confidence_score = EXCLUDED.confidence_score, source = EXCLUDED.source,
                            needs_review = EXCLUDED.needs_review, model = EXCLUDED.model,
                            prompt_version = EXCLUDED.prompt_version, updated_at = now()
                        WHERE transaction_categorization.source <> 'MANUAL'
                        """)
                .param("category", u.category().name())
                .param("merchant", u.merchantName(), Types.VARCHAR)
                .param("confidence", u.confidence(), Types.NUMERIC)
                .param("source", u.source().name())
                .param("review", u.needsReview())
                .param("model", u.model(), Types.VARCHAR)
                .param("prompt", u.promptVersion(), Types.VARCHAR)
                .param("id", u.transactionId())
                .param("user", owner.value())
                .update();
    }

    @Override
    public List<SpendingRow> findSpendingRows(long accountId, LocalDate from, LocalDate to) {
        return jdbc.sql(
                        """
                        SELECT t.transaction_date, t.amount, c.category,
                               COALESCE(NULLIF(c.merchant_name, ''), t.normalized_description) AS merchant
                        FROM bank_transaction t
                        LEFT JOIN transaction_categorization c ON c.bank_transaction_id = t.id
                        WHERE t.bank_account_id = :account AND t.transaction_date BETWEEN :from AND :to
                        """)
                .param("account", accountId)
                .param("from", from)
                .param("to", to)
                .query(
                        (rs, n) ->
                                new SpendingRow(
                                        rs.getObject("transaction_date", LocalDate.class),
                                        rs.getBigDecimal("amount"),
                                        rs.getString("category"),
                                        rs.getString("merchant")))
                .list();
    }
}

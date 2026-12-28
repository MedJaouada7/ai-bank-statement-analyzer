package com.medj.ai_bank_statement_analyzer.ledger.application;

import com.medj.ai_bank_statement_analyzer.ledger.AccountView;
import com.medj.ai_bank_statement_analyzer.ledger.CategorizationUpdate;
import com.medj.ai_bank_statement_analyzer.ledger.DescriptionNormalizerPort;
import com.medj.ai_bank_statement_analyzer.ledger.LedgerApi;
import com.medj.ai_bank_statement_analyzer.ledger.NewTransaction;
import com.medj.ai_bank_statement_analyzer.ledger.StatementImport;
import com.medj.ai_bank_statement_analyzer.ledger.StatementImportResult;
import com.medj.ai_bank_statement_analyzer.ledger.StatementView;
import com.medj.ai_bank_statement_analyzer.ledger.TransactionForCategorization;
import com.medj.ai_bank_statement_analyzer.ledger.TransactionView;
import com.medj.ai_bank_statement_analyzer.ledger.application.port.out.LedgerStorePort;
import com.medj.ai_bank_statement_analyzer.ledger.domain.DedupeKey;
import com.medj.ai_bank_statement_analyzer.shared.error.ConflictException;
import com.medj.ai_bank_statement_analyzer.shared.error.NotFoundException;
import com.medj.ai_bank_statement_analyzer.shared.events.TransactionsImported;
import com.medj.ai_bank_statement_analyzer.shared.identity.UserId;
import com.medj.ai_bank_statement_analyzer.shared.taxonomy.Category;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class LedgerService implements LedgerApi {

    private final LedgerStorePort store;
    private final ApplicationEventPublisher events;
    private final DescriptionNormalizerPort normalizer;

    LedgerService(
            LedgerStorePort store,
            ApplicationEventPublisher events,
            DescriptionNormalizerPort normalizer) {
        this.store = store;
        this.events = events;
        this.normalizer = normalizer;
    }

    @Override
    @Transactional
    public AccountView createAccount(UserId owner, String bankName, String currency) {
        return store.insertAccount(owner, bankName.strip(), currency.toUpperCase(Locale.ROOT));
    }

    @Override
    @Transactional(readOnly = true)
    public List<AccountView> listAccounts(UserId owner) {
        return store.findAccounts(owner);
    }

    @Override
    @Transactional(readOnly = true)
    public AccountView getAccount(UserId owner, long accountId) {
        return store.findAccount(owner, accountId)
                .orElseThrow(
                        () -> new NotFoundException("Account %d not found".formatted(accountId)));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<StatementView> findStatementByHash(
            UserId owner, long accountId, String fileHash) {
        getAccount(owner, accountId); // 404 if the account is not the caller's
        return store.findStatementByHash(accountId, fileHash);
    }

    @Override
    @Transactional
    public long recordFailedStatement(
            UserId owner,
            long accountId,
            String fileName,
            String fileHash,
            String reconciliationStatus,
            int rejectedCount) {
        getAccount(owner, accountId); // 404 if the account is not the caller's
        return store.insertFailedStatement(
                accountId, fileName, fileHash, reconciliationStatus, rejectedCount);
    }

    @Override
    @Transactional
    public StatementImportResult importStatement(
            UserId owner, long accountId, StatementImport statement) {
        AccountView account = getAccount(owner, accountId);
        long statementId;
        try {
            statementId = store.insertStatement(accountId, statement);
        } catch (DuplicateKeyException e) {
            throw new ConflictException("This file was already imported");
        }
        Map<String, Integer> occurrences = new HashMap<>();
        List<Long> inserted =
                new ArrayList<>(); // tracks the IDs of successfully persisted transactions
        // (excluding duplicates)
        for (NewTransaction t : statement.transactions()) {
            String content = DedupeKey.contentKey(t.date(), t.amount(), t.description());
            int occurrence = occurrences.merge(content, 1, Integer::sum);
            store.insertTransaction(
                            accountId,
                            statementId,
                            account.currency(),
                            t,
                            normalizer.normalize(t.description()),
                            normalizer.version(),
                            DedupeKey.hash(accountId, content, occurrence))
                    .ifPresent(inserted::add);
        }
        int duplicates = statement.transactions().size() - inserted.size();
        store.updateStatementCounts(statementId, inserted.size(), duplicates);
        if (!inserted.isEmpty()) {
            events.publishEvent(
                    new TransactionsImported(owner, accountId, statementId, List.copyOf(inserted)));
        }
        return new StatementImportResult(statementId, inserted.size(), duplicates);
    }

    @Override
    @Transactional(readOnly = true)
    public List<TransactionView> listTransactions(UserId owner, long accountId, int limit) {
        getAccount(owner, accountId); // 404 if the account is not the caller's
        return store.findTransactions(accountId, Math.max(1, Math.min(limit, 200)));
    }

    @Override
    @Transactional(readOnly = true)
    public List<TransactionForCategorization> findForCategorization(
            UserId owner, List<Long> transactionIds) {
        return store.findForCategorization(owner, transactionIds);
    }

    @Override
    @Transactional
    public void saveCategorizations(UserId owner, List<CategorizationUpdate> updates) {
        updates.forEach(update -> store.upsertCategorization(owner, update));
    }

    @Override
    @Transactional(readOnly = true)
    public List<TransactionView> listToReview(UserId owner, long accountId, int limit) {
        getAccount(owner, accountId);
        return store.findToReview(accountId, Math.max(1, Math.min(limit, 200)));
    }

    @Override
    @Transactional
    public String correctCategory(
            UserId owner, long transactionId, Category category, String merchantName) {
        // Also the ownership check: the lookup only finds the user's own transactions.
        TransactionForCategorization transaction =
                store.findForCategorization(owner, List.of(transactionId)).stream()
                        .findFirst()
                        .orElseThrow(
                                () ->
                                        new NotFoundException(
                                                "Transaction %d not found"
                                                        .formatted(transactionId)));
        store.applyManualCategory(owner, transactionId, category, merchantName);
        return transaction.normalizedDescription();
    }
}

package com.medj.ai_bank_statement_analyzer.ledger;

import static com.medj.ai_bank_statement_analyzer.support.TestData.statement;
import static com.medj.ai_bank_statement_analyzer.support.TestData.tx;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import com.medj.ai_bank_statement_analyzer.governance.UserDirectory;
import com.medj.ai_bank_statement_analyzer.shared.error.NotFoundException;
import com.medj.ai_bank_statement_analyzer.shared.identity.UserId;
import com.medj.ai_bank_statement_analyzer.shared.taxonomy.Category;
import com.medj.ai_bank_statement_analyzer.support.AbstractIntegrationTest;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** Descriptions start with NEUTRAL so that no seed rule categorizes them automatically. */
class LedgerReviewIntegrationTests extends AbstractIntegrationTest {

    @Autowired LedgerApi ledger;
    @Autowired UserDirectory users;

    private UserId newUser() {
        return users.create(UUID.randomUUID() + "@test.local", "x");
    }

    private TransactionView find(UserId user, AccountView account, String description) {
        return ledger.listTransactions(user, account.id(), 50).stream()
                .filter(t -> t.originalDescription().equals(description))
                .findFirst()
                .orElseThrow();
    }

    private void save(
            UserId user, TransactionView transaction, Category category, boolean needsReview) {
        ledger.saveCategorizations(
                user,
                List.of(
                        new CategorizationUpdate(
                                transaction.id(),
                                category,
                                null,
                                new BigDecimal("0.500"),
                                CategorizationSource.LLM,
                                needsReview,
                                "model",
                                "prompt")));
    }

    @Test
    void theQueueHoldsUncategorizedAndSuggestedTransactionsBiggestFirst() {
        UserId user = newUser();
        AccountView account = ledger.createAccount(user, "Banque Exemple", "EUR");
        ledger.importStatement(
                user,
                account.id(),
                statement(
                        tx("2025-10-01", "-5.00", "NEUTRAL SMALL"),
                        tx("2025-10-02", "-90.00", "NEUTRAL BIG"),
                        tx("2025-10-03", "-40.00", "NEUTRAL SUGGESTED"),
                        tx("2025-10-04", "-70.00", "NEUTRAL SETTLED")));
        save(user, find(user, account, "NEUTRAL SUGGESTED"), Category.SHOPPING, true);
        save(user, find(user, account, "NEUTRAL SETTLED"), Category.HEALTH, false);

        assertThat(ledger.listToReview(user, account.id(), 50))
                .extracting(TransactionView::originalDescription)
                .containsExactly("NEUTRAL BIG", "NEUTRAL SUGGESTED", "NEUTRAL SMALL");
    }

    @Test
    void aCorrectionAlsoSettlesTheSameDescriptionWithoutOverwritingWhatTheUserSet() {
        UserId user = newUser();
        AccountView account = ledger.createAccount(user, "Banque Exemple", "EUR");
        ledger.importStatement(
                user,
                account.id(),
                statement(
                        tx("2025-10-01", "-10.00", "NEUTRAL SHOP"),
                        tx("2025-10-02", "-20.00", "NEUTRAL SHOP"),
                        tx("2025-10-03", "-30.00", "NEUTRAL SHOP"),
                        tx("2025-10-04", "-40.00", "NEUTRAL OTHER SHOP")));
        List<TransactionView> shops =
                ledger.listTransactions(user, account.id(), 50).stream()
                        .filter(t -> t.originalDescription().equals("NEUTRAL SHOP"))
                        .toList();

        ledger.correctCategory(user, shops.get(2).id(), Category.HEALTH, null);
        String normalized =
                ledger.correctCategory(user, shops.get(0).id(), Category.SHOPPING, "Shop");

        assertThat(normalized).isEqualTo("NEUTRAL SHOP");
        assertThat(ledger.listTransactions(user, account.id(), 50))
                .extracting(TransactionView::category, TransactionView::source)
                .containsExactly(
                        tuple(
                                Category.SHOPPING,
                                CategorizationSource.MANUAL), // the one just decided
                        tuple(
                                Category.SHOPPING,
                                CategorizationSource.RULE), // followed the decision
                        tuple(
                                Category.HEALTH,
                                CategorizationSource.MANUAL), // set by the user earlier, kept
                        tuple(null, null)); // another description, untouched
    }

    @Test
    void aCorrectionReplacesAnEarlierChoiceAndClearsTheReviewFlag() {
        UserId user = newUser();
        AccountView account = ledger.createAccount(user, "Banque Exemple", "EUR");
        ledger.importStatement(
                user, account.id(), statement(tx("2025-10-01", "-10.00", "NEUTRAL ONE")));
        TransactionView transaction = find(user, account, "NEUTRAL ONE");
        save(user, transaction, Category.SHOPPING, true);

        ledger.correctCategory(user, transaction.id(), Category.HEALTH, null);
        ledger.correctCategory(user, transaction.id(), Category.DINING, "Zen");

        TransactionView saved = find(user, account, "NEUTRAL ONE");
        assertThat(saved.category()).isEqualTo(Category.DINING);
        assertThat(saved.source()).isEqualTo(CategorizationSource.MANUAL);
        assertThat(saved.merchantName()).isEqualTo("Zen");
        assertThat(saved.needsReview()).isFalse();
        assertThat(ledger.listToReview(user, account.id(), 50)).isEmpty();
    }

    @Test
    void anotherUsersTransactionCannotBeCorrectedOrListed() {
        UserId owner = newUser();
        UserId intruder = newUser();
        AccountView account = ledger.createAccount(owner, "Banque Exemple", "EUR");
        ledger.importStatement(
                owner, account.id(), statement(tx("2025-10-01", "-10.00", "NEUTRAL ONE")));
        TransactionView transaction = find(owner, account, "NEUTRAL ONE");

        assertThatThrownBy(
                        () ->
                                ledger.correctCategory(
                                        intruder, transaction.id(), Category.HEALTH, null))
                .isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> ledger.listToReview(intruder, account.id(), 50))
                .isInstanceOf(NotFoundException.class);
        assertThat(find(owner, account, "NEUTRAL ONE").category()).isNull();
    }
}

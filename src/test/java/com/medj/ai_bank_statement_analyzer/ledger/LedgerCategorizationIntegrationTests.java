package com.medj.ai_bank_statement_analyzer.ledger;

import static com.medj.ai_bank_statement_analyzer.support.TestData.statement;
import static com.medj.ai_bank_statement_analyzer.support.TestData.tx;
import static org.assertj.core.api.Assertions.assertThat;

import com.medj.ai_bank_statement_analyzer.governance.UserDirectory;
import com.medj.ai_bank_statement_analyzer.shared.identity.UserId;
import com.medj.ai_bank_statement_analyzer.shared.taxonomy.Category;
import com.medj.ai_bank_statement_analyzer.support.AbstractIntegrationTest;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** Integration tests for verifying end-to-end transaction categorization behavior. */
class LedgerCategorizationIntegrationTests extends AbstractIntegrationTest {

    @Autowired LedgerApi ledger;
    @Autowired UserDirectory users;

    private UserId newUser() {
        return users.create(UUID.randomUUID() + "@test.local", "x");
    }

    private static CategorizationUpdate update(
            long id, Category category, CategorizationSource source) {
        return new CategorizationUpdate(
                id, category, null, BigDecimal.ONE, source, false, null, null);
    }

    private TransactionView importOne(UserId user, AccountView account, String description) {
        ledger.importStatement(
                user, account.id(), statement(tx("2025-10-01", "-1.00", description)));
        return ledger.listTransactions(user, account.id(), 50).get(0);
    }

    @Test
    void savedCategorizationAppearsInTheTransactionList() {
        UserId user = newUser();
        AccountView account = ledger.createAccount(user, "Banque Exemple", "EUR");
        TransactionView transaction = importOne(user, account, "NEUTRAL ONE");

        ledger.saveCategorizations(
                user,
                List.of(update(transaction.id(), Category.TELECOM, CategorizationSource.RULE)));

        TransactionView saved = ledger.listTransactions(user, account.id(), 50).get(0);
        assertThat(saved.category()).isEqualTo(Category.TELECOM);
        assertThat(saved.source()).isEqualTo(CategorizationSource.RULE);
        assertThat(saved.needsReview()).isFalse();
    }

    @Test
    void everyTaxonomyCategoryIsAcceptedByTheDatabase() {
        UserId user = newUser();
        AccountView account = ledger.createAccount(user, "Banque Exemple", "EUR");
        List<NewTransaction> transactions = new ArrayList<>();
        for (Category category : Category.values()) {
            transactions.add(
                    tx(
                            "2025-10-01",
                            "-1.00",
                            "NEUTRAL "
                                    + category.name())); // Descriptions are deliberately "NEUTRAL
            // ..." so no seed rule categorizes them
            // automatically.
        }
        ledger.importStatement(
                user, account.id(), statement(transactions.toArray(NewTransaction[]::new)));

        List<CategorizationUpdate> updates = new ArrayList<>();
        for (TransactionView view : ledger.listTransactions(user, account.id(), 200)) {
            Category category =
                    Category.valueOf(view.originalDescription().substring("NEUTRAL ".length()));
            updates.add(update(view.id(), category, CategorizationSource.RULE));
        }
        ledger.saveCategorizations(user, updates);

        assertThat(ledger.listTransactions(user, account.id(), 200))
                .extracting(TransactionView::category)
                .containsExactlyInAnyOrder(Category.values());
    }

    @Test
    void aManualCategorizationIsNeverOverwritten() {
        UserId user = newUser();
        AccountView account = ledger.createAccount(user, "Banque Exemple", "EUR");
        TransactionView transaction = importOne(user, account, "NEUTRAL TWO");

        ledger.saveCategorizations(
                user,
                List.of(update(transaction.id(), Category.HEALTH, CategorizationSource.MANUAL)));
        ledger.saveCategorizations(
                user,
                List.of(update(transaction.id(), Category.SHOPPING, CategorizationSource.RULE)));

        TransactionView saved = ledger.listTransactions(user, account.id(), 50).get(0);
        assertThat(saved.category()).isEqualTo(Category.HEALTH);
        assertThat(saved.source()).isEqualTo(CategorizationSource.MANUAL);
    }

    @Test
    void anAutomaticResultIsReplacedByALaterOne() {
        UserId user = newUser();
        AccountView account = ledger.createAccount(user, "Banque Exemple", "EUR");
        TransactionView transaction = importOne(user, account, "NEUTRAL THREE");

        ledger.saveCategorizations(
                user,
                List.of(update(transaction.id(), Category.SHOPPING, CategorizationSource.RULE)));
        ledger.saveCategorizations(
                user, List.of(update(transaction.id(), Category.DINING, CategorizationSource.KNN)));

        assertThat(ledger.listTransactions(user, account.id(), 50).get(0).category())
                .isEqualTo(Category.DINING);
    }

    @Test
    void anotherUsersTransactionCannotBeCategorized() {
        UserId owner = newUser();
        UserId intruder = newUser();
        AccountView account = ledger.createAccount(owner, "Banque Exemple", "EUR");
        TransactionView transaction = importOne(owner, account, "NEUTRAL FOUR");

        ledger.saveCategorizations(
                intruder,
                List.of(update(transaction.id(), Category.OTHER, CategorizationSource.RULE)));

        assertThat(ledger.listTransactions(owner, account.id(), 50).get(0).category()).isNull();
        assertThat(ledger.findForCategorization(intruder, List.of(transaction.id()))).isEmpty();
    }
}

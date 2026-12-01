package com.medj.ai_bank_statement_analyzer.ledger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.medj.ai_bank_statement_analyzer.governance.UserDirectory;
import com.medj.ai_bank_statement_analyzer.shared.error.ConflictException;
import com.medj.ai_bank_statement_analyzer.shared.error.NotFoundException;
import com.medj.ai_bank_statement_analyzer.shared.events.TransactionsImported;
import com.medj.ai_bank_statement_analyzer.shared.identity.UserId;
import com.medj.ai_bank_statement_analyzer.support.AbstractIntegrationTest;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;

@RecordApplicationEvents
class LedgerServiceIntegrationTests extends AbstractIntegrationTest {

    @Autowired LedgerApi ledger;
    @Autowired UserDirectory users;
    @Autowired ApplicationEvents events;

    private UserId newUser() {
        return users.create(UUID.randomUUID() + "@test.local", "x");
    }

    private static NewTransaction tx(String date, String amount, String description) {
        return new NewTransaction(LocalDate.parse(date), new BigDecimal(amount), description);
    }

    private static StatementImport statement(String hash, NewTransaction... txs) {
        return new StatementImport(
                "s.pdf",
                hash,
                LocalDate.parse("2025-10-01"),
                LocalDate.parse("2025-10-31"),
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                "VERIFIED",
                List.of(txs));
    }

    @Test
    void overlappingStatementsDoNotDuplicateTransactions() {
        UserId user = newUser();
        AccountView account = ledger.createAccount(user, "Banque Exemple", "EUR");
        NewTransaction a = tx("2025-10-01", "-42.30", "CARTE X4521 01/10 CARREFOUR MARKET LYON");
        NewTransaction b = tx("2025-10-02", "2100.00", "VIR SEPA SALAIRE ACME SAS OCTOBRE");

        StatementImportResult first =
                ledger.importStatement(user, account.id(), statement("h1", a, b));
        StatementImportResult second =
                ledger.importStatement(user, account.id(), statement("h2", a, b));

        assertThat(first.imported()).isEqualTo(2);
        assertThat(second.imported()).isZero();
        assertThat(second.duplicates()).isEqualTo(2);
        assertThat(events.stream(TransactionsImported.class)).hasSize(1);
        assertThat(ledger.listTransactions(user, account.id(), 50))
                .hasSize(2)
                .first()
                .satisfies(
                        t -> assertThat(t.normalizedDescription()).isEqualTo("CARREFOUR MARKET"));
    }

    @Test
    void identicalRowsInOneStatementAreBothKept() {
        UserId user = newUser();
        AccountView account = ledger.createAccount(user, "Banque Exemple", "EUR");
        NewTransaction coffee = tx("2025-10-01", "-3.50", "PAIEMENT CB 0110 STARBUCKS PARIS");
        assertThat(
                        ledger.importStatement(user, account.id(), statement("h1", coffee, coffee))
                                .imported())
                .isEqualTo(2);
    }

    @Test
    void sameFileTwiceIsAConflictButAFailedImportCanBeRetried() {
        UserId user = newUser();
        AccountView account = ledger.createAccount(user, "Banque Exemple", "EUR");
        ledger.recordFailedStatement(user, account.id(), "s.pdf", "h1", "MISMATCH", 0);
        ledger.importStatement(user, account.id(), statement("h1", tx("2025-10-01", "-1", "X")));
        assertThatThrownBy(() -> ledger.importStatement(user, account.id(), statement("h1")))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void anotherUserCannotUseMyAccount() {
        AccountView account = ledger.createAccount(newUser(), "Banque Exemple", "EUR");
        UserId other = newUser();
        assertThatThrownBy(() -> ledger.getAccount(other, account.id()))
                .isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> ledger.importStatement(other, account.id(), statement("h1")))
                .isInstanceOf(NotFoundException.class);
        assertThat(ledger.listAccounts(other)).isEmpty();
    }
}

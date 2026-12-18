package com.medj.ai_bank_statement_analyzer.enrichment;

import static com.medj.ai_bank_statement_analyzer.support.TestData.statement;
import static com.medj.ai_bank_statement_analyzer.support.TestData.tx;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.medj.ai_bank_statement_analyzer.enrichment.EnrichmentApi.CategorizationSummary;
import com.medj.ai_bank_statement_analyzer.governance.UserDirectory;
import com.medj.ai_bank_statement_analyzer.ledger.AccountView;
import com.medj.ai_bank_statement_analyzer.ledger.CategorizationSource;
import com.medj.ai_bank_statement_analyzer.ledger.CategorizationUpdate;
import com.medj.ai_bank_statement_analyzer.ledger.LedgerApi;
import com.medj.ai_bank_statement_analyzer.ledger.TransactionView;
import com.medj.ai_bank_statement_analyzer.shared.identity.UserId;
import com.medj.ai_bank_statement_analyzer.shared.taxonomy.Category;
import com.medj.ai_bank_statement_analyzer.support.AbstractIntegrationTest;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;

class EnrichmentServiceIntegrationTests extends AbstractIntegrationTest {

    private static final String ZARA = "CARTE X4521 ZARA FRANCE PARIS";

    @Autowired EnrichmentApi enrichment;
    @Autowired LedgerApi ledger;
    @Autowired UserDirectory users;
    @Autowired JdbcClient jdbc;

    private UserId newUser() {
        return users.create(UUID.randomUUID() + "@test.local", "x");
    }

    private Map<String, TransactionView> byDescription(UserId user, AccountView account) {
        Map<String, TransactionView> result = new HashMap<>();
        ledger.listTransactions(user, account.id(), 50)
                .forEach(t -> result.put(t.originalDescription(), t));
        return result;
    }

    private static List<Long> ids(List<TransactionView> transactions) {
        return transactions.stream().map(TransactionView::id).toList();
    }

    private void insertUserExactRule(UserId user, String value, String category, String merchant) {
        jdbc.sql(
                        """
                        INSERT INTO categorization_rule (user_id, rule_type, match_value, category, merchant_name, priority)
                        VALUES (:user, 'EXACT', :value, :category, :merchant, 0)
                        """)
                .param("user", user.value())
                .param("value", value)
                .param("category", category)
                .param("merchant", merchant)
                .update();
    }

    @Test
    void categorizesWhatTheRulesKnowAndLeavesTheRest() {
        UserId user = newUser();
        AccountView account = ledger.createAccount(user, "Banque Exemple", "EUR");
        ledger.importStatement(
                user,
                account.id(),
                statement(
                        tx("2025-10-06", "-60.00", "RETRAIT DAB 1411 BNP PARIS"),
                        tx("2025-10-03", "-2.50", "COTISATION CARTE VISA CLASSIC"),
                        tx("2025-10-28", "2100.00", "VIR SEPA SALAIRE ACME SAS OCTOBRE"),
                        tx("2025-10-05", "-650.00", "VIR SEPA M DUPONT LOYER NOVEMBRE"),
                        tx("2025-10-08", "-47.24", "VIR SEPA A. MARTIN REMBOURSEMENT"),
                        tx("2025-10-31", "-39.99", ZARA)));
        List<TransactionView> imported = ledger.listTransactions(user, account.id(), 50);

        CategorizationSummary summary = enrichment.categorize(user, ids(imported));

        assertThat(summary.processed()).isEqualTo(6);
        assertThat(summary.categorized()).isEqualTo(5);
        assertThat(summary.unresolved()).isEqualTo(1);
        Map<String, TransactionView> saved = byDescription(user, account);
        assertThat(saved.get("RETRAIT DAB 1411 BNP PARIS").category())
                .isEqualTo(Category.CASH_WITHDRAWAL);
        assertThat(saved.get("COTISATION CARTE VISA CLASSIC").category()).isEqualTo(Category.FEES);
        assertThat(saved.get("VIR SEPA SALAIRE ACME SAS OCTOBRE").category())
                .isEqualTo(Category.INCOME);
        assertThat(saved.get("VIR SEPA M DUPONT LOYER NOVEMBRE").category())
                .isEqualTo(Category.HOUSING);
        assertThat(saved.get("VIR SEPA A. MARTIN REMBOURSEMENT").category())
                .isEqualTo(Category.TRANSFERS);
        assertThat(saved.get(ZARA).category()).isNull();
        assertThat(saved.get("RETRAIT DAB 1411 BNP PARIS").source())
                .isEqualTo(CategorizationSource.RULE);
    }

    @Test
    void aSalaryRuleDoesNotApplyToADebit() {
        UserId user = newUser();
        AccountView account = ledger.createAccount(user, "Banque Exemple", "EUR");
        ledger.importStatement(
                user,
                account.id(),
                statement(tx("2025-10-28", "-5.00", "VIR SEPA SALAIRE ACME SAS OCTOBRE")));

        enrichment.categorize(user, ids(ledger.listTransactions(user, account.id(), 50)));

        assertThat(ledger.listTransactions(user, account.id(), 50).get(0).category())
                .isEqualTo(Category.TRANSFERS);
    }

    @Test
    void aUserRuleCategorizesWhatNoGlobalRuleKnows() {
        UserId user = newUser();
        insertUserExactRule(user, "ZARA FRANCE", "SHOPPING", "Zara");
        AccountView account = ledger.createAccount(user, "Banque Exemple", "EUR");
        ledger.importStatement(user, account.id(), statement(tx("2025-10-31", "-39.99", ZARA)));

        enrichment.categorize(user, ids(ledger.listTransactions(user, account.id(), 50)));

        TransactionView saved = ledger.listTransactions(user, account.id(), 50).get(0);
        assertThat(saved.category()).isEqualTo(Category.SHOPPING);
        assertThat(saved.merchantName()).isEqualTo("Zara");
    }

    @Test
    void aManualCategorizationSurvivesARerun() {
        UserId user = newUser();
        insertUserExactRule(user, "ZARA FRANCE", "SHOPPING", "Zara");
        AccountView account = ledger.createAccount(user, "Banque Exemple", "EUR");
        ledger.importStatement(user, account.id(), statement(tx("2025-10-31", "-39.99", ZARA)));
        TransactionView transaction = ledger.listTransactions(user, account.id(), 50).get(0);

        ledger.saveCategorizations(
                user,
                List.of(
                        new CategorizationUpdate(
                                transaction.id(),
                                Category.HEALTH,
                                null,
                                BigDecimal.ONE,
                                CategorizationSource.MANUAL,
                                false,
                                null,
                                null)));
        enrichment.categorize(user, List.of(transaction.id()));

        TransactionView saved = ledger.listTransactions(user, account.id(), 50).get(0);
        assertThat(saved.category()).isEqualTo(Category.HEALTH);
        assertThat(saved.source()).isEqualTo(CategorizationSource.MANUAL);
    }

    @Test
    void theImportEventTriggersCategorizationAutomatically() {
        UserId user = newUser();
        AccountView account = ledger.createAccount(user, "Banque Exemple", "EUR");

        ledger.importStatement(
                user,
                account.id(),
                statement(tx("2025-10-06", "-60.00", "RETRAIT DAB 1411 BNP PARIS")));

        await().atMost(Duration.ofSeconds(15))
                .untilAsserted(
                        () ->
                                assertThat(ledger.listTransactions(user, account.id(), 50))
                                        .extracting(TransactionView::category)
                                        .containsExactly(Category.CASH_WITHDRAWAL));
    }
}

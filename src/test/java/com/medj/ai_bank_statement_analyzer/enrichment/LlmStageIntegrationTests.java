package com.medj.ai_bank_statement_analyzer.enrichment;

import static com.medj.ai_bank_statement_analyzer.support.TestData.statement;
import static com.medj.ai_bank_statement_analyzer.support.TestData.tx;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.medj.ai_bank_statement_analyzer.enrichment.application.LlmProperties;
import com.medj.ai_bank_statement_analyzer.enrichment.application.port.out.EmbeddingPort;
import com.medj.ai_bank_statement_analyzer.enrichment.application.port.out.ExampleStorePort;
import com.medj.ai_bank_statement_analyzer.governance.UserDirectory;
import com.medj.ai_bank_statement_analyzer.ledger.AccountView;
import com.medj.ai_bank_statement_analyzer.ledger.CategorizationSource;
import com.medj.ai_bank_statement_analyzer.ledger.LedgerApi;
import com.medj.ai_bank_statement_analyzer.ledger.TransactionView;
import com.medj.ai_bank_statement_analyzer.shared.identity.UserId;
import com.medj.ai_bank_statement_analyzer.shared.taxonomy.Category;
import com.medj.ai_bank_statement_analyzer.support.AbstractIntegrationTest;
import com.medj.ai_bank_statement_analyzer.support.ScriptedCategorizer;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.TestPropertySource;

@TestPropertySource(
        properties = {"app.categorization.knn.enabled=true", "app.categorization.llm.enabled=true"})
class LlmStageIntegrationTests extends AbstractIntegrationTest {

    @Autowired LedgerApi ledger;
    @Autowired UserDirectory users;
    @Autowired ScriptedCategorizer categorizer;
    @Autowired ExampleStorePort examples;
    @Autowired EmbeddingPort embedding;
    @Autowired LlmProperties properties;
    @Autowired JdbcClient jdbc;

    @BeforeEach
    void resetTheScriptedModel() {
        categorizer.reset();
    }

    private UserId newUser() {
        return users.create(UUID.randomUUID() + "@test.local", "x");
    }

    /** Imports one transaction and waits until the automatic categorization has finished. */
    private TransactionView importAndSettle(UserId user, String description, String amount) {
        AccountView account = ledger.createAccount(user, "Banque Exemple", "EUR");
        ledger.importStatement(
                user, account.id(), statement(tx("2025-10-14", amount, description)));
        await().atMost(Duration.ofSeconds(20))
                .untilAsserted(() -> assertThat(unprocessedEvents()).isZero());
        return ledger.listTransactions(user, account.id(), 10).get(0);
    }

    private long unprocessedEvents() {
        return jdbc.sql("SELECT count(*) FROM event_publication WHERE completion_date IS NULL")
                .query(Long.class)
                .single();
    }

    @Test
    void anUnresolvedDescriptionGetsAnLlmSuggestionThatWaitsForReview() {
        categorizer.answer("SPOTIFY", Category.SUBSCRIPTIONS);

        TransactionView saved =
                importAndSettle(newUser(), "PAIEMENT CB SPOTIFY AB STOCKHOLM 1710", "-10.99");

        assertThat(saved.category()).isEqualTo(Category.SUBSCRIPTIONS);
        assertThat(saved.source()).isEqualTo(CategorizationSource.LLM);
        assertThat(saved.needsReview()).isTrue();
        Map<String, Object> row =
                jdbc.sql(
                                "SELECT model, prompt_version FROM transaction_categorization WHERE bank_transaction_id = :id")
                        .param("id", saved.id())
                        .query()
                        .singleRow();
        assertThat(row)
                .containsEntry("model", properties.model())
                .containsEntry("prompt_version", properties.promptVersion());
    }

    @Test
    void aRuleDecisionNeverCallsTheModel() {
        TransactionView saved = importAndSettle(newUser(), "RETRAIT DAB 1411 BNP PARIS", "-60.00");

        assertThat(saved.category()).isEqualTo(Category.CASH_WITHDRAWAL);
        assertThat(categorizer.calls()).isZero();
    }

    @Test
    void aKnnDecisionNeverCallsTheModel() {
        UserId user = newUser();
        examples.upsert(
                user.value(),
                Category.DINING,
                "Zen Garden",
                "ZEN GARDEN BISTRO",
                embedding.embed("ZEN GARDEN BISTRO"),
                embedding.modelName());

        TransactionView saved =
                importAndSettle(user, "CARTE X4521 14/10 ZEN GARDEN BISTRO LYON", "-42.00");

        assertThat(saved.source()).isEqualTo(CategorizationSource.KNN);
        assertThat(categorizer.calls()).isZero();
    }

    @Test
    void anImpossibleIncomeAnswerIsReplacedByOtherAndFlagged() {
        categorizer.answer("MYSTERY", Category.INCOME);

        TransactionView saved =
                importAndSettle(newUser(), "CARTE X4521 14/10 MYSTERY SHOP", "-12.00");

        assertThat(saved.category()).isEqualTo(Category.OTHER);
        assertThat(saved.needsReview()).isTrue();
    }

    @Test
    void aModelFailureLeavesTheTransactionUncategorizedButTheImportIntact() {
        categorizer.fail(true);

        TransactionView saved =
                importAndSettle(newUser(), "CARTE X4521 14/10 MYSTERY SHOP", "-12.00");

        assertThat(saved.category()).isNull();
        assertThat(categorizer.calls()).isPositive();
    }
}

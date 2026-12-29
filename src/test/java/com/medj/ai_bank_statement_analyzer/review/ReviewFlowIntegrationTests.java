package com.medj.ai_bank_statement_analyzer.review;

import static com.medj.ai_bank_statement_analyzer.support.TestData.statement;
import static com.medj.ai_bank_statement_analyzer.support.TestData.tx;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.medj.ai_bank_statement_analyzer.governance.CurrentUser;
import com.medj.ai_bank_statement_analyzer.governance.UserDirectory;
import com.medj.ai_bank_statement_analyzer.ledger.AccountView;
import com.medj.ai_bank_statement_analyzer.ledger.CategorizationSource;
import com.medj.ai_bank_statement_analyzer.ledger.LedgerApi;
import com.medj.ai_bank_statement_analyzer.ledger.TransactionView;
import com.medj.ai_bank_statement_analyzer.shared.identity.UserId;
import com.medj.ai_bank_statement_analyzer.shared.taxonomy.Category;
import com.medj.ai_bank_statement_analyzer.support.AbstractIntegrationTest;
import java.time.Duration;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

/**
 * kNN is switched on so that the labeled example can be stored. The LLM stays off (test profile).
 */
@TestPropertySource(properties = "app.categorization.knn.enabled=true")
class ReviewFlowIntegrationTests extends AbstractIntegrationTest {

    private static final String QUEUE_ITEM = "QWZX PLMK VBNT";
    private static final String LOOP_ITEM = "HJKL ZXCV RTYU";

    @Autowired WebApplicationContext context;
    @Autowired LedgerApi ledger;
    @Autowired CurrentUser currentUser;
    @Autowired UserDirectory users;
    @Autowired JdbcClient jdbc;

    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).build();
    }

    private AccountView newAccount() {
        return ledger.createAccount(currentUser.id(), "Banque Exemple", "EUR");
    }

    private TransactionView only(AccountView account) {
        return ledger.listTransactions(currentUser.id(), account.id(), 10).get(0);
    }

    private long count(String sql, String description) {
        return jdbc.sql(sql)
                .param("user", currentUser.id().value())
                .param("value", description)
                .query(Long.class)
                .single();
    }

    private static final String PUT_BODY = "{\"category\":\"DINING\",\"merchantName\":\"Zen\"}";

    @Test
    void theQueueShowsWhatNeedsAttentionAndADecisionResolvesIt() throws Exception {
        AccountView account = newAccount();
        ledger.importStatement(
                currentUser.id(), account.id(), statement(tx("2025-10-14", "-30.00", QUEUE_ITEM)));
        TransactionView transaction = only(account);

        mvc.perform(get("/api/v1/accounts/{id}/review", account.id()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].originalDescription").value(QUEUE_ITEM));

        mvc.perform(
                        put("/api/v1/transactions/{id}/category", transaction.id())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(PUT_BODY))
                .andExpect(status().isNoContent());

        mvc.perform(get("/api/v1/accounts/{id}/review", account.id()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isEmpty());
        assertThat(only(account).category()).isEqualTo(Category.DINING);
        assertThat(only(account).source()).isEqualTo(CategorizationSource.MANUAL);
    }

    @Test
    void aDecisionTeachesThePipelineSoTheSameDescriptionIsNeverAskedAgain() throws Exception {
        AccountView account = newAccount();
        UserId user = currentUser.id();
        ledger.importStatement(
                user, account.id(), statement(tx("2025-10-14", "-30.00", LOOP_ITEM)));

        mvc.perform(
                        put("/api/v1/transactions/{id}/category", only(account).id())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(PUT_BODY))
                .andExpect(status().isNoContent());

        await().atMost(Duration.ofSeconds(15))
                .untilAsserted(
                        () -> {
                            assertThat(
                                            count(
                                                    "SELECT count(*) FROM categorization_rule WHERE user_id = :user "
                                                            + "AND rule_type = 'EXACT' AND match_value = :value",
                                                    LOOP_ITEM))
                                    .isEqualTo(1);
                            assertThat(
                                            count(
                                                    "SELECT count(*) FROM labeled_example WHERE user_id = :user "
                                                            + "AND normalized_description = :value",
                                                    LOOP_ITEM))
                                    .isEqualTo(1);
                        });

        ledger.importStatement(
                user, account.id(), statement(tx("2025-10-20", "-12.00", LOOP_ITEM)));

        await().atMost(Duration.ofSeconds(15))
                .untilAsserted(
                        () ->
                                assertThat(
                                                ledger
                                                        .listTransactions(user, account.id(), 10)
                                                        .stream()
                                                        .filter(
                                                                t ->
                                                                        t.date()
                                                                                .equals(
                                                                                        LocalDate
                                                                                                .of(
                                                                                                        2025,
                                                                                                        10,
                                                                                                        20)))
                                                        .toList())
                                        .singleElement()
                                        .satisfies(
                                                second -> {
                                                    assertThat(second.category())
                                                            .isEqualTo(Category.DINING);
                                                    assertThat(second.source())
                                                            .isEqualTo(CategorizationSource.RULE);
                                                    assertThat(second.needsReview()).isFalse();
                                                }));
    }

    @Test
    void invalidAndForeignRequestsAreRejected() throws Exception {
        UserId other = users.create(UUID.randomUUID() + "@test.local", "x");
        AccountView foreign = ledger.createAccount(other, "Theirs", "EUR");
        ledger.importStatement(
                other, foreign.id(), statement(tx("2025-10-14", "-30.00", "NEUTRAL FOREIGN")));
        long foreignId = ledger.listTransactions(other, foreign.id(), 10).get(0).id();

        mvc.perform(
                        put("/api/v1/transactions/{id}/category", foreignId)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(PUT_BODY))
                .andExpect(status().isNotFound());
        mvc.perform(
                        put("/api/v1/transactions/{id}/category", 1)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.category").exists());
        mvc.perform(
                        put("/api/v1/transactions/{id}/category", 1)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"category\":\"NOPE\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/accounts/{id}/review", foreign.id()))
                .andExpect(status().isNotFound());
    }
}

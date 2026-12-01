package com.medj.ai_bank_statement_analyzer.ingestion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.medj.ai_bank_statement_analyzer.governance.CurrentUser;
import com.medj.ai_bank_statement_analyzer.governance.UserDirectory;
import com.medj.ai_bank_statement_analyzer.ledger.AccountView;
import com.medj.ai_bank_statement_analyzer.ledger.LedgerApi;
import com.medj.ai_bank_statement_analyzer.shared.events.TransactionsImported;
import com.medj.ai_bank_statement_analyzer.shared.identity.UserId;
import com.medj.ai_bank_statement_analyzer.support.AbstractIntegrationTest;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

/** Integration tests for the statement import flow. */
@RecordApplicationEvents
class StatementImportFlowIntegrationTests extends AbstractIntegrationTest {

    @Autowired WebApplicationContext context;
    @Autowired LedgerApi ledger;
    @Autowired CurrentUser currentUser;
    @Autowired UserDirectory users;
    @Autowired JdbcClient jdbc;
    @Autowired ApplicationEvents events;

    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).build();
    }

    private AccountView newAccount() {
        return ledger.createAccount(currentUser.id(), "Banque Exemple", "EUR");
    }

    private static MockMultipartFile pdf(String resource) throws IOException {
        return new MockMultipartFile(
                "file",
                resource,
                "application/pdf",
                new ClassPathResource("statements/" + resource).getContentAsByteArray());
    }

    private int transactionCount(long accountId) {
        return jdbc.sql("SELECT count(*) FROM bank_transaction WHERE bank_account_id = :id")
                .param("id", accountId)
                .query(Integer.class)
                .single();
    }

    @Test
    void importsAReconcilingStatement() throws Exception {
        AccountView account = newAccount();
        String expected =
                new ClassPathResource("statements/statement_layout_a_2025-10.expected.json")
                        .getContentAsString(StandardCharsets.UTF_8);
        int expectedCount = JsonPath.<List<Object>>read(expected, "$.transactions").size();

        mvc.perform(
                        multipart("/api/v1/accounts/{id}/statements", account.id())
                                .file(pdf("statement_layout_a_2025-10.pdf")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.reconciliationStatus").value("VERIFIED"))
                .andExpect(jsonPath("$.imported").value(expectedCount));

        assertThat(transactionCount(account.id())).isEqualTo(expectedCount);
        BigDecimal movement =
                jdbc.sql("SELECT sum(amount) FROM bank_transaction WHERE bank_account_id = :id")
                        .param("id", account.id())
                        .query(BigDecimal.class)
                        .single();
        BigDecimal opening =
                new BigDecimal(JsonPath.<String>read(expected, "$.statement.opening_balance"));
        BigDecimal closing =
                new BigDecimal(JsonPath.<String>read(expected, "$.statement.closing_balance"));
        assertThat(movement).isEqualByComparingTo(closing.subtract(opening));
        assertThat(events.stream(TransactionsImported.class)).hasSize(1);
        assertThat(
                        jdbc.sql(
                                        "SELECT count(*) FROM bank_transaction WHERE bank_account_id = :id AND normalized_description = '' ")
                                .param("id", account.id())
                                .query(Integer.class)
                                .single())
                .isZero();
    }

    @Test
    void reuploadingTheSameFileIsAConflict() throws Exception {
        AccountView account = newAccount();
        mvc.perform(
                        multipart("/api/v1/accounts/{id}/statements", account.id())
                                .file(pdf("statement_layout_a_2025-10.pdf")))
                .andExpect(status().isCreated());
        mvc.perform(
                        multipart("/api/v1/accounts/{id}/statements", account.id())
                                .file(pdf("statement_layout_a_2025-10.pdf")))
                .andExpect(status().isConflict());
    }

    @Test
    void aStatementThatDoesNotReconcileIsRejectedAndNothingIsImported() throws Exception {
        AccountView account = newAccount();
        mvc.perform(
                        multipart("/api/v1/accounts/{id}/statements", account.id())
                                .file(pdf("statement_layout_a_2025-10_tampered.pdf")))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.status").value("FAILED"))
                .andExpect(jsonPath("$.reconciliationStatus").value("MISMATCH"))
                .andExpect(jsonPath("$.difference").value(10.0));

        assertThat(transactionCount(account.id())).isZero();
        String status =
                jdbc.sql("SELECT status FROM bank_statement WHERE bank_account_id = :id")
                        .param("id", account.id())
                        .query(String.class)
                        .single();
        assertThat(status).isEqualTo("FAILED");
    }

    @Test
    void rejectsFilesThatAreNotPdfs() throws Exception {
        AccountView account = newAccount();
        mvc.perform(
                        multipart("/api/v1/accounts/{id}/statements", account.id())
                                .file(
                                        new MockMultipartFile(
                                                "file",
                                                "x.pdf",
                                                "application/pdf",
                                                "not a pdf".getBytes())))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.type").value("urn:problem-type:business-rule-violation"));
    }

    @Test
    void cannotImportIntoAnotherUsersAccount() throws Exception {
        UserId other = users.create(UUID.randomUUID() + "@test.local", "x");
        AccountView foreign = ledger.createAccount(other, "Theirs", "EUR");
        mvc.perform(
                        multipart("/api/v1/accounts/{id}/statements", foreign.id())
                                .file(pdf("statement_layout_a_2025-10.pdf")))
                .andExpect(status().isNotFound());
    }

    @Test
    void accountCreationIsValidated() throws Exception {
        mvc.perform(
                        post("/api/v1/accounts")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"bankName\":\"\",\"currency\":\"EU\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.bankName").exists())
                .andExpect(jsonPath("$.errors.currency").exists());
    }
}

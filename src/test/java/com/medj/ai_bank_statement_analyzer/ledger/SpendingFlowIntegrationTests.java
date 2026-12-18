package com.medj.ai_bank_statement_analyzer.ledger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.medj.ai_bank_statement_analyzer.governance.CurrentUser;
import com.medj.ai_bank_statement_analyzer.governance.UserDirectory;
import com.medj.ai_bank_statement_analyzer.ingestion.application.StatementImportService;
import com.medj.ai_bank_statement_analyzer.ingestion.domain.ImportReport;
import com.medj.ai_bank_statement_analyzer.ledger.SpendingApi.CategoryTotal;
import com.medj.ai_bank_statement_analyzer.ledger.SpendingApi.MonthTotal;
import com.medj.ai_bank_statement_analyzer.ledger.SpendingApi.PeriodComparison;
import com.medj.ai_bank_statement_analyzer.ledger.SpendingApi.SpendingSummary;
import com.medj.ai_bank_statement_analyzer.shared.identity.UserId;
import com.medj.ai_bank_statement_analyzer.support.AbstractIntegrationTest;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

class SpendingFlowIntegrationTests extends AbstractIntegrationTest {

    @Autowired WebApplicationContext context;
    @Autowired LedgerApi ledger;
    @Autowired SpendingApi spending;
    @Autowired StatementImportService importService;
    @Autowired CurrentUser currentUser;
    @Autowired UserDirectory users;

    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).build();
    }

    /** Imports the sample statement and waits until the automatic categorization has run. */
    private AccountView importSampleStatement() throws IOException {
        UserId user = currentUser.id();
        AccountView account = ledger.createAccount(user, "Banque Exemple", "EUR");
        byte[] pdf =
                new ClassPathResource("statements/statement_layout_a_2025-10.pdf")
                        .getContentAsByteArray();

        ImportReport report = importService.importPdf(user, account.id(), "sample.pdf", pdf);

        assertThat(report.status()).isEqualTo("COMPLETED");
        await().atMost(Duration.ofSeconds(20))
                .untilAsserted(
                        () ->
                                assertThat(ledger.listTransactions(user, account.id(), 200))
                                        .anyMatch(t -> t.category() != null));
        return account;
    }

    @Test
    void summaryIsConsistentWithTheTransactions() throws IOException {
        AccountView account = importSampleStatement();
        UserId user = currentUser.id();
        List<TransactionView> transactions = ledger.listTransactions(user, account.id(), 200);

        SpendingSummary summary = spending.summarize(user, account.id(), null, null);

        BigDecimal debits =
                transactions.stream()
                        .map(TransactionView::amount)
                        .filter(amount -> amount.signum() < 0)
                        .reduce(BigDecimal.ZERO, BigDecimal::add)
                        .negate();
        BigDecimal categoryTotals =
                summary.byCategory().stream()
                        .map(CategoryTotal::total)
                        .reduce(BigDecimal.ZERO, BigDecimal::add);
        assertThat(summary.totalSpent()).isEqualByComparingTo(debits);
        assertThat(categoryTotals).isEqualByComparingTo(summary.totalSpent());
        assertThat(summary.transactionCount()).isEqualTo(transactions.size());
        assertThat(summary.byMonth()).extracting(MonthTotal::month).containsExactly("2025-10");
        assertThat(summary.uncategorizedCount()).isPositive();
    }

    @Test
    void twoHalvesOfTheMonthAddUpToTheWholeMonth() throws IOException {
        AccountView account = importSampleStatement();
        UserId user = currentUser.id();
        SpendingSummary whole = spending.summarize(user, account.id(), null, null);

        PeriodComparison comparison =
                spending.compare(
                        user,
                        account.id(),
                        LocalDate.of(2025, 10, 1),
                        LocalDate.of(2025, 10, 15),
                        LocalDate.of(2025, 10, 16),
                        LocalDate.of(2025, 10, 31));

        assertThat(comparison.periodA().totalSpent().add(comparison.periodB().totalSpent()))
                .isEqualByComparingTo(whole.totalSpent());
        assertThat(comparison.changes()).isNotEmpty();
    }

    @Test
    void transactionsExposeTheirCategory() throws Exception {
        AccountView account = importSampleStatement();

        mvc.perform(get("/api/v1/accounts/{id}/transactions", account.id()).param("limit", "200"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.category == 'CASH_WITHDRAWAL')]").exists());
    }

    @Test
    void invalidRequestsAreReportedAsProblemDetails() throws Exception {
        AccountView account = importSampleStatement();

        mvc.perform(
                        get("/api/v1/accounts/{id}/spending/summary", account.id())
                                .param("from", "2025-10-31")
                                .param("to", "2025-10-01"))
                .andExpect(status().isUnprocessableContent());
        mvc.perform(
                        get("/api/v1/accounts/{id}/spending/compare", account.id())
                                .param("fromA", "2025-10-01"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void anotherUsersAccountIsNotFound() throws Exception {
        UserId other = users.create(UUID.randomUUID() + "@test.local", "x");
        AccountView foreign = ledger.createAccount(other, "Theirs", "EUR");

        mvc.perform(get("/api/v1/accounts/{id}/spending/summary", foreign.id()))
                .andExpect(status().isNotFound());
    }
}

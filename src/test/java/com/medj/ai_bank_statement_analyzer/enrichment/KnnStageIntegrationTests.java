package com.medj.ai_bank_statement_analyzer.enrichment;

import static com.medj.ai_bank_statement_analyzer.support.TestData.statement;
import static com.medj.ai_bank_statement_analyzer.support.TestData.tx;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.medj.ai_bank_statement_analyzer.enrichment.application.LabeledItemParser;
import com.medj.ai_bank_statement_analyzer.enrichment.application.SeedExampleService;
import com.medj.ai_bank_statement_analyzer.enrichment.application.port.out.EmbeddingPort;
import com.medj.ai_bank_statement_analyzer.enrichment.application.port.out.ExampleStorePort;
import com.medj.ai_bank_statement_analyzer.enrichment.domain.DescriptorNormalizer;
import com.medj.ai_bank_statement_analyzer.governance.UserDirectory;
import com.medj.ai_bank_statement_analyzer.ledger.AccountView;
import com.medj.ai_bank_statement_analyzer.ledger.CategorizationSource;
import com.medj.ai_bank_statement_analyzer.ledger.LedgerApi;
import com.medj.ai_bank_statement_analyzer.ledger.TransactionView;
import com.medj.ai_bank_statement_analyzer.shared.identity.UserId;
import com.medj.ai_bank_statement_analyzer.shared.taxonomy.Category;
import com.medj.ai_bank_statement_analyzer.support.AbstractIntegrationTest;
import java.io.IOException;
import java.io.InputStream;
import java.time.Duration;
import java.util.UUID;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.TestPropertySource;

@TestPropertySource(properties = "app.categorization.knn.enabled=true")
class KnnStageIntegrationTests extends AbstractIntegrationTest {

    private static final String RAW =
            "CARTE X4521 14/10 ZEN GARDEN BISTRO LYON"; // normalizes to ZEN GARDEN BISTRO

    @Autowired LedgerApi ledger;
    @Autowired UserDirectory users;
    @Autowired ExampleStorePort examples;
    @Autowired EmbeddingPort embedding;
    @Autowired SeedExampleService seedExamples;
    @Autowired JdbcClient jdbc;

    private UserId newUser() {
        return users.create(UUID.randomUUID() + "@test.local", "x");
    }

    private void addUserExample(UserId user, String key, Category category) {
        examples.upsert(
                user.value(),
                category,
                "Zen Garden",
                key,
                embedding.embed(key),
                embedding.modelName());
    }

    private TransactionView categorizedAfterImport(UserId user, String description, String amount) {
        AccountView account = ledger.createAccount(user, "Banque Exemple", "EUR");
        ledger.importStatement(
                user, account.id(), statement(tx("2025-10-14", amount, description)));
        await().atMost(Duration.ofSeconds(15))
                .untilAsserted(
                        () ->
                                assertThat(ledger.listTransactions(user, account.id(), 10))
                                        .hasSize(1));
        return ledger.listTransactions(user, account.id(), 10).get(0);
    }

    @Test
    void seedExamplesAreStoredAtStartupAndLoadingAgainChangesNothing() throws IOException {
        DescriptorNormalizer normalizer = new DescriptorNormalizer();
        long expected;
        try (InputStream in = new ClassPathResource("seed/seed.jsonl").getInputStream()) {
            expected =
                    LabeledItemParser.parse(in).stream()
                            .map(item -> normalizer.normalize(item.rawDescription()).key())
                            .filter(key -> !key.isBlank())
                            .collect(Collectors.toSet())
                            .size();
        }

        int addedAgain = seedExamples.loadMissing();

        Long stored =
                jdbc.sql(
                                "SELECT count(*) FROM labeled_example WHERE user_id IS NULL AND embedding_model = :m")
                        .param("m", embedding.modelName())
                        .query(Long.class)
                        .single();
        assertThat(addedAgain).isZero();
        assertThat(stored).isEqualTo(expected);
    }

    @Test
    void aDescriptionCloseToAKnownExampleIsCategorizedByKnn() {
        UserId user = newUser();
        addUserExample(user, "ZEN GARDEN BISTRO", Category.DINING);

        TransactionView saved = categorizedAfterImportWithCategory(user, RAW, "-42.00");

        assertThat(saved.category()).isEqualTo(Category.DINING);
        assertThat(saved.source()).isEqualTo(CategorizationSource.KNN);
        assertThat(saved.needsReview()).isFalse();
    }

    @Test
    void aDescriptionUnlikeAnyExampleStaysUnresolved() {
        UserId user = newUser();
        addUserExample(user, "ZEN GARDEN BISTRO", Category.DINING);

        TransactionView saved =
                categorizedAfterImport(user, "CARTE X4521 14/10 XQZJ WVKT PLMN", "-42.00");

        assertThat(saved.category()).isNull();
    }

    @Test
    void anotherUsersExamplesAreNotUsed() {
        UserId owner = newUser();
        addUserExample(owner, "ZEN GARDEN BISTRO", Category.DINING);
        UserId other = newUser();

        TransactionView saved = categorizedAfterImport(other, RAW, "-42.00");

        assertThat(saved.category()).isNull();
    }

    private TransactionView categorizedAfterImportWithCategory(
            UserId user, String description, String amount) {
        AccountView account = ledger.createAccount(user, "Banque Exemple", "EUR");
        ledger.importStatement(
                user, account.id(), statement(tx("2025-10-14", amount, description)));
        await().atMost(Duration.ofSeconds(15))
                .untilAsserted(
                        () ->
                                assertThat(ledger.listTransactions(user, account.id(), 10))
                                        .extracting(TransactionView::category)
                                        .containsExactly(Category.DINING));
        return ledger.listTransactions(user, account.id(), 10).get(0);
    }

    @Test
    void theStoredSharedExamplesCanBeCheckedAgainstTheSeedFile() {
        assertThat(seedExamples.verifyStored()).isEmpty();

        jdbc.sql(
                        """
                        DELETE FROM labeled_example WHERE id =
                            (SELECT min(id) FROM labeled_example WHERE user_id IS NULL AND embedding_model = :model)
                        """)
                .param("model", embedding.modelName())
                .update();
        assertThat(seedExamples.verifyStored())
                .hasValueSatisfying(problem -> assertThat(problem).contains("1 missing"));

        seedExamples.loadMissing();
        assertThat(seedExamples.verifyStored()).isEmpty();
    }
}

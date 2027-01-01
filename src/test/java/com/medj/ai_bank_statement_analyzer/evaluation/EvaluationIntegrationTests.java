package com.medj.ai_bank_statement_analyzer.evaluation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.medj.ai_bank_statement_analyzer.evaluation.EvaluationApi.ConfigSummary;
import com.medj.ai_bank_statement_analyzer.evaluation.EvaluationApi.RunRequest;
import com.medj.ai_bank_statement_analyzer.evaluation.EvaluationApi.RunSummary;
import com.medj.ai_bank_statement_analyzer.shared.taxonomy.Category;
import com.medj.ai_bank_statement_analyzer.support.AbstractIntegrationTest;
import com.medj.ai_bank_statement_analyzer.support.ScriptedCategorizer;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
import org.springframework.test.context.TestPropertySource;

/** kNN is switched on so that the packaged seed examples are stored (with the fake embedding). */
@TestPropertySource(properties = "app.categorization.knn.enabled=true")
class EvaluationIntegrationTests extends AbstractIntegrationTest {

    private static final String VALIDATION =
            """
            {"id": "t-val-1", "split": "validation", "merchant_group": "ZETACORP", "raw_description": "VIR SEPA SALAIRE ZETACORP TESTMONTH", "amount": "2000.00", "currency": "EUR", "expected": {"category": "INCOME", "merchant": "Zetacorp"}, "tags": []}
            {"id": "t-val-2", "split": "validation", "merchant_group": "ZZTEST", "raw_description": "COTISATION CARTE ZZTEST", "amount": "-2.50", "currency": "EUR", "expected": {"category": "FEES", "merchant": "Bank fee"}, "tags": []}
            {"id": "t-val-3", "split": "validation", "merchant_group": "QWZX", "raw_description": "CARTE X4521 14/10 QWZX PLMK VBNT", "amount": "-30.00", "currency": "EUR", "expected": {"category": "DINING", "merchant": "Qwzx"}, "tags": ["ambiguous"]}
            """;

    private static final String TEST =
            """
            {"id": "t-test-1", "split": "test", "merchant_group": "OMEGACORP", "raw_description": "VIR SEPA SALAIRE OMEGACORP TESTMONTH", "amount": "1800.00", "currency": "EUR", "expected": {"category": "INCOME", "merchant": "Omegacorp"}, "tags": []}
            """;

    @Autowired EvaluationApi evaluation;
    @Autowired ScriptedCategorizer categorizer;

    @TempDir Path temp;

    @BeforeEach
    void resetTheScriptedModel() {
        categorizer.reset();
        categorizer.answer("QWZX", Category.DINING);
    }

    private Path dataset(String validation) throws IOException {
        Path directory = Files.createDirectories(temp.resolve("ds"));
        try (InputStream seed = new ClassPathResource("seed/seed.jsonl").getInputStream()) {
            Files.write(directory.resolve("seed.jsonl"), seed.readAllBytes());
        }
        Files.writeString(
                directory.resolve("validation.jsonl"), validation, StandardCharsets.UTF_8);
        Files.writeString(directory.resolve("test.jsonl"), TEST, StandardCharsets.UTF_8);
        return directory;
    }

    private RunRequest request(
            Path dataset, String split, List<String> configurations, boolean allowRerun) {
        return new RunRequest(dataset, temp.resolve("runs"), split, configurations, allowRerun);
    }

    @Test
    void comparesRulesOnlyWithTheHybridPipelineAndWritesTheReports() throws IOException {
        RunSummary summary =
                evaluation.run(
                        request(
                                dataset(VALIDATION),
                                "validation",
                                List.of("rules-only", "hybrid"),
                                false));

        ConfigSummary rules = summary.configurations().get(0);
        assertThat(rules.configuration()).isEqualTo("rules-only");
        assertThat(rules.total()).isEqualTo(3);
        assertThat(rules.correct())
                .isEqualTo(2); // salary and fee by rule, the third stays unresolved
        assertThat(rules.autoAccepted()).isEqualTo(2);
        assertThat(rules.reachedLlm()).isZero();

        ConfigSummary hybrid = summary.configurations().get(1);
        assertThat(hybrid.correct()).isEqualTo(3); // the scripted model answers the third
        assertThat(hybrid.autoAccepted())
                .isEqualTo(2); // its answer has no example, so it waits for review
        assertThat(hybrid.reachedLlm()).isEqualTo(1);

        Path directory = summary.directory();
        assertThat(directory).isEqualTo(temp.resolve("runs").resolve("ds").resolve("validation"));
        assertThat(Files.readString(directory.resolve("comparison.md")))
                .contains("rules-only")
                .contains("hybrid");
        assertThat(Files.readString(directory.resolve("hybrid/report.md")))
                .contains("embedding model")
                .contains("prompt version")
                .contains("| LLM |");
        assertThat(Files.readString(directory.resolve("hybrid/items.csv")))
                .contains("QWZX PLMK VBNT")
                .contains("t-val-3,QWZX,false,DINING,DINING,LLM,true,true,true");
        assertThat(Files.readString(directory.resolve("hybrid/confusion.csv")))
                .startsWith("expected \\ predicted,");
    }

    @Test
    void theTestSetIsRunOnceUnlessRerunningIsAllowed() throws IOException {
        Path dataset = dataset(VALIDATION);

        evaluation.run(request(dataset, "test", List.of("rules-only"), false));

        assertThatThrownBy(
                        () ->
                                evaluation.run(
                                        request(dataset, "test", List.of("rules-only"), false)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("run once");
        assertThat(
                        evaluation
                                .run(request(dataset, "test", List.of("rules-only"), true))
                                .configurations())
                .hasSize(1);
    }

    @Test
    void aFailingLanguageModelAbortsTheRunAndWritesNothing() throws IOException {
        categorizer.fail(true);
        Path dataset = dataset(VALIDATION);

        assertThatThrownBy(
                        () ->
                                evaluation.run(
                                        request(dataset, "validation", List.of("hybrid"), false)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("unavailable");
        assertThat(temp.resolve("runs")).doesNotExist();
    }

    @Test
    void invalidRequestsAreRejected() throws IOException {
        Path dataset = dataset(VALIDATION);
        Path duplicateIds = temp.resolve("bad");
        Files.createDirectories(duplicateIds);
        Files.copy(dataset.resolve("seed.jsonl"), duplicateIds.resolve("seed.jsonl"));
        Files.copy(dataset.resolve("test.jsonl"), duplicateIds.resolve("test.jsonl"));
        Files.writeString(duplicateIds.resolve("validation.jsonl"), VALIDATION + VALIDATION);

        assertThatThrownBy(() -> evaluation.run(request(dataset, "seed", List.of("hybrid"), false)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("cannot be evaluated");
        assertThatThrownBy(
                        () ->
                                evaluation.run(
                                        request(dataset, "validation", List.of("magic"), false)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Unknown configuration");
        assertThatThrownBy(
                        () ->
                                evaluation.run(
                                        request(
                                                duplicateIds,
                                                "validation",
                                                List.of("hybrid"),
                                                false)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("duplicate id");
    }
}

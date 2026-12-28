package com.medj.ai_bank_statement_analyzer.enrichment.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.medj.ai_bank_statement_analyzer.enrichment.application.LabeledItemParser.LabeledItem;
import com.medj.ai_bank_statement_analyzer.enrichment.application.port.out.CategorizationPrompt;
import com.medj.ai_bank_statement_analyzer.enrichment.application.port.out.CategorizerPort;
import com.medj.ai_bank_statement_analyzer.enrichment.application.port.out.EmbeddingPort;
import com.medj.ai_bank_statement_analyzer.enrichment.domain.CategoryGuard;
import com.medj.ai_bank_statement_analyzer.enrichment.domain.DescriptorNormalizer;
import com.medj.ai_bank_statement_analyzer.enrichment.domain.KnnNeighbor;
import com.medj.ai_bank_statement_analyzer.enrichment.domain.LlmConfidence;
import com.medj.ai_bank_statement_analyzer.enrichment.domain.NormalizedDescriptor;
import com.medj.ai_bank_statement_analyzer.enrichment.domain.PaymentChannel;
import com.medj.ai_bank_statement_analyzer.enrichment.domain.VectorMath;
import com.medj.ai_bank_statement_analyzer.shared.taxonomy.Category;
import com.medj.ai_bank_statement_analyzer.support.PostgresTestcontainersConfiguration;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

/** Manual experiment. Uses the real chat and embedding models, seed and validation only. */
@SpringBootTest
@ActiveProfiles("test")
@Import(
        PostgresTestcontainersConfiguration
                .class) // deliberately without the fake embedding and categorizer
@EnabledIfEnvironmentVariable(named = "OLLAMA_LIVE", matches = "true")
class LlmCalibrationLiveTests {

    /** Adjust to the folder of your dataset. */
    private static final Path DATASET = Path.of("eval", "datasets", "v1");

    private static final int K = 5;

    private record Embedded(LabeledItem item, String key, float[] vector) {}

    @Autowired EmbeddingPort embedding;
    @Autowired CategorizerPort categorizer;
    @Autowired CategorizationPromptBuilder prompts;
    @Autowired LlmProperties properties;

    private final DescriptorNormalizer normalizer = new DescriptorNormalizer();

    @Test
    void classifiesTheTransactionsKnnCouldNotResolve() throws IOException {
        List<Embedded> seed = embed("seed.jsonl");
        String[][] cases = {
            {"TOTALENERGIES STATION", "CARD"},
            {"ENGIE ENERGIE", "SEPA_DEBIT"},
            {"SPOTIFY AB STOCKHOLM", "CARD"},
            {"LE COMPTOIR DU RELAIS", "CARD"}
        };
        System.out.println("\nTransactions left by rules and kNN:");
        for (String[] testCase : cases) {
            PaymentChannel channel = PaymentChannel.valueOf(testCase[1]);
            List<KnnNeighbor> examples =
                    LlmStage.examplesFor(
                            nearest(embedding.embed(testCase[0]), seed),
                            CategoryGuard.allowed(channel, false),
                            properties.fewShotCount(),
                            properties.fewShotMinSimilarity());
            Category answer =
                    categorizer.classify(prompts.build(testCase[0], channel, false, examples));
            System.out.printf(
                    Locale.ROOT,
                    "%-24s %-11s -> %-14s confidence %.2f, %d of %d examples agree, auto-accepted: %s%n",
                    testCase[0],
                    testCase[1],
                    answer,
                    LlmConfidence.score(answer, examples),
                    LlmConfidence.agreeingCount(answer, examples),
                    examples.size(),
                    LlmStage.autoAccepted(answer, channel, false, examples, properties));
        }
    }

    @Test
    void measuresZeroShotAgainstRetrievedExamplesOnTheValidationSet() throws IOException {
        List<Embedded> seed = embed("seed.jsonl");
        List<Embedded> validation = embed("validation.jsonl");

        System.out.println(
                "\nexamples | correct | accuracy | auto-accepted | precision when accepted | median ms");
        for (int shown : new int[] {0, properties.fewShotCount()}) {
            int correct = 0;
            int accepted = 0;
            int acceptedCorrect = 0;
            List<Long> millis = new ArrayList<>();
            List<String> wrong = new ArrayList<>();
            for (Embedded item : validation) {
                NormalizedDescriptor descriptor =
                        normalizer.normalize(item.item().rawDescription());
                boolean moneyIn = item.item().amount().signum() > 0;
                Set<Category> allowed = CategoryGuard.allowed(descriptor.channel(), moneyIn);
                List<KnnNeighbor> examples =
                        LlmStage.examplesFor(
                                nearest(item.vector(), seed),
                                allowed,
                                shown,
                                properties.fewShotMinSimilarity());
                CategorizationPrompt prompt =
                        prompts.build(item.key(), descriptor.channel(), moneyIn, examples);

                long start = System.nanoTime();
                Category answer = categorizer.classify(prompt);
                millis.add((System.nanoTime() - start) / 1_000_000);

                boolean right = answer == item.item().category();
                boolean autoAccepted =
                        LlmStage.autoAccepted(
                                answer, descriptor.channel(), moneyIn, examples, properties);
                if (right) {
                    correct++;
                } else {
                    wrong.add(
                            "%s [%s] -> %s (expected %s)"
                                    .formatted(
                                            item.key(),
                                            descriptor.channel(),
                                            answer,
                                            item.item().category()));
                }
                if (autoAccepted) {
                    accepted++;
                    if (right) {
                        acceptedCorrect++;
                    }
                }
            }
            Collections.sort(millis);
            System.out.printf(
                    Locale.ROOT,
                    "%8d | %7d | %7.0f%% | %13d | %23s | %9d%n",
                    shown,
                    correct,
                    100.0 * correct / validation.size(),
                    accepted,
                    accepted == 0 ? "n/a" : "%.0f%%".formatted(100.0 * acceptedCorrect / accepted),
                    millis.get(millis.size() / 2));
            if (shown > 0) {
                System.out.println("\nWrong answers with retrieved examples:");
                wrong.forEach(System.out::println);
            }
        }
        assertThat(validation).isNotEmpty();
    }

    private List<Embedded> embed(String file) throws IOException {
        List<Embedded> result = new ArrayList<>();
        try (InputStream in = Files.newInputStream(DATASET.resolve(file))) {
            for (LabeledItem item : LabeledItemParser.parse(in)) {
                String key = normalizer.normalize(item.rawDescription()).key();
                if (!key.isBlank()) {
                    result.add(new Embedded(item, key, embedding.embed(key)));
                }
            }
        }
        return result;
    }

    private static List<KnnNeighbor> nearest(float[] query, List<Embedded> seed) {
        return seed.stream()
                .map(
                        example ->
                                new KnnNeighbor(
                                        example.key(),
                                        example.item().category(),
                                        example.item().merchant(),
                                        VectorMath.cosine(query, example.vector())))
                .sorted(Comparator.comparingDouble(KnnNeighbor::similarity).reversed())
                .limit(K)
                .toList();
    }
}

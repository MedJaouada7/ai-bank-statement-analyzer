package com.medj.ai_bank_statement_analyzer.enrichment;

import static org.assertj.core.api.Assertions.assertThat;

import com.medj.ai_bank_statement_analyzer.enrichment.application.KnnProperties;
import com.medj.ai_bank_statement_analyzer.enrichment.application.LabeledItemParser;
import com.medj.ai_bank_statement_analyzer.enrichment.application.LabeledItemParser.LabeledItem;
import com.medj.ai_bank_statement_analyzer.enrichment.application.port.out.EmbeddingPort;
import com.medj.ai_bank_statement_analyzer.enrichment.domain.DescriptorNormalizer;
import com.medj.ai_bank_statement_analyzer.enrichment.domain.KnnDecision;
import com.medj.ai_bank_statement_analyzer.enrichment.domain.KnnNeighbor;
import com.medj.ai_bank_statement_analyzer.enrichment.domain.KnnParameters;
import com.medj.ai_bank_statement_analyzer.enrichment.domain.KnnVoter;
import com.medj.ai_bank_statement_analyzer.enrichment.domain.VectorMath;
import com.medj.ai_bank_statement_analyzer.support.PostgresTestcontainersConfiguration;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

/**
 * Manual experiment. Run with OLLAMA_LIVE=true. It uses the real embedding model and the validation
 * set only.
 */
@SpringBootTest
@ActiveProfiles("test")
@Import(PostgresTestcontainersConfiguration.class) // deliberately without the fake embedding
@EnabledIfEnvironmentVariable(named = "OLLAMA_LIVE", matches = "true")
class KnnCalibrationLiveTests {

    private static final Path DATASET = Path.of("eval", "datasets", "v1");
    private static final int K = 5;

    private record Embedded(LabeledItem item, String key, float[] vector) {}

    @Autowired EmbeddingPort embedding;
    @Autowired KnnProperties properties;

    private final DescriptorNormalizer normalizer = new DescriptorNormalizer();

    @BeforeEach
    void printConfiguration() {
        System.out.printf(
                "%nCONFIG model='%s' prefix='%s' normalizer v%d%n",
                embedding.modelName(), properties.embeddingPrefix(), DescriptorNormalizer.VERSION);
    }

    @Test
    void printsHowSimilarSomeDescriptionsAre() {
        List<String> texts =
                List.of(
                        "STARBUCKS",
                        "STARBUCKS PARIS",
                        "MCDONALDS",
                        "CARREFOUR MARKET",
                        "CARREFOUR CITY",
                        "SNCF INTERNET",
                        "ZEN GARDEN BISTRO");
        List<float[]> vectors = texts.stream().map(embedding::embed).toList();

        System.out.println("\nCosine similarity between normalized descriptions:");
        System.out.printf("%-20s", "");
        for (int j = 0; j < texts.size(); j++) {
            System.out.printf(Locale.ROOT, "%-7s", "#" + (j + 1));
        }
        System.out.println();
        for (int i = 0; i < texts.size(); i++) {
            System.out.printf(Locale.ROOT, "#%d %-17.17s", i + 1, texts.get(i));
            for (int j = 0; j < texts.size(); j++) {
                System.out.printf(
                        Locale.ROOT, "%-7.2f", VectorMath.cosine(vectors.get(i), vectors.get(j)));
            }
            System.out.println();
        }
        assertThat(vectors).hasSize(texts.size());
    }

    @Test
    void printsCoverageAndPrecisionForSeveralSimilarityThresholds() throws IOException {
        List<Embedded> seed = embed("seed.jsonl");
        List<Embedded> validation = embed("validation.jsonl");

        System.out.println("\nminSimilarity | answered | coverage | correct | precision");
        for (double minSimilarity : new double[] {0.60, 0.65, 0.70, 0.75, 0.80, 0.85, 0.90, 0.95}) {
            KnnParameters parameters = new KnnParameters(K, minSimilarity, 0.60);
            int answered = 0;
            int correct = 0;
            for (Embedded item : validation) {
                Optional<KnnDecision> decision = KnnVoter.decide(nearest(item, seed), parameters);
                if (decision.isPresent()) {
                    answered++;
                    if (decision.get().category() == item.item().category()) {
                        correct++;
                    }
                }
            }
            System.out.printf(
                    Locale.ROOT,
                    "%13.2f | %8d | %7.0f%% | %7d | %9s%n",
                    minSimilarity,
                    answered,
                    100.0 * answered / validation.size(),
                    correct,
                    answered == 0 ? "n/a" : "%.0f%%".formatted(100.0 * correct / answered));
        }

        System.out.println(
                "\nValidation items whose single closest seed example has the wrong category:");
        for (Embedded item : validation) {
            KnnNeighbor top = nearest(item, seed).get(0);
            if (top.category() != item.item().category()) {
                System.out.printf(
                        Locale.ROOT,
                        "%.2f  '%s'  closest: '%s'  expected %s, closest says %s%n",
                        top.similarity(),
                        item.key(),
                        top.text(),
                        item.item().category(),
                        top.category());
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

    private static List<KnnNeighbor> nearest(Embedded query, List<Embedded> seed) {
        return seed.stream()
                .map(
                        example ->
                                new KnnNeighbor(
                                        example.key(),
                                        example.item().category(),
                                        example.item().merchant(),
                                        VectorMath.cosine(query.vector(), example.vector())))
                .sorted(Comparator.comparingDouble(KnnNeighbor::similarity).reversed())
                .limit(K)
                .toList();
    }
}

package com.medj.ai_bank_statement_analyzer.enrichment.application;

import com.medj.ai_bank_statement_analyzer.enrichment.application.LabeledItemParser.LabeledItem;
import com.medj.ai_bank_statement_analyzer.enrichment.application.port.out.EmbeddingPort;
import com.medj.ai_bank_statement_analyzer.enrichment.application.port.out.ExampleStorePort;
import com.medj.ai_bank_statement_analyzer.enrichment.domain.DescriptorNormalizer;
import com.medj.ai_bank_statement_analyzer.shared.taxonomy.Category;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;

@Service
public class SeedExampleService {

    static final String LOCATION = "seed/seed.jsonl";

    private static final Logger log = LoggerFactory.getLogger(SeedExampleService.class);

    private final EmbeddingPort embedding;
    private final ExampleStorePort store;
    private final KnnProperties properties;
    private final DescriptorNormalizer normalizer = new DescriptorNormalizer();

    SeedExampleService(EmbeddingPort embedding, ExampleStorePort store, KnnProperties properties) {
        this.embedding = embedding;
        this.store = store;
        this.properties = properties;
    }

    /**
     * Embeds the seed examples that are not stored yet. Safe to run at every startup. Returns how
     * many were added.
     */
    public int loadMissing() {
        if (!properties.enabled()) {
            return 0;
        }
        Map<String, LabeledItem> examples = distinctExamples();
        Set<String> existing = store.sharedExampleKeys(embedding.modelName());
        int loaded = 0;
        for (Map.Entry<String, LabeledItem> example : examples.entrySet()) {
            if (existing.contains(example.getKey())) {
                continue;
            }
            LabeledItem item = example.getValue();
            store.upsert(
                    null,
                    item.category(),
                    item.merchant(),
                    example.getKey(),
                    embedding.embed(example.getKey()),
                    embedding.modelName());
            loaded++;
        }
        log.info("Seed examples: {} added, {} already stored", loaded, examples.size() - loaded);
        return loaded;
    }

    /**
     * One example per normalized description. The first one is kept, and a conflicting category is
     * reported.
     */
    private Map<String, LabeledItem> distinctExamples() {
        Map<String, LabeledItem> examples = new LinkedHashMap<>();
        try (InputStream in = new ClassPathResource(LOCATION).getInputStream()) {
            for (LabeledItem item : LabeledItemParser.parse(in)) {
                String key = normalizer.normalize(item.rawDescription()).key();
                if (key.isBlank()) {
                    continue;
                }
                LabeledItem previous = examples.putIfAbsent(key, item);
                if (previous != null && previous.category() != item.category()) {
                    log.warn(
                            "Seed items {} and {} share the normalized text '{}' but have different categories",
                            previous.id(),
                            item.id(),
                            key);
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read " + LOCATION, e);
        }
        return examples;
    }

    /**
     * Compares the shared examples in the database with {@code seed.jsonl}. A difference (leftovers
     * of an older normalizer or prefix, or a changed label) would silently change the kNN results.
     *
     * @return a description of the difference, or empty if they are identical
     */
    public Optional<String> verifyStored() {
        Map<String, LabeledItem> expected = distinctExamples();
        Map<String, Category> stored = store.sharedExamples(embedding.modelName());
        long missing = expected.keySet().stream().filter(key -> !stored.containsKey(key)).count();
        long extra = stored.keySet().stream().filter(key -> !expected.containsKey(key)).count();
        long different =
                expected.entrySet().stream()
                        .filter(
                                entry ->
                                        stored.containsKey(entry.getKey())
                                                && stored.get(entry.getKey())
                                                        != entry.getValue().category())
                        .count();
        if (missing + extra + different == 0) {
            return Optional.empty();
        }
        return Optional.of(
                ("The shared examples in the database differ from seed.jsonl "
                                + "(%d missing, %d extra, %d with another category). Check that app.categorization.knn.enabled "
                                + "is true and that the packaged seed.jsonl is current. To start clean, run "
                                + "DELETE FROM labeled_example WHERE user_id IS NULL; and restart the application.")
                        .formatted(missing, extra, different));
    }
}

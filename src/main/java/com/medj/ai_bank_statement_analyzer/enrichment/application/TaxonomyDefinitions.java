package com.medj.ai_bank_statement_analyzer.enrichment.application;

import com.medj.ai_bank_statement_analyzer.shared.taxonomy.Category;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import org.yaml.snakeyaml.Yaml;

/** The one-line definition of every category, read from {@code taxonomy/taxonomy-v1.yml}. */
@Component
class TaxonomyDefinitions {

    static final String LOCATION = "taxonomy/taxonomy-v1.yml";

    private final Map<Category, String> definitions;

    /** Loads the file and fails at startup if a category has no definition. */
    TaxonomyDefinitions() {
        this.definitions = load();
    }

    /**
     * Renders the given categories for the prompt, one line each, in declaration order.
     *
     * @param allowed the categories to list
     * @return lines such as {@code - GROCERIES: Supermarkets, grocery stores, food markets.}
     */
    String render(Set<Category> allowed) {
        return definitions.entrySet().stream()
                .filter(entry -> allowed.contains(entry.getKey()))
                .map(entry -> "- " + entry.getKey().name() + ": " + entry.getValue())
                .collect(Collectors.joining("\n"));
    }

    /** Loads the definition of each category from {@code taxonomy/taxonomy-v1.yml} into a map */
    @SuppressWarnings("unchecked")
    private static Map<Category, String> load() {
        try (InputStream in = new ClassPathResource(LOCATION).getInputStream()) {
            Map<String, Object> document = new Yaml().load(in);
            List<Map<String, Object>> entries =
                    (List<Map<String, Object>>) document.get("categories");
            Map<Category, String> result = new EnumMap<>(Category.class);
            for (Map<String, Object> entry : entries) {
                result.put(
                        Category.valueOf(entry.get("id").toString()),
                        entry.get("definition").toString().strip());
            }
            for (Category category : Category.values()) {
                if (!result.containsKey(category)) {
                    throw new IllegalStateException("No definition for category " + category);
                }
            }
            return result;
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read " + LOCATION, e);
        }
    }
}

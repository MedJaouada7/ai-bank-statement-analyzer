package com.medj.ai_bank_statement_analyzer.enrichment.application;

import com.medj.ai_bank_statement_analyzer.shared.taxonomy.Category;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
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
     * Renders the categories for the prompt, one line each, in declaration order.
     *
     * @return lines such as {@code - GROCERIES: Supermarkets, grocery stores, food markets.}
     */
    String render() {
        StringBuilder text = new StringBuilder();
        definitions.forEach(
                (category, definition) -> {
                    if (text.length() > 0) {
                        text.append('\n');
                    }
                    text.append("- ").append(category.name()).append(": ").append(definition);
                });
        return text.toString();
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

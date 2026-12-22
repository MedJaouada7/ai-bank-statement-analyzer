package com.medj.ai_bank_statement_analyzer.enrichment.application;

import com.medj.ai_bank_statement_analyzer.shared.taxonomy.Category;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.yaml.snakeyaml.Yaml;

/**
 * Reads the dataset format of eval/datasets: one JSON object per line and parses it into labeled
 * items.
 */
public final class LabeledItemParser {

    public record LabeledItem(
            String id,
            String group,
            String rawDescription,
            BigDecimal amount,
            Category category,
            String merchant) {}

    private LabeledItemParser() {}

    /** Parses the input stream into a list of labeled items. */
    public static List<LabeledItem> parse(InputStream in) throws IOException {
        List<LabeledItem> items = new ArrayList<>();
        Yaml yaml = new Yaml(); // JSON is valid YAML
        try (BufferedReader reader =
                new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            String line;
            int lineNumber = 0;
            while ((line = reader.readLine()) != null) {
                lineNumber++;
                if (lineNumber == 1 && line.startsWith("\uFEFF")) {
                    line = line.substring(1);
                }
                if (line.isBlank()) {
                    continue;
                }
                try {
                    items.add(toItem(yaml.load(line)));
                } catch (RuntimeException e) {
                    throw new IllegalStateException(
                            "Invalid dataset line " + lineNumber + ": " + e.getMessage(), e);
                }
            }
        }
        return List.copyOf(items);
    }

    @SuppressWarnings("unchecked")
    private static LabeledItem toItem(Object parsed) {
        Map<String, Object> item = (Map<String, Object>) parsed;
        Map<String, Object> expected = (Map<String, Object>) item.get("expected");
        return new LabeledItem(
                text(item, "id"),
                text(item, "merchant_group"),
                text(item, "raw_description"),
                new BigDecimal(text(item, "amount")),
                Category.valueOf(text(expected, "category")),
                expected.get("merchant") == null ? null : expected.get("merchant").toString());
    }

    private static String text(Map<String, Object> map, String key) {
        Object value = map.get(key);
        if (value == null) {
            throw new IllegalArgumentException("missing '" + key + "'");
        }
        return value.toString();
    }
}

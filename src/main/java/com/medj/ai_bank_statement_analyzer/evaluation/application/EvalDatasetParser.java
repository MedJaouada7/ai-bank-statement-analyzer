package com.medj.ai_bank_statement_analyzer.evaluation.application;

import com.medj.ai_bank_statement_analyzer.evaluation.domain.EvalItem;
import com.medj.ai_bank_statement_analyzer.evaluation.domain.Split;
import com.medj.ai_bank_statement_analyzer.shared.taxonomy.Category;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.yaml.snakeyaml.Yaml;

/** Reads one dataset file: one JSON object per line. JSON is valid YAML, so SnakeYAML parses it. */
final class EvalDatasetParser {

    private EvalDatasetParser() {}

    /**
     * Parses a dataset file.
     *
     * @param in the file content
     * @param split the split the file belongs to; every item must declare the same split
     * @return the items in file order
     * @throws IllegalStateException with the line number if an item is invalid
     */
    static List<EvalItem> parse(InputStream in, Split split) throws IOException {
        List<EvalItem> items = new ArrayList<>();
        Yaml yaml = new Yaml();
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
                    items.add(toItem(yaml.load(line), split));
                } catch (RuntimeException e) {
                    throw new IllegalStateException(
                            "Invalid item at line %d of %s.jsonl: %s"
                                    .formatted(lineNumber, split.directoryName(), e.getMessage()),
                            e);
                }
            }
        }
        return List.copyOf(items);
    }

    @SuppressWarnings("unchecked")
    private static EvalItem toItem(Object parsed, Split split) {
        Map<String, Object> item = (Map<String, Object>) parsed;
        Map<String, Object> expected = (Map<String, Object>) item.get("expected");
        if (!split.directoryName().equalsIgnoreCase(text(item, "split"))) {
            throw new IllegalArgumentException("the item says split '" + item.get("split") + "'");
        }
        Set<String> tags = new LinkedHashSet<>();
        if (item.get("tags") instanceof Collection<?> values) {
            values.forEach(tag -> tags.add(tag.toString()));
        }
        return new EvalItem(
                text(item, "id"),
                split,
                text(item, "merchant_group"),
                text(item, "raw_description"),
                new BigDecimal(text(item, "amount")),
                Category.valueOf(text(expected, "category")),
                Set.copyOf(tags));
    }

    private static String text(Map<String, Object> map, String key) {
        Object value = map.get(key);
        if (value == null) {
            throw new IllegalArgumentException("missing '" + key + "'");
        }
        return value.toString();
    }
}

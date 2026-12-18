package com.medj.ai_bank_statement_analyzer.rules.application;

import com.medj.ai_bank_statement_analyzer.rules.domain.RuleEngine;
import com.medj.ai_bank_statement_analyzer.rules.domain.RuleType;
import com.medj.ai_bank_statement_analyzer.rules.domain.SeedRule;
import com.medj.ai_bank_statement_analyzer.rules.domain.SeedRule.Scope;
import com.medj.ai_bank_statement_analyzer.shared.taxonomy.Category;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.yaml.snakeyaml.Yaml;

/** Parses seed rules from a YAML input stream. */
public final class SeedRuleParser {

    private SeedRuleParser() {}

    @SuppressWarnings("unchecked")
    public static List<SeedRule> parse(InputStream in) {
        Map<String, Object> document = new Yaml().load(in);
        List<Map<String, Object>> entries = (List<Map<String, Object>>) document.get("rules");
        List<SeedRule> rules = new ArrayList<>();
        for (Map<String, Object> entry : entries) {
            rules.add(toRule(entry));
        }
        return List.copyOf(rules);
    }

    private static SeedRule toRule(Map<String, Object> entry) {
        try {
            SeedRule rule =
                    new SeedRule(
                            RuleType.valueOf(text(entry, "type")),
                            text(entry, "value"),
                            entry.get("channel") == null ? null : text(entry, "channel"),
                            Category.valueOf(text(entry, "category")),
                            entry.get("merchant") == null ? null : text(entry, "merchant"),
                            entry.get("priority") == null
                                    ? 100
                                    : ((Number) entry.get("priority")).intValue(),
                            Scope.valueOf(text(entry, "scope").toUpperCase(Locale.ROOT)));
            new RuleEngine(
                    List.of(rule.toRule(0))); // compiles the pattern: a bad regex fails at startup
            return rule;
        } catch (RuntimeException e) {
            throw new IllegalStateException(
                    "Invalid seed rule " + entry + ": " + e.getMessage(), e);
        }
    }

    private static String text(Map<String, Object> entry, String key) {
        Object value = entry.get(key);
        if (value == null) {
            throw new IllegalArgumentException("missing '" + key + "'");
        }
        return value.toString();
    }
}

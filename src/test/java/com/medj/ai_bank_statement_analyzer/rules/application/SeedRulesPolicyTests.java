package com.medj.ai_bank_statement_analyzer.rules.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import com.medj.ai_bank_statement_analyzer.enrichment.domain.DescriptorNormalizer;
import com.medj.ai_bank_statement_analyzer.enrichment.domain.NormalizedDescriptor;
import com.medj.ai_bank_statement_analyzer.rules.RuleInput;
import com.medj.ai_bank_statement_analyzer.rules.domain.RuleEngine;
import com.medj.ai_bank_statement_analyzer.rules.domain.SeedRule;
import com.medj.ai_bank_statement_analyzer.rules.domain.SeedRule.Scope;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

/**
 * Tests for the policy governing seed rules. Brand rules may not match a validation or test item
 * whose merchant is absent from the seed set, and every brand rule must be traceable to a seed
 * item.
 */
class SeedRulesPolicyTests {

    private static final Path DATASET = Path.of("eval", "datasets", "v1");

    private final DescriptorNormalizer normalizer = new DescriptorNormalizer();

    private record Item(String id, String group, String description, BigDecimal amount) {}

    private static List<Item> items(String file) throws IOException {
        List<Item> items = new ArrayList<>();
        for (String line : Files.readAllLines(DATASET.resolve(file), StandardCharsets.UTF_8)) {
            if (line.isBlank()) {
                continue;
            }
            items.add(
                    new Item(
                            JsonPath.read(line, "$.id"),
                            JsonPath.read(line, "$.merchant_group"),
                            JsonPath.read(line, "$.raw_description"),
                            new BigDecimal(JsonPath.<String>read(line, "$.amount"))));
        }
        return items;
    }

    private static List<SeedRule> seedRules(Scope scope) throws IOException {
        try (InputStream in = new ClassPathResource("rules/seed-rules-fr.yml").getInputStream()) {
            return SeedRuleParser.parse(in).stream().filter(rule -> rule.scope() == scope).toList();
        }
    }

    private boolean matches(RuleEngine engine, Item item) {
        NormalizedDescriptor descriptor = normalizer.normalize(item.description());
        return engine.match(
                        new RuleInput(
                                descriptor.key(), descriptor.channel().name(), null, item.amount()))
                .isPresent();
    }

    @Test
    void merchantRulesNeverMatchMerchantsOutsideTheSeedSet() throws IOException {
        RuleEngine merchantRules =
                new RuleEngine(
                        seedRules(Scope.MERCHANT).stream().map(rule -> rule.toRule(0)).toList());
        Set<String> seedGroups =
                items("seed.jsonl").stream().map(Item::group).collect(Collectors.toSet());

        List<String> leaks = new ArrayList<>();
        for (String file : List.of("validation.jsonl", "test.jsonl")) {
            for (Item item : items(file)) {
                if (!seedGroups.contains(item.group()) && matches(merchantRules, item)) {
                    leaks.add(file + " / " + item.id() + " / " + item.group());
                }
            }
        }

        assertThat(leaks)
                .as(
                        "brand rules matched evaluation items from merchants that are not in the seed set")
                .isEmpty();
    }

    @Test
    void everyMerchantRuleIsTraceableToASeedItem() throws IOException {
        List<Item> seed = items("seed.jsonl");

        for (SeedRule rule : seedRules(Scope.MERCHANT)) {
            RuleEngine single = new RuleEngine(List.of(rule.toRule(0)));
            assertThat(seed.stream().anyMatch(item -> matches(single, item)))
                    .as("merchant rule '%s' matches no item of seed.jsonl", rule.value())
                    .isTrue();
        }
    }
}

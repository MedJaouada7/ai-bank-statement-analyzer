package com.medj.ai_bank_statement_analyzer.rules.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.medj.ai_bank_statement_analyzer.rules.domain.SeedRule;
import com.medj.ai_bank_statement_analyzer.rules.domain.SeedRule.Scope;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

class SeedRuleParserTests {

    private static InputStream yaml(String content) {
        return new ByteArrayInputStream(content.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void parsesTheBundledSeedFile() throws IOException {
        List<SeedRule> rules;
        try (InputStream in = new ClassPathResource("rules/seed-rules-fr.yml").getInputStream()) {
            rules = SeedRuleParser.parse(in);
        }

        assertThat(rules).isNotEmpty();
        assertThat(rules).extracting(SeedRule::scope).contains(Scope.GENERIC, Scope.MERCHANT);
    }

    @Test
    void appliesTheDefaultPriority() {
        List<SeedRule> rules =
                SeedRuleParser.parse(
                        yaml(
                                "rules:\n  - {type: KEYWORD, value: X, category: OTHER, scope: generic}\n"));

        assertThat(rules.get(0).priority()).isEqualTo(100);
    }

    @Test
    void rejectsAnInvalidRegexWithAClearMessage() {
        assertThatThrownBy(
                        () ->
                                SeedRuleParser.parse(
                                        yaml(
                                                "rules:\n  - {type: REGEX, value: \"(\", category: OTHER, scope: generic}\n")))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Invalid seed rule");
    }

    @Test
    void rejectsAnUnknownCategory() {
        assertThatThrownBy(
                        () ->
                                SeedRuleParser.parse(
                                        yaml(
                                                "rules:\n  - {type: KEYWORD, value: X, category: NOPE, scope: generic}\n")))
                .isInstanceOf(IllegalStateException.class);
    }
}

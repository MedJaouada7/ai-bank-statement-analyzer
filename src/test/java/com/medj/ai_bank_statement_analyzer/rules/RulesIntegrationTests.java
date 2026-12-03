package com.medj.ai_bank_statement_analyzer.rules;

import static org.assertj.core.api.Assertions.assertThat;

import com.medj.ai_bank_statement_analyzer.governance.UserDirectory;
import com.medj.ai_bank_statement_analyzer.rules.application.SeedRuleService;
import com.medj.ai_bank_statement_analyzer.shared.identity.UserId;
import com.medj.ai_bank_statement_analyzer.shared.taxonomy.Category;
import com.medj.ai_bank_statement_analyzer.support.AbstractIntegrationTest;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;

class RulesIntegrationTests extends AbstractIntegrationTest {

    @Autowired RulesApi rules;
    @Autowired SeedRuleService seedRules;
    @Autowired UserDirectory users;
    @Autowired JdbcClient jdbc;

    private UserId newUser() {
        return users.create(UUID.randomUUID() + "@test.local", "x");
    }

    private int globalRuleCount() {
        return jdbc.sql("SELECT count(*) FROM categorization_rule WHERE user_id IS NULL")
                .query(Integer.class)
                .single();
    }

    @Test
    void seedRulesAreLoadedAtStartupAndLoadingTwiceChangesNothing() {
        int before = globalRuleCount();
        seedRules.loadFromClasspath();

        assertThat(before).isPositive();
        assertThat(globalRuleCount()).isEqualTo(before);
    }

    @Test
    void aGlobalRuleMatchesForAnyUser() {
        RuleMatch match =
                rules.matcherFor(newUser())
                        .match(new RuleInput("BNP", "ATM", null, new BigDecimal("-60")))
                        .orElseThrow();

        assertThat(match.category()).isEqualTo(Category.CASH_WITHDRAWAL);
        assertThat(match.userRule()).isFalse();
    }

    @Test
    void aUsersExactRuleOverridesTheGlobalRuleForThatUserOnly() {
        UserId owner = newUser();
        UserId other = newUser();
        jdbc.sql(
                        """
                        INSERT INTO categorization_rule (user_id, rule_type, match_value, category, priority)
                        VALUES (:user, 'EXACT', 'BNP', 'OTHER', 0)
                        """)
                .param("user", owner.value())
                .update();
        RuleInput input = new RuleInput("BNP", "ATM", null, new BigDecimal("-60"));

        assertThat(rules.matcherFor(owner).match(input).orElseThrow().category())
                .isEqualTo(Category.OTHER);
        assertThat(rules.matcherFor(other).match(input).orElseThrow().category())
                .isEqualTo(Category.CASH_WITHDRAWAL);
    }
}

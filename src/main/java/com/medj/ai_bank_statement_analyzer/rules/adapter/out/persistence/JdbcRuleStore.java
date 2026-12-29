package com.medj.ai_bank_statement_analyzer.rules.adapter.out.persistence;

import com.medj.ai_bank_statement_analyzer.rules.application.port.out.RuleStorePort;
import com.medj.ai_bank_statement_analyzer.rules.domain.Rule;
import com.medj.ai_bank_statement_analyzer.rules.domain.RuleType;
import com.medj.ai_bank_statement_analyzer.rules.domain.SeedRule;
import com.medj.ai_bank_statement_analyzer.shared.identity.UserId;
import com.medj.ai_bank_statement_analyzer.shared.taxonomy.Category;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcRuleStore implements RuleStorePort {

    private final JdbcClient jdbc;

    JdbcRuleStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<Rule> findActive(UserId user) {
        return jdbc.sql(
                        """
                        SELECT id, user_id, rule_type, match_value, channel, category, merchant_name, priority
                        FROM categorization_rule
                        WHERE is_active AND (user_id IS NULL OR user_id = :user)
                        """)
                .param("user", user.value())
                .query(JdbcRuleStore::toRule)
                .list();
    }

    @Override
    public void upsertGlobal(SeedRule rule) {
        jdbc.sql(
                        """
                        INSERT INTO categorization_rule
                            (user_id, rule_type, match_value, channel, category, merchant_name, priority, is_active)
                        VALUES (NULL, :type, :value, :channel, :category, :merchant, :priority, TRUE)
                        ON CONFLICT ON CONSTRAINT uq_categorization_rule
                        DO UPDATE SET category = EXCLUDED.category, merchant_name = EXCLUDED.merchant_name,
                                      priority = EXCLUDED.priority, is_active = TRUE
                        """)
                .param("type", rule.type().name())
                .param("value", rule.value())
                .param("channel", rule.channel(), Types.VARCHAR)
                .param("category", rule.category().name())
                .param("merchant", rule.merchant(), Types.VARCHAR)
                .param("priority", rule.priority())
                .update();
    }

    private static Rule toRule(ResultSet rs, int rowNumber) throws SQLException {
        return new Rule(
                rs.getLong("id"),
                rs.getObject("user_id", Long.class),
                RuleType.valueOf(rs.getString("rule_type")),
                rs.getString("match_value"),
                rs.getString("channel"),
                Category.valueOf(rs.getString("category")),
                rs.getString("merchant_name"),
                rs.getInt("priority"));
    }

    @Override
    public void upsertUserRule(
            UserId user, String normalizedDescription, Category category, String merchantName) {
        jdbc.sql(
                        """
                        INSERT INTO categorization_rule
                            (user_id, rule_type, match_value, channel, category, merchant_name, priority, is_active)
                        VALUES (:user, 'EXACT', :value, NULL, :category, :merchant, 0, TRUE)
                        ON CONFLICT ON CONSTRAINT uq_categorization_rule
                        DO UPDATE SET category = EXCLUDED.category, merchant_name = EXCLUDED.merchant_name,
                                      priority = 0, is_active = TRUE
                        """)
                .param("user", user.value())
                .param("value", normalizedDescription)
                .param("category", category.name())
                .param("merchant", merchantName, Types.VARCHAR)
                .update();
    }
}

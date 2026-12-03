package com.medj.ai_bank_statement_analyzer.rules.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.medj.ai_bank_statement_analyzer.rules.RuleInput;
import com.medj.ai_bank_statement_analyzer.rules.RuleMatch;
import com.medj.ai_bank_statement_analyzer.shared.taxonomy.Category;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

class RuleEngineTests {

    private static Rule rule(
            long id,
            Long userId,
            RuleType type,
            String value,
            String channel,
            Category category,
            int priority) {
        return new Rule(id, userId, type, value, channel, category, null, priority);
    }

    private static RuleInput input(String description, String channel, String amount) {
        return new RuleInput(description, channel, null, new BigDecimal(amount));
    }

    @Test
    void keywordMatchesWholeWordsOnly() {
        RuleEngine engine =
                new RuleEngine(
                        List.of(
                                rule(
                                        1,
                                        null,
                                        RuleType.KEYWORD,
                                        "ORANGE",
                                        null,
                                        Category.TELECOM,
                                        100)));

        assertThat(engine.match(input("ORANGE SA", "SEPA_DEBIT", "-29.99"))).isPresent();
        assertThat(engine.match(input("PAIEMENT ORANGE.FR", "CARD", "-10"))).isPresent();
        assertThat(engine.match(input("ORANGERIE DU PARC", "CARD", "-12"))).isEmpty();
    }

    @Test
    void theChannelDecidesBetweenTwoRulesForTheSameMerchant() {
        RuleEngine engine =
                new RuleEngine(
                        List.of(
                                rule(
                                        1,
                                        null,
                                        RuleType.KEYWORD,
                                        "TOTALENERGIES",
                                        "CARD",
                                        Category.FUEL,
                                        100),
                                rule(
                                        2,
                                        null,
                                        RuleType.KEYWORD,
                                        "TOTALENERGIES",
                                        "SEPA_DEBIT",
                                        Category.UTILITIES,
                                        100)));

        assertThat(
                        engine.match(input("TOTALENERGIES STATION", "CARD", "-58.10"))
                                .orElseThrow()
                                .category())
                .isEqualTo(Category.FUEL);
        assertThat(
                        engine.match(input("TOTALENERGIES", "SEPA_DEBIT", "-64.20"))
                                .orElseThrow()
                                .category())
                .isEqualTo(Category.UTILITIES);
        assertThat(engine.match(input("TOTALENERGIES", "UNKNOWN", "-5"))).isEmpty();
    }

    @Test
    void theLowestPriorityNumberWins() {
        RuleEngine engine =
                new RuleEngine(
                        List.of(
                                rule(
                                        1,
                                        null,
                                        RuleType.REGEX,
                                        ".*",
                                        "SEPA_TRANSFER",
                                        Category.TRANSFERS,
                                        200),
                                rule(
                                        2,
                                        null,
                                        RuleType.KEYWORD,
                                        "LOYER",
                                        null,
                                        Category.HOUSING,
                                        60)));

        assertThat(
                        engine.match(input("M DUPONT LOYER", "SEPA_TRANSFER", "-650"))
                                .orElseThrow()
                                .category())
                .isEqualTo(Category.HOUSING);
        assertThat(
                        engine.match(input("A. MARTIN", "SEPA_TRANSFER", "-20"))
                                .orElseThrow()
                                .category())
                .isEqualTo(Category.TRANSFERS);
    }

    @Test
    void aUserRuleBeatsAGlobalRuleWithTheSamePriority() {
        RuleEngine engine =
                new RuleEngine(
                        List.of(
                                rule(
                                        1,
                                        null,
                                        RuleType.KEYWORD,
                                        "CARREFOUR",
                                        null,
                                        Category.GROCERIES,
                                        100),
                                rule(
                                        2,
                                        7L,
                                        RuleType.KEYWORD,
                                        "CARREFOUR",
                                        null,
                                        Category.DINING,
                                        100)));

        RuleMatch match = engine.match(input("CARREFOUR MARKET", "CARD", "-10")).orElseThrow();

        assertThat(match.category()).isEqualTo(Category.DINING);
        assertThat(match.userRule()).isTrue();
    }

    @Test
    void anExactRuleMatchesTheWholeDescriptionOnly() {
        RuleEngine engine =
                new RuleEngine(
                        List.of(
                                rule(
                                        1,
                                        7L,
                                        RuleType.EXACT,
                                        "ZEN GARDEN BISTRO",
                                        null,
                                        Category.DINING,
                                        0)));

        assertThat(engine.match(input("zen garden bistro", "CARD", "-20"))).isPresent();
        assertThat(engine.match(input("ZEN GARDEN BISTRO 2", "CARD", "-20"))).isEmpty();
    }

    @Test
    void aChannelOnlyRuleUsesTheMatchAllRegex() {
        RuleEngine engine =
                new RuleEngine(
                        List.of(
                                rule(
                                        1,
                                        null,
                                        RuleType.REGEX,
                                        ".*",
                                        "ATM",
                                        Category.CASH_WITHDRAWAL,
                                        100)));

        assertThat(engine.match(input("BNP", "ATM", "-60"))).isPresent();
        assertThat(engine.match(input("BNP", "CARD", "-60"))).isEmpty();
    }

    @Test
    void anIncomeRuleNeverMatchesADebit() {
        RuleEngine engine =
                new RuleEngine(
                        List.of(
                                rule(
                                        1,
                                        null,
                                        RuleType.KEYWORD,
                                        "SALAIRE",
                                        null,
                                        Category.INCOME,
                                        50)));

        assertThat(engine.match(input("SALAIRE ACME SAS", "SEPA_TRANSFER", "2100"))).isPresent();
        assertThat(engine.match(input("SALAIRE ACME SAS", "SEPA_TRANSFER", "-5"))).isEmpty();
    }

    @Test
    void anMccRuleMatchesTheMccCode() {
        RuleEngine engine =
                new RuleEngine(
                        List.of(
                                rule(
                                        1,
                                        null,
                                        RuleType.MCC,
                                        "5411",
                                        null,
                                        Category.GROCERIES,
                                        100)));

        assertThat(engine.match(new RuleInput("ANYTHING", "CARD", "5411", new BigDecimal("-3"))))
                .isPresent();
        assertThat(engine.match(new RuleInput("ANYTHING", "CARD", null, new BigDecimal("-3"))))
                .isEmpty();
    }

    @Test
    void anInvalidRegexFailsWhenTheEngineIsBuilt() {
        assertThatThrownBy(
                        () ->
                                new RuleEngine(
                                        List.of(
                                                rule(
                                                        1,
                                                        null,
                                                        RuleType.REGEX,
                                                        "(",
                                                        null,
                                                        Category.OTHER,
                                                        100))))
                .isInstanceOf(IllegalArgumentException.class);
    }
}

package com.medj.ai_bank_statement_analyzer.rules.domain;

import com.medj.ai_bank_statement_analyzer.rules.RuleInput;
import com.medj.ai_bank_statement_analyzer.rules.RuleMatch;
import com.medj.ai_bank_statement_analyzer.rules.RuleMatcher;
import com.medj.ai_bank_statement_analyzer.shared.taxonomy.Category;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;

/** A rule engine for matching transactions against a set of rules. */
public final class RuleEngine implements RuleMatcher {

    /**
     * Defines rule evaluation order: 1. Lower priority number first. 2. User-defined rules before
     * global rules. 3. More specific rule types first (based on RuleType declaration order). 4.
     * Longer match values first. 5. Lower rule ID first, ensuring deterministic ordering.
     */
    private static final Comparator<Rule> ORDER =
            Comparator.comparingInt(Rule::priority)

                    // userId == null is false for user rules, so they come first.
                    .thenComparing(rule -> rule.userId() == null)

                    // Uses the enum declaration order to rank rule types.
                    .thenComparingInt(rule -> rule.type().ordinal())

                    // Negation reverses the comparison: longer values come first.
                    .thenComparingInt(rule -> -rule.matchValue().length())

                    // Final tie-breaker to guarantee a stable, deterministic order.
                    .thenComparingLong(Rule::id);

    /** Holds a rule and its precompiled regex pattern, if required by its type. */
    private record Compiled(Rule rule, Pattern pattern) {}

    private final List<Compiled> rules;

    /**
     * Sorts and compiles rules once during initialization rather than on every match. Invalid regex
     * patterns therefore fail at initialization, not during transaction processing.
     */
    public RuleEngine(List<Rule> rules) {
        this.rules =
                rules.stream()
                        .sorted(ORDER)
                        .map(rule -> new Compiled(rule, compile(rule)))
                        .toList();
    }

    /**
     * Matches a RuleInput (which contains transaction details) against the rules.
     *
     * @return the matched rule, or empty if no match is found
     */
    @Override
    public Optional<RuleMatch> match(RuleInput input) {
        String text = canonical(input.normalizedDescription());

        // First matching rule wins, according to the predefined evaluation order.
        for (Compiled compiled : rules) {
            Rule rule = compiled.rule();

            // Skip rules restricted to a different payment channel.
            if (rule.channel() != null && !rule.channel().equals(input.channel())) {
                continue;
            }

            if (!matches(compiled, text, input)) {
                continue;
            }

            // Prevent income rules from categorizing debits as income.
            if (rule.category() == Category.INCOME && input.amount().signum() <= 0) {
                continue;
            }

            return Optional.of(
                    new RuleMatch(
                            rule.id(),
                            rule.category(),
                            rule.merchantName(),
                            rule.userId() != null));
        }

        return Optional.empty();
    }

    private static boolean matches(Compiled compiled, String text, RuleInput input) {
        Rule rule = compiled.rule();

        return switch (rule.type()) {
            // The entire normalized transaction description must match.
            case EXACT -> text.equals(canonical(rule.matchValue()));

            // MCC matching requires an available transaction MCC code.
            case MCC -> input.mccCode() != null && input.mccCode().equals(rule.matchValue());

            // Keyword and regex rules match if their pattern occurs anywhere in the text.
            case KEYWORD, REGEX -> compiled.pattern().matcher(text).find();
        };
    }

    private static Pattern compile(Rule rule) {
        return switch (rule.type()) {
            case KEYWORD ->
                    Pattern.compile(
                            // Matches the keyword as a standalone token, preventing matches within
                            // larger
                            // alphanumeric strings while allowing punctuation and whitespace around
                            // it.
                            "(?<![A-Z0-9])"
                                    + Pattern.quote(canonical(rule.matchValue()))
                                    + "(?![A-Z0-9])");

            // Regex rules are case-insensitive; their patterns are otherwise preserved.
            case REGEX -> Pattern.compile(rule.matchValue(), Pattern.CASE_INSENSITIVE);

            // These rule types do not require a compiled pattern.
            case EXACT, MCC -> null;
        };
    }

    /** Normalizes text for consistent, case-insensitive matching. */
    private static String canonical(String value) {
        return value.strip().toUpperCase(Locale.ROOT);
    }
}

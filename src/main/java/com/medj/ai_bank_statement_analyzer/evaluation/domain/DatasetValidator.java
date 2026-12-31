package com.medj.ai_bank_statement_analyzer.evaluation.domain;

import com.medj.ai_bank_statement_analyzer.shared.taxonomy.Category;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Checks the rules of eval/README.md on a whole dataset. Valid category names are guaranteed by the
 * parser.
 */
public final class DatasetValidator {

    private DatasetValidator() {}

    /**
     * Validates a dataset.
     *
     * @param items the items of all splits
     * @return the problems found, empty if the dataset is valid
     */
    public static List<String> validate(List<EvalItem> items) {
        List<String> errors = new ArrayList<>();

        Set<String> ids = new HashSet<>();
        Map<String, String> descriptions = new HashMap<>();
        for (EvalItem item : items) {
            if (!ids.add(item.id())) {
                errors.add("duplicate id " + item.id());
            }
            String description =
                    item.rawDescription().strip().replaceAll("\\s+", " ").toUpperCase(Locale.ROOT);
            String previous = descriptions.putIfAbsent(description, item.id());
            if (previous != null) {
                errors.add(
                        "items %s and %s have the same description".formatted(previous, item.id()));
            }
            if (item.expected() == Category.INCOME && item.amount().signum() <= 0) {
                errors.add("item %s is INCOME but its amount is not a credit".formatted(item.id()));
            }
        }

        Set<String> validationGroups = groups(items, Split.VALIDATION);
        groups(items, Split.TEST).stream()
                .filter(validationGroups::contains)
                .sorted()
                .forEach(
                        group ->
                                errors.add(
                                        "merchant group '%s' is in both validation and test"
                                                .formatted(group)));
        return List.copyOf(errors);
    }

    private static Set<String> groups(List<EvalItem> items, Split split) {
        return items.stream()
                .filter(item -> item.split() == split)
                .map(EvalItem::group)
                .collect(Collectors.toSet());
    }
}

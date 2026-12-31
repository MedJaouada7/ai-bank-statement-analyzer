package com.medj.ai_bank_statement_analyzer.evaluation.domain;

import static org.assertj.core.api.Assertions.assertThat;

import com.medj.ai_bank_statement_analyzer.shared.taxonomy.Category;
import java.math.BigDecimal;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class DatasetValidatorTests {

    private static EvalItem item(
            String id,
            Split split,
            String group,
            String description,
            String amount,
            Category category) {
        return new EvalItem(
                id, split, group, description, new BigDecimal(amount), category, Set.of());
    }

    @Test
    void aCleanDatasetHasNoProblems() {
        List<EvalItem> items =
                List.of(
                        item(
                                "s1",
                                Split.SEED,
                                "STARBUCKS",
                                "PAIEMENT CB STARBUCKS PARIS",
                                "-5.00",
                                Category.DINING),
                        item(
                                "v1",
                                Split.VALIDATION,
                                "LIDL",
                                "PAIEMENT CB LIDL MARSEILLE",
                                "-20.00",
                                Category.GROCERIES),
                        item(
                                "t1",
                                Split.TEST,
                                "STARBUCKS",
                                "PAIEMENT CB STARBUCKS LYON",
                                "-6.00",
                                Category.DINING),
                        item(
                                "t2",
                                Split.TEST,
                                "ZARA",
                                "CARTE X4521 ZARA PARIS",
                                "-40.00",
                                Category.SHOPPING));

        assertThat(DatasetValidator.validate(items)).isEmpty();
    }

    @Test
    void duplicateIdsAndDescriptionsAreReported() {
        List<EvalItem> items =
                List.of(
                        item("a", Split.SEED, "A", "Same  Description", "-1.00", Category.DINING),
                        item(
                                "a",
                                Split.VALIDATION,
                                "B",
                                "SAME DESCRIPTION",
                                "-1.00",
                                Category.DINING));

        assertThat(DatasetValidator.validate(items))
                .anyMatch(error -> error.contains("duplicate id a"))
                .anyMatch(error -> error.contains("same description"));
    }

    @Test
    void aMerchantGroupInBothValidationAndTestIsReported() {
        List<EvalItem> items =
                List.of(
                        item(
                                "v1",
                                Split.VALIDATION,
                                "LIDL",
                                "LIDL ONE",
                                "-1.00",
                                Category.GROCERIES),
                        item("t1", Split.TEST, "LIDL", "LIDL TWO", "-1.00", Category.GROCERIES));

        assertThat(DatasetValidator.validate(items))
                .singleElement()
                .satisfies(
                        error ->
                                assertThat(error)
                                        .contains("'LIDL'")
                                        .contains("both validation and test"));
    }

    @Test
    void incomeMustBeACredit() {
        List<EvalItem> items =
                List.of(
                        item(
                                "v1",
                                Split.VALIDATION,
                                "ACME",
                                "SALAIRE ACME",
                                "-5.00",
                                Category.INCOME));

        assertThat(DatasetValidator.validate(items))
                .singleElement()
                .satisfies(error -> assertThat(error).contains("v1").contains("INCOME"));
    }
}

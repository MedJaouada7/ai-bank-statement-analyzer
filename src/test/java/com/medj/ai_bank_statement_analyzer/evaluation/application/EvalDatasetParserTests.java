package com.medj.ai_bank_statement_analyzer.evaluation.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.medj.ai_bank_statement_analyzer.evaluation.domain.EvalItem;
import com.medj.ai_bank_statement_analyzer.evaluation.domain.Split;
import com.medj.ai_bank_statement_analyzer.shared.taxonomy.Category;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;

class EvalDatasetParserTests {

    private static final String LINE =
            """
            {"id": "val-001", "split": "validation", "merchant_group": "ZARA", "raw_description": "CARTE X4521 ZARA PARIS", "amount": "-39.99", "currency": "EUR", "expected": {"category": "SHOPPING", "merchant": "Zara"}, "tags": ["ambiguous"]}
            """;

    private static InputStream stream(String content) {
        return new ByteArrayInputStream(content.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void parsesItemsWithTagsAndIgnoresBlankLines() throws IOException {
        List<EvalItem> items =
                EvalDatasetParser.parse(
                        stream(LINE + "\n\n" + LINE.replace("val-001", "val-002")),
                        Split.VALIDATION);

        assertThat(items).hasSize(2);
        assertThat(items.get(0).expected()).isEqualTo(Category.SHOPPING);
        assertThat(items.get(0).tags()).containsExactly("ambiguous");
        assertThat(items.get(0).amount()).isEqualByComparingTo("-39.99");
    }

    @Test
    void anItemWithoutTagsHasNone() throws IOException {
        String line = LINE.replace(", \"tags\": [\"ambiguous\"]", "");

        assertThat(EvalDatasetParser.parse(stream(line), Split.VALIDATION).get(0).tags()).isEmpty();
    }

    @Test
    void aWrongSplitIsRejectedWithTheLineNumber() {
        assertThatThrownBy(() -> EvalDatasetParser.parse(stream(LINE), Split.TEST))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("line 1")
                .hasMessageContaining("test.jsonl");
    }

    @Test
    void anUnknownCategoryIsRejected() {
        assertThatThrownBy(
                        () ->
                                EvalDatasetParser.parse(
                                        stream(LINE.replace("SHOPPING", "NOPE")), Split.VALIDATION))
                .isInstanceOf(IllegalStateException.class);
    }
}

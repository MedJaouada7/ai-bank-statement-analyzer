package com.medj.ai_bank_statement_analyzer.enrichment.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.medj.ai_bank_statement_analyzer.enrichment.application.LabeledItemParser.LabeledItem;
import com.medj.ai_bank_statement_analyzer.shared.taxonomy.Category;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;

class LabeledItemParserTests {

    private static InputStream stream(String content) {
        return new ByteArrayInputStream(content.getBytes(StandardCharsets.UTF_8));
    }

    private static final String LINE =
            """
            {"id": "seed-001", "split": "seed", "merchant_group": "BOULANGERIE", "raw_description": "BOULANGERIE ÉTOILE PARIS", "amount": "-4.50", "currency": "EUR", "expected": {"category": "GROCERIES", "merchant": "Boulangerie Étoile"}, "tags": []}
            """;

    @Test
    void parsesAnItemAndKeepsAccents() throws IOException {
        List<LabeledItem> items = LabeledItemParser.parse(stream(LINE));

        assertThat(items)
                .singleElement()
                .satisfies(
                        item -> {
                            assertThat(item.id()).isEqualTo("seed-001");
                            assertThat(item.group()).isEqualTo("BOULANGERIE");
                            assertThat(item.rawDescription()).isEqualTo("BOULANGERIE ÉTOILE PARIS");
                            assertThat(item.amount()).isEqualByComparingTo("-4.50");
                            assertThat(item.category()).isEqualTo(Category.GROCERIES);
                            assertThat(item.merchant()).isEqualTo("Boulangerie Étoile");
                        });
    }

    @Test
    void ignoresBlankLinesAndAByteOrderMark() throws IOException {
        assertThat(LabeledItemParser.parse(stream("\uFEFF" + LINE + "\n\n" + LINE))).hasSize(2);
    }

    @Test
    void reportsTheLineOfAnInvalidItem() {
        String invalid = LINE.replace("GROCERIES", "NOT_A_CATEGORY");

        assertThatThrownBy(() -> LabeledItemParser.parse(stream(LINE + invalid)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("line 2");
    }
}

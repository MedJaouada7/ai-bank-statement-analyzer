package com.medj.ai_bank_statement_analyzer.enrichment.adapter.out.llm;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.medj.ai_bank_statement_analyzer.enrichment.domain.CategoryGuard;
import com.medj.ai_bank_statement_analyzer.enrichment.domain.PaymentChannel;
import com.medj.ai_bank_statement_analyzer.shared.taxonomy.Category;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class SpringAiCategorizerTests {

    @Test
    @SuppressWarnings("unchecked")
    void theSchemaOffersExactlyTheAllowedCategories() {
        Set<Category> allowed = CategoryGuard.allowed(PaymentChannel.CARD, false);

        Map<String, Object> schema = SpringAiCategorizer.schemaFor(allowed);

        Map<String, Object> category =
                (Map<String, Object>)
                        ((Map<String, Object>) schema.get("properties")).get("category");
        assertThat((List<String>) category.get("enum"))
                .containsExactlyElementsOf(allowed.stream().map(Category::name).toList())
                .doesNotContain("CASH_WITHDRAWAL", "FEES", "INCOME");
        assertThat(schema.get("required")).isEqualTo(List.of("category"));
        assertThat(schema.get("additionalProperties")).isEqualTo(false);
    }

    @Test
    void readsAValidAnswer() {
        assertThat(SpringAiCategorizer.parse("{\"category\":\"DINING\"}\n"))
                .isEqualTo(Category.DINING);
    }

    @Test
    void rejectsEmptyUnknownAndIncompleteAnswers() {
        assertThatThrownBy(() -> SpringAiCategorizer.parse(" "))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> SpringAiCategorizer.parse("{\"category\":\"NOPE\"}"))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> SpringAiCategorizer.parse("{}"))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> SpringAiCategorizer.parse("[1, 2]"))
                .isInstanceOf(IllegalStateException.class);
    }
}

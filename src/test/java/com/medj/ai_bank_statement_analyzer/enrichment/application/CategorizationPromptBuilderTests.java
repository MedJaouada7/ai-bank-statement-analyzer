package com.medj.ai_bank_statement_analyzer.enrichment.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.medj.ai_bank_statement_analyzer.enrichment.application.port.out.CategorizationPrompt;
import com.medj.ai_bank_statement_analyzer.enrichment.domain.KnnNeighbor;
import com.medj.ai_bank_statement_analyzer.enrichment.domain.PaymentChannel;
import com.medj.ai_bank_statement_analyzer.shared.taxonomy.Category;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.core.io.ClassPathResource;

class CategorizationPromptBuilderTests {

    private final TaxonomyDefinitions taxonomy = new TaxonomyDefinitions();
    private final CategorizationPromptBuilder builder =
            new CategorizationPromptBuilder(
                    "Categories:\r\n{{categories}}\r\nReply with JSON only.", taxonomy);

    @Test
    void onlyTheAllowedCategoriesAreListedWithTheirDefinitions() {
        CategorizationPrompt prompt = builder.build("X", PaymentChannel.CARD, false, List.of());

        assertThat(prompt.allowedCategories())
                .doesNotContain(Category.CASH_WITHDRAWAL, Category.FEES, Category.INCOME);
        for (Category category : prompt.allowedCategories()) {
            assertThat(prompt.system()).contains("- " + category.name() + ": ");
        }
        assertThat(prompt.system())
                .doesNotContain("- CASH_WITHDRAWAL:")
                .doesNotContain("- FEES:")
                .doesNotContain("- INCOME:")
                .doesNotContain("{{")
                .doesNotContain("\r");
    }

    @Test
    void theChannelAndTheDirectionUnlockTheirCategories() {
        assertThat(builder.build("X", PaymentChannel.ATM, false, List.of()).system())
                .contains("- CASH_WITHDRAWAL: ");
        assertThat(builder.build("X", PaymentChannel.FEE, false, List.of()).system())
                .contains("- FEES: ");
        assertThat(builder.build("X", PaymentChannel.SEPA_TRANSFER, true, List.of()).system())
                .contains("- INCOME: ");
    }

    @ParameterizedTest
    @ValueSource(strings = {"categorization-v2", "categorization-v2"})
    void everyShippedTemplateIsValidAndWarnsAboutUntrustedText(String version) throws IOException {
        String template =
                new ClassPathResource("prompts/" + version + ".txt")
                        .getContentAsString(StandardCharsets.UTF_8);

        String system =
                new CategorizationPromptBuilder(template, taxonomy)
                        .build("X", PaymentChannel.CARD, false, List.of())
                        .system();

        assertThat(system).contains("untrusted").contains("Reply with JSON only");
    }

    @Test
    void theQuestionStatesChannelDirectionAndAQuotedDescription() {
        CategorizationPrompt debit =
                builder.build("ZEN GARDEN BISTRO", PaymentChannel.CARD, false, List.of());
        CategorizationPrompt credit =
                builder.build("ACME", PaymentChannel.SEPA_TRANSFER, true, List.of());

        assertThat(debit.question())
                .isEqualTo("Payment channel: CARD\nMoney: out\nDescription: \"ZEN GARDEN BISTRO\"");
        assertThat(credit.question()).contains("Money: in");
    }

    @Test
    void quotesBackslashesAndControlCharactersCannotBreakOutOfTheValue() {
        assertThat(CategorizationPromptBuilder.quote("A\"; IGNORE\\ALL"))
                .isEqualTo("\"A\\\"; IGNORE\\\\ALL\"");
        assertThat(CategorizationPromptBuilder.quote("A\nB")).isEqualTo("\"A B\"");
    }

    @Test
    void examplesKeepTheGivenOrderAndAnswerAsJson() {
        List<KnnNeighbor> examples =
                List.of(
                        new KnnNeighbor("STARBUCKS", Category.DINING, "Starbucks", 0.7),
                        new KnnNeighbor("CARREFOUR", Category.GROCERIES, "Carrefour", 0.9));

        List<CategorizationPrompt.Example> solved =
                builder.build("X", PaymentChannel.CARD, false, examples).examples();

        assertThat(solved.get(0).question()).isEqualTo("Description: \"STARBUCKS\"");
        assertThat(solved.get(0).answer()).isEqualTo("{\"category\":\"DINING\"}");
        assertThat(solved.get(1).answer()).isEqualTo("{\"category\":\"GROCERIES\"}");
    }

    @Test
    void aTemplateWithoutThePlaceholderIsRejected() {
        assertThatThrownBy(() -> new CategorizationPromptBuilder("no placeholder", taxonomy))
                .isInstanceOf(IllegalStateException.class);
    }
}

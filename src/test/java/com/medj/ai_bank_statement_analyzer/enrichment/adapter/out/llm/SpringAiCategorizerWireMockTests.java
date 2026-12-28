package com.medj.ai_bank_statement_analyzer.enrichment.adapter.out.llm;

import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static org.assertj.core.api.Assertions.assertThat;

import com.github.tomakehurst.wiremock.junit5.WireMockExtension;
import com.medj.ai_bank_statement_analyzer.enrichment.application.LlmProperties;
import com.medj.ai_bank_statement_analyzer.enrichment.application.port.out.CategorizationPrompt;
import com.medj.ai_bank_statement_analyzer.enrichment.application.port.out.CategorizerPort;
import com.medj.ai_bank_statement_analyzer.enrichment.domain.CategoryGuard;
import com.medj.ai_bank_statement_analyzer.enrichment.domain.PaymentChannel;
import com.medj.ai_bank_statement_analyzer.shared.taxonomy.Category;
import com.medj.ai_bank_statement_analyzer.support.OllamaWireMock;
import com.medj.ai_bank_statement_analyzer.support.PostgresTestcontainersConfiguration;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/** Uses the real Spring AI adapter against a stubbed Ollama (no fake categorizer is imported). */
@SpringBootTest
@ActiveProfiles("test")
@Import(PostgresTestcontainersConfiguration.class)
class SpringAiCategorizerWireMockTests {

    @RegisterExtension static WireMockExtension ollama = OllamaWireMock.extension();

    @DynamicPropertySource
    static void ollamaUrl(DynamicPropertyRegistry registry) {
        registry.add("spring.ai.ollama.base-url", ollama::baseUrl);
    }

    @Autowired CategorizerPort categorizer;
    @Autowired LlmProperties properties;

    @Test
    void sendsOnlyTheAllowedCategoriesTheOptionsAndTheMessagesToOllama() {
        OllamaWireMock.stubChat(ollama, "{\"category\":\"DINING\"}");
        Set<Category> allowed = CategoryGuard.allowed(PaymentChannel.CARD, false);
        CategorizationPrompt prompt =
                new CategorizationPrompt(
                        "SYSTEM TEXT",
                        List.of(
                                new CategorizationPrompt.Example(
                                        "Description: \"STARBUCKS\"", "{\"category\":\"DINING\"}")),
                        "Payment channel: CARD\nMoney: out\nDescription: \"ZEN GARDEN BISTRO\"",
                        allowed);

        Category answer = categorizer.classify(prompt);

        assertThat(answer).isEqualTo(Category.DINING);
        String body =
                ollama.findAll(postRequestedFor(urlEqualTo("/api/chat"))).get(0).getBodyAsString();
        assertThat(body).contains("\"format\"").contains("\"enum\"");
        for (Category category : allowed) {
            assertThat(body).contains("\"" + category.name() + "\"");
        }
        assertThat(body)
                .doesNotContain("CASH_WITHDRAWAL")
                .doesNotContain("FEES")
                .doesNotContain("INCOME")
                .contains("\"seed\":42")
                .contains("\"temperature\":0.0")
                .contains(properties.model())
                .contains("SYSTEM TEXT")
                .contains("ZEN GARDEN BISTRO");
    }

    @Test
    void anAtmPaymentOffersTheCashWithdrawalCategory() {
        OllamaWireMock.stubChat(ollama, "{\"category\":\"CASH_WITHDRAWAL\"}");
        CategorizationPrompt prompt =
                new CategorizationPrompt(
                        "SYSTEM TEXT",
                        List.of(),
                        "q",
                        CategoryGuard.allowed(PaymentChannel.ATM, false));

        assertThat(categorizer.classify(prompt)).isEqualTo(Category.CASH_WITHDRAWAL);
        assertThat(
                        ollama.findAll(postRequestedFor(urlEqualTo("/api/chat")))
                                .get(0)
                                .getBodyAsString())
                .contains("CASH_WITHDRAWAL");
    }
}

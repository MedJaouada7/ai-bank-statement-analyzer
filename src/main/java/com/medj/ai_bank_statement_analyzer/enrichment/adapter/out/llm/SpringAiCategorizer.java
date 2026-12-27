package com.medj.ai_bank_statement_analyzer.enrichment.adapter.out.llm;

import com.medj.ai_bank_statement_analyzer.enrichment.application.LlmProperties;
import com.medj.ai_bank_statement_analyzer.enrichment.application.port.out.CategorizationPrompt;
import com.medj.ai_bank_statement_analyzer.enrichment.application.port.out.CategorizerPort;
import com.medj.ai_bank_statement_analyzer.shared.taxonomy.Category;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.ollama.api.OllamaChatOptions;
import org.springframework.stereotype.Component;
import org.yaml.snakeyaml.Yaml;

/**
 * Calls the local Ollama model through Spring AI.
 *
 * <p>Every request carries its own JSON schema in the {@code format} option. The schema allows only
 * the categories that are possible for the transaction, so Ollama constrains the output to them and
 * a forbidden answer cannot be produced. The options are always passed explicitly (see
 * docs/spike2.md).
 */
@Component
class SpringAiCategorizer implements CategorizerPort {

    private final ChatClient client;
    private final LlmProperties properties;

    SpringAiCategorizer(ChatClient.Builder builder, LlmProperties properties) {
        this.client = builder.build();
        this.properties = properties;
    }

    @Override
    public Category classify(CategorizationPrompt prompt) {
        List<Message> messages = new ArrayList<>();
        messages.add(new SystemMessage(prompt.system()));
        for (CategorizationPrompt.Example example : prompt.examples()) {
            messages.add(new UserMessage(example.question()));
            messages.add(new AssistantMessage(example.answer()));
        }
        messages.add(new UserMessage(prompt.question()));

        String json =
                client.prompt()
                        .messages(messages)
                        .options(
                                OllamaChatOptions.builder()
                                        .model(properties.model())
                                        .temperature(properties.temperature())
                                        .seed(properties.seed())
                                        .numCtx(properties.numCtx())
                                        .numPredict(properties.numPredict())
                                        .keepAlive(properties.keepAlive())
                                        .format(schemaFor(prompt.allowedCategories())))
                        .call()
                        .content();
        return parse(json);
    }

    /**
     * Builds the JSON schema of the answer.
     *
     * @param allowed the categories the model may choose from
     * @return a schema for {@code {"category": "<one of the allowed>"}}
     */
    static Map<String, Object> schemaFor(Set<Category> allowed) {
        List<String> names = allowed.stream().map(Category::name).toList();
        return Map.of(
                "type",
                "object",
                "properties",
                Map.of("category", Map.of("type", "string", "enum", names)),
                "required",
                List.of("category"),
                "additionalProperties",
                false);
    }

    /**
     * Reads the model's answer.
     *
     * @param json the answer text, expected to be {@code {"category": "..."}}
     * @return the category
     * @throws IllegalStateException if the answer is empty, malformed or names an unknown category
     */
    static Category parse(String json) {
        if (json == null || json.isBlank()) {
            throw new IllegalStateException("The model returned no answer");
        }
        Object parsed = new Yaml().load(json); // JSON is valid YAML
        if (!(parsed instanceof Map<?, ?> answer) || answer.get("category") == null) {
            throw new IllegalStateException("The model answer has no category");
        }
        try {
            return Category.valueOf(answer.get("category").toString());
        } catch (IllegalArgumentException e) {
            throw new IllegalStateException("The model returned an unknown category", e);
        }
    }
}

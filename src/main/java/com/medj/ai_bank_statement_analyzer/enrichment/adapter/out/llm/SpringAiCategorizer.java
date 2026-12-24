package com.medj.ai_bank_statement_analyzer.enrichment.adapter.out.llm;

import com.medj.ai_bank_statement_analyzer.enrichment.application.LlmProperties;
import com.medj.ai_bank_statement_analyzer.enrichment.application.port.out.CategorizationPrompt;
import com.medj.ai_bank_statement_analyzer.enrichment.application.port.out.CategorizerPort;
import com.medj.ai_bank_statement_analyzer.shared.taxonomy.Category;
import java.util.ArrayList;
import java.util.List;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.ollama.api.OllamaChatOptions;
import org.springframework.stereotype.Component;

/**
 * Calls the local Ollama model through Spring AI.
 *
 * <p>Native structured output sends a JSON schema whose only field is the {@link Category} enum, so
 * the model can only answer with a valid category. The options are always passed explicitly,
 * because Spring AI ignores the native mode when the options are not a supported type (see
 * docs/spike2.md).
 */
@Component
class SpringAiCategorizer implements CategorizerPort {

    /** The shape of the model's answer. Its JSON schema is what constrains the output. */
    record Answer(Category category) {}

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

        Answer answer =
                client.prompt()
                        .messages(messages)
                        .options(
                                OllamaChatOptions.builder()
                                        .model(properties.model())
                                        .temperature(properties.temperature())
                                        .seed(properties.seed())
                                        .numCtx(properties.numCtx())
                                        .numPredict(properties.numPredict())
                                        .keepAlive(properties.keepAlive()))
                        .call()
                        .entity(Answer.class, spec -> spec.useProviderStructuredOutput());
        if (answer == null || answer.category() == null) {
            throw new IllegalStateException("The model returned no category");
        }
        return answer.category();
    }
}

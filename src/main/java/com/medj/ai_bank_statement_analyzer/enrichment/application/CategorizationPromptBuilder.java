package com.medj.ai_bank_statement_analyzer.enrichment.application;

import com.medj.ai_bank_statement_analyzer.enrichment.application.port.out.CategorizationPrompt;
import com.medj.ai_bank_statement_analyzer.enrichment.domain.CategoryGuard;
import com.medj.ai_bank_statement_analyzer.enrichment.domain.KnnNeighbor;
import com.medj.ai_bank_statement_analyzer.enrichment.domain.PaymentChannel;
import com.medj.ai_bank_statement_analyzer.shared.taxonomy.Category;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

/**
 * Builds the prompt of one transaction from the versioned template, the taxonomy and the examples.
 *
 * <p>Only the categories that {@link CategoryGuard} allows for the transaction are listed, and the
 * same set is returned in the prompt so that the response schema can be restricted to it.
 */
@Component
class CategorizationPromptBuilder {

    private static final String PLACEHOLDER = "{{categories}}";

    private final String template;
    private final TaxonomyDefinitions taxonomy;

    /** Production constructor: loads {@code prompts/<promptVersion>.txt}. */
    @Autowired
    CategorizationPromptBuilder(TaxonomyDefinitions taxonomy, LlmProperties properties) {
        this(readTemplate(properties.promptVersion()), taxonomy);
    }

    /**
     * Creates a builder from template text.
     *
     * @param template the instructions, containing the placeholder for the category list
     * @param taxonomy the category definitions
     * @throws IllegalStateException if the template has no placeholder
     */
    CategorizationPromptBuilder(String template, TaxonomyDefinitions taxonomy) {
        // Line endings must not depend on how the file was checked out, or results would differ per
        // machine.
        String normalized = template.replace("\r\n", "\n").strip();
        if (!normalized.contains(PLACEHOLDER)) {
            throw new IllegalStateException(
                    "The prompt template has no " + PLACEHOLDER + " placeholder");
        }
        this.template = normalized;
        this.taxonomy = taxonomy;
    }

    /**
     * Builds the prompt for one transaction.
     *
     * @param description the normalized description
     * @param channel the payment channel
     * @param moneyIn true for a credit, false for a debit
     * @param examples labeled examples to show, in the order they should appear. Their categories
     *     must be allowed for this transaction, which the caller checks.
     * @return the prompt
     */
    CategorizationPrompt build(
            String description,
            PaymentChannel channel,
            boolean moneyIn,
            List<KnnNeighbor> examples) {
        Set<Category> allowed = CategoryGuard.allowed(channel, moneyIn);
        String system = template.replace(PLACEHOLDER, taxonomy.render(allowed));
        List<CategorizationPrompt.Example> solved =
                examples.stream()
                        .map(
                                example ->
                                        new CategorizationPrompt.Example(
                                                "Description: " + quote(example.text()),
                                                "{\"category\":\""
                                                        + example.category().name()
                                                        + "\"}"))
                        .toList();
        String question =
                "Payment channel: "
                        + channel.name()
                        + "\nMoney: "
                        + (moneyIn ? "in" : "out")
                        + "\nDescription: "
                        + quote(description);
        return new CategorizationPrompt(system, solved, question, allowed);
    }

    /**
     * Writes text as a quoted literal, so that nothing inside it can end the value or start a new
     * line.
     *
     * @param text untrusted text from a bank statement
     * @return the text between double quotes, with quotes and backslashes escaped
     */
    static String quote(String text) {
        StringBuilder out = new StringBuilder("\"");
        for (char c : text.toCharArray()) {
            if (c == '\\' || c == '"') {
                out.append('\\').append(c);
            } else if (Character.isISOControl(c)) {
                out.append(' ');
            } else {
                out.append(c);
            }
        }
        return out.append('"').toString();
    }

    private static String readTemplate(String version) {
        try (InputStream in =
                new ClassPathResource("prompts/" + version + ".txt").getInputStream()) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read the prompt template " + version, e);
        }
    }
}

package org.example.agents;

import org.example.client.LlmClient;
import org.example.prompts.PromptTemplate;

import java.util.Objects;
import java.util.function.Consumer;

/**
 * Agente genérico parametrizado por una {@link PromptTemplate}.
 *
 * <p>Centraliza la validación de entrada y la delegación al {@link LlmClient} tanto
 * en modo bloqueante como en streaming, evitando duplicar clases de agente que sólo
 * difieren en su prompt.
 */
public class PromptAgent implements IAgent {

    private final LlmClient llmClient;
    private final PromptTemplate promptTemplate;

    public PromptAgent(LlmClient llmClient, PromptTemplate promptTemplate) {
        this.llmClient = Objects.requireNonNull(llmClient, "llmClient");
        this.promptTemplate = Objects.requireNonNull(promptTemplate, "promptTemplate");
    }

    @Override
    public String execute(String text) {
        String prompt = buildPrompt(text);
        return llmClient.generate(prompt);
    }

    @Override
    public String executeStreaming(String text, Consumer<String> onChunk) {
        String prompt = buildPrompt(text);
        return llmClient.generateStreaming(prompt, onChunk);
    }

    private String buildPrompt(String text) {
        if (text == null || text.isBlank()) {
            throw new IllegalArgumentException("La entrada no puede estar vacía");
        }
        return promptTemplate.build(text);
    }
}

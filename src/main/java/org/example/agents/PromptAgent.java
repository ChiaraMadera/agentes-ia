package org.example.agents;

import org.example.client.LlmClient;
import org.example.client.LlmRequest;
import org.example.prompts.PromptTemplate;

import java.util.Objects;
import java.util.function.Consumer;

/**
 * Agente genérico parametrizado por un {@code systemPrompt} (y temperatura opcional)
 * o por una {@link PromptTemplate}.
 *
 * <p>Centraliza la validación de entrada y la delegación al {@link LlmClient} tanto
 * en modo bloqueante como en streaming.
 */
public class PromptAgent implements IAgent {

    private final LlmClient llmClient;
    private final PromptTemplate promptTemplate;
    private final String systemPrompt;
    private final Double temperature;

    public PromptAgent(LlmClient llmClient, PromptTemplate promptTemplate) {
        this.llmClient = Objects.requireNonNull(llmClient, "llmClient");
        this.promptTemplate = Objects.requireNonNull(promptTemplate, "promptTemplate");
        this.systemPrompt = null;
        this.temperature = null;
    }

    public PromptAgent(LlmClient llmClient, String systemPrompt, Double temperature) {
        this.llmClient = Objects.requireNonNull(llmClient, "llmClient");
        if (systemPrompt == null || systemPrompt.isBlank()) {
            throw new IllegalArgumentException("systemPrompt no puede estar vacío");
        }
        this.promptTemplate = null;
        this.systemPrompt = systemPrompt;
        this.temperature = temperature;
    }

    @Override
    public String execute(String text) {
        return execute(text, null);
    }

    @Override
    public String execute(String text, String model) {
        return llmClient.generate(buildRequest(text, model));
    }

    @Override
    public String executeStreaming(String text, Consumer<String> onChunk) {
        return executeStreaming(text, null, onChunk);
    }

    @Override
    public String executeStreaming(String text, String model, Consumer<String> onChunk) {
        return llmClient.generateStreaming(buildRequest(text, model), onChunk);
    }

    private LlmRequest buildRequest(String text, String model) {
        if (text == null || text.isBlank()) {
            throw new IllegalArgumentException("La entrada no puede estar vacía");
        }
        String userPrompt = promptTemplate != null ? promptTemplate.build(text) : text;
        return new LlmRequest(userPrompt, systemPrompt, model, temperature);
    }
}

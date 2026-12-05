package org.example.agents;

import org.example.client.LlmClient;
import org.example.prompts.PromptTemplate;

import java.util.Objects;
import java.util.function.Function;

/**
 * Definición inmutable de un agente disponible en la aplicación.
 *
 * <p>Desacopla los metadatos de dominio (identificador, nombre visible, etiqueta de
 * entrada y fábrica) de cualquier mecanismo de renderizado de UI.
 */
public record AgentDefinition(
        String id,
        String displayName,
        String inputLabel,
        Function<LlmClient, IAgent> factory
) {

    public AgentDefinition {
        requireText(id, "id");
        requireText(displayName, "displayName");
        requireText(inputLabel, "inputLabel");
        Objects.requireNonNull(factory, "factory");
    }

    /**
     * Atajo para definir un agente respaldado por {@link PromptAgent} con plantilla combinada.
     */
    public static AgentDefinition fromPrompt(
            String id,
            String displayName,
            String inputLabel,
            PromptTemplate promptTemplate) {
        Objects.requireNonNull(promptTemplate, "promptTemplate");
        return new AgentDefinition(id, displayName, inputLabel,
                client -> new PromptAgent(client, promptTemplate));
    }

    /**
     * Atajo para definir un agente respaldado por {@link PromptAgent} con {@code systemPrompt}
     * separado del texto del usuario y temperatura opcional.
     */
    public static AgentDefinition fromSystemPrompt(
            String id,
            String displayName,
            String inputLabel,
            String systemPrompt,
            Double temperature) {
        requireText(systemPrompt, "systemPrompt");
        return new AgentDefinition(id, displayName, inputLabel,
                client -> new PromptAgent(client, systemPrompt, temperature));
    }

    /**
     * Crea una instancia del agente con el cliente indicado.
     */
    public IAgent create(LlmClient client) {
        return factory.apply(Objects.requireNonNull(client, "client"));
    }

    private static void requireText(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("'" + field + "' no puede estar vacío");
        }
    }
}

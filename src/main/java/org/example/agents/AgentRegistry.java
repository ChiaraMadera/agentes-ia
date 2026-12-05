package org.example.agents;

import org.example.prompts.desarrollo.GeneratorCodePrompt;
import org.example.prompts.texto.TranslatorTextPrompt;

import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Registro extensible e inmutable de {@link AgentDefinition}.
 *
 * <p>Permite inyectar conjuntos personalizados de agentes (en producción o en tests)
 * sin modificar un {@code enum} ni acoplar las interfaces a implementaciones concretas.
 */
public final class AgentRegistry {

    private final List<AgentDefinition> definitions;

    private AgentRegistry(List<AgentDefinition> definitions) {
        Objects.requireNonNull(definitions, "definitions");
        if (definitions.isEmpty()) {
            throw new IllegalArgumentException("El registro debe contener al menos un agente");
        }
        Set<String> seenIds = new HashSet<>();
        for (AgentDefinition definition : definitions) {
            Objects.requireNonNull(definition, "definition");
            if (!seenIds.add(definition.id())) {
                throw new IllegalArgumentException("ID de agente duplicado: " + definition.id());
            }
        }
        this.definitions = List.copyOf(definitions);
    }

    /**
     * Crea un registro con la lista de agentes proporcionada.
     */
    public static AgentRegistry of(List<AgentDefinition> definitions) {
        return new AgentRegistry(definitions);
    }

    /**
     * Registro por defecto de la aplicación.
     */
    public static AgentRegistry defaultRegistry() {
        return of(List.of(
                AgentDefinition.fromSystemPrompt(
                        "code-generator",
                        "Generador de código",
                        "Ingrese las especificaciones del código:",
                        GeneratorCodePrompt.SYSTEM_PROMPT,
                        0.2),
                AgentDefinition.fromSystemPrompt(
                        "text-translator",
                        "Traductor de textos al español",
                        "Ingrese el texto a traducir:",
                        TranslatorTextPrompt.SYSTEM_PROMPT,
                        0.3)
        ));
    }

    /** Lista inmutable de todos los agentes registrados. */
    public List<AgentDefinition> all() {
        return definitions;
    }

    /** Busca un agente por su identificador único. */
    public Optional<AgentDefinition> findById(String id) {
        if (id == null || id.isBlank()) {
            return Optional.empty();
        }
        return definitions.stream()
                .filter(definition -> definition.id().equals(id))
                .findFirst();
    }
}

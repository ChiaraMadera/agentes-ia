package org.example.prompts;

/**
 * Plantilla que construye el prompt completo a partir de la entrada del usuario.
 */
@FunctionalInterface
public interface PromptTemplate {

    /**
     * Construye el prompt final para enviar al modelo.
     *
     * @param userInput entrada del usuario (no vacía)
     * @return prompt formateado
     */
    String build(String userInput);
}

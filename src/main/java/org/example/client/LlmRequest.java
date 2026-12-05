package org.example.client;

/**
 * Parámetros de una petición al modelo de lenguaje.
 *
 * <p>{@code systemPrompt}, {@code model} y {@code temperature} son opcionales: cuando
 * son {@code null}, el cliente aplica los valores por defecto de su configuración.
 */
public record LlmRequest(
        String prompt,
        String systemPrompt,
        String model,
        Double temperature
) {

    /** Crea una petición simple solo con el texto del usuario. */
    public static LlmRequest of(String prompt) {
        return new LlmRequest(prompt, null, null, null);
    }
}

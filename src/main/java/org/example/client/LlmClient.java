package org.example.client;

import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * Puerto de salida hacia un modelo de lenguaje.
 *
 * <p>Los agentes dependen de esta interfaz y no de la implementación HTTP concreta,
 * lo que permite reemplazarla por un doble de prueba sin levantar Ollama.
 */
public interface LlmClient {

    /**
     * Envía un prompt y devuelve la respuesta completa del modelo.
     *
     * @param prompt texto de entrada ya construido por el agente
     * @return texto generado por el modelo
     * @throws LlmClientException si la llamada falla o la respuesta no es utilizable
     */
    String generate(String prompt);

    /**
     * Envía una petición estructurada (con {@code systemPrompt}, modelo y opciones)
     * y devuelve la respuesta completa del modelo.
     */
    default String generate(LlmRequest request) {
        Objects.requireNonNull(request, "request");
        return generate(request.prompt());
    }

    /**
     * Envía un prompt y entrega la respuesta por fragmentos a medida que llega.
     *
     * <p>La implementación por defecto delega en {@link #generate(String)} y entrega
     * el resultado completo como un único fragmento, de modo que los dobles de prueba
     * no necesiten implementar streaming.
     *
     * @param prompt  texto de entrada ya construido por el agente
     * @param onChunk consumidor de cada fragmento recibido (puede ser {@code null})
     * @return texto completo generado por el modelo
     * @throws LlmClientException si la llamada falla o la respuesta no es utilizable
     */
    default String generateStreaming(String prompt, Consumer<String> onChunk) {
        String result = generate(prompt);
        if (onChunk != null) {
            onChunk.accept(result);
        }
        return result;
    }

    /**
     * Envía una petición estructurada entregando la respuesta por fragmentos.
     */
    default String generateStreaming(LlmRequest request, Consumer<String> onChunk) {
        Objects.requireNonNull(request, "request");
        return generateStreaming(request.prompt(), onChunk);
    }

    /** Modelo configurado por defecto, o cadena vacía si no aplica. */
    default String defaultModel() {
        return "";
    }

    /** Lista los modelos disponibles en el backend, o una lista vacía si no se soporta. */
    default List<String> listModels() {
        return List.of();
    }
}

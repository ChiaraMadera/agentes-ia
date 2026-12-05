package org.example.client;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.example.config.Config;
import org.example.dtos.RequestDTO;
import org.example.dtos.ResponseDTO;
import org.example.dtos.TagsResponseDTO;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * Implementación de {@link LlmClient} contra la API de generación de Ollama.
 *
 * <p>Tres responsabilidades que antes estaban mezcladas y ahora son explícitas:
 * validar el status HTTP, respetar un timeout y distinguir una falla de una respuesta
 * real del modelo.
 */
public class OllamaClient implements LlmClient, AutoCloseable {

    private static final Logger LOGGER = LoggerFactory.getLogger(OllamaClient.class);
    private static final int MAX_BODY_PREVIEW = 200;
    private static final int MAX_ATTEMPTS = 3;

    private final Config config;
    private final HttpClient httpClient;
    private final ObjectMapper mapper;

    public OllamaClient(Config config) {
        this(
                config,
                HttpClient.newBuilder()
                        .connectTimeout(config.getConnectTimeout())
                        .build(),
                new ObjectMapper()
        );
    }

    /**
     * Constructor para pruebas: permite inyectar un {@link HttpClient} apuntado a un
     * servidor falso y así ejercitar respuestas de error, timeout o body inválido.
     */
    OllamaClient(Config config, HttpClient httpClient, ObjectMapper mapper) {
        this.config = config;
        this.httpClient = httpClient;
        this.mapper = mapper;
    }

    @Override
    public String generate(String prompt) {
        return generate(LlmRequest.of(prompt));
    }

    @Override
    public String generate(LlmRequest llmRequest) {
        Objects.requireNonNull(llmRequest, "llmRequest");
        if (llmRequest.prompt() == null || llmRequest.prompt().isBlank()) {
            throw new LlmClientException("El prompt está vacío");
        }

        String model = resolveModel(llmRequest);
        HttpRequest request = buildRequest(llmRequest, model, false);
        long startedAt = System.nanoTime();
        HttpResponse<String> response = sendWithRetry(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8), model);
        long elapsedMs = (System.nanoTime() - startedAt) / 1_000_000;

        LOGGER.info("Ollama respondió {} en {} ms con el modelo {}",
                response.statusCode(), elapsedMs, model);

        if (response.statusCode() / 100 != 2) {
            String detail = describeError(response.body());
            LOGGER.warn("Ollama rechazó la petición (HTTP {}): {}", response.statusCode(), detail);
            throw new LlmClientException(
                    "Ollama rechazó la petición (HTTP " + response.statusCode() + "): " + detail);
        }

        return extractResponse(response.body());
    }

    @Override
    public String generateStreaming(String prompt, Consumer<String> onChunk) {
        return generateStreaming(LlmRequest.of(prompt), onChunk);
    }

    @Override
    public String generateStreaming(LlmRequest llmRequest, Consumer<String> onChunk) {
        Objects.requireNonNull(llmRequest, "llmRequest");
        if (llmRequest.prompt() == null || llmRequest.prompt().isBlank()) {
            throw new LlmClientException("El prompt está vacío");
        }

        String model = resolveModel(llmRequest);
        HttpRequest request = buildRequest(llmRequest, model, true);
        long startedAt = System.nanoTime();
        HttpResponse<InputStream> response = sendWithRetry(request, HttpResponse.BodyHandlers.ofInputStream(), model);

        if (response.statusCode() / 100 != 2) {
            String rawBody = readAllSilently(response.body());
            String detail = describeError(rawBody);
            LOGGER.warn("Ollama rechazó la petición de streaming (HTTP {}): {}",
                    response.statusCode(), detail);
            throw new LlmClientException(
                    "Ollama rechazó la petición (HTTP " + response.statusCode() + "): " + detail);
        }

        StringBuilder accumulated = new StringBuilder();
        boolean streamCompleted = false;

        try (InputStream body = response.body();
             BufferedReader reader = new BufferedReader(new InputStreamReader(body, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (Thread.currentThread().isInterrupted()) {
                    throw new LlmClientException("La llamada al LLM fue interrumpida");
                }
                if (line.isBlank()) {
                    continue;
                }
                ResponseDTO chunk = parse(line);
                if (chunk.error() != null && !chunk.error().isBlank()) {
                    throw new LlmClientException(chunk.error());
                }
                if (chunk.response() != null) {
                    accumulated.append(chunk.response());
                    if (onChunk != null) {
                        onChunk.accept(chunk.response());
                    }
                }
                if (Boolean.TRUE.equals(chunk.done())) {
                    streamCompleted = true;
                    break;
                }
            }
        } catch (IOException e) {
            if (Thread.currentThread().isInterrupted() || hasInterruptedCause(e)) {
                Thread.currentThread().interrupt();
                throw new LlmClientException("La llamada al LLM fue interrumpida", e);
            }
            throw new LlmClientException("Se perdió la conexión con Ollama durante el streaming", e);
        }

        long elapsedMs = (System.nanoTime() - startedAt) / 1_000_000;
        LOGGER.info("Ollama streaming respondió {} en {} ms con el modelo {}",
                response.statusCode(), elapsedMs, model);

        if (!streamCompleted) {
            throw new LlmClientException("La respuesta de Ollama se cortó antes de completarse");
        }

        String result = accumulated.toString();
        if (result.isBlank()) {
            throw new LlmClientException("Ollama devolvió una respuesta vacía");
        }
        return result;
    }

    @Override
    public String defaultModel() {
        return config.getModel();
    }

    @Override
    public List<String> listModels() {
        URI tagsUri = URI.create(config.getUrl()).resolve("/api/tags");
        HttpRequest request = HttpRequest.newBuilder()
                .uri(tagsUri)
                .timeout(config.getConnectTimeout())
                .GET()
                .build();

        HttpResponse<String> response = sendWithRetry(
                request,
                HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8),
                config.getModel());

        if (response.statusCode() / 100 != 2) {
            String detail = describeError(response.body());
            throw new LlmClientException(
                    "Ollama rechazó la consulta de modelos (HTTP " + response.statusCode() + "): " + detail);
        }

        final TagsResponseDTO tags;
        try {
            tags = mapper.readValue(response.body(), TagsResponseDTO.class);
        } catch (JsonProcessingException e) {
            throw new LlmClientException(
                    "La lista de modelos de Ollama no es JSON válido: " + preview(response.body()), e);
        }

        if (tags == null || tags.models() == null) {
            return List.of();
        }
        return tags.models().stream()
                .filter(Objects::nonNull)
                .map(TagsResponseDTO.ModelInfo::name)
                .filter(name -> name != null && !name.isBlank())
                .distinct()
                .toList();
    }

    @Override
    public void close() {
        httpClient.close();
    }

    private String resolveModel(LlmRequest request) {
        return (request.model() != null && !request.model().isBlank())
                ? request.model().trim()
                : config.getModel();
    }

    private HttpRequest buildRequest(LlmRequest llmRequest, String model, boolean stream) {
        String system = (llmRequest.systemPrompt() != null && !llmRequest.systemPrompt().isBlank())
                ? llmRequest.systemPrompt()
                : null;
        Map<String, Object> options = llmRequest.temperature() != null
                ? Map.of("temperature", llmRequest.temperature())
                : null;
        RequestDTO body = new RequestDTO(model, llmRequest.prompt(), system, stream, options);

        final String json;
        try {
            json = mapper.writeValueAsString(body);
        } catch (JsonProcessingException e) {
            throw new LlmClientException("No se pudo serializar la petición al LLM", e);
        }

        return HttpRequest.newBuilder()
                .uri(URI.create(config.getUrl()))
                .timeout(config.getRequestTimeout())
                .header("Content-Type", "application/json; charset=utf-8")
                .POST(HttpRequest.BodyPublishers.ofString(json, StandardCharsets.UTF_8))
                .build();
    }

    private <T> HttpResponse<T> sendWithRetry(
            HttpRequest request,
            HttpResponse.BodyHandler<T> handler,
            String model) {
        IOException lastIo = null;
        for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
            try {
                return httpClient.send(request, handler);
            } catch (HttpTimeoutException e) {
                throw new LlmClientException(
                        "Ollama no respondió en " + config.getRequestTimeout().toSeconds()
                                + " s (modelo " + model + ")", e);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new LlmClientException("La llamada al LLM fue interrumpida", e);
            } catch (IOException e) {
                lastIo = e;
            }

            if (attempt < MAX_ATTEMPTS) {
                try {
                    Thread.sleep(200L * attempt);
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    throw new LlmClientException("La llamada al LLM fue interrumpida", ie);
                }
            }
        }

        throw new LlmClientException(
                "No se pudo conectar con Ollama en " + config.getUrl()
                        + "; verificá que el servicio esté corriendo", lastIo);
    }

    private static String readAllSilently(InputStream body) {
        try (InputStream in = body) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            return "";
        }
    }

    private static boolean hasInterruptedCause(Throwable t) {
        for (Throwable current = t; current != null; current = current.getCause()) {
            if (current instanceof InterruptedException) {
                return true;
            }
        }
        return false;
    }

    private String extractResponse(String body) {
        ResponseDTO result = parse(body);
        if (result.response() == null || result.response().isBlank()) {
            throw new LlmClientException("Ollama devolvió una respuesta vacía");
        }
        return result.response();
    }

    private ResponseDTO parse(String body) {
        try {
            return mapper.readValue(body, ResponseDTO.class);
        } catch (JsonProcessingException e) {
            throw new LlmClientException(
                    "La respuesta del LLM no es JSON válido: " + preview(body), e);
        }
    }

    /**
     * Ollama responde los errores como {@code {"error": "..."}}. Si el body no es JSON
     * (por ejemplo, un proxy devolviendo HTML) se muestra un fragmento crudo.
     */
    private String describeError(String body) {
        try {
            ResponseDTO error = mapper.readValue(body, ResponseDTO.class);
            if (error.error() != null && !error.error().isBlank()) {
                return error.error();
            }
        } catch (JsonProcessingException ignored) {
            // El cuerpo del error no es JSON: se usa el preview crudo.
        }
        return preview(body);
    }

    private static String preview(String body) {
        if (body == null || body.isBlank()) {
            return "<cuerpo vacío>";
        }
        String trimmed = body.strip();
        return trimmed.length() <= MAX_BODY_PREVIEW
                ? trimmed
                : trimmed.substring(0, MAX_BODY_PREVIEW) + "…";
    }
}

package org.example.dtos;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.Map;

/**
 * Data Transfer Object para peticiones a la API de generación de Ollama.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
@JsonInclude(JsonInclude.Include.NON_NULL)
public record RequestDTO(
        String model,
        String prompt,
        String system,
        boolean stream,
        Map<String, Object> options
) {
}

package org.example.dtos;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.List;

/**
 * Data Transfer Object para la respuesta de {@code GET /api/tags} de Ollama.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record TagsResponseDTO(List<ModelInfo> models) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ModelInfo(String name) {
    }
}

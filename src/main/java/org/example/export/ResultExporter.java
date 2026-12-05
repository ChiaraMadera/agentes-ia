package org.example.export;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Objects;

/**
 * Encapsula la lógica de exportación de resultados a disco en UTF-8, desacoplada de Swing.
 */
public class ResultExporter {

    private static final DateTimeFormatter TIMESTAMP_FORMAT =
            DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");

    private final Clock clock;

    public ResultExporter() {
        this(Clock.systemDefaultZone());
    }

    public ResultExporter(Clock clock) {
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    /**
     * Genera la ruta sugerida para un archivo de exportación dentro del directorio base.
     */
    public Path suggestFile(Path baseDir) {
        Objects.requireNonNull(baseDir, "baseDir");
        String timestamp = LocalDateTime.now(clock).format(TIMESTAMP_FORMAT);
        return baseDir.resolve("resultado-" + timestamp + ".txt");
    }

    /**
     * Escribe el contenido en UTF-8 en {@code targetFile}, creando directorios padre si hace falta.
     *
     * @throws IllegalArgumentException si {@code content} es {@code null} o está en blanco
     * @throws IOException              si falla la creación del directorio o la escritura
     */
    public Path export(Path targetFile, String content) throws IOException {
        Objects.requireNonNull(targetFile, "targetFile");
        if (content == null || content.isBlank()) {
            throw new IllegalArgumentException("No hay resultado para exportar.");
        }
        Path parent = targetFile.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        return Files.writeString(targetFile, content, StandardCharsets.UTF_8);
    }
}

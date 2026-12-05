package org.example.export;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ResultExporterTest {

    @Test
    void sugiereNombreConTimestampDeterministico(@TempDir Path tempDir) {
        Clock fixedClock = Clock.fixed(Instant.parse("2026-12-04T21:30:45Z"), ZoneOffset.UTC);
        ResultExporter exporter = new ResultExporter(fixedClock);

        Path suggested = exporter.suggestFile(tempDir);

        assertEquals(tempDir.resolve("resultado-20261204-213045.txt"), suggested);
    }

    @Test
    void exportaEnUtf8YCreaDirectoriosPadre(@TempDir Path tempDir) throws Exception {
        ResultExporter exporter = new ResultExporter();
        Path target = tempDir.resolve("sub/exports/salida.txt");
        String content = "Código generado: ñandú — ¡listo!";

        Path written = exporter.export(target, content);

        assertEquals(target, written);
        assertTrue(Files.exists(target));
        assertEquals(content, Files.readString(target, StandardCharsets.UTF_8));
    }

    @Test
    void rechazaContenidoVacioONull(@TempDir Path tempDir) {
        ResultExporter exporter = new ResultExporter();
        Path target = tempDir.resolve("salida.txt");

        assertThrows(IllegalArgumentException.class, () -> exporter.export(target, null));
        assertThrows(IllegalArgumentException.class, () -> exporter.export(target, "   "));
    }
}

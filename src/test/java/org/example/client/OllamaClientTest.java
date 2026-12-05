package org.example.client;

import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;
import org.example.config.Config;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OllamaClientTest {

    private HttpServer server;

    private Config configFor(int port) throws Exception {
        String props = "ollama.url=http://localhost:" + port + "/api/generate\n"
                + "ollama.model=llama3.2:3b\n"
                + "ollama.timeout.seconds=5\n";
        return Config.load(new ByteArrayInputStream(props.getBytes(StandardCharsets.UTF_8)));
    }

    private HttpServer startServer(HttpHandler handler) throws IOException {
        server = HttpServer.create(new InetSocketAddress(0), 0);
        server.createContext("/api/generate", handler);
        server.start();
        return server;
    }

    @AfterEach
    void stop() {
        if (server != null) {
            server.stop(0);
        }
    }

    @Test
    void statusNo2xxLanzaExcepcionConDetalle() throws Exception {
        startServer(exchange -> {
            byte[] body = "{\"error\":\"model not found\"}".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(404, body.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(body);
            }
        });

        Config config = configFor(server.getAddress().getPort());
        OllamaClient client = new OllamaClient(config);

        LlmClientException ex = assertThrows(LlmClientException.class,
                () -> client.generate("hola"));
        assertTrue(ex.getMessage().contains("404"));
        assertTrue(ex.getMessage().contains("model not found"));
    }

    @Test
    void respuestaVaciaLanzaExcepcion() throws Exception {
        startServer(exchange -> {
            byte[] body = "{\"response\":\"   \"}".getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, body.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(body);
            }
        });

        Config config = configFor(server.getAddress().getPort());
        OllamaClient client = new OllamaClient(config);

        assertThrows(LlmClientException.class, () -> client.generate("hola"));
    }

    @Test
    void bodyNoJsonLanzaExcepcion() throws Exception {
        startServer(exchange -> {
            byte[] body = "<html>proxy error</html>".getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, body.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(body);
            }
        });

        Config config = configFor(server.getAddress().getPort());
        OllamaClient client = new OllamaClient(config);

        LlmClientException ex = assertThrows(LlmClientException.class,
                () -> client.generate("hola"));
        assertTrue(ex.getMessage().contains("JSON"));
    }

    @Test
    void respuestaExitosaDevuelveTexto() throws Exception {
        startServer(exchange -> {
            byte[] body = "{\"response\":\"Hola mundo\"}".getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, body.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(body);
            }
        });

        Config config = configFor(server.getAddress().getPort());
        OllamaClient client = new OllamaClient(config);

        assertEquals("Hola mundo", client.generate("hola"));
    }

    @Test
    void promptVacioLanzaExcepcion() throws Exception {
        Config config = configFor(1234);
        OllamaClient client = new OllamaClient(config);
        assertThrows(LlmClientException.class, () -> client.generate("   "));
    }

    @Test
    void timeoutLanzaExcepcionYNoReintenta() throws Exception {
        AtomicInteger attempts = new AtomicInteger();
        startServer(exchange -> {
            attempts.incrementAndGet();
            try {
                Thread.sleep(3_000);
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            }
            byte[] body = "{\"response\":\"tarde\"}".getBytes(StandardCharsets.UTF_8);
            try {
                exchange.sendResponseHeaders(200, body.length);
                try (OutputStream os = exchange.getResponseBody()) {
                    os.write(body);
                }
            } catch (IOException ignored) {
            }
        });

        String props = "ollama.url=http://localhost:" + server.getAddress().getPort() + "/api/generate\n"
                + "ollama.model=llama3.2:3b\n"
                + "ollama.timeout.seconds=1\n";
        Config config = Config.load(new ByteArrayInputStream(props.getBytes(StandardCharsets.UTF_8)));
        OllamaClient client = new OllamaClient(config);

        LlmClientException ex = assertThrows(LlmClientException.class,
                () -> client.generate("hola"));
        assertTrue(ex.getMessage().toLowerCase().contains("no respondió")
                || ex.getMessage().toLowerCase().contains("timeout"));
        assertEquals(1, attempts.get(), "Un timeout no debe reintentarse");
    }

    @Test
    void streamingExitosoEntregaChunksYDevuelveTextoCompleto() throws Exception {
        String ndjson = "{\"response\":\"Hola \",\"done\":false}\n"
                + "{\"response\":\"mundo\",\"done\":false}\n"
                + "{\"response\":\"!\",\"done\":true}\n";
        startServer(exchange -> {
            byte[] body = ndjson.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, body.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(body);
            }
        });

        OllamaClient client = new OllamaClient(configFor(server.getAddress().getPort()));
        List<String> chunks = new ArrayList<>();

        String result = client.generateStreaming("hola", chunks::add);

        assertEquals("Hola mundo!", result);
        assertEquals(List.of("Hola ", "mundo", "!"), chunks);
    }

    @Test
    void streamingStatusNo2xxExtraeMensajeDeError() throws Exception {
        startServer(exchange -> {
            byte[] body = "{\"error\":\"model not found\"}".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(404, body.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(body);
            }
        });

        OllamaClient client = new OllamaClient(configFor(server.getAddress().getPort()));

        LlmClientException ex = assertThrows(LlmClientException.class,
                () -> client.generateStreaming("hola", chunk -> {}));
        assertTrue(ex.getMessage().contains("404"));
        assertTrue(ex.getMessage().contains("model not found"));
        assertFalse(ex.getMessage().contains("{\"error\""), "Debe extraer el mensaje y no volcar el JSON crudo");
    }

    @Test
    void streamingCortadoSinDoneLanzaExcepcion() throws Exception {
        String truncated = "{\"response\":\"Hola \",\"done\":false}\n";
        startServer(exchange -> {
            byte[] body = truncated.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, body.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(body);
            }
        });

        OllamaClient client = new OllamaClient(configFor(server.getAddress().getPort()));

        LlmClientException ex = assertThrows(LlmClientException.class,
                () -> client.generateStreaming("hola", chunk -> {}));
        assertTrue(ex.getMessage().toLowerCase().contains("cortó")
                || ex.getMessage().toLowerCase().contains("incomplet"));
    }

    @Test
    void streamingInterrumpidoAbortaLimpio() throws Exception {
        CountDownLatch firstChunkReceived = new CountDownLatch(1);
        CountDownLatch releaseServer = new CountDownLatch(1);
        startServer(exchange -> {
            exchange.sendResponseHeaders(200, 0);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write("{\"response\":\"Hola\",\"done\":false}\n".getBytes(StandardCharsets.UTF_8));
                os.flush();
                releaseServer.await(5, TimeUnit.SECONDS);
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            } catch (IOException ignored) {
            }
        });

        OllamaClient client = new OllamaClient(configFor(server.getAddress().getPort()));
        AtomicReference<Throwable> thrown = new AtomicReference<>();

        Thread worker = new Thread(() -> {
            try {
                client.generateStreaming("hola", chunk -> firstChunkReceived.countDown());
            } catch (Throwable t) {
                thrown.set(t);
            }
        });
        worker.start();

        assertTrue(firstChunkReceived.await(5, TimeUnit.SECONDS), "Debió llegar el primer chunk");
        worker.interrupt();
        worker.join(3_000);
        releaseServer.countDown();

        assertFalse(worker.isAlive(), "El hilo de streaming debió terminar tras la interrupción");
        assertNotNull(thrown.get());
        assertTrue(thrown.get() instanceof LlmClientException);
    }

    @Test
    void reintentaFallaTransitoriaDeConexionYRecupera() throws Exception {
        AtomicInteger attempts = new AtomicInteger();
        startServer(exchange -> {
            if (attempts.incrementAndGet() == 1) {
                // Cierra la conexión sin responder para simular falla transitoria de IO
                exchange.close();
                return;
            }
            byte[] body = "{\"response\":\"recuperado\"}".getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, body.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(body);
            }
        });

        OllamaClient client = new OllamaClient(configFor(server.getAddress().getPort()));

        assertEquals("recuperado", client.generate("hola"));
        assertEquals(2, attempts.get());
    }

    @Test
    void enviaSystemPromptModeloYTemperaturaEnJson() throws Exception {
        AtomicReference<String> receivedBody = new AtomicReference<>();
        startServer(exchange -> {
            receivedBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            byte[] body = "{\"response\":\"ok\"}".getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, body.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(body);
            }
        });

        try (OllamaClient client = new OllamaClient(configFor(server.getAddress().getPort()))) {
            LlmRequest request = new LlmRequest("hola", "Eres un asistente.", "mistral:7b", 0.2);
            assertEquals("ok", client.generate(request));
            assertEquals("llama3.2:3b", client.defaultModel());
        }

        String json = receivedBody.get();
        assertTrue(json.contains("\"model\":\"mistral:7b\""));
        assertTrue(json.contains("\"prompt\":\"hola\""));
        assertTrue(json.contains("\"system\":\"Eres un asistente.\""));
        assertTrue(json.contains("\"temperature\":0.2"));
    }

    @Test
    void listModelsConsultaApiTagsYDevuelveNombres() throws Exception {
        server = HttpServer.create(new InetSocketAddress(0), 0);
        server.createContext("/api/tags", exchange -> {
            byte[] body = "{\"models\":[{\"name\":\"llama3.2:3b\"},{\"name\":\"qwen2.5-coder:7b\"},{\"name\":\"llama3.2:3b\"}]}"
                    .getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, body.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(body);
            }
        });
        server.start();

        try (OllamaClient client = new OllamaClient(configFor(server.getAddress().getPort()))) {
            assertEquals(List.of("llama3.2:3b", "qwen2.5-coder:7b"), client.listModels());
        }
    }

    @Test
    void listModelsFallaAnteErrorHttp() throws Exception {
        server = HttpServer.create(new InetSocketAddress(0), 0);
        server.createContext("/api/tags", exchange -> {
            byte[] body = "{\"error\":\"internal error\"}".getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(500, body.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(body);
            }
        });
        server.start();

        try (OllamaClient client = new OllamaClient(configFor(server.getAddress().getPort()))) {
            LlmClientException ex = assertThrows(LlmClientException.class, client::listModels);
            assertTrue(ex.getMessage().contains("500"));
        }
    }
}
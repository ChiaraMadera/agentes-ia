package org.example.agents;

import org.example.client.LlmClient;
import org.example.prompts.desarrollo.GeneratorCodePrompt;
import org.example.prompts.texto.TranslatorTextPrompt;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class AgentTest {

    private static LlmClient recordingClient(String expectedPromptContains, String response) {
        return prompt -> {
            if (!prompt.contains(expectedPromptContains)) {
                throw new AssertionError("El prompt no contiene: " + expectedPromptContains);
            }
            return response;
        };
    }

    @Test
    void generadorDelegaPromptYDevuelveRespuesta() {
        LlmClient client = recordingClient("Genera el codigo", "public class Foo {}");
        IAgent agent = new PromptAgent(client, GeneratorCodePrompt::build);

        assertEquals("public class Foo {}", agent.execute("haz una clase Foo"));
    }

    @Test
    void traductorDelegaPromptYDevuelveRespuesta() {
        LlmClient client = recordingClient("Traduce", "Hola mundo");
        IAgent agent = new PromptAgent(client, TranslatorTextPrompt::build);

        assertEquals("Hola mundo", agent.execute("Hello world"));
    }

    @Test
    void executeStreamingDelegaEnClienteYEntregaChunks() {
        LlmClient streamingClient = new LlmClient() {
            @Override
            public String generate(String prompt) {
                throw new AssertionError("No debía llamar a generate()");
            }

            @Override
            public String generateStreaming(String prompt, Consumer<String> onChunk) {
                if (!prompt.contains("Traduce")) {
                    throw new AssertionError("Prompt inesperado: " + prompt);
                }
                onChunk.accept("Hola ");
                onChunk.accept("mundo");
                return "Hola mundo";
            }
        };

        IAgent agent = new PromptAgent(streamingClient, TranslatorTextPrompt::build);
        List<String> chunks = new ArrayList<>();

        String result = agent.executeStreaming("Hello world", chunks::add);

        assertEquals("Hola mundo", result);
        assertEquals(List.of("Hola ", "mundo"), chunks);
    }

    @Test
    void agenteRechazaEntradaVaciaONull() {
        IAgent agent = new PromptAgent(prompt -> "ok", GeneratorCodePrompt::build);

        assertThrows(IllegalArgumentException.class, () -> agent.execute(null));
        assertThrows(IllegalArgumentException.class, () -> agent.execute("   "));
        assertThrows(IllegalArgumentException.class, () -> agent.executeStreaming(null, c -> {}));
        assertThrows(IllegalArgumentException.class, () -> agent.executeStreaming("  ", c -> {}));
    }

    @Test
    void agentePropagaFallaDelCliente() {
        LlmClient client = prompt -> { throw new RuntimeException("boom"); };
        IAgent agent = new PromptAgent(client, GeneratorCodePrompt::build);

        assertThrows(RuntimeException.class, () -> agent.execute("x"));
    }

    @Test
    void agenteRechazaDependenciasNull() {
        assertThrows(NullPointerException.class, () -> new PromptAgent(null, GeneratorCodePrompt::build));
        assertThrows(NullPointerException.class, () -> new PromptAgent(prompt -> "ok", null));
    }
}

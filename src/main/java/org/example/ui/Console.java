package org.example.ui;

import org.example.agents.AgentDefinition;
import org.example.agents.AgentRegistry;
import org.example.client.LlmClient;

import java.io.InputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Objects;
import java.util.Scanner;

/**
 * Alternativa por línea de comandos a {@link AgentUI}.
 *
 * <p>Usa el mismo {@link AgentRegistry} que la interfaz gráfica. Lee siempre
 * líneas completas y parsea el número, de modo que una entrada no numérica produce
 * un mensaje de error en lugar de una excepción.
 */
public class Console {

    private final LlmClient client;
    private final AgentRegistry registry;
    private final Scanner scanner;
    private final PrintStream out;

    public Console(LlmClient client) {
        this(client, AgentRegistry.defaultRegistry(), System.in, System.out);
    }

    public Console(LlmClient client, AgentRegistry registry) {
        this(client, registry, System.in, System.out);
    }

    /** Constructor que permite inyectar entrada y salida para pruebas. */
    public Console(LlmClient client, InputStream in, PrintStream out) {
        this(client, AgentRegistry.defaultRegistry(), in, out);
    }

    /** Constructor completo para inyectar cliente, registro, entrada y salida. */
    public Console(LlmClient client, AgentRegistry registry, InputStream in, PrintStream out) {
        this.client = Objects.requireNonNull(client, "client");
        this.registry = Objects.requireNonNull(registry, "registry");
        this.scanner = new Scanner(Objects.requireNonNull(in, "in"), StandardCharsets.UTF_8);
        this.out = Objects.requireNonNull(out, "out");
    }

    public void menu() {
        List<AgentDefinition> agents = registry.all();

        while (true) {
            printMenu(agents);

            String line = readLine();
            if (line == null) {
                return;
            }
            if (line.isEmpty()) {
                continue;
            }

            int option;
            try {
                option = Integer.parseInt(line);
            } catch (NumberFormatException e) {
                out.println("Error: debe ingresar un número válido.");
                continue;
            }

            if (option == 0) {
                out.println("Saliendo.....");
                return;
            }
            if (option < 1 || option > agents.size()) {
                out.println("Opción inválida, vuelva a intentar.");
                continue;
            }

            AgentDefinition selected = agents.get(option - 1);
            out.println(selected.inputLabel());

            String prompt = readLine();
            if (prompt == null) {
                return;
            }
            if (prompt.isEmpty()) {
                out.println("La entrada no puede estar vacía.");
                continue;
            }

            boolean[] printedChunk = {false};
            try {
                selected.create(client).executeStreaming(prompt, chunk -> {
                    printedChunk[0] = true;
                    out.print(chunk);
                    out.flush();
                });
                out.println();
            } catch (Exception e) {
                if (printedChunk[0]) {
                    out.println();
                }
                String message = e.getMessage() != null ? e.getMessage() : e.toString();
                out.println("Error: " + message);
            }
        }
    }

    private void printMenu(List<AgentDefinition> agents) {
        out.println("Seleccione una opción:");
        for (int i = 0; i < agents.size(); i++) {
            out.println((i + 1) + "- " + agents.get(i).displayName());
        }
        out.println("0- Salir");
    }

    /** Devuelve la línea sin espacios, o {@code null} si la entrada terminó. */
    private String readLine() {
        if (!scanner.hasNextLine()) {
            return null;
        }
        return scanner.nextLine().trim();
    }
}

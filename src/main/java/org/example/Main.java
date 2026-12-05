package org.example;

import com.formdev.flatlaf.FlatLightLaf;
import org.example.agents.AgentRegistry;
import org.example.client.LlmClient;
import org.example.client.OllamaClient;
import org.example.config.Config;
import org.example.config.ConfigException;
import org.example.export.ResultExporter;
import org.example.ui.AgentUI;
import org.example.ui.Console;

import javax.swing.*;

/**
 * Punto de entrada y raíz de composición: arma la configuración y el cliente una sola
 * vez y los inyecta en la interfaz elegida.
 *
 * <p>Uso: sin argumentos abre la ventana; con {@code --console} usa la interfaz de texto.
 */
public class Main {

    private static final String CONSOLE_FLAG = "--console";

    public static void main(String[] args) {
        boolean consoleMode = args.length > 0 && CONSOLE_FLAG.equalsIgnoreCase(args[0]);

        final Config config;
        try {
            config = Config.load();
        } catch (ConfigException e) {
            if (consoleMode) {
                System.err.println("Configuración inválida: " + e.getMessage());
                System.exit(1);
                return;
            }
            SwingUtilities.invokeLater(() -> {
                installLookAndFeel();
                JOptionPane.showMessageDialog(null,
                        "Configuración inválida: " + e.getMessage(),
                        "Error de configuración",
                        JOptionPane.ERROR_MESSAGE);
                System.exit(1);
            });
            return;
        }

        AgentRegistry registry = AgentRegistry.defaultRegistry();

        if (consoleMode) {
            try (OllamaClient client = new OllamaClient(config)) {
                new Console(client, registry).menu();
            }
            return;
        }

        LlmClient client = new OllamaClient(config);
        ResultExporter exporter = new ResultExporter();
        SwingUtilities.invokeLater(() -> {
            installLookAndFeel();
            new AgentUI(client, registry, exporter).setVisible(true);
        });
    }

    private static void installLookAndFeel() {
        if (!FlatLightLaf.setup()) {
            try {
                UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
            } catch (Exception ignored) {
                // Se usa el L&F por defecto.
            }
        }
    }
}

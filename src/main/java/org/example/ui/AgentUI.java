package org.example.ui;

import org.example.agents.AgentDefinition;
import org.example.agents.AgentRegistry;
import org.example.client.LlmClient;
import org.example.export.ResultExporter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.swing.*;
import java.awt.*;
import java.awt.datatransfer.StringSelection;
import java.awt.event.ActionEvent;
import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ExecutionException;

/**
 * Ventana principal: selección de agente, entrada, resultado y estado de progreso.
 *
 * <p>El cliente del LLM, el registro de agentes y el exportador se reciben por
 * constructor. La ventana no arma sus propias dependencias ni se muestra a sí misma:
 * eso queda a cargo del punto de entrada.
 */
public class AgentUI extends JFrame {

    private static final Logger LOGGER = LoggerFactory.getLogger(AgentUI.class);
    private static final Path DEFAULT_EXPORTS_DIR = Path.of("exports");

    private final LlmClient client;
    private final ResultExporter exporter;

    private final JComboBox<AgentDefinition> agentComboBox;
    private final JComboBox<String> modelComboBox;
    private final JLabel inputLabel;
    private final JTextArea inputArea;
    private final JTextArea outputArea;
    private final JButton executeButton;
    private final JButton cancelButton;
    private final JButton copyButton;
    private final JButton exportButton;
    private final JButton clearButton;
    private final JProgressBar progressBar;

    private SwingWorker<String, String> currentWorker;

    public AgentUI(LlmClient client) {
        this(client, AgentRegistry.defaultRegistry(), new ResultExporter());
    }

    public AgentUI(LlmClient client, AgentRegistry registry, ResultExporter exporter) {
        this.client = Objects.requireNonNull(client, "client");
        Objects.requireNonNull(registry, "registry");
        this.exporter = Objects.requireNonNull(exporter, "exporter");

        setTitle("Agentes IA - Agentes Inteligentes");
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setSize(700, 600);
        setLocationRelativeTo(null);
        setLayout(new BorderLayout(10, 10));
        ((JPanel) getContentPane()).setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));

        // Panel superior: selección de agente y modelo
        JPanel topPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 10));
        topPanel.add(new JLabel("Agente:"));
        agentComboBox = new JComboBox<>(registry.all().toArray(AgentDefinition[]::new));
        agentComboBox.setRenderer(new DefaultListCellRenderer() {
            @Override
            public Component getListCellRendererComponent(
                    JList<?> list, Object value, int index, boolean isSelected, boolean cellHasFocus) {
                super.getListCellRendererComponent(list, value, index, isSelected, cellHasFocus);
                if (value instanceof AgentDefinition definition) {
                    setText(definition.displayName());
                }
                return this;
            }
        });
        agentComboBox.addActionListener(e -> updateInputLabel());
        topPanel.add(agentComboBox);

        topPanel.add(new JLabel("Modelo:"));
        modelComboBox = new JComboBox<>();
        String defaultModel = client.defaultModel();
        if (defaultModel != null && !defaultModel.isBlank()) {
            modelComboBox.addItem(defaultModel);
            modelComboBox.setSelectedItem(defaultModel);
        }
        topPanel.add(modelComboBox);
        add(topPanel, BorderLayout.NORTH);

        // Panel central: input y output
        JPanel centerPanel = new JPanel(new GridBagLayout());
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.fill = GridBagConstraints.BOTH;
        gbc.insets = new Insets(5, 10, 5, 10);

        // Label de input
        AgentDefinition initialAgent = (AgentDefinition) agentComboBox.getSelectedItem();
        inputLabel = new JLabel(initialAgent != null ? initialAgent.inputLabel() : "");
        gbc.gridx = 0;
        gbc.gridy = 0;
        gbc.weightx = 1.0;
        gbc.weighty = 0.0;
        centerPanel.add(inputLabel, gbc);

        // Área de input
        inputArea = new JTextArea(5, 40);
        inputArea.setLineWrap(true);
        inputArea.setWrapStyleWord(true);
        JScrollPane inputScroll = new JScrollPane(inputArea);
        inputScroll.setBorder(BorderFactory.createTitledBorder("Entrada"));

        // Área de output
        outputArea = new JTextArea(8, 40);
        outputArea.setLineWrap(true);
        outputArea.setWrapStyleWord(true);
        outputArea.setEditable(false);
        outputArea.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        JScrollPane outputScroll = new JScrollPane(outputArea);
        outputScroll.setBorder(BorderFactory.createTitledBorder("Resultado"));

        // Split redimensionable entre entrada y resultado
        JSplitPane splitPane = new JSplitPane(JSplitPane.VERTICAL_SPLIT, inputScroll, outputScroll);
        splitPane.setResizeWeight(0.4);
        splitPane.setOneTouchExpandable(true);
        gbc.gridy = 1;
        gbc.weighty = 1.0;
        centerPanel.add(splitPane, gbc);

        // Barra de progreso (oculta por defecto)
        progressBar = new JProgressBar();
        progressBar.setIndeterminate(true);
        progressBar.setString("Procesando...");
        progressBar.setStringPainted(true);
        progressBar.setVisible(false);
        gbc.gridy = 2;
        gbc.weighty = 0.0;
        centerPanel.add(progressBar, gbc);

        // Botones
        JPanel buttonPanel = new JPanel(new BorderLayout(10, 5));

        JPanel primaryPanel = new JPanel(new FlowLayout(FlowLayout.CENTER, 10, 5));
        executeButton = new JButton("Ejecutar");
        executeButton.setMnemonic('E');
        executeButton.addActionListener(e -> executeAgent());
        cancelButton = new JButton("Cancelar");
        cancelButton.setMnemonic('C');
        cancelButton.setEnabled(false);
        cancelButton.addActionListener(e -> cancelExecution());
        primaryPanel.add(executeButton);
        primaryPanel.add(cancelButton);

        JPanel secondaryPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 5));
        copyButton = new JButton("Copiar");
        copyButton.setMnemonic('P');
        copyButton.setEnabled(false);
        copyButton.addActionListener(e -> copyResult());
        exportButton = new JButton("Exportar");
        exportButton.setMnemonic('X');
        exportButton.setEnabled(false);
        exportButton.addActionListener(e -> exportResult());
        clearButton = new JButton("Limpiar");
        clearButton.setMnemonic('L');
        clearButton.addActionListener(e -> clearFields());
        secondaryPanel.add(copyButton);
        secondaryPanel.add(exportButton);
        secondaryPanel.add(clearButton);

        buttonPanel.add(primaryPanel, BorderLayout.CENTER);
        buttonPanel.add(secondaryPanel, BorderLayout.EAST);
        gbc.gridy = 3;
        gbc.weighty = 0.0;
        centerPanel.add(buttonPanel, gbc);

        add(centerPanel, BorderLayout.CENTER);

        // Botón por defecto + atajo Ctrl+Enter para ejecutar
        getRootPane().setDefaultButton(executeButton);
        InputMap inputMap = inputArea.getInputMap(JComponent.WHEN_FOCUSED);
        ActionMap actionMap = inputArea.getActionMap();
        inputMap.put(KeyStroke.getKeyStroke("control ENTER"), "execute");
        actionMap.put("execute", new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                executeAgent();
            }
        });

        // Panel inferior: autoría
        JPanel bottomPanel = new JPanel(new FlowLayout(FlowLayout.CENTER, 0, 5));
        JLabel authorLabel = new JLabel("Desarrollado por Chiara Madera");
        authorLabel.setFont(new Font("Arial", Font.ITALIC, 11));
        authorLabel.setForeground(Color.GRAY);
        bottomPanel.add(authorLabel);
        add(bottomPanel, BorderLayout.SOUTH);

        loadAvailableModels();
    }

    private void loadAvailableModels() {
        new SwingWorker<List<String>, Void>() {
            @Override
            protected List<String> doInBackground() {
                return client.listModels();
            }

            @Override
            protected void done() {
                try {
                    List<String> models = get();
                    if (models == null || models.isEmpty()) {
                        return;
                    }
                    String previous = (String) modelComboBox.getSelectedItem();
                    modelComboBox.removeAllItems();
                    for (String model : models) {
                        modelComboBox.addItem(model);
                    }
                    if (previous != null && models.contains(previous)) {
                        modelComboBox.setSelectedItem(previous);
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException e) {
                    LOGGER.debug("No se pudieron consultar los modelos disponibles en Ollama", e.getCause());
                }
            }
        }.execute();
    }

    private void updateInputLabel() {
        AgentDefinition selected = (AgentDefinition) agentComboBox.getSelectedItem();
        if (selected != null) {
            inputLabel.setText(selected.inputLabel());
        }
        inputArea.requestFocusInWindow();
    }

    private void executeAgent() {
        if (currentWorker != null && !currentWorker.isDone()) {
            return;
        }

        AgentDefinition selected = (AgentDefinition) agentComboBox.getSelectedItem();
        if (selected == null) {
            JOptionPane.showMessageDialog(this,
                    "Seleccione un agente.",
                    "Error",
                    JOptionPane.WARNING_MESSAGE);
            return;
        }

        String input = inputArea.getText().trim();
        if (input.isEmpty()) {
            JOptionPane.showMessageDialog(this,
                    "El campo de entrada no puede estar vacío.",
                    "Error",
                    JOptionPane.WARNING_MESSAGE);
            return;
        }

        String selectedModel = (String) modelComboBox.getSelectedItem();

        executeButton.setEnabled(false);
        cancelButton.setEnabled(true);
        copyButton.setEnabled(false);
        exportButton.setEnabled(false);
        clearButton.setEnabled(false);
        agentComboBox.setEnabled(false);
        modelComboBox.setEnabled(false);
        progressBar.setVisible(true);
        outputArea.setText("");

        currentWorker = new SwingWorker<>() {
            @Override
            protected String doInBackground() {
                return selected.create(client).executeStreaming(input, selectedModel, chunk -> {
                    if (!isCancelled()) {
                        publish(chunk);
                    }
                });
            }

            @Override
            protected void process(List<String> chunks) {
                if (isCancelled()) {
                    return;
                }
                for (String chunk : chunks) {
                    outputArea.append(chunk);
                }
            }

            @Override
            protected void done() {
                boolean succeeded = false;
                try {
                    if (isCancelled()) {
                        outputArea.setText("Operación cancelada.");
                        return;
                    }
                    String result = get();
                    if (result != null && !result.isEmpty() && outputArea.getText().isEmpty()) {
                        outputArea.setText(result);
                    }
                    succeeded = !outputArea.getText().isBlank();
                } catch (CancellationException e) {
                    outputArea.setText("Operación cancelada.");
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    outputArea.setText("Operación cancelada.");
                } catch (ExecutionException e) {
                    showExecutionError(e);
                } finally {
                    executeButton.setEnabled(true);
                    cancelButton.setEnabled(false);
                    clearButton.setEnabled(true);
                    copyButton.setEnabled(succeeded);
                    exportButton.setEnabled(succeeded);
                    agentComboBox.setEnabled(true);
                    modelComboBox.setEnabled(true);
                    progressBar.setVisible(false);
                    currentWorker = null;
                }
            }
        };

        currentWorker.execute();
    }

    private void cancelExecution() {
        if (currentWorker != null && !currentWorker.isDone()) {
            currentWorker.cancel(true);
        }
    }

    /**
     * Muestra la causa real del fallo en vez del envoltorio {@link ExecutionException}
     * que agrega {@link SwingWorker#get()}.
     */
    private void showExecutionError(ExecutionException e) {
        Throwable cause = e.getCause() != null ? e.getCause() : e;
        String message = cause.getMessage() != null ? cause.getMessage() : cause.toString();

        LOGGER.error("Error al ejecutar el agente", cause);
        outputArea.setText("Error: " + message);
        JOptionPane.showMessageDialog(this,
                message,
                "Error al ejecutar el agente",
                JOptionPane.ERROR_MESSAGE);
    }

    private void exportResult() {
        String text = outputArea.getText();
        if (text.isBlank()) {
            JOptionPane.showMessageDialog(this,
                    "No hay resultado para exportar.",
                    "Exportar",
                    JOptionPane.WARNING_MESSAGE);
            return;
        }

        File exportsDir = DEFAULT_EXPORTS_DIR.toFile();
        File suggested = exporter.suggestFile(DEFAULT_EXPORTS_DIR).toFile();

        JFileChooser chooser = new JFileChooser(exportsDir.exists() ? exportsDir : new File("."));
        chooser.setSelectedFile(suggested);
        if (chooser.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) {
            return;
        }

        Path target = chooser.getSelectedFile().toPath();
        try {
            exporter.export(target, text);
            JOptionPane.showMessageDialog(this,
                    "Archivo exportado exitosamente.",
                    "Exportar",
                    JOptionPane.INFORMATION_MESSAGE);
        } catch (IOException | IllegalArgumentException e) {
            LOGGER.error("Error al exportar el resultado", e);
            JOptionPane.showMessageDialog(this,
                    "No se pudo exportar el archivo: " + e.getMessage(),
                    "Error al exportar",
                    JOptionPane.ERROR_MESSAGE);
        }
    }

    private void copyResult() {
        String text = outputArea.getText();
        if (text.isBlank()) {
            return;
        }
        Toolkit.getDefaultToolkit()
                .getSystemClipboard()
                .setContents(new StringSelection(text), null);
    }

    private void clearFields() {
        if (currentWorker != null && !currentWorker.isDone()) {
            return;
        }
        inputArea.setText("");
        outputArea.setText("");
        progressBar.setVisible(false);
        copyButton.setEnabled(false);
        exportButton.setEnabled(false);
        inputArea.requestFocusInWindow();
    }
}

package org.example.prompts.desarrollo;

public final class GeneratorCodePrompt {

    public static final String SYSTEM_PROMPT = """
            Eres un programador.
            Genera el código solicitado por el usuario.
            No incluyas explicaciones ni sugerencias.
            """.strip();

    private GeneratorCodePrompt() {
    }

    public static String build(String text) {
        return SYSTEM_PROMPT + "\n\n" + text + "\n";
    }
}

package org.example.prompts.texto;

public final class TranslatorTextPrompt {

    public static final String SYSTEM_PROMPT = "Traduce el siguiente texto al castellano.";

    private TranslatorTextPrompt() {
    }

    public static String build(String text) {
        return SYSTEM_PROMPT + "\n\n" + text + "\n";
    }
}

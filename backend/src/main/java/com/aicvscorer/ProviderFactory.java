package com.aicvscorer;

import java.util.Locale;

final class ProviderFactory {
    private ProviderFactory() {
    }

    static ChatProvider fromEnvironment() {
        String provider = environment("AI_PROVIDER", "ollama").toLowerCase(Locale.ROOT);
        return switch (provider) {
            case "ollama" -> new OllamaClient(
                    environment("OLLAMA_BASE_URL", "http://localhost:11434"),
                    environment("LLM_MODEL", environment("OLLAMA_MODEL", "qwen2.5:3b")));
            case "openai-compatible" -> new OpenAiCompatibleProvider(
                    requiredEnvironment("LLM_BASE_URL"),
                    requiredEnvironment("LLM_API_KEY"),
                    requiredEnvironment("LLM_MODEL"),
                    Boolean.parseBoolean(environment("LLM_JSON_MODE", "true")));
            default -> throw new IllegalArgumentException(
                    "Unsupported AI_PROVIDER '" + provider + "'. Use ollama or openai-compatible.");
        };
    }

    static String environment(String name, String defaultValue) {
        String value = System.getenv(name);
        return value == null || value.isBlank() ? defaultValue : value.trim();
    }

    private static String requiredEnvironment(String name) {
        String value = System.getenv(name);
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Required environment variable is missing: " + name);
        }
        return value.trim();
    }
}

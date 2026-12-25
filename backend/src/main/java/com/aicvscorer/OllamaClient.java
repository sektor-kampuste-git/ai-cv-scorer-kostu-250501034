package com.aicvscorer;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;

final class OllamaClient implements ChatProvider {
    private final String baseUrl;
    private final String model;
    private final HttpClient httpClient;

    OllamaClient(String baseUrl, String model) {
        this.baseUrl = trimTrailingSlash(baseUrl);
        this.model = model;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .build();
    }

    @Override
    public String providerName() {
        return "ollama";
    }

    @Override
    public String modelName() {
        return model;
    }

    @Override
    public Completion complete(String systemPrompt, String userPrompt) throws IOException, InterruptedException {
        Map<String, Object> request = Map.of(
                "model", model,
                "stream", false,
                "format", responseSchema(),
                "options", Map.of("temperature", 0.1, "num_predict", 1800),
                "messages", List.of(
                        Map.of("role", "system", "content", systemPrompt),
                        Map.of("role", "user", "content", userPrompt)));
        Map<String, Object> response = post("/api/chat", request);
        Object rawMessage = response.get("message");
        if (!(rawMessage instanceof Map<?, ?> message)
                || !(message.get("content") instanceof String content)
                || content.isBlank()) {
            throw new IOException("Ollama returned an empty chat response");
        }
        long inputTokens = numberOrEstimate(response.get("prompt_eval_count"), systemPrompt.length() + userPrompt.length());
        long outputTokens = numberOrEstimate(response.get("eval_count"), content.length());
        boolean estimated = !(response.get("prompt_eval_count") instanceof Number)
                || !(response.get("eval_count") instanceof Number);
        return new Completion(content.trim(), inputTokens, outputTokens, estimated);
    }

    private static Map<String, Object> responseSchema() throws IOException {
        Path schemaPath = Path.of("data", "schemas", "analysis-output.schema.json");
        try {
            return Json.parseObject(Files.readString(schemaPath, StandardCharsets.UTF_8));
        } catch (IllegalArgumentException exception) {
            throw new IOException("The local analysis output schema is invalid: " + schemaPath, exception);
        }
    }

    private Map<String, Object> post(String endpoint, Map<String, Object> body)
            throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(URI.create(baseUrl + endpoint))
                .timeout(Duration.ofMinutes(3))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(Json.stringify(body)))
                .build();
        HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            throw new IOException("Ollama returned HTTP " + response.statusCode() + ": " + response.body());
        }
        try {
            return Json.parseObject(response.body());
        } catch (IllegalArgumentException exception) {
            throw new IOException("Ollama returned invalid JSON", exception);
        }
    }

    private static long numberOrEstimate(Object value, int characters) {
        return value instanceof Number number ? number.longValue() : Math.max(1, (characters + 3L) / 4L);
    }

    private static String trimTrailingSlash(String value) {
        String result = value.trim();
        while (result.endsWith("/")) {
            result = result.substring(0, result.length() - 1);
        }
        return result;
    }
}

package com.aicvscorer;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

final class OpenAiCompatibleProvider implements ChatProvider {
    private final String baseUrl;
    private final String apiKey;
    private final String model;
    private final boolean jsonMode;
    private final HttpClient httpClient;

    OpenAiCompatibleProvider(String baseUrl, String apiKey, String model, boolean jsonMode) {
        this.baseUrl = trimTrailingSlash(baseUrl);
        this.apiKey = apiKey;
        this.model = model;
        this.jsonMode = jsonMode;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .build();
    }

    @Override
    public String providerName() {
        return "openai-compatible";
    }

    @Override
    public String modelName() {
        return model;
    }

    @Override
    public Completion complete(String systemPrompt, String userPrompt) throws IOException, InterruptedException {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", model);
        body.put("temperature", 0.1);
        body.put("max_tokens", 1800);
        body.put("messages", List.of(
                Map.of("role", "system", "content", systemPrompt),
                Map.of("role", "user", "content", userPrompt)));
        if (jsonMode) {
            body.put("response_format", Map.of("type", "json_object"));
        }

        HttpRequest request = HttpRequest.newBuilder(URI.create(chatEndpoint()))
                .timeout(Duration.ofMinutes(3))
                .header("Content-Type", "application/json")
                .header("Authorization", "Bearer " + apiKey)
                .POST(HttpRequest.BodyPublishers.ofString(Json.stringify(body)))
                .build();
        HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            throw new IOException("AI provider returned HTTP " + response.statusCode()
                    + ". Check provider settings and quota; response body omitted to avoid exposing sensitive data.");
        }
        try {
            Map<String, Object> parsed = Json.parseObject(response.body());
            Object rawChoices = parsed.get("choices");
            if (!(rawChoices instanceof List<?> choices) || choices.isEmpty()
                    || !(choices.get(0) instanceof Map<?, ?> choice)
                    || !(choice.get("message") instanceof Map<?, ?> message)) {
                throw new IOException("AI provider returned an unexpected response shape");
            }
            Object content = message.get("content");
            String responseText = null;
            if (content instanceof String text && !text.isBlank()) {
                responseText = text.trim();
            } else if (content instanceof List<?> contentParts) {
                List<String> textParts = new ArrayList<>();
                for (Object part : contentParts) {
                    if (part instanceof Map<?, ?> map && map.get("text") instanceof String text) {
                        textParts.add(text);
                    }
                }
                String combined = String.join("\n", textParts).trim();
                if (!combined.isEmpty()) {
                    responseText = combined;
                }
            }
            if (responseText == null) {
                throw new IOException("AI provider returned no text content");
            }
            Object rawUsage = parsed.get("usage");
            Map<?, ?> usage = rawUsage instanceof Map<?, ?> map ? map : Map.of();
            long inputTokens = numberOrEstimate(usage.get("prompt_tokens"), systemPrompt.length() + userPrompt.length());
            long outputTokens = numberOrEstimate(usage.get("completion_tokens"), responseText.length());
            boolean estimated = !(usage.get("prompt_tokens") instanceof Number)
                    || !(usage.get("completion_tokens") instanceof Number);
            return new Completion(responseText, inputTokens, outputTokens, estimated);
        } catch (IllegalArgumentException exception) {
            throw new IOException("AI provider returned invalid JSON", exception);
        }
    }

    private String chatEndpoint() {
        return baseUrl.endsWith("/chat/completions") ? baseUrl : baseUrl + "/chat/completions";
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

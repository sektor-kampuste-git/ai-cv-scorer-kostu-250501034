package com.aicvscorer;

import java.io.IOException;

interface ChatProvider {
    String providerName();

    String modelName();

    Completion complete(String systemPrompt, String userPrompt) throws IOException, InterruptedException;

    record Completion(String text, long inputTokens, long outputTokens, boolean usageEstimated) {
    }
}

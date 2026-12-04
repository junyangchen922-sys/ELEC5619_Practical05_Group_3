package com.elec5619.tripplanner.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Shared credentials for provider selection and feature availability. */
@Component
public final class LlmProviderSettings {

    private final String claudeApiKey;
    private final String geminiApiKey;

    public LlmProviderSettings(@Value("${llm.claude.api-key:}") String claudeApiKey,
                               @Value("${llm.gemini.api-key:}") String geminiApiKey,
                               @Value("${llm.api.key:}") String legacyGeminiApiKey) {
        this.claudeApiKey = normalized(claudeApiKey);
        String explicitGeminiKey = normalized(geminiApiKey);
        this.geminiApiKey = explicitGeminiKey.isEmpty()
                ? normalized(legacyGeminiApiKey) : explicitGeminiKey;
    }

    public String claudeApiKey() {
        return claudeApiKey;
    }

    public String geminiApiKey() {
        return geminiApiKey;
    }

    public boolean isConfigured() {
        return !claudeApiKey.isEmpty() || !geminiApiKey.isEmpty();
    }

    private static String normalized(String value) {
        return value == null ? "" : value.strip();
    }
}

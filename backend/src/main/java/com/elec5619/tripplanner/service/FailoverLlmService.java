package com.elec5619.tripplanner.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.util.Map;

/**
 * The one LlmService the drafting, review and recommendation code receives.
 *
 * With a Claude key configured, Claude answers and Gemini stands behind it:
 * when Claude is down, overloaded, unreachable, or refuses the account --
 * which is how the shared course credit running out will show -- the same
 * request goes to Gemini once. Without a Claude key, Gemini answers alone,
 * exactly as before Claude was added.
 *
 * A rate limit, a refusal and a truncated or empty answer are not moved to
 * Gemini. Those say something about the request or the load on it, and a
 * second provider would only hide that behind a different answer.
 */
@Service
public class FailoverLlmService implements LlmService {

    private static final Logger log = LoggerFactory.getLogger(FailoverLlmService.class);

    private final LlmService claude;
    private final LlmService gemini;
    private final boolean geminiConfigured;

    @Autowired
    public FailoverLlmService(RestClient llmRestClient,
                              LlmProviderSettings settings,
                              @Value("${llm.claude.model}") String claudeModel,
                              @Value("${llm.claude.base-url:}") String claudeBaseUrl,
                              @Value("${llm.base-url}") String geminiBaseUrl,
                              @Value("${llm.model}") String geminiModel,
                              @Value("${llm.fallback-model:}") String geminiFallbackModel) {
        this(settings.claudeApiKey().isEmpty() ? null
                        : new ClaudeLlmService(ClaudeLlmService.client(settings.claudeApiKey(), claudeBaseUrl), claudeModel),
                new GeminiLlmService(llmRestClient, geminiBaseUrl, geminiModel, geminiFallbackModel, settings.geminiApiKey()),
                !settings.geminiApiKey().isEmpty());
        if (!settings.isConfigured()) {
            log.info("LLM provider: not configured");
        } else {
            log.info("LLM provider: {}{}", settings.claudeApiKey().isEmpty() ? "Gemini " + geminiModel : "Claude " + claudeModel,
                    !settings.claudeApiKey().isEmpty() && geminiConfigured ? ", Gemini " + geminiModel + " as backup" : "");
        }
    }

    /** @param claude null when no Claude key is configured */
    FailoverLlmService(LlmService claude, LlmService gemini, boolean geminiConfigured) {
        this.claude = claude;
        this.gemini = gemini;
        this.geminiConfigured = geminiConfigured;
    }

    @Override
    public String generateJson(String systemInstruction, String prompt,
                               Map<String, Object> responseSchema, Integer thinkingBudget) {
        if (claude == null) {
            return gemini.generateJson(systemInstruction, prompt, responseSchema, thinkingBudget);
        }
        try {
            return claude.generateJson(systemInstruction, prompt, responseSchema, thinkingBudget);
        } catch (ClaudeLlmService.Unavailable ex) {
            if (!geminiConfigured) {
                throw ex;
            }
            log.warn("Claude was unavailable ({}); answering from Gemini", ex.getMessage());
            return gemini.generateJson(systemInstruction, prompt, responseSchema, thinkingBudget);
        }
    }
}

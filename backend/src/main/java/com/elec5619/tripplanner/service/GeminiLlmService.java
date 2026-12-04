package com.elec5619.tripplanner.service;

import com.elec5619.tripplanner.dto.external.GeminiResponse;
import com.elec5619.tripplanner.exception.ExternalServiceException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

import java.net.URI;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Gemini-backed LlmService (INFRA-13).
 *
 * Follows the INFRA-6 calling pattern: the client comes from RestClientConfig,
 * the key from configuration, the payload through a dto/external record, and
 * every provider failure leaves as ExternalServiceException so that callers
 * have one type to catch when deciding how to degrade (NFR-4).
 *
 * The key travels in the x-goog-api-key header rather than the query parameter
 * the provider also accepts, so that it cannot reach an access log, an
 * exception message or anywhere else a URL is recorded (NFR-3).
 *
 * Not a bean of its own: FailoverLlmService builds it, as the only provider
 * when no Claude key is configured and as Claude's backup when one is.
 */
public class GeminiLlmService implements LlmService {

    private static final Logger log = LoggerFactory.getLogger(GeminiLlmService.class);

    private static final String SERVICE_NAME = "Gemini LLM";

    /**
     * This budget covers the model's reasoning as well as its answer, and the
     * reasoning is the larger and far more variable half: a four-day draft
     * measured 553 tokens of itinerary against 2838 of thinking, and thinking
     * grows with the number of places the draft has to choose between.
     * Counting the answer alone suggests a tenth of this is enough, and a draft
     * grounded in forty places then truncates.
     *
     * Set well clear of that rather than close to it. Nothing is charged for
     * headroom that goes unused, whereas reaching the ceiling costs a whole
     * generation: a truncated response is reported as unusable rather than
     * salvaged, since half an itinerary is the "cannot be interpreted as an
     * itinerary" case in UC-D1 E2. The provider's own ceiling is 65536.
     */
    private static final int MAX_OUTPUT_TOKENS = 32768;

    private final RestClient restClient;
    private final String baseUrl;
    private final String model;
    private final String fallbackModel;
    private final String apiKey;

    public GeminiLlmService(RestClient llmRestClient, String baseUrl, String model,
                            String fallbackModel, String apiKey) {
        this.restClient = llmRestClient;
        this.baseUrl = baseUrl;
        this.model = model;
        this.fallbackModel = fallbackModel;
        this.apiKey = apiKey;
    }

    @Override
    public String generateJson(String systemInstruction, String prompt,
                               Map<String, Object> responseSchema, Integer thinkingBudget) {
        if (apiKey == null || apiKey.isBlank()) {
            // Distinguished from a provider outage so the operator sees the
            // real cause in the log, while the member still sees the one
            // message UC-D1 E1 specifies.
            throw new ExternalServiceException(SERVICE_NAME,
                    "No LLM API key is configured", null);
        }

        Map<String, Object> generationConfig = new LinkedHashMap<>();
        generationConfig.put("responseMimeType", "application/json");
        generationConfig.put("responseSchema", responseSchema);
        generationConfig.put("maxOutputTokens", MAX_OUTPUT_TOKENS);
        if (thinkingBudget != null) {
            // Note that the provider stops reporting thoughtsTokenCount once a
            // budget is set, so a capped call cannot be used to measure how
            // much reasoning it would otherwise have done.
            generationConfig.put("thinkingConfig", Map.of("thinkingBudget", thinkingBudget));
        }

        Map<String, Object> body = Map.of(
                "systemInstruction", Map.of("parts", List.of(Map.of("text", systemInstruction))),
                "contents", List.of(Map.of(
                        "role", "user",
                        "parts", List.of(Map.of("text", prompt)))),
                "generationConfig", generationConfig);

        GeminiResponse response;
        try {
            response = call(model, body);
        } catch (HttpClientErrorException.TooManyRequests ex) {
            // Preserve the rate limit for the caller. An immediate fallback
            // can mask it with a different error and adds another paid request.
            log.warn("Model {} was rate limited; no immediate fallback attempted", model);
            throw new ExternalServiceException(SERVICE_NAME, "LLM request failed", ex);
        } catch (HttpServerErrorException | ResourceAccessException ex) {
            // A server or transport failure may recover on a different model.
            if (!hasFallback()) {
                throw new ExternalServiceException(SERVICE_NAME, "LLM request failed", ex);
            }
            log.warn("Model {} was unavailable ({}); retrying on {}",
                    model, ex.getClass().getSimpleName(), fallbackModel);
            try {
                response = call(fallbackModel, body);
            } catch (Exception fallbackFailure) {
                throw new ExternalServiceException(SERVICE_NAME,
                        "LLM request failed", fallbackFailure);
            }
        } catch (Exception ex) {
            boolean timeout = false;
            Throwable cause = ex;
            for (int depth = 0; cause != null && depth < 12; depth++) {
                if (cause instanceof java.net.SocketTimeoutException
                        || cause instanceof java.net.http.HttpTimeoutException) {
                    timeout = true;
                    break;
                }
                cause = cause.getCause();
            }
            if (!timeout || !hasFallback()) {
                throw new ExternalServiceException(SERVICE_NAME, "LLM request failed", ex);
            }
            log.warn("Model {} timed out inside {}; retrying on {}",
                    model, ex.getClass().getSimpleName(), fallbackModel);
            try {
                response = call(fallbackModel, body);
            } catch (Exception fallbackFailure) {
                throw new ExternalServiceException(SERVICE_NAME,
                        "LLM request failed", fallbackFailure);
            }
        }

        return firstText(response);
    }

    private boolean hasFallback() {
        return fallbackModel != null && !fallbackModel.isBlank() && !fallbackModel.equals(model);
    }

    private GeminiResponse call(String targetModel, Map<String, Object> body) {
        URI uri = URI.create(baseUrl + "/models/" + targetModel + ":generateContent");
        return restClient.post()
                .uri(uri)
                .header("x-goog-api-key", apiKey)
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .body(GeminiResponse.class);
    }

    /**
     * Every shape below arrives as HTTP 200, so none of them would be caught by
     * the transport handling above; each is a response that cannot be read as
     * an itinerary.
     */
    private String firstText(GeminiResponse response) {
        if (response == null) {
            throw new ExternalServiceException(SERVICE_NAME, "LLM returned no response", null);
        }
        if (response.promptFeedback() != null && response.promptFeedback().blockReason() != null) {
            log.warn("LLM declined the request: {}", response.promptFeedback().blockReason());
            throw new ExternalServiceException(SERVICE_NAME, "LLM declined the request", null);
        }
        if (response.candidates() == null || response.candidates().isEmpty()) {
            throw new ExternalServiceException(SERVICE_NAME, "LLM returned no candidates", null);
        }

        GeminiResponse.Candidate candidate = response.candidates().get(0);
        String finishReason = candidate.finishReason();
        if (finishReason != null && !"STOP".equals(finishReason)) {
            // MAX_TOKENS, SAFETY and RECITATION all leave the JSON incomplete.
            log.warn("LLM stopped early: {}", finishReason);
            throw new ExternalServiceException(SERVICE_NAME,
                    "LLM response was incomplete (" + finishReason + ")", null);
        }
        if (candidate.content() == null || candidate.content().parts() == null
                || candidate.content().parts().isEmpty()) {
            throw new ExternalServiceException(SERVICE_NAME, "LLM returned an empty answer", null);
        }

        String text = candidate.content().parts().get(0).text();
        if (text == null || text.isBlank()) {
            throw new ExternalServiceException(SERVICE_NAME, "LLM returned an empty answer", null);
        }
        return text;
    }
}

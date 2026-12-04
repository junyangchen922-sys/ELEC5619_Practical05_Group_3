package com.elec5619.tripplanner.service;

import com.anthropic.client.AnthropicClient;
import com.anthropic.client.okhttp.AnthropicOkHttpClient;
import com.anthropic.core.JsonValue;
import com.anthropic.errors.AnthropicIoException;
import com.anthropic.errors.AnthropicServiceException;
import com.anthropic.errors.RateLimitException;
import com.anthropic.models.messages.JsonOutputFormat;
import com.anthropic.models.messages.Message;
import com.anthropic.models.messages.MessageCreateParams;
import com.anthropic.models.messages.OutputConfig;
import com.anthropic.models.messages.StopReason;
import com.anthropic.models.messages.TextBlock;
import com.elec5619.tripplanner.exception.ExternalServiceException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Claude-backed LlmService (INFRA-13).
 *
 * Not a bean of its own: FailoverLlmService builds it when a Claude key is
 * configured and puts Gemini behind it, so that there is still exactly one
 * LlmService for callers to receive.
 *
 * Every provider failure leaves as ExternalServiceException, as with Gemini.
 * The failures another provider could recover from -- an outage, an overload,
 * a network failure, or the shared credit running out -- leave as the
 * Unavailable subclass so that FailoverLlmService can tell them apart from the
 * ones it should not hide.
 */
public class ClaudeLlmService implements LlmService {

    private static final Logger log = LoggerFactory.getLogger(ClaudeLlmService.class);

    private static final String SERVICE_NAME = "Claude LLM";

    /**
     * As with Gemini, this ceiling covers the model's reasoning as well as its
     * answer. It is lower than Gemini's because effort, not this number, is
     * what bounds the reasoning here, and because a non-streaming request with
     * a much larger ceiling is one the SDK expects to run past any sensible
     * timeout. A six-day draft answers in a few thousand tokens.
     */
    private static final long MAX_OUTPUT_TOKENS = 16000;

    /**
     * Matches the 60 seconds the Gemini client is built with, which is what
     * the frontend's own wait is sized against.
     */
    private static final Duration TIMEOUT = Duration.ofSeconds(60);

    /**
     * Constraints the provider does not enforce in a response schema and
     * rejects the schema over. They are moved into the field's description
     * instead, where the model still reads them; every caller already checks
     * counts and ranges itself, because a schema never guaranteed meaning.
     */
    private static final Set<String> UNSUPPORTED = Set.of(
            "minimum", "maximum", "exclusiveMinimum", "exclusiveMaximum", "multipleOf",
            "minLength", "maxLength", "maxItems", "minItems");

    private final AnthropicClient client;
    private final String model;

    public ClaudeLlmService(AnthropicClient client, String model) {
        this.client = client;
        this.model = model;
    }

    /**
     * Retries are off: the SDK would otherwise retry a rate limit or an
     * overload twice on its own, each attempt paid for from a budget the whole
     * group shares, before FailoverLlmService could move the request to Gemini.
     *
     * @param baseUrl blank for Anthropic's own; OpenRouter's for the course key
     */
    public static AnthropicClient client(String apiKey, String baseUrl) {
        AnthropicOkHttpClient.Builder builder = AnthropicOkHttpClient.builder()
                .apiKey(apiKey)
                .maxRetries(0)
                .timeout(TIMEOUT);
        if (baseUrl != null && !baseUrl.isBlank()) {
            builder.baseUrl(baseUrl);
        }
        return builder.build();
    }

    /**
     * The thinking budget does not carry over: current Claude models reject a
     * token budget and take an effort level instead. A caller that asked for a
     * cap (the review) gets low effort, which is what it wanted the cap for --
     * a bounded wait. Every other caller gets high, the nearest thing to the
     * uncapped reasoning drafting had on Gemini: at medium, Haiku answered two
     * of five live drafts with a single empty day before the trip began, and
     * at high it answered none of the next four that way.
     */
    @Override
    public String generateJson(String systemInstruction, String prompt,
                               Map<String, Object> responseSchema, Integer thinkingBudget) {
        OutputConfig outputConfig = OutputConfig.builder()
                .effort(thinkingBudget == null ? OutputConfig.Effort.HIGH : OutputConfig.Effort.LOW)
                .format(JsonOutputFormat.builder()
                        .schema(JsonOutputFormat.Schema.builder()
                                .putAllAdditionalProperties(toJson(strictSchema(responseSchema)))
                                .build())
                        .build())
                .build();

        MessageCreateParams params = MessageCreateParams.builder()
                .model(model)
                .maxTokens(MAX_OUTPUT_TOKENS)
                .system(systemInstruction)
                .addUserMessage(prompt)
                .outputConfig(outputConfig)
                .build();

        Message response;
        try {
            response = client.messages().create(params);
        } catch (RateLimitException ex) {
            // Preserved for the caller rather than moved to Gemini, for the
            // same reason Gemini does not retry its own rate limit.
            log.warn("Model {} was rate limited", model);
            throw new ExternalServiceException(SERVICE_NAME, "LLM request failed", ex);
        } catch (AnthropicServiceException ex) {
            log.warn("Model {} answered HTTP {}", model, ex.statusCode());
            throw new Unavailable("LLM request failed (HTTP " + ex.statusCode() + ")", ex);
        } catch (AnthropicIoException ex) {
            log.warn("Model {} could not be reached: {}", model, ex.getClass().getSimpleName());
            throw new Unavailable("LLM request failed", ex);
        } catch (RuntimeException ex) {
            throw new ExternalServiceException(SERVICE_NAME, "LLM request failed", ex);
        }

        return firstText(response);
    }

    /**
     * The shapes below all arrive as HTTP 200 and none is an answer, so they
     * fail the request without being moved to another provider, exactly as
     * GeminiLlmService treats their equivalents.
     */
    private String firstText(Message response) {
        StopReason stopReason = response.stopReason().orElse(null);
        if (StopReason.REFUSAL.equals(stopReason)) {
            log.warn("LLM declined the request");
            throw new ExternalServiceException(SERVICE_NAME, "LLM declined the request", null);
        }
        if (stopReason != null && !StopReason.END_TURN.equals(stopReason)) {
            // MAX_TOKENS above all: the JSON is cut off part way through.
            log.warn("LLM stopped early: {}", stopReason);
            throw new ExternalServiceException(SERVICE_NAME,
                    "LLM response was incomplete (" + stopReason + ")", null);
        }
        return response.content().stream()
                .flatMap(block -> block.text().stream())
                .map(TextBlock::text)
                .filter(text -> text != null && !text.isBlank())
                .findFirst()
                .orElseThrow(() -> new ExternalServiceException(SERVICE_NAME,
                        "LLM returned an empty answer", null));
    }

    /**
     * The callers' schemas were written for Gemini, which accepts upper-case
     * type names, leaves extra properties unconstrained, and enforces array
     * lengths. The provider here requires lower-case types and
     * additionalProperties set to false on every object, and refuses the
     * length and range constraints. Converting here keeps the callers'
     * schemas unchanged whichever provider answers.
     */
    public static Map<String, Object> strictSchema(Map<String, Object> schema) {
        Map<String, Object> out = new LinkedHashMap<>();
        List<String> moved = new ArrayList<>();
        for (Map.Entry<String, Object> entry : schema.entrySet()) {
            String key = entry.getKey();
            Object value = entry.getValue();
            if ("minItems".equals(key) && value instanceof Number n && n.intValue() <= 1) {
                out.put(key, value); // the one array constraint the provider accepts
            } else if (UNSUPPORTED.contains(key)) {
                moved.add(key + " " + value);
            } else if ("type".equals(key) && value instanceof String type) {
                out.put(key, type.toLowerCase(Locale.ROOT));
            } else if ("properties".equals(key) && value instanceof Map<?, ?> fields) {
                // Keys here are field names, not keywords: a field called
                // "type" or "maximum" passes through as a field.
                Map<String, Object> converted = new LinkedHashMap<>();
                fields.forEach((name, field) -> converted.put((String) name, subschema(field)));
                out.put(key, converted);
            } else if ("items".equals(key)) {
                out.put(key, subschema(value));
            } else if (("anyOf".equals(key) || "allOf".equals(key)) && value instanceof List<?> options) {
                out.put(key, options.stream().map(ClaudeLlmService::subschema).toList());
            } else {
                out.put(key, value);
            }
        }
        if ("object".equals(out.get("type"))) {
            out.put("additionalProperties", false);
        }
        if (!moved.isEmpty()) {
            Object description = out.get("description");
            out.put("description", (description == null ? "" : description + " ")
                    + "(" + String.join(", ", moved) + ")");
        }
        return out;
    }

    @SuppressWarnings("unchecked")
    private static Object subschema(Object value) {
        return value instanceof Map<?, ?> map ? strictSchema((Map<String, Object>) map) : value;
    }

    private static Map<String, JsonValue> toJson(Map<String, Object> schema) {
        Map<String, JsonValue> out = new LinkedHashMap<>();
        schema.forEach((key, value) -> out.put(key, JsonValue.from(value)));
        return out;
    }

    /**
     * A failure another provider might not share: the provider is down,
     * overloaded or unreachable, or refused the key or the account (which is
     * how an exhausted credit balance arrives).
     */
    public static class Unavailable extends ExternalServiceException {
        public Unavailable(String message, Throwable cause) {
            super(SERVICE_NAME, message, cause);
        }
    }
}

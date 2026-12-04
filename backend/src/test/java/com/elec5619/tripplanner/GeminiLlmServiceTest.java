package com.elec5619.tripplanner;

import com.elec5619.tripplanner.exception.ExternalServiceException;
import com.elec5619.tripplanner.service.GeminiLlmService;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.ExpectedCount.never;
import static org.springframework.test.web.client.ExpectedCount.once;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.anything;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;
import static org.springframework.http.HttpMethod.POST;

/**
 * UC-D1 E1 and E2.
 *
 * Every case below other than the outage arrives as HTTP 200, so none of them
 * would be caught by treating transport errors alone as failure — which is the
 * reason they are worth asserting.
 */
class GeminiLlmServiceTest {

    private static final String BASE = "https://llm.test/v1beta";
    private static final String URL = BASE + "/models/test-model:generateContent";

    private static final Map<String, Object> SCHEMA =
            Map.of("type", "object", "properties", Map.of("days", Map.of("type", "array")));

    /** No fallback configured, so each case below is a single attempt. */
    private static GeminiLlmService service(RestClient.Builder builder, String key) {
        return new GeminiLlmService(builder.build(), BASE, "test-model", "", key);
    }

    private static GeminiLlmService withFallback(RestClient.Builder builder) {
        return new GeminiLlmService(builder.build(), BASE, "test-model", "backup-model", "secret-key");
    }

    private static String answer(String text, String finishReason) {
        return """
                {"candidates":[{"finishReason":"%s","content":{"role":"model",
                  "parts":[{"text":"%s"}]}}]}
                """.formatted(finishReason, text);
    }

    @Test
    void sendsTheKeyAsAHeaderAndReturnsTheAnswer() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();

        server.expect(once(), requestTo(URL))
                .andExpect(method(POST))
                // NFR-3: never a query parameter, so the key cannot reach a log.
                .andExpect(header("x-goog-api-key", "secret-key"))
                .andExpect(jsonPath("$.generationConfig.responseMimeType").value("application/json"))
                .andExpect(jsonPath("$.systemInstruction.parts[0].text").value("be a planner"))
                .andExpect(jsonPath("$.contents[0].parts[0].text").value("plan Tokyo"))
                .andRespond(withSuccess(answer("{\\\"days\\\":[]}", "STOP"),
                        MediaType.APPLICATION_JSON));

        assertThat(service(builder, "secret-key")
                .generateJson("be a planner", "plan Tokyo", SCHEMA))
                .isEqualTo("{\"days\":[]}");
        server.verify();
    }

    @Test
    void aMissingKeyFailsBeforeAnythingIsSent() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(never(), anything());

        assertThatThrownBy(() -> service(builder, "  ")
                .generateJson("be a planner", "plan Tokyo", SCHEMA))
                .isInstanceOf(ExternalServiceException.class)
                .hasMessage("No LLM API key is configured");
        server.verify();
    }

    @Test
    void anOutageIsReportedAsAServiceFailure() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(once(), requestTo(URL)).andRespond(withServerError());

        assertThatThrownBy(() -> service(builder, "secret-key")
                .generateJson("be a planner", "plan Tokyo", SCHEMA))
                .isInstanceOf(ExternalServiceException.class)
                .hasMessage("LLM request failed");
        server.verify();
    }

    @Test
    void aTruncatedAnswerIsRejectedRatherThanParsedAsAnItinerary() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();

        // Hitting the token ceiling still returns 200, with JSON that stops
        // mid-object. Salvaging it would put half a day in the preview.
        server.expect(once(), requestTo(URL))
                .andRespond(withSuccess(answer("{\\\"days\\\":[{\\\"date\\\"", "MAX_TOKENS"),
                        MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> service(builder, "secret-key")
                .generateJson("be a planner", "plan Tokyo", SCHEMA))
                .isInstanceOf(ExternalServiceException.class)
                .hasMessageContaining("MAX_TOKENS");
        server.verify();
    }

    @Test
    void aDeclinedPromptIsReportedRatherThanTreatedAsAnEmptyItinerary() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();

        server.expect(once(), requestTo(URL))
                .andRespond(withSuccess("{\"promptFeedback\":{\"blockReason\":\"SAFETY\"}}",
                        MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> service(builder, "secret-key")
                .generateJson("be a planner", "plan Tokyo", SCHEMA))
                .isInstanceOf(ExternalServiceException.class)
                .hasMessage("LLM declined the request");
        server.verify();
    }

    @Test
    void anAnswerWithNoCandidatesIsReported() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();

        server.expect(once(), requestTo(URL))
                .andRespond(withSuccess("{\"candidates\":[]}", MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> service(builder, "secret-key")
                .generateJson("be a planner", "plan Tokyo", SCHEMA))
                .isInstanceOf(ExternalServiceException.class)
                .hasMessage("LLM returned no candidates");
        server.verify();
    }

    @Test
    void unknownProviderFieldsDoNotBreakParsing() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();

        // The provider adds fields over time; the pattern requires that a new
        // one not turn a good answer into a failure.
        server.expect(once(), requestTo(URL))
                .andRespond(withSuccess("""
                        {"modelVersion":"test-model","usageMetadata":{"totalTokenCount":42},
                         "candidates":[{"finishReason":"STOP","safetyRatings":[],
                           "content":{"role":"model","parts":[{"text":"{}"}]}}]}
                        """, MediaType.APPLICATION_JSON));

        assertThat(service(builder, "secret-key")
                .generateJson("be a planner", "plan Tokyo", SCHEMA)).isEqualTo("{}");
        server.verify();
    }

    @Test
    void anUnavailableModelIsRetriedOnTheFallback() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();

        // The free tier serves only part of the model line and answers 503 for
        // the rest, so this is the ordinary failure rather than a rare one.
        server.expect(once(), requestTo(URL))
                .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));
        server.expect(once(), requestTo(BASE + "/models/backup-model:generateContent"))
                .andRespond(withSuccess(answer("{}", "STOP"), MediaType.APPLICATION_JSON));

        assertThat(withFallback(builder).generateJson("be a planner", "plan Tokyo", SCHEMA))
                .isEqualTo("{}");
        server.verify();
    }

    @Test
    void aRateLimitIsPreservedWithoutCallingTheFallback() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();

        server.expect(once(), requestTo(URL))
                .andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS)
                        .header("Retry-After", "30"));

        assertThatThrownBy(() -> withFallback(builder)
                .generateJson("be a planner", "plan Tokyo", SCHEMA))
                .isInstanceOf(ExternalServiceException.class)
                .hasCauseInstanceOf(org.springframework.web.client.HttpClientErrorException.TooManyRequests.class)
                .satisfies(error -> {
                    var cause = (org.springframework.web.client.HttpClientErrorException) error.getCause();
                    assertThat(cause.getResponseHeaders().getFirst("Retry-After")).isEqualTo("30");
                });
        // Any fallback request is unexpected and makes this test fail.
        server.verify();
    }

    @Test
    void bothModelsFailingIsReportedAsOneServiceFailure() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();

        server.expect(once(), requestTo(URL))
                .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));
        server.expect(once(), requestTo(BASE + "/models/backup-model:generateContent"))
                .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));

        assertThatThrownBy(() -> withFallback(builder)
                .generateJson("be a planner", "plan Tokyo", SCHEMA))
                .isInstanceOf(ExternalServiceException.class)
                .hasMessage("LLM request failed");
        server.verify();
    }

    @Test
    void aDeclinedPromptIsNotRetriedOnTheFallback() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();

        // A second model would decline the same prompt, so retrying only makes
        // the member wait twice as long for the same answer.
        server.expect(once(), requestTo(URL))
                .andRespond(withSuccess("{\"promptFeedback\":{\"blockReason\":\"SAFETY\"}}",
                        MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> withFallback(builder)
                .generateJson("be a planner", "plan Tokyo", SCHEMA))
                .isInstanceOf(ExternalServiceException.class)
                .hasMessage("LLM declined the request");
        server.verify();
    }

    @Test
    void aTruncatedAnswerIsNotRetriedOnTheFallback() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();

        server.expect(once(), requestTo(URL))
                .andRespond(withSuccess(answer("{\\\"days\\\":[", "MAX_TOKENS"),
                        MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> withFallback(builder)
                .generateJson("be a planner", "plan Tokyo", SCHEMA))
                .isInstanceOf(ExternalServiceException.class)
                .hasMessageContaining("MAX_TOKENS");
        server.verify();
    }

    @Test
    void theSchemaIsSentSoTheProviderConstrainsGeneration() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();

        server.expect(once(), requestTo(URL))
                .andExpect(jsonPath("$.generationConfig.responseSchema.type").value("object"))
                .andExpect(jsonPath("$.generationConfig.maxOutputTokens").exists())
                .andRespond(withSuccess(answer("{}", "STOP"), MediaType.APPLICATION_JSON));

        assertThat(service(builder, "secret-key")
                .generateJson("be a planner", "plan Tokyo", SCHEMA)).isEqualTo("{}");
        server.verify();
    }

    @Test
    void thinkingBudgetIsPerCallAndPreservedOnFallback() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo(URL))
                .andExpect(jsonPath("$.generationConfig.thinkingConfig.thinkingBudget").value(2048))
                .andExpect(jsonPath("$.generationConfig.thinkingConfig.thinkingLevel").doesNotExist())
                .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));
        server.expect(requestTo(BASE + "/models/backup-model:generateContent"))
                .andExpect(jsonPath("$.generationConfig.thinkingConfig.thinkingBudget").value(2048))
                .andRespond(withSuccess(answer("{}", "STOP"), MediaType.APPLICATION_JSON));
        server.expect(requestTo(URL))
                .andExpect(jsonPath("$.generationConfig.thinkingConfig").doesNotExist())
                .andRespond(withSuccess(answer("{}", "STOP"), MediaType.APPLICATION_JSON));
        var service = withFallback(builder);
        assertThat(service.generateJson("review", "trip", SCHEMA, 2048)).isEqualTo("{}");
        assertThat(service.generateJson("draft", "trip", SCHEMA)).isEqualTo("{}");
        server.verify();
    }

    @Test
    void wrappedJdkTimeoutRetriesOnFallback() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo(URL)).andRespond(request -> {
            throw new org.springframework.web.client.RestClientException("read failed",
                    new java.net.http.HttpTimeoutException("timed out"));
        });
        server.expect(requestTo(BASE + "/models/backup-model:generateContent"))
                .andRespond(withSuccess(answer("{}", "STOP"), MediaType.APPLICATION_JSON));
        assertThat(withFallback(builder).generateJson("draft", "trip", SCHEMA)).isEqualTo("{}");
        server.verify();
    }
}

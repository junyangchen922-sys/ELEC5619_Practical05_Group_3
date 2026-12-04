package com.elec5619.tripplanner.service;

import com.elec5619.tripplanner.exception.ExternalServiceException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The Claude half of INFRA-13, against a local stand-in for the provider, so
 * that no test spends the group's shared credit.
 *
 * Which failures leave as Unavailable is the point of most cases here: it is
 * what decides whether FailoverLlmService hands the request to Gemini.
 */
class ClaudeLlmServiceTest {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private static final Map<String, Object> SCHEMA =
            Map.of("type", "object", "required", List.of("days"),
                    "properties", Map.of("days", Map.of("type", "array", "items", Map.of("type", "string"))));

    private HttpServer server;
    private final List<JsonNode> requests = new ArrayList<>();
    private final List<String> keys = new ArrayList<>();
    private final AtomicInteger calls = new AtomicInteger();
    private int status;
    private String body;

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1/messages", exchange -> {
            calls.incrementAndGet();
            keys.add(exchange.getRequestHeaders().getFirst("x-api-key"));
            requests.add(JSON.readTree(exchange.getRequestBody()));
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        server.start();
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    private ClaudeLlmService service() {
        String base = "http://127.0.0.1:" + server.getAddress().getPort();
        return new ClaudeLlmService(ClaudeLlmService.client("secret-key", base), "test-model");
    }

    private void answer(String text, String stopReason) {
        status = 200;
        body = """
                {"id":"msg_1","type":"message","role":"assistant","model":"test-model",
                 "content":[{"type":"text","text":%s}],"stop_reason":"%s","stop_sequence":null,
                 "usage":{"input_tokens":10,"output_tokens":5}}
                """.formatted(JSON.valueToTree(text).toString(), stopReason);
    }

    private void error(int code, String type) {
        status = code;
        body = """
                {"type":"error","error":{"type":"%s","message":"stand-in"}}
                """.formatted(type);
    }

    @Test
    void sendsTheKeyTheModelAndAStrictSchemaAndReturnsTheAnswer() {
        answer("{\"days\":[]}", "end_turn");

        String result = service().generateJson("be brief", "plan a trip", SCHEMA);

        assertThat(result).isEqualTo("{\"days\":[]}");
        assertThat(keys).containsExactly("secret-key");
        JsonNode sent = requests.get(0);
        assertThat(sent.path("model").asString()).isEqualTo("test-model");
        assertThat(sent.path("system").toString()).contains("be brief");
        assertThat(sent.path("messages").toString()).contains("plan a trip");
        JsonNode schema = sent.path("output_config").path("format").path("schema");
        assertThat(sent.path("output_config").path("format").path("type").asString()).isEqualTo("json_schema");
        assertThat(schema.path("additionalProperties").asBoolean(true)).isFalse();
        assertThat(sent.path("output_config").path("effort").asString()).isEqualTo("high");
    }

    @Test
    void aThinkingBudgetBecomesLowEffort() {
        answer("{\"days\":[]}", "end_turn");

        service().generateJson("s", "p", SCHEMA, 2048);

        assertThat(requests.get(0).path("output_config").path("effort").asString()).isEqualTo("low");
        assertThat(requests.get(0).has("thinking")).isFalse();
    }

    @Test
    void anOutageIsUnavailableSoGeminiCanTakeOver() {
        error(529, "overloaded_error");

        assertThatThrownBy(() -> service().generateJson("s", "p", SCHEMA))
                .isInstanceOf(ClaudeLlmService.Unavailable.class);
        assertThat(calls.get()).as("the SDK must not retry on the group's credit").isEqualTo(1);
    }

    @Test
    void anExhaustedCreditIsUnavailableSoGeminiCanTakeOver() {
        error(402, "billing_error");

        assertThatThrownBy(() -> service().generateJson("s", "p", SCHEMA))
                .isInstanceOf(ClaudeLlmService.Unavailable.class);
    }

    @Test
    void aRateLimitIsReportedAndNotHandedOn() {
        error(429, "rate_limit_error");

        assertThatThrownBy(() -> service().generateJson("s", "p", SCHEMA))
                .isInstanceOf(ExternalServiceException.class)
                .isNotInstanceOf(ClaudeLlmService.Unavailable.class);
        assertThat(calls.get()).isEqualTo(1);
    }

    @Test
    void aTruncatedAnswerFailsWithoutBeingHandedOn() {
        answer("{\"days\":[", "max_tokens");

        assertThatThrownBy(() -> service().generateJson("s", "p", SCHEMA))
                .isInstanceOf(ExternalServiceException.class)
                .isNotInstanceOf(ClaudeLlmService.Unavailable.class)
                .hasMessageContaining("incomplete");
    }

    @Test
    void aRefusalFailsWithoutBeingHandedOn() {
        answer("", "refusal");

        assertThatThrownBy(() -> service().generateJson("s", "p", SCHEMA))
                .isInstanceOf(ExternalServiceException.class)
                .isNotInstanceOf(ClaudeLlmService.Unavailable.class)
                .hasMessageContaining("declined");
    }

    @Test
    void aGeminiStyleSchemaIsMadeStrict() {
        // The shape the recommendation and highlight callers send.
        Map<String, Object> gemini = Map.of("type", "OBJECT",
                "properties", Map.of(
                        "places", Map.of("type", "ARRAY", "minItems", 4, "maxItems", 8,
                                "items", Map.of("type", "OBJECT",
                                        "properties", Map.of("name", Map.of("type", "STRING"))),
                                "description", "highlights"),
                        "type", Map.of("type", "STRING", "enum", List.of("CITY", "REGION")),
                        "tags", Map.of("type", "ARRAY", "minItems", 1, "items", Map.of("type", "STRING"))),
                "required", List.of("places"));

        Map<String, Object> strict = ClaudeLlmService.strictSchema(gemini);
        JsonNode node = JSON.valueToTree(strict);

        assertThat(node.path("type").asString()).isEqualTo("object");
        assertThat(node.path("additionalProperties").asBoolean(true)).isFalse();
        JsonNode places = node.path("properties").path("places");
        assertThat(places.path("type").asString()).isEqualTo("array");
        assertThat(places.has("minItems")).isFalse();
        assertThat(places.has("maxItems")).isFalse();
        assertThat(places.path("description").asString()).contains("highlights").contains("minItems 4").contains("maxItems 8");
        assertThat(places.path("items").path("additionalProperties").asBoolean(true)).isFalse();
        assertThat(places.path("items").path("properties").path("name").path("type").asString()).isEqualTo("string");
        // A field named "type" is a field, not the keyword, and enum values keep their case.
        assertThat(node.path("properties").path("type").path("enum").toString()).isEqualTo("[\"CITY\",\"REGION\"]");
        assertThat(node.path("properties").path("tags").path("minItems").asInt()).isEqualTo(1);
    }
}

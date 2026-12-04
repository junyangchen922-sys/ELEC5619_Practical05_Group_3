package com.elec5619.tripplanner.service;

import com.elec5619.tripplanner.destination.CityFallbackService;
import com.elec5619.tripplanner.destination.DestinationIdentityService;
import com.elec5619.tripplanner.destination.DestinationRecommendationService;
import com.elec5619.tripplanner.destination.LlmDestinationRecommendationGateway;
import com.elec5619.tripplanner.exception.ExternalServiceException;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.env.SystemEnvironmentPropertySource;
import org.springframework.core.io.support.ResourcePropertySource;
import org.springframework.web.client.RestClient;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

/** Exercises Spring binding, recommendation availability and real adapter requests together. */
class LlmProviderConfigurationTest {

    private static final Map<String, Object> SCHEMA = Map.of("type", "object",
            "properties", Map.of("provider", Map.of("type", "string")),
            "required", List.of("provider"));
    private static final String CLAUDE_ANSWER = "{\"provider\":\"claude\"}";
    private static final String GEMINI_ANSWER = "{\"provider\":\"gemini\"}";

    private HttpServer server;
    private final List<String> claudeKeys = new CopyOnWriteArrayList<>();
    private final List<String> geminiKeys = new CopyOnWriteArrayList<>();
    private volatile int claudeStatus;

    @BeforeEach
    void startProviders() throws IOException {
        claudeStatus = 200;
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1/messages", exchange -> {
            claudeKeys.add(exchange.getRequestHeaders().getFirst("x-api-key"));
            if (claudeStatus == 200) {
                reply(exchange, 200, """
                        {"id":"msg_1","type":"message","role":"assistant","model":"claude-test",
                         "content":[{"type":"text","text":"{\\"provider\\":\\"claude\\"}"}],
                         "stop_reason":"end_turn","stop_sequence":null,
                         "usage":{"input_tokens":10,"output_tokens":5}}
                        """);
            } else {
                reply(exchange, claudeStatus,
                        "{\"type\":\"error\",\"error\":{\"type\":\"api_error\",\"message\":\"unavailable\"}}");
            }
        });
        server.createContext("/v1beta/models/gemini-test:generateContent", exchange -> {
            geminiKeys.add(exchange.getRequestHeaders().getFirst("x-goog-api-key"));
            reply(exchange, 200, """
                    {"candidates":[{"finishReason":"STOP","content":{"role":"model",
                     "parts":[{"text":"{\\"provider\\":\\"gemini\\"}"}]}}]}
                    """);
        });
        server.start();
    }

    @AfterEach
    void stopProviders() {
        if (server != null) server.stop(0);
    }

    private static void reply(HttpExchange exchange, int status, String body) throws IOException {
        exchange.getRequestBody().readAllBytes();
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, bytes.length);
        try (var response = exchange.getResponseBody()) {
            response.write(bytes);
        } finally {
            exchange.close();
        }
    }

    private ApplicationContextRunner runner(Map<String, Object> environment,
                                            String... localProperties) throws IOException {
        // Read the real default aliases; isolate all credentials from the machine running the test.
        var defaults = new ResourcePropertySource("classpath:application.properties");
        String base = "http://127.0.0.1:" + server.getAddress().getPort();
        return new ApplicationContextRunner()
                .withInitializer(context -> {
                    var sources = context.getEnvironment().getPropertySources();
                    sources.remove(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME);
                    sources.remove(StandardEnvironment.SYSTEM_PROPERTIES_PROPERTY_SOURCE_NAME);
                    sources.addLast(defaults);
                    sources.addLast(new SystemEnvironmentPropertySource("providerTestEnvironment", environment));
                })
                .withBean(LlmProviderSettings.class)
                .withBean("llmRestClient", RestClient.class, () -> RestClient.builder().build())
                .withBean(FailoverLlmService.class)
                .withBean(PlaceSearchService.class, () -> mock(PlaceSearchService.class))
                .withBean(CityFallbackService.class, () -> mock(CityFallbackService.class))
                .withBean(DestinationIdentityService.class, () -> mock(DestinationIdentityService.class))
                .withBean(LlmDestinationRecommendationGateway.class)
                .withBean(DestinationRecommendationService.class)
                .withPropertyValues(
                        "llm.claude.base-url=" + base,
                        "llm.claude.model=claude-test",
                        "llm.base-url=" + base + "/v1beta",
                        "llm.model=gemini-test",
                        "llm.fallback-model=")
                .withPropertyValues(localProperties);
    }

    private void expectGemini(Map<String, Object> environment, String expectedKey,
                              String... localProperties) throws IOException {
        runner(environment, localProperties).run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context.getBean(DestinationRecommendationService.class).status().available()).isTrue();
            assertThat(context.getBean(LlmService.class).generateJson("system", "prompt", SCHEMA))
                    .isEqualTo(GEMINI_ANSWER);
            assertThat(geminiKeys).containsExactly(expectedKey);
            assertThat(claudeKeys).isEmpty();
        });
    }

    @Test
    void aClaudePropertyAloneEnablesRecommendationsAndSuppliesTheClaudeRequest() throws IOException {
        runner(Map.of(), "llm.claude.api-key=claude-file-key").run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context.getBean(DestinationRecommendationService.class).status().available()).isTrue();
            assertThat(context.getBean(LlmService.class).generateJson("system", "prompt", SCHEMA))
                    .isEqualTo(CLAUDE_ANSWER);
            assertThat(claudeKeys).containsExactly("claude-file-key");
            assertThat(geminiKeys).isEmpty();
        });
    }

    @Test
    void aGeminiPropertyAloneEnablesRecommendationsAndSuppliesTheGeminiRequest() throws IOException {
        expectGemini(Map.of(), "gemini-file-key", "llm.gemini.api-key=gemini-file-key");
    }

    @Test
    void theLegacyPropertyStillSuppliesTheGeminiRequest() throws IOException {
        expectGemini(Map.of(), "legacy-key", "llm.api.key=legacy-key");
    }

    @Test
    void anExplicitGeminiKeyTakesPrecedenceOverTheLegacyProperty() throws IOException {
        expectGemini(Map.of(), "new-key", "llm.gemini.api-key=new-key", "llm.api.key=legacy-key");
    }

    @Test
    void aBlankGeminiPropertyStillAllowsTheLegacyKey() throws IOException {
        expectGemini(Map.of(), "legacy-key", "llm.gemini.api-key=   ", "llm.api.key=legacy-key");
    }

    @Test
    void theGeminiEnvironmentKeyWorksWithoutAClaudeVariable() throws IOException {
        expectGemini(Map.of("LLM_API_KEY", "gemini-env-key"), "gemini-env-key");
    }

    @Test
    void anEmptyClaudeEnvironmentVariableDoesNotDisableGeminiRecommendations() throws IOException {
        expectGemini(Map.of("ANTHROPIC_API_KEY", "", "LLM_API_KEY", "gemini-env-key"), "gemini-env-key");
    }

    @Test
    void aWhitespaceClaudeEnvironmentVariableDoesNotDisableGeminiRecommendations() throws IOException {
        expectGemini(Map.of("ANTHROPIC_API_KEY", "   ", "LLM_API_KEY", "gemini-env-key"), "gemini-env-key");
    }

    @Test
    void copyingTheLocalExampleDoesNotMaskEnvironmentCredentials() throws IOException {
        var example = new ResourcePropertySource("classpath:application-local.properties.example");
        runner(Map.of("ANTHROPIC_API_KEY", "claude-env-key", "LLM_API_KEY", "gemini-env-key"))
                .withInitializer(context -> context.getEnvironment().getPropertySources().addFirst(example))
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context.getBean(DestinationRecommendationService.class).status().available()).isTrue();
                    LlmService llm = context.getBean(LlmService.class);
                    assertThat(llm.generateJson("system", "prompt", SCHEMA)).isEqualTo(CLAUDE_ANSWER);

                    claudeStatus = 503;
                    assertThat(llm.generateJson("system", "prompt", SCHEMA)).isEqualTo(GEMINI_ANSWER);
                    assertThat(claudeKeys).containsExactly("claude-env-key", "claude-env-key");
                    assertThat(geminiKeys).containsExactly("gemini-env-key");
                });
    }

    @Test
    void claudeAnswersFirstAndTheLegacyGeminiKeyWorksAsItsBackup() throws IOException {
        runner(Map.of(), "llm.claude.api-key=claude-file-key", "llm.api.key=legacy-backup-key")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context.getBean(DestinationRecommendationService.class).status().available()).isTrue();
                    LlmService llm = context.getBean(LlmService.class);
                    assertThat(llm.generateJson("system", "prompt", SCHEMA)).isEqualTo(CLAUDE_ANSWER);
                    assertThat(geminiKeys).isEmpty();

                    claudeStatus = 503;
                    assertThat(llm.generateJson("system", "prompt", SCHEMA)).isEqualTo(GEMINI_ANSWER);
                    assertThat(claudeKeys).containsExactly("claude-file-key", "claude-file-key");
                    assertThat(geminiKeys).containsExactly("legacy-backup-key");
                });
    }

    @Test
    void aClaudeEnvironmentKeyIsNeverUsedAsAGeminiBackupKey() throws IOException {
        runner(Map.of("ANTHROPIC_API_KEY", "claude-env-key")).run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context.getBean(DestinationRecommendationService.class).status().available()).isTrue();
            assertThat(context.getBean(LlmService.class).generateJson("system", "prompt", SCHEMA))
                    .isEqualTo(CLAUDE_ANSWER);

            claudeStatus = 503;
            assertThatThrownBy(() -> context.getBean(LlmService.class).generateJson("system", "prompt", SCHEMA))
                    .isInstanceOf(ClaudeLlmService.Unavailable.class);
            assertThat(claudeKeys).containsExactly("claude-env-key", "claude-env-key");
            assertThat(geminiKeys).isEmpty();
        });
    }

    @Test
    void noKeysDisablesRecommendationsAndMakesNoProviderRequest() throws IOException {
        runner(Map.of()).run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context.getBean(DestinationRecommendationService.class).status().available()).isFalse();
            assertThatThrownBy(() -> context.getBean(LlmService.class).generateJson("system", "prompt", SCHEMA))
                    .isInstanceOf(ExternalServiceException.class)
                    .hasMessage("No LLM API key is configured");
            assertThat(claudeKeys).isEmpty();
            assertThat(geminiKeys).isEmpty();
        });
    }
}

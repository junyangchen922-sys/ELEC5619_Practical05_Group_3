package com.elec5619.tripplanner.service;

import com.anthropic.client.AnthropicClient;
import com.elec5619.tripplanner.destination.CityFallbackService;
import com.elec5619.tripplanner.destination.DestinationController;
import com.elec5619.tripplanner.destination.DestinationRecommendationService;
import com.elec5619.tripplanner.destination.LlmDestinationRecommendationGateway;
import com.elec5619.tripplanner.destination.PopularDestinationService;
import com.elec5619.tripplanner.exception.ExternalServiceException;
import com.elec5619.tripplanner.exception.GlobalExceptionHandler;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.client.HttpClientErrorException;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Exercises provider HTTP errors through the real recommendation HTTP response. */
class ClaudeRecommendationRateLimitTest {

    private static final String REQUEST = """
            {"departure":"Sydney","groupSize":2,"startDate":"2026-11-01",
             "endDate":"2026-11-04","budget":5000,"country":"Japan","currency":"AUD"}
            """;

    private final LlmService gemini = mock(LlmService.class);
    private final PlaceSearchService places = mock(PlaceSearchService.class);
    private final CityFallbackService fallback = mock(CityFallbackService.class);
    private final AtomicInteger providerCalls = new AtomicInteger();
    private HttpServer server;
    private AnthropicClient client;
    private int providerStatus;
    private String providerErrorType;

    @BeforeEach
    void startProvider() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1/messages", exchange -> {
            providerCalls.incrementAndGet();
            exchange.getRequestBody().readAllBytes();
            byte[] body = """
                    {"type":"error","error":{"type":"%s","message":"private-provider-detail"}}
                    """.formatted(providerErrorType).getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(providerStatus, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();
        client = ClaudeLlmService.client("test-claude-secret",
                "http://127.0.0.1:" + server.getAddress().getPort());
    }

    @AfterEach
    void stopProvider() {
        if (client != null) client.close();
        if (server != null) server.stop(0);
    }

    @Test
    void claudeRateLimitReachesTheApiAs429WithoutRetryingOrCallingGemini() throws Exception {
        providerStatus = 429;
        providerErrorType = "rate_limit_error";
        var llm = new FailoverLlmService(new ClaudeLlmService(client, "test-model"), gemini, true);

        MvcResult result = api(llm).perform(post("/api/destinations/recommendations")
                        .contentType(MediaType.APPLICATION_JSON).content(REQUEST))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value(
                        "The recommendation limit has been reached. Please try again later."))
                .andReturn();

        assertSanitised(result);
        assertThat(providerCalls).hasValue(1);
        verifyNoInteractions(gemini, places, fallback);
    }

    @Test
    void geminiRateLimitStillReachesTheApiAs429() throws Exception {
        var rateLimit = HttpClientErrorException.create(HttpStatus.TOO_MANY_REQUESTS,
                "private-provider-detail", new HttpHeaders(), new byte[0], StandardCharsets.UTF_8);
        when(gemini.generateJson(anyString(), anyString(), anyMap(), isNull()))
                .thenThrow(new ExternalServiceException("Gemini LLM", "LLM request failed", rateLimit));
        var llm = new FailoverLlmService(null, gemini, true);

        MvcResult result = api(llm).perform(post("/api/destinations/recommendations")
                        .contentType(MediaType.APPLICATION_JSON).content(REQUEST))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.message").value(
                        "The recommendation limit has been reached. Please try again later."))
                .andReturn();

        assertSanitised(result);
        verify(gemini).generateJson(anyString(), anyString(), anyMap(), isNull());
        assertThat(providerCalls).hasValue(0);
        verifyNoInteractions(places, fallback);
    }

    @Test
    void claudeOutageWithoutABackupStillReachesTheApiAs503() throws Exception {
        providerStatus = 503;
        providerErrorType = "api_error";
        var llm = new FailoverLlmService(new ClaudeLlmService(client, "test-model"), gemini, false);

        MvcResult result = api(llm).perform(post("/api/destinations/recommendations")
                        .contentType(MediaType.APPLICATION_JSON).content(REQUEST))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.message").value(
                        "The recommendation service is temporarily unavailable."))
                .andReturn();

        assertSanitised(result);
        assertThat(providerCalls).hasValue(1);
        verifyNoInteractions(gemini, places, fallback);
    }

    private MockMvc api(LlmService llm) {
        var settings = new LlmProviderSettings("test-claude-secret", "test-gemini-secret", "");
        var gateway = new LlmDestinationRecommendationGateway(llm, places, fallback, settings);
        var service = new DestinationRecommendationService(List.of(gateway));
        return MockMvcBuilders.standaloneSetup(
                        new DestinationController(mock(PopularDestinationService.class), service))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    private void assertSanitised(MvcResult result) throws Exception {
        assertThat(result.getResponse().getContentAsString())
                .doesNotContain("private-provider-detail", "test-claude-secret", "test-gemini-secret");
    }
}

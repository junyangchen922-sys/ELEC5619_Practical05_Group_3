package com.elec5619.tripplanner.config;

import org.springframework.beans.factory.annotation.Value;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import java.net.http.HttpClient;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import java.time.Duration;

/**
 * Shared configuration for outbound calls to third-party services.
 *
 * INFRA-6: every external call goes through a RestClient built here, so that
 * connect and read timeouts are applied consistently across Weather, Map and LLM.
 */
@Configuration
public class RestClientConfig {

    private static final Logger log = LoggerFactory.getLogger(RestClientConfig.class);

    // Opt-in transport comparison; keep the existing transport unless explicitly enabled.
    @Value("${LLM_HTTP_CLIENT:legacy}")
    private String llmHttpClient = "legacy";

    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(3);
    private static final Duration READ_TIMEOUT = Duration.ofSeconds(5);

    /**
     * Generation takes far longer than a lookup does. Five seconds is the right
     * ceiling for a geocode or a forecast, where a slow answer is worth less
     * than a fast failure; applying it to an LLM would time out every call.
     * NFR-1 already excludes UC-D1 and UC-R1 from the 500 ms budget for this
     * reason and defers to the timeout set here.
     */
    private static final Duration LLM_READ_TIMEOUT = Duration.ofSeconds(60);

    /** Homepage batches six cities; allow that request its own bounded budget. */
    @Bean
    public RestClient destinationDiscoveryRestClient() {
        var client = HttpClient.newBuilder().connectTimeout(CONNECT_TIMEOUT).build();
        var factory = new JdkClientHttpRequestFactory(client);
        factory.setReadTimeout(Duration.ofSeconds(12));
        return RestClient.builder().requestFactory(factory).build();
    }

    @Bean
    public RestClient externalServiceRestClient() {
        return build(READ_TIMEOUT);
    }

    /**
     * INFRA-13: the calling pattern is the same one INFRA-6 established, with
     * only the read timeout raised. Kept as a separate bean rather than a
     * per-request override so that the two budgets are declared in one place.
     */
    @Bean
    public RestClient llmRestClient() {
        if ("legacy".equalsIgnoreCase(llmHttpClient)) {
            log.info("LLM HTTP transport=legacy connectTimeoutSeconds=3 readTimeoutSeconds=60");
            return build(LLM_READ_TIMEOUT);
        }
        if (!"jdk".equalsIgnoreCase(llmHttpClient)) {
            throw new IllegalArgumentException("LLM_HTTP_CLIENT must be legacy or jdk");
        }
        HttpClient client = HttpClient.newBuilder()
                .connectTimeout(CONNECT_TIMEOUT)
                .version(HttpClient.Version.HTTP_1_1)
                .build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(client);
        factory.setReadTimeout(LLM_READ_TIMEOUT);
        log.info("LLM HTTP transport=jdk protocol=HTTP_1_1 connectTimeoutSeconds=3 readTimeoutSeconds=60");
        return RestClient.builder().requestFactory(factory).build();
    }

    /** Photon can exceed the general lookup budget; weather and LLM keep their own limits. */
    @Bean
    public RestClient placeSearchRestClient() {
        return build(Duration.ofSeconds(15));
    }

    /** One bounded batch for real POIs when Photon is unavailable. */
    @Bean
    public RestClient overpassRestClient() {
        return build(Duration.ofSeconds(25));
    }

    private RestClient build(Duration readTimeout) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout((int) CONNECT_TIMEOUT.toMillis());
        factory.setReadTimeout((int) readTimeout.toMillis());

        return RestClient.builder()
                .requestFactory(factory)
                .build();
    }
}

package com.elec5619.tripplanner;

import com.elec5619.tripplanner.destination.DestinationIdentityService;
import com.elec5619.tripplanner.service.WeatherService;
import com.elec5619.tripplanner.dto.WeatherStatus;
import com.elec5619.tripplanner.destination.DestinationLocation;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cache.CacheManager;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.time.LocalDate;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

/**
 * AC-W3: a forecast that is still valid is reused rather than re-requested.
 *
 * Caching is applied by a Spring proxy, so this needs the application context —
 * a directly constructed WeatherService would bypass @Cacheable entirely. The
 * outbound RestClient is replaced with one bound to MockRestServiceServer, which
 * expects exactly one request however many times the service is called.
 */
@SpringBootTest
@Import(WeatherCachingIntegrationTest.StubbedProviderConfig.class)
@ActiveProfiles("test")
class WeatherCachingIntegrationTest {

    private static final DestinationLocation SYDNEY = new DestinationLocation("Sydney", "New South Wales", "AU", -33.87, 151.21, 2147714L);

    @MockitoBean
    private DestinationIdentityService destinationIdentities;

    @Autowired
    private WeatherService weatherService;

    @Autowired
    private MockRestServiceServer provider;

    @Autowired
    private CacheManager cacheManager;

    /**
     * Both the mock server and the cache are context-scoped, so each test starts
     * from a clean slate rather than inheriting the previous one's expectations
     * or cached entries.
     */
    @BeforeEach
    void resetSharedState() {
        provider.reset();
        cacheManager.getCacheNames()
                .forEach(name -> cacheManager.getCache(name).clear());
    }

    @Test
    @DisplayName("AC-W3: a repeat lookup is served from the cache without a new request")
    void reusesAValidForecast() {
        when(destinationIdentities.legacy(any())).thenReturn(SYDNEY);

        LocalDate date = LocalDate.of(2026, 9, 5);
        long noon = date.atTime(12, 0).toEpochSecond(java.time.ZoneOffset.ofHours(10));

        provider.expect(requestTo(org.hamcrest.Matchers.startsWith(
                        "https://api.openweathermap.org/data/2.5/forecast")))
                .andRespond(withSuccess("""
                        {
                          "city": {"name": "Sydney", "timezone": 36000},
                          "list": [{
                            "dt": %d,
                            "main": {"temp": 19.0},
                            "weather": [{"main": "Clear", "description": "clear sky", "icon": "01d"}]
                          }]
                        }
                        """.formatted(noon), APPLICATION_JSON));

        var first = weatherService.getWeather("Sydney", date, date);
        var second = weatherService.getWeather("Sydney", date, date);

        assertThat(first.getStatus()).isEqualTo(WeatherStatus.OK);
        assertThat(second.getStatus()).isEqualTo(WeatherStatus.OK);
        assertThat(second.getDays()).hasSize(1);

        // One expectation, two calls: the second was served from the cache.
        provider.verify();
    }

    @Test
    @DisplayName("A failed lookup is not cached, so the provider is retried once it recovers")
    void doesNotCacheAFailedLookup() {
        when(destinationIdentities.legacy(any())).thenReturn(SYDNEY);

        LocalDate date = LocalDate.of(2026, 9, 6);
        long noon = date.atTime(12, 0).toEpochSecond(java.time.ZoneOffset.ofHours(10));

        provider.expect(requestTo(org.hamcrest.Matchers.startsWith(
                        "https://api.openweathermap.org/data/2.5/forecast")))
                .andRespond(withServerError());

        provider.expect(requestTo(org.hamcrest.Matchers.startsWith(
                        "https://api.openweathermap.org/data/2.5/forecast")))
                .andRespond(withSuccess("""
                        {
                          "city": {"name": "Sydney", "timezone": 36000},
                          "list": [{
                            "dt": %d,
                            "main": {"temp": 19.0},
                            "weather": [{"main": "Clear", "description": "clear sky", "icon": "01d"}]
                          }]
                        }
                        """.formatted(noon), APPLICATION_JSON));

        var failed = weatherService.getWeather("Sydney", date, date);
        var recovered = weatherService.getWeather("Sydney", date, date);

        assertThat(failed.getStatus()).isEqualTo(WeatherStatus.SERVICE_UNAVAILABLE);

        // Had the failure been cached, this would still be SERVICE_UNAVAILABLE and the
        // second expectation would go unmet.
        assertThat(recovered.getStatus()).isEqualTo(WeatherStatus.OK);
        provider.verify();
    }

    @TestConfiguration
    static class StubbedProviderConfig {

        @Bean
        RestClient.Builder stubbedBuilder() {
            return RestClient.builder();
        }

        @Bean
        MockRestServiceServer stubbedProvider(RestClient.Builder stubbedBuilder) {
            return MockRestServiceServer.bindTo(stubbedBuilder).build();
        }

        /**
         * Takes precedence over the shared client from RestClientConfig.
         *
         * Deliberately not named externalServiceRestClient: registering a second
         * definition under that name is rejected, because bean overriding is
         * disabled. A distinct name plus @Primary wins the injection instead,
         * and leaves the real configuration untouched.
         *
         * Depends on the mock server so that binding happens before the client
         * is built.
         */
        @Bean
        @Primary
        RestClient stubbedRestClient(RestClient.Builder stubbedBuilder,
                                     MockRestServiceServer stubbedProvider) {
            return stubbedBuilder.build();
        }
    }
}

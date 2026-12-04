package com.elec5619.tripplanner;

import com.elec5619.tripplanner.exception.ExternalServiceException;
import com.elec5619.tripplanner.model.Coordinates;
import com.elec5619.tripplanner.service.OpenWeatherGeocodingService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

/**
 * The geocoding call behind UC-W1.
 *
 * Distinguishes the two outcomes the caller treats differently: a destination
 * the provider has no match for is empty, which WeatherService reports as
 * DESTINATION_UNRESOLVED, while a provider that fails or answers with something
 * unusable is an ExternalServiceException and degrades to SERVICE_UNAVAILABLE.
 */
class OpenWeatherGeocodingServiceTest {

    private MockRestServiceServer provider;
    private OpenWeatherGeocodingService geocodingService;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        provider = MockRestServiceServer.bindTo(builder).ignoreExpectOrder(true).build();
        geocodingService = new OpenWeatherGeocodingService(builder.build(), "test-key");
    }

    @Test
    void resolvesTheFirstMatch() {
        respondWith("""
                [{"name": "Sydney", "lat": -33.87, "lon": 151.21, "country": "AU"},
                 {"name": "Sydney", "lat": 46.14, "lon": -60.19, "country": "CA"}]
                """);

        Optional<Coordinates> resolved = geocodingService.resolve("Sydney");

        assertThat(resolved).isPresent();
        assertThat(resolved.get().latitude()).isEqualTo(-33.87);
        assertThat(resolved.get().longitude()).isEqualTo(151.21);
        provider.verify();
    }

    @Test
    void returnsEmptyWhenTheProviderHasNoMatch() {
        respondWith("[]");

        assertThat(geocodingService.resolve("Nowhereville")).isEmpty();
        provider.verify();
    }

    @Test
    @DisplayName("A blank destination is answered without calling the provider")
    void doesNotCallOutForABlankDestination() {
        assertThat(geocodingService.resolve("   ")).isEmpty();
        assertThat(geocodingService.resolve(null)).isEmpty();

        // No expectation was registered, so any request would have failed the test.
        provider.verify();
    }

    @Test
    void treatsAMatchWithoutCoordinatesAsAProviderFailure() {
        respondWith("""
                [{"name": "Sydney", "country": "AU"}]
                """);

        assertThatThrownBy(() -> geocodingService.resolve("Sydney"))
                .isInstanceOf(ExternalServiceException.class);
    }

    @Test
    void wrapsATransportFailure() {
        provider.expect(requestTo(org.hamcrest.Matchers.startsWith(
                        "https://api.openweathermap.org/geo/1.0/direct")))
                .andRespond(withServerError());

        assertThatThrownBy(() -> geocodingService.resolve("Sydney"))
                .isInstanceOf(ExternalServiceException.class);
    }

    private void respondWith(String body) {
        provider.expect(requestTo(org.hamcrest.Matchers.startsWith(
                        "https://api.openweathermap.org/geo/1.0/direct")))
                .andRespond(withSuccess(body, APPLICATION_JSON));
    }
}

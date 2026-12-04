package com.elec5619.tripplanner;

import com.elec5619.tripplanner.dto.PlaceCandidate;
import com.elec5619.tripplanner.service.PlaceSearchService;
import com.elec5619.tripplanner.config.CacheConfig;
import com.elec5619.tripplanner.exception.ExternalServiceException;
import org.junit.jupiter.api.Test;
import org.springframework.cache.caffeine.CaffeineCacheManager;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.ExpectedCount.once;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class PlaceSearchServiceTest {
    @Test
    void repeatedValidSearchReusesCachedPlaceData() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(once(), requestTo("https://example.test/api?q=Opera&limit=8&lang=en"))
                .andRespond(withSuccess("""
                        {"features":[{"geometry":{"coordinates":[151.215297,-33.856784]},
                          "properties":{"name":"Opera House"}}]}
                        """, MediaType.APPLICATION_JSON));

        try (AnnotationConfigApplicationContext context =
                     new AnnotationConfigApplicationContext()) {
            context.register(CacheConfig.class);
            context.registerBean(CaffeineCacheManager.class,
                    () -> new CaffeineCacheManager("places"));
            context.registerBean(PlaceSearchService.class,
                    () -> new PlaceSearchService(builder.build(), "https://example.test/api"));
            context.refresh();

            PlaceSearchService service = context.getBean(PlaceSearchService.class);
            assertThat(service.search("Opera")).hasSize(1);
            assertThat(service.search(" opera ")).hasSize(1);
            server.verify();
        }
    }

    @Test
    void candidatesCarryCoordinatesAndEmptyResultsAreDifferentFromFailure() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        PlaceSearchService service = new PlaceSearchService(builder.build(), "https://example.test/api");

        server.expect(once(), requestTo("https://example.test/api?q=Opera&limit=8&lang=en"))
                .andRespond(withSuccess("""
                        {"features":[{"geometry":{"coordinates":[151.215297,-33.856784]},
                          "properties":{"name":"Opera House","city":"Sydney","country":"Australia"}}]}
                        """, MediaType.APPLICATION_JSON));
        server.expect(once(), requestTo("https://example.test/api?q=Nothing&limit=8&lang=en"))
                .andRespond(withSuccess("{\"features\":[]}", MediaType.APPLICATION_JSON));
        server.expect(once(), requestTo("https://example.test/api?q=Failure&limit=8&lang=en"))
                .andRespond(withServerError());
        assertThat(service.search("Opera")).singleElement().satisfies(place -> {
            assertThat(place.name()).isEqualTo("Opera House");
            assertThat(place.latitude()).isEqualTo(-33.856784);
            assertThat(place.longitude()).isEqualTo(151.215297);
        });

        assertThat(service.search("Nothing")).isEmpty();

        assertThatThrownBy(() -> service.search("Failure"))
                .isInstanceOf(ExternalServiceException.class)
                .hasMessage("Place search request failed");
        server.verify();
    }

    @Test
    void aMultiWordSearchIsEncodedOnceSoThatPhotonStillMatchesIt() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        PlaceSearchService service = new PlaceSearchService(builder.build(), "https://example.test/api");

        // The space must arrive as %20. Encoding it twice sends %2520, which
        // Photon reads as the literal text "Sydney%20Opera" and answers with
        // nothing at all — so every place name containing a space silently
        // returned no results.
        server.expect(once(), requestTo("https://example.test/api?q=Sydney%20Opera&limit=8&lang=en"))
                .andRespond(withSuccess("""
                        {"features":[{"geometry":{"coordinates":[151.215297,-33.856784]},
                          "properties":{"name":"Sydney Opera House"}}]}
                        """, MediaType.APPLICATION_JSON));

        assertThat(service.search("Sydney Opera")).singleElement()
                .satisfies(place -> assertThat(place.name()).isEqualTo("Sydney Opera House"));
        server.verify();
    }

    @Test
    void nearbySearchReturnsSydneyBeforeDistantNameMatches() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        PlaceSearchService service = new PlaceSearchService(builder.build(), "https://example.test/api");

        server.expect(once(), requestTo("https://example.test/api?q=McDonalds&limit=20&lang=en&lat=-33.8568&lon=151.2153"))
                .andRespond(withSuccess("""
                        {"features":[
                          {"geometry":{"coordinates":[-73.9857,40.7484]},"properties":{"name":"McDonald's New York"}},
                          {"geometry":{"coordinates":[151.2155,-33.8569]},"properties":{"name":"McDonald Lane"}},
                          {"geometry":{"coordinates":[151.211,-33.87]},"properties":{"name":"McDonald's Sydney"}},
                          {"geometry":{"coordinates":[144.9631,-37.8136]},"properties":{"name":"McDonald's Melbourne"}}
                        ]}
                        """, MediaType.APPLICATION_JSON));

        assertThat(service.searchNearby("McDonald's", -33.8568, 151.2153))
                .extracting(PlaceCandidate::name)
                .containsExactly("McDonald's Sydney", "McDonald's Melbourne", "McDonald's New York");
        server.verify();
    }

    @Test
    void nearbySearchRejectsAnIncompleteCentre() {
        PlaceSearchService service = new PlaceSearchService(RestClient.create(), "https://example.test/api");

        assertThatThrownBy(() -> service.searchNearby("McDonald's", -33.8568, null))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(error -> assertThat(((ResponseStatusException) error).getStatusCode())
                        .isEqualTo(HttpStatus.BAD_REQUEST));
    }
}

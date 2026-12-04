package com.elec5619.tripplanner.destination;

import com.elec5619.tripplanner.exception.ExternalServiceException;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class CityFallbackServiceTest {
    @Test void countryIsRequiredAndAmbiguousCitiesAreRejected() {
        var service = org.mockito.Mockito.spy(new CityFallbackService(RestClient.builder().build(), "https://example.test"));
        var first = new com.elec5619.tripplanner.dto.PlaceCandidate("Suzhou", "CN", 31.3, 120.6);
        var second = new com.elec5619.tripplanner.dto.PlaceCandidate("Suzhou", "CN", 33.6, 116.9);
        org.mockito.Mockito.doReturn(java.util.List.of(first, second)).when(service).search("Suzhou", "CN");
        assertThatThrownBy(() -> service.resolveDestination("Suzhou, China"))
                .isInstanceOf(org.springframework.web.server.ResponseStatusException.class)
                .hasMessageContaining("Several cities");
        assertThat(service.resolveDestination("Suzhou")).isEmpty();
        org.mockito.Mockito.doReturn(java.util.List.of(first)).when(service).search("Suzhou", "CN");
        assertThat(service.resolveDestination("Suzhou, China")).containsExactly(first);
    }

    @Test void acceptsOnlyMatchingPopulatedPlacesWithValidCoordinates() {
        var builder = RestClient.builder();
        var server = MockRestServiceServer.bindTo(builder).build();
        var service = new CityFallbackService(builder.build(), "https://example.test/search");
        server.expect(requestTo("https://example.test/search?name=Wuhan&countryCode=CN&language=en&count=10"))
                .andRespond(withSuccess("""
                {"results":[
                  {"name":"Wuhan","country_code":"CN","feature_code":"PPLA","latitude":30.59,"longitude":114.30},
                  {"name":"Wuhan","country_code":"AU","feature_code":"PPL","latitude":30,"longitude":114},
                  {"name":"Wuhan Hotel","country_code":"CN","feature_code":"PPL","latitude":30,"longitude":114},
                  {"name":"Wuhan","country_code":"CN","feature_code":"AIRP","latitude":30,"longitude":114},
                  {"name":"Wuhan","country_code":"CN","feature_code":"PPL","latitude":91,"longitude":114},
                  {"name":"Wuhan","country_code":"CN","feature_code":"PPL","longitude":114}
                ]}
                """, MediaType.APPLICATION_JSON));
        var result = service.search("Wuhan", "CN");
        assertThat(result).hasSize(1);
        assertThat(result.get(0).latitude()).isEqualTo(30.59);
        server.verify();
    }

    @Test void emptySearchIsDistinctFromProviderFailure() {
        var builder = RestClient.builder();
        var server = MockRestServiceServer.bindTo(builder).build();
        var service = new CityFallbackService(builder.build(), "https://example.test/search");
        String uri = "https://example.test/search?name=Nowhere&countryCode=CN&language=en&count=10";
        server.expect(requestTo(uri)).andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));
        server.expect(requestTo(uri)).andRespond(withServerError());
        assertThat(service.search("Nowhere", "CN")).isEmpty();
        assertThatThrownBy(() -> service.search("Nowhere", "CN")).isInstanceOf(ExternalServiceException.class);
        server.verify();
    }
}

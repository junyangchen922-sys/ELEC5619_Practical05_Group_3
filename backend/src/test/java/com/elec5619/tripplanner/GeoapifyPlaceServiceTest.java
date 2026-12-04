package com.elec5619.tripplanner;

import com.elec5619.tripplanner.service.GeoapifyPlaceService;
import com.elec5619.tripplanner.exception.ExternalServiceException;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import java.util.List;
import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class GeoapifyPlaceServiceTest {
    private static final String URL = "https://example.test/places?categories=tourism.sights&filter=circle:120.6,31.3,25000&bias=proximity:120.6,31.3&limit=20&lang=en&apiKey=test-secret";
    @Test void onlyNamedNearbyPlacesWithMatchingCategoriesAndRealCoordinatesAreAccepted() {
        var builder = RestClient.builder();
        var server = MockRestServiceServer.bindTo(builder).build();
        var service = new GeoapifyPlaceService(builder.build(), "test-secret", "https://example.test/places");
        server.expect(requestTo(URL)).andRespond(withSuccess("""
                {"features":[
                {"properties":{"name":"Garden","lat":31.31,"lon":120.61,"categories":["tourism.sights"],"formatted":"Garden, Suzhou"}},
                {"properties":{"name":"Garden","lat":31.31,"lon":120.61,"categories":["tourism.sights"]}},
                {"properties":{"name":"Distant","lat":40,"lon":120.61,"categories":["tourism.sights"]}},
                {"properties":{"name":"Missing","lon":120.61,"categories":["tourism.sights"]}},
                {"properties":{"name":"Wrong category","lat":31.31,"lon":120.61,"categories":["commercial"]}},
                {"properties":{"lat":31.31,"lon":120.61,"categories":["tourism.sights"]}}
                ]}
                """,MediaType.APPLICATION_JSON));
        var results = service.search(31.3,120.6,List.of("tourism.sights"));
        assertThat(results).hasSize(1);
        assertThat(results.get(0).name()).isEqualTo("Garden");
        assertThat(results.get(0).latitude()).isEqualTo(31.31);
        server.verify();
    }
    @Test void providerFailureDoesNotExposeKeyOrOriginalException() {
        var builder = RestClient.builder();
        var server = MockRestServiceServer.bindTo(builder).build();
        var service = new GeoapifyPlaceService(builder.build(), "test-secret", "https://example.test/places");
        server.expect(requestTo(URL)).andRespond(withUnauthorizedRequest());
        assertThatThrownBy(() -> service.search(31.3,120.6,List.of("tourism.sights")))
                .isInstanceOf(ExternalServiceException.class)
                .hasMessageNotContaining("test-secret").hasNoCause();
        server.verify();
    }
    @Test void malformedResponseIsNotAnOrdinaryEmptyResult() {
        var builder = RestClient.builder();
        var server = MockRestServiceServer.bindTo(builder).build();
        var service = new GeoapifyPlaceService(builder.build(), "test-secret", "https://example.test/places");
        server.expect(requestTo(URL)).andRespond(withSuccess("{}",MediaType.APPLICATION_JSON));
        server.expect(requestTo(URL)).andRespond(withSuccess("{\"features\":[]}",MediaType.APPLICATION_JSON));
        assertThatThrownBy(() -> service.search(31.3,120.6,List.of("tourism.sights")))
                .isInstanceOf(ExternalServiceException.class);
        assertThat(service.search(31.3,120.6,List.of("tourism.sights"))).isEmpty();
        server.verify();
    }
    @Test void absentKeyDisablesProvider() {
        var service = new GeoapifyPlaceService(RestClient.builder().build(), " ", "https://example.test");
        assertThat(service.enabled()).isFalse();
        assertThatThrownBy(() -> service.search(31.3,120.6,List.of("tourism.sights")))
                .isInstanceOf(ExternalServiceException.class);
    }
}

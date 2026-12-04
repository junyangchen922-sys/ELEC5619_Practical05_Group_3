package com.elec5619.tripplanner;

import com.elec5619.tripplanner.service.OverpassPlaceService;
import com.elec5619.tripplanner.exception.ExternalServiceException;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.http.HttpMethod;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import java.util.List;
import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class OverpassPlaceServiceTest {
    @Test void usesRealNodeOrWayCoordinatesAndRejectsWrongTagsDistantAndMissingCoordinates() {
        var builder = RestClient.builder();
        var server = MockRestServiceServer.bindTo(builder).build();
        var service = new OverpassPlaceService(builder.build(), "https://example.test/interpreter");
        server.expect(requestTo("https://example.test/interpreter")).andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess("""
                {"elements":[
                  {"type":"node","lat":31.3,"lon":120.6,"tags":{"name":"Garden","tourism":"attraction"}},
                  {"type":"way","center":{"lat":31.31,"lon":120.61},"tags":{"name":"园","name:en":"Museum","tourism":"museum"}},
                  {"type":"node","lat":31.3,"lon":120.6,"tags":{"name":"Garden","tourism":"attraction"}},
                  {"type":"node","lat":40,"lon":120,"tags":{"name":"Distant","tourism":"attraction"}},
                  {"type":"node","lat":31.3,"lon":120.6,"tags":{"name":"City","place":"city"}},
                  {"type":"way","tags":{"name":"Missing","tourism":"museum"}},
                  {"type":"node","lat":95,"lon":120.6,"tags":{"name":"Invalid","tourism":"attraction"}}
                ]}
                """, MediaType.APPLICATION_JSON));
        assertThat(service.search(31.3, 120.6, List.of("tourism:attraction", "tourism:museum")))
                .extracting(p -> p.name()).containsExactly("Garden", "Museum");
        server.verify();
    }
    @Test void refusesHttp200PartialResponseAndDistinguishesEmptyResult() {
        var builder = RestClient.builder();
        var server = MockRestServiceServer.bindTo(builder).build();
        var service = new OverpassPlaceService(builder.build(), "https://example.test/interpreter");
        server.expect(requestTo("https://example.test/interpreter")).andRespond(withSuccess(
                "{\"remark\":\"runtime error: timeout\",\"elements\":[]}", MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://example.test/interpreter")).andRespond(withSuccess(
                "{\"elements\":[]}", MediaType.APPLICATION_JSON));
        assertThatThrownBy(() -> service.search(31.3,120.6,List.of("tourism:attraction")))
                .isInstanceOf(ExternalServiceException.class);
        assertThat(service.search(31.3,120.6,List.of("tourism:attraction"))).isEmpty();
        server.verify();
    }
    @Test void rejectsUntrustedQueryTagsWithoutCallingProvider() {
        var service = new OverpassPlaceService(RestClient.builder().build(), "https://example.test");
        assertThatThrownBy(() -> service.search(31,120,List.of("anything:injected")))
                .isInstanceOf(IllegalArgumentException.class);
    }
}

package com.elec5619.tripplanner;

import com.elec5619.tripplanner.destination.CityFallbackService;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class CityDestinationDisambiguationTest {
    private static final String RESPONSE = """
            {"results":[
            {"name":"Suzhou","country_code":"CN","feature_code":"PPLA2","admin1":"Anhui","latitude":33.63,"longitude":116.96},
            {"name":"Suzhou","country_code":"CN","feature_code":"PPLA2","admin1":"Jiangsu","latitude":31.31,"longitude":120.62}]}
            """;
    @Test void provinceSelectsCorrectCityEvenWhenOtherCityComesFirst() {
        var builder=RestClient.builder();var server=MockRestServiceServer.bindTo(builder).build();
        var service=new CityFallbackService(builder.build(),"https://test/cities");
        server.expect(requestTo("https://test/cities?name=Suzhou&countryCode=CN&language=en&count=10"))
                .andRespond(withSuccess(RESPONSE,MediaType.APPLICATION_JSON));
        var result=service.resolveDestination("Suzhou, Jiangsu, China");
        assertThat(result).hasSize(1);
        assertThat(result.get(0).latitude()).isEqualTo(31.31);
        assertThat(result.get(0).longitude()).isEqualTo(120.62);
        server.verify();
    }
    @Test void ambiguousCityWithoutProvinceIsNotSilentlyResolvedToFirstResult() {
        var builder=RestClient.builder();var server=MockRestServiceServer.bindTo(builder).build();
        var service=new CityFallbackService(builder.build(),"https://test/cities");
        server.expect(anything()).andRespond(withSuccess(RESPONSE,MediaType.APPLICATION_JSON));
        assertThatThrownBy(() -> service.resolveDestination("Suzhou, China"))
                .isInstanceOf(org.springframework.web.server.ResponseStatusException.class)
                .hasMessageContaining("Several cities");
        server.verify();
    }
    @Test void unknownProvinceCannotFallBackToAnotherCity() {
        var builder=RestClient.builder();var server=MockRestServiceServer.bindTo(builder).build();
        var service=new CityFallbackService(builder.build(),"https://test/cities");
        server.expect(anything()).andRespond(withSuccess(RESPONSE,MediaType.APPLICATION_JSON));
        assertThatThrownBy(() -> service.resolveDestination("Suzhou, Unknown, China"))
                .hasMessageContaining("No city matched");
        server.verify();
    }
}

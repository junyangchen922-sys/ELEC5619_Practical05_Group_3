package com.elec5619.tripplanner;

import com.elec5619.tripplanner.dto.PlaceCandidate;
import com.elec5619.tripplanner.service.DraftPlaceVerification;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import java.util.List;
import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class DraftPlaceVerificationTest {
    @Test void sameNameWrongCountryCityResultAndDistantCoordinatesAreRejected() {
        var builder=RestClient.builder(); var server=MockRestServiceServer.bindTo(builder).build();
        var service=new DraftPlaceVerification(builder.build(),"secret","https://test/geocode","https://test/route");
        server.expect(requestTo(org.hamcrest.Matchers.startsWith("https://test/geocode?"))).andRespond(withSuccess("""
                {"results":[
                {"name":"Museum","country_code":"au","lat":31.31,"lon":120.61},
                {"name":"Museum","country_code":"cn","result_type":"city","lat":31.31,"lon":120.61},
                {"name":"Museum","country_code":"cn","lat":50,"lon":120.61},
                {"name":"Different Museum","country_code":"cn","lat":31.31,"lon":120.61},
                {"name":"Museum","country_code":"cn","result_type":"amenity","lat":31.31,"lon":120.61}]}
                """,MediaType.APPLICATION_JSON));
        var found=service.find("博物馆","Museum","Suzhou, China","CN",new PlaceCandidate("City","",31.3,120.6),25);
        assertThat(found).isPresent();assertThat(found.orElseThrow().name()).isEqualTo("Museum");
        server.verify();
    }
    @Test void providerErrorsNeverPropagateApiKeyUrls() {
        var builder=RestClient.builder(); var server=MockRestServiceServer.bindTo(builder).build();
        var service=new DraftPlaceVerification(builder.build(),"secret","https://test/geocode","https://test/route");
        server.expect(requestTo(org.hamcrest.Matchers.startsWith("https://test/geocode?"))).andRespond(withUnauthorizedRequest());
        assertThatThrownBy(() -> service.find("Museum","","City","CN",new PlaceCandidate("City","",31.3,120.6),25))
                .hasMessageNotContaining("secret").hasNoCause();
        server.verify();
    }
    @Test void malformedRouteCannotPassAsInstantTravel() {
        var builder=RestClient.builder(); var server=MockRestServiceServer.bindTo(builder).build();
        var service=new DraftPlaceVerification(builder.build(),"secret","https://test/geocode","https://test/route");
        server.expect(requestTo(org.hamcrest.Matchers.startsWith("https://test/route?"))).andRespond(withSuccess(
                "{\"results\":[{\"legs\":[]}]}",MediaType.APPLICATION_JSON));
        assertThatThrownBy(() -> service.drivingSeconds(List.of(new PlaceCandidate("A","",31.3,120.6),
                new PlaceCandidate("B","",31.4,120.7)))).hasMessageContaining("could not be verified").hasNoCause();
        server.verify();
    }
}

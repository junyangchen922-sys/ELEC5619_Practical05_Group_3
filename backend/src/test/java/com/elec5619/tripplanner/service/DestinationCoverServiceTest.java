package com.elec5619.tripplanner.service;
import com.elec5619.tripplanner.model.Trip;
import com.elec5619.tripplanner.dto.TripResponse;
import com.elec5619.tripplanner.destination.DestinationIdentityService;
import com.elec5619.tripplanner.exception.TripAccessDeniedException;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.springframework.http.MediaType;
import org.springframework.web.server.ResponseStatusException;
import java.net.URI;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;
import static org.hamcrest.Matchers.*;
class DestinationCoverServiceTest {
    TripService trips=mock(TripService.class); DestinationIdentityService cities=mock(DestinationIdentityService.class);
    RestClient.Builder builder=RestClient.builder(); MockRestServiceServer server=MockRestServiceServer.bindTo(builder).build();
    DestinationCoverService covers=new DestinationCoverService(trips,cities,builder.build());
    TripResponse trip(long owner,boolean hasCover) {var t=new Trip();t.setId(7L);t.setCreatedBy(owner);t.setDestination("Lisbon");var r=TripResponse.from(t,1L);r.setHasCoverImage(hasCover);return r;}
    @Test void retryUsesExistingCoverWithoutAnyProviderCall() {
        var ready=trip(1,true);when(trips.getTripForUser(7L,1L)).thenReturn(ready);when(trips.ensureCoverTheme(7L,1L)).thenReturn(ready);
        assertThat(covers.prepare(7L,1L)).isSameAs(ready);verify(trips,never()).saveGeneratedCover(any(),any(),any(),any(),any(),any());server.verify();
    }
    @Test void anotherMemberCannotRequestGeneration() {
        when(trips.getTripForUser(7L,1L)).thenReturn(trip(2,false));assertThatThrownBy(()->covers.prepare(7L,1L)).isInstanceOf(TripAccessDeniedException.class);server.verify();
    }
    @Test void providerFailureDoesNotWriteOrCreateAnotherTrip() {
        when(trips.getTripForUser(7L,1L)).thenReturn(trip(1,false));
        server.expect(requestTo(org.hamcrest.Matchers.startsWith("https://en.wikipedia.org/"))).andRespond(withServerError());
        assertThatThrownBy(()->covers.prepare(7L,1L)).isInstanceOf(ResponseStatusException.class);
        verify(trips,never()).saveGeneratedCover(any(),any(),any(),any(),any(),any());verify(trips,never()).createTrip(any(),any());server.verify();
    }
    @Test void acceptsOnlyExactHttpsWikimediaHosts() {
        assertThat(DestinationCoverService.allowedImage(URI.create("https://upload.wikimedia.org/image.jpg"))).isTrue();
        for(String uri:new String[]{"http://upload.wikimedia.org/x","https://upload.wikimedia.org.evil.example/x","https://evil.example/x","https://user@upload.wikimedia.org/x","https://upload.wikimedia.org:8443/x"}) assertThat(DestinationCoverService.allowedImage(URI.create(uri))).isFalse();
    }
    @Test void rejectsFlagsAndSymbolsWithoutRejectingPhotographicPlaceNames() {
        for(String filename:new String[]{"Flag_of_Singapore.svg", "Flag_of_Portugal.png", "Coat_of_arms.jpg", "City_locator_map.png", "City_Logo.JPG", "Emblem.webp"})
            assertThat(DestinationCoverService.isPhotograph(filename)).isFalse();
        for(String filename:new String[]{"Marina_Bay_Skyline.jpg", "Flagstaff_Gardens.jpg", "Maple_Street.jpg"})
            assertThat(DestinationCoverService.isPhotograph(filename)).isTrue();
    }
    @Test void downloadedPhotoAndAttributionAreSavedForTheOriginalTrip() {
        when(trips.getTripForUser(7L,1L)).thenReturn(trip(1,false));
        server.expect(requestTo(org.hamcrest.Matchers.startsWith("https://en.wikipedia.org/"))).andRespond(withSuccess("{\"query\":{\"pages\":[{\"title\":\"Portugal\",\"pageimage\":\"Flag_of_Portugal.svg\",\"coordinates\":[{\"lat\":38.7,\"lon\":-9.1}],\"thumbnail\":{\"source\":\"https://upload.wikimedia.org/flag.png\"}},{\"title\":\"Lisbon\",\"pageimage\":\"Lisbon.jpg\",\"coordinates\":[{\"lat\":38.7,\"lon\":-9.1}],\"thumbnail\":{\"source\":\"https://upload.wikimedia.org/Lisbon.jpg\"}}]}}",MediaType.APPLICATION_JSON));
        server.expect(requestTo(org.hamcrest.Matchers.startsWith("https://commons.wikimedia.org/"))).andRespond(withSuccess("{\"query\":{\"pages\":[{\"imageinfo\":[{\"extmetadata\":{\"Artist\":{\"value\":\"<b>Alice</b>\"},\"LicenseShortName\":{\"value\":\"CC BY-SA 4.0\"}}}]}]}}",MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://upload.wikimedia.org/Lisbon.jpg")).andRespond(withSuccess(new byte[]{1,2,3},MediaType.IMAGE_JPEG));
        covers.prepare(7L,1L);
        verify(trips).saveGeneratedCover(eq(7L),eq(1L),eq(new DestinationCoverSnapshot("Lisbon",null,null)),eq(new byte[]{1,2,3}),contains("File:Lisbon.jpg"),eq("Alice · CC BY-SA 4.0"));server.verify();
    }
}

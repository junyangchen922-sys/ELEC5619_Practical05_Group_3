package com.elec5619.tripplanner;

import com.elec5619.tripplanner.destination.CityFallbackService;
import com.elec5619.tripplanner.dto.PlaceCandidate;
import com.elec5619.tripplanner.model.Trip;
import com.elec5619.tripplanner.service.*;
import com.elec5619.tripplanner.exception.ExternalServiceException;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

class DraftGeoapifyTest {
    @Test void configuredProviderBypassesSlowPrimariesAndSeparatesDiningFromSights() {
        var photon = mock(PlaceSearchService.class);
        var cities = mock(CityFallbackService.class);
        var overpass = mock(OverpassPlaceService.class);
        var geo = mock(GeoapifyPlaceService.class);
        when(geo.enabled()).thenReturn(true);
        when(cities.resolveDestination("Suzhou, China")).thenReturn(List.of(new PlaceCandidate("Suzhou","CN",31.3,120.6)));
        var garden = new PlaceCandidate("Garden","Suzhou",31.31,120.61);
        var restaurant = new PlaceCandidate("Restaurant","Suzhou",31.32,120.62);
        when(geo.search(eq(31.3),eq(120.6),argThat(c -> c != null && c.contains("leisure.park")))).thenReturn(List.of(garden));
        when(geo.search(31.3,120.6,List.of("catering.restaurant"))).thenReturn(List.of(restaurant));
        var service = new DraftGroundingService(photon,cities,overpass,geo);
        var trip = new Trip(); trip.setDestination("Suzhou, China");
        assertThat(service.retrievePlaces(trip)).containsExactly(garden,restaurant);
        verifyNoInteractions(photon,overpass);
        verify(geo,times(2)).search(eq(31.3),eq(120.6),anyList());
    }
    @Test void failedKeyedProviderFailsClosedWithoutCascadingToUnavailableProviders() {
        var photon = mock(PlaceSearchService.class);
        var cities = mock(CityFallbackService.class);
        var overpass = mock(OverpassPlaceService.class);
        var geo = mock(GeoapifyPlaceService.class);
        when(geo.enabled()).thenReturn(true);
        when(cities.resolveDestination("Suzhou, China")).thenReturn(List.of(new PlaceCandidate("Suzhou","CN",31.3,120.6)));
        when(geo.search(anyDouble(),anyDouble(),anyList())).thenThrow(new ExternalServiceException("Geoapify","unavailable",null));
        var service = new DraftGroundingService(photon,cities,overpass,geo);
        var trip = new Trip(); trip.setDestination("Suzhou, China");
        assertThatThrownBy(() -> service.retrievePlaces(trip)).isInstanceOf(ExternalServiceException.class);
        verifyNoInteractions(photon,overpass);
    }
}

package com.elec5619.tripplanner;

import com.elec5619.tripplanner.destination.CityFallbackService;
import com.elec5619.tripplanner.dto.PlaceCandidate;
import com.elec5619.tripplanner.exception.ExternalServiceException;
import com.elec5619.tripplanner.model.Trip;
import com.elec5619.tripplanner.service.*;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

class DraftGroundingFallbackTest {
    private final PlaceSearchService photon = mock(PlaceSearchService.class);
    private final CityFallbackService cities = mock(CityFallbackService.class);
    private final OverpassPlaceService pois = mock(OverpassPlaceService.class);
    private final DraftGroundingService service = new DraftGroundingService(photon, cities, pois);
    private final PlaceCandidate centre = new PlaceCandidate("Suzhou", "CN", 31.3, 120.6);
    private final PlaceCandidate garden = new PlaceCandidate("Garden", "OSM", 31.31, 120.61);
    private Trip trip() { var t = new Trip(); t.setDestination("Suzhou, China"); return t; }
    private ExternalServiceException failed() { return new ExternalServiceException("Photon", "timeout", null); }

    @Test void destinationFailureUsesCityAndRealPoisNeverTheCityAsAnActivity() {
        when(photon.search("Suzhou, China")).thenThrow(failed());
        when(cities.resolveDestination("Suzhou, China")).thenReturn(List.of(centre));
        when(pois.search(eq(31.3), eq(120.6), anyList())).thenReturn(List.of(garden));
        assertThat(service.retrievePlaces(trip())).containsExactly(garden);
        assertThat(service.retrievePlaces(trip())).containsExactly(garden);
        verify(photon, times(1)).search("Suzhou, China");
        verify(photon, never()).search(anyString(), any(), any(), any());
    }
    @Test void firstCategoryFailureUsesOneBackupBatchAndSkipsOtherPrimaryCalls() {
        when(photon.search("Suzhou, China")).thenReturn(List.of(centre));
        when(photon.search(anyString(), any(), any(), any())).thenThrow(failed());
        when(pois.search(eq(31.3), eq(120.6), anyList())).thenReturn(List.of(garden));
        assertThat(service.retrievePlaces(trip())).containsExactly(garden);
        verify(photon, times(1)).search(anyString(), any(), any(), any());
        verify(pois, times(1)).search(eq(31.3), eq(120.6), anyList());
    }
    @Test void bothProvidersFailWithoutReturningInventedPlaces() {
        when(photon.search("Suzhou, China")).thenThrow(failed());
        when(cities.resolveDestination("Suzhou, China")).thenReturn(List.of(centre));
        when(pois.search(eq(31.3), eq(120.6), anyList())).thenThrow(failed());
        assertThatThrownBy(() -> service.retrievePlaces(trip())).isInstanceOf(ExternalServiceException.class);
    }
    @Test void unresolvedCityNeverCallsPoiProvider() {
        when(photon.search("Suzhou, China")).thenThrow(failed());
        when(cities.resolveDestination("Suzhou, China")).thenReturn(List.of());
        assertThatThrownBy(() -> service.retrievePlaces(trip())).isInstanceOf(ExternalServiceException.class);
        verifyNoInteractions(pois);
    }
}

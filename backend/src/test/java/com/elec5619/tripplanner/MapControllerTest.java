package com.elec5619.tripplanner;

import com.elec5619.tripplanner.controller.MapController;
import com.elec5619.tripplanner.exception.ExternalServiceException;
import com.elec5619.tripplanner.service.ActivityService;
import com.elec5619.tripplanner.service.PlaceSearchService;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class MapControllerTest {
    @Test
    void placeProviderFailureIsTranslatedToServiceUnavailableAtApiBoundary() {
        PlaceSearchService places = mock(PlaceSearchService.class);
        when(places.search("Sydney")).thenThrow(
                new ExternalServiceException("Photon Place Search", "request failed", null));
        MapController controller = new MapController(mock(ActivityService.class), places);

        assertThatThrownBy(() -> controller.searchPlaces("Sydney", null, null))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(error -> assertThat(((ResponseStatusException) error).getStatusCode())
                        .isEqualTo(HttpStatus.SERVICE_UNAVAILABLE));
    }

    @Test
    void nearbySearchPassesTheChosenCentreToThePlaceService() {
        PlaceSearchService places = mock(PlaceSearchService.class);
        MapController controller = new MapController(mock(ActivityService.class), places);

        controller.searchPlaces("McDonald's", -33.8568, 151.2153);

        verify(places).searchNearby("McDonald's", -33.8568, 151.2153);
    }
}

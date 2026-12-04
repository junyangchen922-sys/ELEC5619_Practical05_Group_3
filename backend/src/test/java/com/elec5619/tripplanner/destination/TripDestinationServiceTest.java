package com.elec5619.tripplanner.destination;

import com.elec5619.tripplanner.model.Trip;
import com.elec5619.tripplanner.repository.TripCoverImageRepository;
import com.elec5619.tripplanner.repository.TripRepository;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class TripDestinationServiceTest {
    private final TripRepository trips = mock(TripRepository.class);
    private final DestinationIdentityService cities = mock(DestinationIdentityService.class);
    private final TripCoverImageRepository covers = mock(TripCoverImageRepository.class);
    private final TripDestinationService service = new TripDestinationService(trips, cities, covers);
    private final DestinationLocation melbourne = new DestinationLocation("Melbourne", "Victoria", "AU", -37.81, 144.96, 1L);
    private final DestinationLocation sydney = new DestinationLocation("Sydney", "NSW", "AU", -33.87, 151.21, 2L);
    private Trip trip;

    @BeforeEach
    void setup() {
        trip = new Trip(); trip.setId(5L); trip.setCreatedBy(1L);
        trip.setDestinationLocation(melbourne); trip.setDestination(melbourne.label());
        trip.setCoverCreditUrl("https://commons.wikimedia.org/wiki/File:Melbourne.jpg");
        trip.setCoverCredit("Photographer"); trip.setCoverRevision("v2-original");
        trip.setCoverBackground("#263746"); trip.setCoverDeep("#17232e");
        trip.setCoverSoft("#bbccdd"); trip.setCoverAccent("#ccddee"); trip.setCoverDominant("#334455");
        when(trips.findByIdForUpdate(5L)).thenReturn(Optional.of(trip));
        when(cities.verify(sydney)).thenReturn(sydney);
        when(cities.verify(melbourne)).thenReturn(melbourne);
        when(covers.existsById(5L)).thenReturn(true);
    }

    @Test
    void changingDestinationRemovesGeneratedCoverAndItsAutomaticPaletteUnderTripLock() {
        assertThat(service.update(5L, 1L, sydney)).isEqualTo(sydney);
        var ordered = inOrder(trips, covers);
        ordered.verify(trips).findByIdForUpdate(5L);
        ordered.verify(covers).existsById(5L);
        ordered.verify(covers).deleteById(5L);
        ordered.verify(trips).save(trip);
        assertThat(trip.getDestinationLocation()).isEqualTo(sydney);
        assertThat(trip.getCoverCreditUrl()).isNull();
        assertThat(trip.getCoverCredit()).isNull();
        assertThat(trip.getCoverBackground()).isNull();
        assertThat(trip.getCoverDeep()).isNull();
        assertThat(trip.getCoverSoft()).isNull();
        assertThat(trip.getCoverAccent()).isNull();
        assertThat(trip.getCoverDominant()).isNull();
        assertThat(trip.getCoverRevision()).startsWith("v2-").isNotEqualTo("v2-original");
    }

    @Test
    void changingDestinationRetainsManualPaletteWhileInvalidatingGeneratedPhoto() {
        trip.setCoverRevision("m2-original");
        service.update(5L, 1L, sydney);
        verify(covers).deleteById(5L);
        assertThat(trip.getCoverRevision()).startsWith("m2-").isNotEqualTo("m2-original");
        assertThat(trip.getCoverBackground()).isEqualTo("#263746");
        assertThat(trip.getCoverDeep()).isEqualTo("#17232e");
        assertThat(trip.getCoverSoft()).isEqualTo("#bbccdd");
        assertThat(trip.getCoverAccent()).isEqualTo("#ccddee");
        assertThat(trip.getCoverDominant()).isEqualTo("#334455");
    }

    @Test
    void uploadedAndUnknownLegacyCoversArePreserved() {
        trip.setCoverCreditUrl(null); trip.setCoverCredit(null);
        service.update(5L, 1L, sydney);
        verify(covers, never()).deleteById(any());
        assertThat(trip.getCoverRevision()).isEqualTo("v2-original");
        assertThat(trip.getCoverBackground()).isEqualTo("#263746");
    }

    @Test
    void confirmingSameDestinationDoesNotDeleteThePhotoOrChangeRevision() {
        service.update(5L, 1L, melbourne);
        verifyNoInteractions(covers);
        assertThat(trip.getCoverRevision()).isEqualTo("v2-original");
    }

    @Test
    void changingLocationWithoutACoverStillInvalidatesInFlightDownloads() {
        when(covers.existsById(5L)).thenReturn(false);
        trip.setCoverRevision(null); trip.setCoverCreditUrl(null);
        service.update(5L, 1L, sydney);
        String firstRevision = trip.getCoverRevision();
        service.update(5L, 1L, melbourne);
        assertThat(trip.getCoverRevision()).isNotNull().isNotEqualTo(firstRevision);
        verify(covers, never()).deleteById(any());
    }

    @Test
    void nonOwnerCannotMutateDestinationOrCover() {
        assertThatThrownBy(() -> service.update(5L, 2L, sydney))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        ex -> assertThat(ex.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN));
        verifyNoInteractions(cities, covers);
        verify(trips, never()).save(any());
    }
}

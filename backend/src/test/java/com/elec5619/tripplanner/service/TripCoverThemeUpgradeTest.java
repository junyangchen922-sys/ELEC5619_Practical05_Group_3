package com.elec5619.tripplanner.service;

import com.elec5619.tripplanner.destination.DestinationIdentityService;
import com.elec5619.tripplanner.exception.TripAccessDeniedException;
import com.elec5619.tripplanner.model.Trip;
import com.elec5619.tripplanner.model.TripCoverImage;
import com.elec5619.tripplanner.repository.BudgetAllocationRepository;
import com.elec5619.tripplanner.repository.TripCoverImageRepository;
import com.elec5619.tripplanner.repository.TripMemberRepository;
import com.elec5619.tripplanner.repository.TripRepository;
import org.junit.jupiter.api.Test;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import javax.imageio.ImageIO;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class TripCoverThemeUpgradeTest {
    private final TripRepository trips = mock(TripRepository.class);
    private final TripMemberRepository members = mock(TripMemberRepository.class);
    private final TripCoverImageRepository covers = mock(TripCoverImageRepository.class);
    private final BudgetAllocationRepository budgets = mock(BudgetAllocationRepository.class);
    private final TripService service = new TripService(trips, members, budgets, covers,
            mock(DestinationIdentityService.class));

    @Test void upgradesOldThemeOnceWithoutReplacingPhotographOrTripDetails() throws Exception {
        Trip trip = storedTrip();
        BufferedImage image = new BufferedImage(12, 12, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < 12; y++) for (int x = 0; x < 12; x++) image.setRGB(x, y, new Color(100, 130, 40).getRGB());
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        ImageIO.write(image, "png", bytes);
        TripCoverImage cover = new TripCoverImage();
        cover.setTripId(5L); cover.setImageData(bytes.toByteArray()); cover.setContentType("image/png");
        when(covers.findById(5L)).thenReturn(Optional.of(cover));
        when(covers.existsById(5L)).thenReturn(true);
        when(members.existsByTripIdAndUserId(5L, 2L)).thenReturn(true);
        when(members.countByTripId(5L)).thenReturn(3L);
        when(budgets.findByTripId(5L)).thenReturn(List.of());

        var response = service.ensureCoverTheme(5L, 2L);
        assertThat(response.getCoverThemeVersion()).isEqualTo(2);
        assertThat(response.getCoverRevision()).startsWith("v2-").hasSize(35);
        assertThat(response.getMemberCount()).isEqualTo(3);
        assertThat(response.getName()).isEqualTo("Existing trip");
        assertThat(response.getStartDate()).isEqualTo(LocalDate.of(2026, 11, 1));
        assertThat(response.getCoverCredit()).isEqualTo("Original photographer");
        assertThat(cover.getImageData()).containsExactly(bytes.toByteArray());
        String revision = response.getCoverRevision();
        assertThat(service.ensureCoverTheme(5L, 2L).getCoverRevision()).isEqualTo(revision);
        verify(trips, times(1)).save(trip);
        verify(covers, never()).save(any());
    }

    @Test void nonMemberCannotRecomputeAStoredTheme() {
        storedTrip();
        assertThatThrownBy(() -> service.ensureCoverTheme(5L, 99L))
                .isInstanceOf(TripAccessDeniedException.class);
        verify(covers, never()).findById(any());
        verify(trips, never()).save(any());
    }

    private Trip storedTrip() {
        Trip trip = new Trip(); trip.setId(5L); trip.setCreatedBy(1L);
        trip.setName("Existing trip"); trip.setDestination("Melbourne");
        trip.setStartDate(LocalDate.of(2026, 11, 1)); trip.setEndDate(LocalDate.of(2026, 11, 6));
        trip.setCoverRevision("old-revision"); trip.setCoverCredit("Original photographer");
        trip.setCoverCreditUrl("https://example.org/original");
        trip.setCoverBackground("#223344"); trip.setCoverDeep("#112233");
        trip.setCoverSoft("#aabbcc"); trip.setCoverAccent("#ccddee"); trip.setCoverDominant("#334455");
        when(trips.findByIdForUpdate(5L)).thenReturn(Optional.of(trip));
        when(trips.findById(5L)).thenReturn(Optional.of(trip));
        return trip;
    }
}

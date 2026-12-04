package com.elec5619.tripplanner.service;

import com.elec5619.tripplanner.destination.DestinationIdentityService;
import com.elec5619.tripplanner.dto.UpdateTripThemeRequest;
import com.elec5619.tripplanner.exception.TripAccessDeniedException;
import com.elec5619.tripplanner.model.Trip;
import com.elec5619.tripplanner.model.TripCoverImage;
import com.elec5619.tripplanner.repository.BudgetAllocationRepository;
import com.elec5619.tripplanner.repository.TripCoverImageRepository;
import com.elec5619.tripplanner.repository.TripMemberRepository;
import com.elec5619.tripplanner.repository.TripRepository;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.server.ResponseStatusException;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class TripThemeServiceTest {
    private final TripRepository trips = mock(TripRepository.class);
    private final TripMemberRepository members = mock(TripMemberRepository.class);
    private final TripCoverImageRepository covers = mock(TripCoverImageRepository.class);
    private final BudgetAllocationRepository budgets = mock(BudgetAllocationRepository.class);
    private final TripService service = new TripService(trips, members, budgets, covers,
            mock(DestinationIdentityService.class));
    private Trip trip;
    private TripCoverImage cover;

    @BeforeEach
    void setUp() throws Exception {
        trip = new Trip();
        trip.setId(5L); trip.setCreatedBy(1L); trip.setName("Existing trip"); trip.setDestination("Melbourne");
        trip.setStartDate(LocalDate.of(2026, 11, 1)); trip.setEndDate(LocalDate.of(2026, 11, 6));
        trip.setGroupSize(2); trip.setCoverRevision("v2-original");
        trip.setCoverBackground("#555118"); trip.setCoverDeep("#3b3815");
        trip.setCoverSoft("#d0ceb1"); trip.setCoverAccent("#eceac7"); trip.setCoverDominant("#9a931e");
        trip.setCoverCredit("Original photographer"); trip.setCoverCreditUrl("https://example.org/photo");
        cover = new TripCoverImage();
        cover.setTripId(5L); cover.setImageData(image(Color.GREEN)); cover.setContentType("image/png");
        when(trips.findByIdForUpdate(5L)).thenReturn(Optional.of(trip));
        when(trips.findById(5L)).thenReturn(Optional.of(trip));
        when(members.existsByTripIdAndUserId(5L, 1L)).thenReturn(true);
        when(members.existsByTripIdAndUserId(5L, 2L)).thenReturn(true);
        when(members.countByTripId(5L)).thenReturn(3L);
        when(budgets.findByTripId(5L)).thenReturn(List.of());
        when(covers.findById(5L)).thenReturn(Optional.of(cover));
        when(covers.existsById(5L)).thenReturn(true);
    }

    @Test
    void savesExactManualBackgroundSharedWithMembersAndRetainsCoverDetails() {
        var response = service.updateTheme(5L, 1L, manual("#51443C", "v2-original"));
        assertThat(response.getCoverThemeMode()).isEqualTo("manual");
        assertThat(response.getCoverThemeVersion()).isEqualTo(2);
        assertThat(response.getCoverRevision()).startsWith("m2-").hasSize(35);
        assertThat(response.getCoverTheme().get("bg")).isEqualTo("#51443c");
        assertThat(response.getCoverTheme().get("deep")).isEqualTo("#3a322d");
        assertThat(response.getCoverCredit()).isEqualTo("Original photographer");
        assertThat(response.getName()).isEqualTo("Existing trip");
        assertThat(response.getMemberCount()).isEqualTo(3);
        assertThat(service.getTripForUser(5L, 2L).getCoverTheme()).isEqualTo(response.getCoverTheme());
        verify(covers, never()).save(any());
    }

    @Test
    void repeatedEnsureNeverOverwritesASavedChoiceOrChangesItsRevision() {
        var saved = service.updateTheme(5L, 1L, manual("#51443c", "v2-original"));
        assertThat(service.ensureCoverTheme(5L, 2L).getCoverTheme()).isEqualTo(saved.getCoverTheme());
        assertThat(service.ensureCoverTheme(5L, 1L).getCoverRevision()).isEqualTo(saved.getCoverRevision());
        verify(trips, times(1)).save(trip);
    }

    @Test
    void replacingCoverRetainsManualPaletteAndRefreshesImageRevision() throws Exception {
        var saved = service.updateTheme(5L, 1L, manual("#263746", "v2-original"));
        byte[] original = cover.getImageData().clone();
        var response = service.updateCover(5L, 1L,
                new MockMultipartFile("file", "new-cover.png", "image/png", image(Color.RED)));
        assertThat(response.getCoverTheme()).isEqualTo(saved.getCoverTheme());
        assertThat(response.getCoverThemeMode()).isEqualTo("manual");
        assertThat(response.getCoverRevision()).startsWith("m2-").isNotEqualTo(saved.getCoverRevision());
        assertThat(cover.getImageData()).isNotEqualTo(original);
        assertThat(response.getCoverCredit()).isNull();
        verify(covers).save(cover);
    }

    @Test
    void automaticModeReextractsTheSavedPhotoWithoutChangingItsBytes() {
        var saved = service.updateTheme(5L, 1L, manual("#51443c", "v2-original"));
        byte[] original = cover.getImageData().clone();
        var response = service.updateTheme(5L, 1L,
                new UpdateTripThemeRequest("automatic", null, saved.getCoverRevision()));
        CoverPalette expected = CoverPalette.from(original);
        assertThat(response.getCoverThemeMode()).isEqualTo("automatic");
        assertThat(response.getCoverRevision()).startsWith("v2-").hasSize(35);
        assertThat(response.getCoverTheme().get("bg")).isEqualTo(expected.bg());
        assertThat(response.getCoverCredit()).isEqualTo("Original photographer");
        assertThat(cover.getImageData()).containsExactly(original);
        verify(covers, never()).save(any());
    }

    @Test
    void staleThemeFormCannotOverwriteASecondSaveOrAnUpload() {
        var saved = service.updateTheme(5L, 1L, manual("#51443c", "v2-original"));
        assertStatus(HttpStatus.CONFLICT, () -> service.updateTheme(5L, 1L, manual("#263746", "v2-original")));
        assertThat(trip.getCoverRevision()).isEqualTo(saved.getCoverRevision());
        assertThat(trip.getCoverBackground()).isEqualTo("#51443c");
        verify(trips, times(1)).save(trip);
    }

    @Test
    void rejectsMembersAndInvalidColoursWithoutSavingAnything() {
        assertThatThrownBy(() -> service.updateTheme(5L, 2L, manual("#51443c", "v2-original")))
                .isInstanceOf(TripAccessDeniedException.class);
        for (String color : new String[] { null, "", "#abc", "red", "#ffffff", "#gggggg" }) {
            assertStatus(HttpStatus.BAD_REQUEST, () -> service.updateTheme(5L, 1L, manual(color, "v2-original")));
        }
        assertStatus(HttpStatus.BAD_REQUEST, () -> service.updateTheme(5L, 1L,
                new UpdateTripThemeRequest("unknown", null, "v2-original")));
        assertThat(trip.getCoverRevision()).isEqualTo("v2-original");
        assertThat(trip.getCoverBackground()).isEqualTo("#555118");
        verify(trips, never()).save(any());
    }

    @Test
    void manualModeWorksBeforeCoverAndSurvivesItsLaterGeneration() throws Exception {
        trip.setCoverRevision(null);
        when(covers.existsById(5L)).thenReturn(false, false, true);
        var saved = service.updateTheme(5L, 1L, manual("#51443c", null));
        assertThat(saved.getHasCoverImage()).isFalse();
        var generated = service.saveGeneratedCover(5L, 1L, DestinationCoverSnapshot.from(saved), image(Color.BLUE),
                "https://example.org/generated", "New photographer");
        assertThat(generated.getCoverTheme()).isEqualTo(saved.getCoverTheme());
        assertThat(generated.getCoverThemeMode()).isEqualTo("manual");
        assertThat(generated.getHasCoverImage()).isTrue();
        assertThat(generated.getCoverCredit()).isEqualTo("New photographer");
    }

    @Test
    void automaticModeWithoutPhotoDoesNotDiscardManualChoice() {
        var saved = service.updateTheme(5L, 1L, manual("#51443c", "v2-original"));
        when(covers.findById(5L)).thenReturn(Optional.empty());
        assertStatus(HttpStatus.CONFLICT, () -> service.updateTheme(5L, 1L,
                new UpdateTripThemeRequest("automatic", null, saved.getCoverRevision())));
        assertThat(trip.getCoverRevision()).isEqualTo(saved.getCoverRevision());
        assertThat(trip.getCoverBackground()).isEqualTo("#51443c");
    }

    @Test
    void oldCityDownloadCannotAttachToAnotherCityWithTheSameName() {
        var original = new com.elec5619.tripplanner.destination.DestinationLocation(
                "Suzhou", "Anhui", "CN", 33.645, 116.959, 1L);
        trip.setDestinationLocation(original);
        var snapshot = new DestinationCoverSnapshot("Melbourne", original, "v2-original");
        trip.setDestinationLocation(new com.elec5619.tripplanner.destination.DestinationLocation(
                "Suzhou", "Jiangsu", "CN", 31.299, 120.585, 2L));
        when(covers.existsById(5L)).thenReturn(false);
        assertStatus(HttpStatus.CONFLICT, () -> service.saveGeneratedCover(5L, 1L, snapshot,
                new byte[]{1}, "https://example.org/photo", "Credit"));
        verify(covers, never()).save(any());
    }

    @Test
    void revisionRejectsAStaleDownloadEvenAfterReturningToTheOriginalCity() {
        var snapshot = new DestinationCoverSnapshot("Melbourne", null, "v2-original");
        trip.setCoverRevision("v2-destination-changed-twice");
        when(covers.existsById(5L)).thenReturn(false);
        assertStatus(HttpStatus.CONFLICT, () -> service.saveGeneratedCover(5L, 1L, snapshot,
                new byte[]{1}, "https://example.org/photo", "Credit"));
        verify(covers, never()).save(any());
    }

    @Test
    void aConcurrentUploadedCoverWinsOverAStaleAutomaticDownload() {
        trip.setCoverCreditUrl(null);
        trip.setCoverCredit(null);
        byte[] uploaded = cover.getImageData().clone();
        var result = service.saveGeneratedCover(5L, 1L,
                new DestinationCoverSnapshot("Previous city", null, null),
                new byte[]{1}, "https://example.org/photo", "Old credit");
        assertThat(result.getHasCoverImage()).isTrue();
        assertThat(result.getCoverCreditUrl()).isNull();
        assertThat(cover.getImageData()).containsExactly(uploaded);
        verify(covers, never()).save(any());
    }

    private UpdateTripThemeRequest manual(String color, String revision) {
        return new UpdateTripThemeRequest("manual", color, revision);
    }

    private void assertStatus(HttpStatus status, org.assertj.core.api.ThrowableAssert.ThrowingCallable action) {
        assertThatThrownBy(action).isInstanceOfSatisfying(ResponseStatusException.class,
                error -> assertThat(error.getStatusCode()).isEqualTo(status));
    }

    private byte[] image(Color color) throws Exception {
        var image = new BufferedImage(12, 12, BufferedImage.TYPE_INT_RGB);
        var graphics = image.createGraphics();
        graphics.setColor(color); graphics.fillRect(0, 0, 12, 12); graphics.dispose();
        var bytes = new ByteArrayOutputStream(); ImageIO.write(image, "png", bytes); return bytes.toByteArray();
    }
}

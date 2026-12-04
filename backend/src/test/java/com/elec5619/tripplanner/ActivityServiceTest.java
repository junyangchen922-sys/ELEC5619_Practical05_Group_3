package com.elec5619.tripplanner;

import com.elec5619.tripplanner.dto.CreateActivityRequest;
import com.elec5619.tripplanner.dto.UpdateActivityRequest;
import com.elec5619.tripplanner.exception.ActivityDuplicateException;
import com.elec5619.tripplanner.model.Activity;
import com.elec5619.tripplanner.model.Trip;
import com.elec5619.tripplanner.repository.ActivityRepository;
import com.elec5619.tripplanner.repository.TripMemberRepository;
import com.elec5619.tripplanner.repository.TripRepository;
import com.elec5619.tripplanner.service.ActivityService;
import com.elec5619.tripplanner.service.TripItineraryChanged;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ActivityServiceTest {

    private static final Long TRIP_ID = 1L;
    private static final Long USER_ID = 10L;
    private static final Long ACTIVITY_ID = 100L;

    private static final LocalDate DATE =
            LocalDate.of(2026, 9, 12);

    private static final LocalDate OTHER_DATE =
            LocalDate.of(2026, 9, 13);

    private ActivityRepository activityRepository;
    private TripRepository tripRepository;
    private TripMemberRepository tripMemberRepository;
    private ApplicationEventPublisher eventPublisher;
    private ActivityService activityService;

    @BeforeEach
    void setUp() {
        activityRepository = mock(ActivityRepository.class);
        tripRepository = mock(TripRepository.class);
        tripMemberRepository = mock(TripMemberRepository.class);
        eventPublisher = mock(ApplicationEventPublisher.class);

        activityService = new ActivityService(
                activityRepository,
                tripRepository,
                tripMemberRepository,
                eventPublisher
        );

        Trip trip = mock(Trip.class);

        when(tripRepository.findById(TRIP_ID))
                .thenReturn(Optional.of(trip));
        when(tripRepository.findByIdForUpdate(TRIP_ID))
                .thenReturn(Optional.of(trip));

        when(tripMemberRepository.existsByTripIdAndUserId(
                TRIP_ID,
                USER_ID
        )).thenReturn(true);

        when(trip.getStartDate())
                .thenReturn(LocalDate.of(2026, 9, 10));

        when(trip.getEndDate())
                .thenReturn(LocalDate.of(2026, 9, 20));
    }

    @Test
    void activityCreationChecksDatesFromTheLockedTripAfterAConcurrentDateChange() {
        Trip moved = new Trip();
        moved.setStartDate(DATE.plusDays(10));
        moved.setEndDate(DATE.plusDays(15));
        when(tripRepository.findByIdForUpdate(TRIP_ID)).thenReturn(Optional.of(moved));

        ResponseStatusException failure = assertThrows(ResponseStatusException.class,
                () -> activityService.createActivity(TRIP_ID, USER_ID,
                        new CreateActivityRequest("Stale browser stop", "OTHER", DATE,
                                null, "Melbourne", null, null, null)));

        assertEquals(HttpStatus.BAD_REQUEST, failure.getStatusCode());
        verify(tripRepository).findByIdForUpdate(TRIP_ID);
        verify(tripRepository, never()).findById(TRIP_ID);
        verify(activityRepository, never()).saveAll(anyList());
        verify(eventPublisher, never()).publishEvent(org.mockito.ArgumentMatchers.any(TripItineraryChanged.class));
    }

    @Test
    void uploadedPhotoIsValidatedAndOldClientsPreserveIt() throws Exception {
        var bytes = new java.io.ByteArrayOutputStream();
        javax.imageio.ImageIO.write(new java.awt.image.BufferedImage(2, 2,
                java.awt.image.BufferedImage.TYPE_INT_RGB), "png", bytes);
        String encoded = java.util.Base64.getEncoder().encodeToString(bytes.toByteArray());
        Activity activity = activityService.createActivity(TRIP_ID, USER_ID,
                new CreateActivityRequest("Photo stop", "OTHER", DATE, null, "Sydney", null, null, null, encoded));
        org.junit.jupiter.api.Assertions.assertNotNull(activity.getPhotoImage());
        org.junit.jupiter.api.Assertions.assertNotNull(javax.imageio.ImageIO.read(
                new java.io.ByteArrayInputStream(activity.getPhotoImage())));
        activity.setId(ACTIVITY_ID);
        activity.setVersion(0L);
        when(activityRepository.findById(ACTIVITY_ID)).thenReturn(Optional.of(activity));
        byte[] saved = activity.getPhotoImage();
        activityService.updateActivity(TRIP_ID, ACTIVITY_ID, USER_ID,
                new UpdateActivityRequest("Photo stop", "OTHER", DATE, null, "Sydney", null, null, "Edited", 0L));
        org.junit.jupiter.api.Assertions.assertArrayEquals(saved, activity.getPhotoImage());
        activityService.updateActivity(TRIP_ID, ACTIVITY_ID, USER_ID,
                new UpdateActivityRequest("Photo stop", "OTHER", DATE, null, "Sydney", null, null, "Edited", 0L, ""));
        org.junit.jupiter.api.Assertions.assertNull(activity.getPhotoImage());
    }

    @Test
    void photoReadRequiresMembershipAndMatchingTrip() {
        Activity activity = new Activity();
        activity.setTripId(TRIP_ID + 1);
        activity.setPhotoImage(new byte[] { 1 });
        when(activityRepository.findById(ACTIVITY_ID)).thenReturn(Optional.of(activity));
        assertEquals(HttpStatus.NOT_FOUND, assertThrows(ResponseStatusException.class,
                () -> activityService.getPhoto(TRIP_ID, ACTIVITY_ID, USER_ID)).getStatusCode());
        when(tripMemberRepository.existsByTripIdAndUserId(TRIP_ID, USER_ID)).thenReturn(false);
        assertEquals(HttpStatus.FORBIDDEN, assertThrows(ResponseStatusException.class, () -> activityService.getPhoto(TRIP_ID, ACTIVITY_ID, USER_ID)).getStatusCode());
    }

    @Test
    void invalidPhotoIsRejectedAndStaleVersionCannotReplacePhoto() {
        assertThrows(com.elec5619.tripplanner.exception.InvalidTripException.class, () -> activityService.createActivity(TRIP_ID, USER_ID,
                new CreateActivityRequest("Photo stop", "OTHER", DATE, null, "Sydney", null, null, null, "invalid")));
        Activity activity = new Activity();
        activity.setTripId(TRIP_ID); activity.setVersion(2L); activity.setPhotoImage(new byte[] { 7 });
        when(activityRepository.findById(ACTIVITY_ID)).thenReturn(Optional.of(activity));
        assertEquals(HttpStatus.CONFLICT, assertThrows(ResponseStatusException.class,
                () -> activityService.updateActivity(TRIP_ID, ACTIVITY_ID, USER_ID,
                        new UpdateActivityRequest("Photo stop", "OTHER", DATE, null, "Sydney", null, null, null, 1L, ""))).getStatusCode());
        org.junit.jupiter.api.Assertions.assertArrayEquals(new byte[] { 7 }, activity.getPhotoImage());
    }

    @Test
    void createActivity_shouldRejectDuplicateNameOnSameDate() {
        Activity existing = existingActivity(
                200L,
                "Opera House",
                DATE,
                LocalTime.of(9, 0)
        );

        when(activityRepository
                .findByTripIdAndActivityDateOrderBySortOrderAsc(
                        TRIP_ID,
                        DATE
                ))
                .thenReturn(List.of(existing));

        CreateActivityRequest request =
                createRequest(
                        "opera house",
                        DATE,
                        LocalTime.of(10, 0)
                );

        ResponseStatusException exception =
                assertThrows(
                        ResponseStatusException.class,
                        () -> activityService.createActivity(
                                TRIP_ID,
                                USER_ID,
                                request
                        )
                );

        assertEquals(
                HttpStatus.BAD_REQUEST,
                exception.getStatusCode()
        );

        assertEquals(
                "An activity with the same name already exists on this date",
                exception.getReason()
        );

        assertEquals(200L, ((ActivityDuplicateException) exception).getConflictingActivityId());
        assertEquals("Opera House", ((ActivityDuplicateException) exception).getConflictingActivityName());
        verify(activityRepository, never())
                .saveAll(anyList());
    }

    @Test
    void createActivity_shouldRejectDuplicateStartTimeOnSameDate() {
        Activity existing = existingActivity(
                200L,
                "Opera House",
                DATE,
                LocalTime.of(9, 0)
        );

        when(activityRepository
                .findByTripIdAndActivityDateOrderBySortOrderAsc(
                        TRIP_ID,
                        DATE
                ))
                .thenReturn(List.of(existing));

        CreateActivityRequest request =
                createRequest(
                        "Bondi Beach",
                        DATE,
                        LocalTime.of(9, 0)
                );

        ResponseStatusException exception =
                assertThrows(
                        ResponseStatusException.class,
                        () -> activityService.createActivity(
                                TRIP_ID,
                                USER_ID,
                                request
                        )
                );

        assertEquals(
                HttpStatus.BAD_REQUEST,
                exception.getStatusCode()
        );

        assertEquals(
                "Another activity already uses this start time on this date",
                exception.getReason()
        );

        assertEquals(200L, ((ActivityDuplicateException) exception).getConflictingActivityId());
        assertEquals("Opera House", ((ActivityDuplicateException) exception).getConflictingActivityName());
        verify(activityRepository, never())
                .saveAll(anyList());
    }

    @Test
    void updateActivity_shouldRejectDuplicateNameOnSameDate() {
        Activity target = updateTarget();

        Activity other = existingActivity(
                200L,
                "Museum",
                DATE,
                LocalTime.of(11, 0)
        );

        when(activityRepository.findById(ACTIVITY_ID))
                .thenReturn(Optional.of(target));

        when(activityRepository
                .findByTripIdAndActivityDateOrderBySortOrderAsc(
                        TRIP_ID,
                        DATE
                ))
                .thenReturn(List.of(target, other));

        UpdateActivityRequest request =
                updateRequest(
                        " museum ",
                        DATE,
                        LocalTime.of(10, 0)
                );

        ResponseStatusException exception =
                assertThrows(
                        ResponseStatusException.class,
                        () -> activityService.updateActivity(
                                TRIP_ID,
                                ACTIVITY_ID,
                                USER_ID,
                                request
                        )
                );

        assertEquals(
                HttpStatus.BAD_REQUEST,
                exception.getStatusCode()
        );

        assertEquals(
                "An activity with the same name already exists on this date",
                exception.getReason()
        );
    }

    @Test
    void updateActivity_shouldRejectDuplicateStartTimeOnSameDate() {
        Activity target = updateTarget();

        Activity other = existingActivity(
                200L,
                "Museum",
                DATE,
                LocalTime.of(11, 0)
        );

        when(activityRepository.findById(ACTIVITY_ID))
                .thenReturn(Optional.of(target));

        when(activityRepository
                .findByTripIdAndActivityDateOrderBySortOrderAsc(
                        TRIP_ID,
                        DATE
                ))
                .thenReturn(List.of(target, other));

        UpdateActivityRequest request =
                updateRequest(
                        "Bondi Beach",
                        DATE,
                        LocalTime.of(11, 0)
                );

        ResponseStatusException exception =
                assertThrows(
                        ResponseStatusException.class,
                        () -> activityService.updateActivity(
                                TRIP_ID,
                                ACTIVITY_ID,
                                USER_ID,
                                request
                        )
                );

        assertEquals(
                HttpStatus.BAD_REQUEST,
                exception.getStatusCode()
        );

        assertEquals(
                "Another activity already uses this start time on this date",
                exception.getReason()
        );
    }

    @Test
    void createActivity_shouldAllowSameNameOnDifferentDate() {
        when(activityRepository
                .findByTripIdAndActivityDateOrderBySortOrderAsc(
                        TRIP_ID,
                        OTHER_DATE
                ))
                .thenReturn(List.of());

        CreateActivityRequest request =
                createRequest(
                        "Opera House",
                        OTHER_DATE,
                        LocalTime.of(9, 0)
                );

        assertDoesNotThrow(
                () -> activityService.createActivity(
                        TRIP_ID,
                        USER_ID,
                        request
                )
        );

        verify(activityRepository)
                .saveAll(anyList());

        verify(eventPublisher)
                .publishEvent(
                        new TripItineraryChanged(
                                TRIP_ID,
                                USER_ID
                        )
                );
    }

    @Test
    void createActivity_shouldAllowMultipleUnscheduledActivities() {
        Activity existing = existingActivity(
                200L,
                "Museum",
                DATE,
                null
        );

        when(activityRepository
                .findByTripIdAndActivityDateOrderBySortOrderAsc(
                        TRIP_ID,
                        DATE
                ))
                .thenReturn(List.of(existing));

        CreateActivityRequest request =
                createRequest(
                        "Opera House",
                        DATE,
                        null
                );

        assertDoesNotThrow(
                () -> activityService.createActivity(
                        TRIP_ID,
                        USER_ID,
                        request
                )
        );

        verify(activityRepository)
                .saveAll(anyList());

        verify(eventPublisher)
                .publishEvent(
                        new TripItineraryChanged(
                                TRIP_ID,
                                USER_ID
                        )
                );
    }

    @Test
    void updateActivity_shouldPublishItineraryChangedEvent() {
        Activity target = updateTarget();

        when(activityRepository.findById(ACTIVITY_ID))
                .thenReturn(Optional.of(target));

        when(activityRepository
                .findByTripIdAndActivityDateOrderBySortOrderAsc(
                        TRIP_ID,
                        DATE
                ))
                .thenReturn(List.of(target));

        UpdateActivityRequest request =
                updateRequest(
                        "Bondi Beach",
                        DATE,
                        LocalTime.of(10, 0)
                );

        assertDoesNotThrow(
                () -> activityService.updateActivity(
                        TRIP_ID,
                        ACTIVITY_ID,
                        USER_ID,
                        request
                )
        );

        verify(eventPublisher)
                .publishEvent(
                        new TripItineraryChanged(
                                TRIP_ID,
                                USER_ID
                        )
                );
    }

    private CreateActivityRequest createRequest(
            String name,
            LocalDate date,
            LocalTime startTime
    ) {
        return new CreateActivityRequest(
                name,
                "Sightseeing",
                date,
                startTime,
                "Sydney",
                null,
                null,
                null
        );
    }

    private UpdateActivityRequest updateRequest(
            String name,
            LocalDate date,
            LocalTime startTime
    ) {
        return new UpdateActivityRequest(
                name,
                "Sightseeing",
                date,
                startTime,
                "Sydney",
                null,
                null,
                null,
                1L
        );
    }

    private Activity existingActivity(
            Long id,
            String name,
            LocalDate date,
            LocalTime startTime
    ) {
        Activity activity = mock(Activity.class);

        when(activity.getId()).thenReturn(id);
        when(activity.getName()).thenReturn(name);
        when(activity.getActivityDate()).thenReturn(date);
        when(activity.getStartTime()).thenReturn(startTime);

        return activity;
    }

    private Activity updateTarget() {
        Activity activity = existingActivity(
                ACTIVITY_ID,
                "Bondi Beach",
                DATE,
                LocalTime.of(10, 0)
        );

        when(activity.getTripId()).thenReturn(TRIP_ID);
        when(activity.getVersion()).thenReturn(1L);

        return activity;
    }
}

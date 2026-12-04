package com.elec5619.tripplanner.service;

import com.elec5619.tripplanner.dto.PresenceResponse;
import com.elec5619.tripplanner.repository.TripMemberRepository;
import com.elec5619.tripplanner.repository.TripRepository;
import com.elec5619.tripplanner.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class TripPresenceServiceTest {
    private static final Long TRIP_ID = 10L;
    private static final Long FIRST_USER = 1L;
    private static final Long SECOND_USER = 2L;

    @Test
    void heartbeatExpiresAfterThirtySeconds() {
        Clock clock = mock(Clock.class);
        Instant start = Instant.parse("2026-09-16T00:00:00Z");
        when(clock.instant()).thenReturn(start, start, start.plusSeconds(31));
        TripPresenceService service = service(clock);

        service.heartbeat(TRIP_ID, FIRST_USER, null);
        assertThat(service.heartbeat(TRIP_ID, SECOND_USER, null).otherMembers())
                .extracting("userId").containsExactly(FIRST_USER);

        assertThat(service.heartbeat(TRIP_ID, FIRST_USER, null).otherMembers()).isEmpty();
    }

    @Test
    void revisionOlderThanRetainedHistoryConservativelyReportsChange() {
        Clock clock = mock(Clock.class);
        when(clock.instant()).thenReturn(Instant.parse("2026-09-16T00:00:00Z"));
        TripPresenceService service = service(clock);

        for (int index = 0; index < 101; index++) {
            service.onItineraryChanged(new TripItineraryChanged(TRIP_ID, FIRST_USER));
        }

        PresenceResponse response = service.heartbeat(TRIP_ID, FIRST_USER, 0L);
        assertThat(response.revision()).isEqualTo(101L);
        assertThat(response.changedByAnotherMember()).isTrue();
    }

    @Test
    void deletionRemovesOnlyTheDeletedTripsPresenceAndRevisionHistory() {
        TripRepository trips = mock(TripRepository.class);
        TripMemberRepository members = mock(TripMemberRepository.class);
        UserRepository users = mock(UserRepository.class);
        TripPresenceService service = new TripPresenceService(trips, members, users);
        long otherTripId = 20L;
        for (Long tripId : List.of(TRIP_ID, otherTripId)) {
            when(trips.existsById(tripId)).thenReturn(true);
            when(members.existsByTripIdAndUserId(tripId, FIRST_USER)).thenReturn(true);
            service.heartbeat(tripId, FIRST_USER, null);
            service.onItineraryChanged(new TripItineraryChanged(tripId, SECOND_USER));
        }

        service.onTripDeleted(new TripDeleted(TRIP_ID));

        Map<?, ?> states = (Map<?, ?>) ReflectionTestUtils.getField(service, "states");
        assertThat(states.containsKey(TRIP_ID)).isFalse();
        assertThat(states.containsKey(otherTripId)).isTrue();
        assertThat(service.heartbeat(otherTripId, FIRST_USER, 0L).revision()).isEqualTo(1L);
    }

    @Test
    void delayedChangeAndHeartbeatCannotRecreateDeletedTripState() {
        TripRepository trips = mock(TripRepository.class);
        TripMemberRepository members = mock(TripMemberRepository.class);
        UserRepository users = mock(UserRepository.class);
        TripPresenceService service = new TripPresenceService(trips, members, users);
        when(trips.existsById(TRIP_ID)).thenReturn(true);
        when(members.existsByTripIdAndUserId(TRIP_ID, FIRST_USER)).thenReturn(true);
        service.heartbeat(TRIP_ID, FIRST_USER, null);
        service.onTripDeleted(new TripDeleted(TRIP_ID));
        when(trips.existsById(TRIP_ID)).thenReturn(false);

        service.onItineraryChanged(new TripItineraryChanged(TRIP_ID, SECOND_USER));
        assertThatThrownBy(() -> service.heartbeat(TRIP_ID, FIRST_USER, 0L))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        error -> assertThat(error.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND));

        Map<?, ?> states = (Map<?, ?>) ReflectionTestUtils.getField(service, "states");
        assertThat(states).isEmpty();
    }

    private TripPresenceService service(Clock clock) {
        TripRepository trips = mock(TripRepository.class);
        TripMemberRepository members = mock(TripMemberRepository.class);
        UserRepository users = mock(UserRepository.class);
        when(trips.existsById(TRIP_ID)).thenReturn(true);
        when(members.existsByTripIdAndUserId(TRIP_ID, FIRST_USER)).thenReturn(true);
        when(members.existsByTripIdAndUserId(TRIP_ID, SECOND_USER)).thenReturn(true);
        when(users.findAllById(anyList())).thenReturn(List.of());
        return new TripPresenceService(trips, members, users, clock);
    }
}

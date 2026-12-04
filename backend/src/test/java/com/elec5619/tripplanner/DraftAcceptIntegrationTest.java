package com.elec5619.tripplanner;

import com.elec5619.tripplanner.model.Activity;
import com.elec5619.tripplanner.model.Trip;
import com.elec5619.tripplanner.model.TripMember;
import com.elec5619.tripplanner.model.User;
import com.elec5619.tripplanner.repository.ActivityRepository;
import com.elec5619.tripplanner.repository.TripMemberRepository;
import com.elec5619.tripplanner.repository.TripRepository;
import com.elec5619.tripplanner.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Acceptance as the endpoint really runs it: validation, the transaction and
 * the writes, rather than a mocked ActivityService.
 *
 * Raised in review of PR #45 — the service tests mock the write, so they prove
 * that acceptance calls ActivityService and nothing about what happens when it
 * refuses. These cover the two cases that matter: input the manual form would
 * have rejected, and a batch whose later member fails after earlier ones have
 * been written.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class DraftAcceptIntegrationTest {

    @Autowired MockMvc mockMvc;
    @Autowired UserRepository userRepository;
    @Autowired TripRepository tripRepository;
    @Autowired TripMemberRepository tripMemberRepository;
    @Autowired ActivityRepository activityRepository;

    private Long tripId;
    private MockHttpSession session;

    private static final LocalDate DAY = LocalDate.of(2026, 10, 1);

    @BeforeEach
    void setUp() {
        activityRepository.deleteAll();
        tripMemberRepository.deleteAll();
        tripRepository.deleteAll();
        userRepository.deleteAll();

        User user = userRepository.save(
                new User("draft-accept@test.local", "hash", "Draft Accept"));

        Trip trip = new Trip();
        trip.setCreatedBy(user.getId());
        trip.setName("Accept test");
        trip.setDestination("Kyoto");
        trip.setStartDate(DAY);
        trip.setEndDate(DAY.plusDays(3));
        trip.setGroupSize(2);
        trip.setGroupBudget(new BigDecimal("1000.00"));
        trip.setCreatedAt(LocalDateTime.now());
        trip.setUpdatedAt(LocalDateTime.now());
        tripId = tripRepository.save(trip).getId();

        TripMember member = new TripMember();
        member.setTripId(tripId);
        member.setUserId(user.getId());
        member.setPersonalBudget(new BigDecimal("500.00"));
        member.setJoinedAt(LocalDateTime.now());
        tripMemberRepository.save(member);

        session = new MockHttpSession();
        session.setAttribute("authenticatedUserId", user.getId());
    }

    /** The marker for an itinerary with nothing in it. */
    private String emptyMarker() throws Exception {
        return DAY + ":" + DAY.plusDays(3) + ":e3b0c44298fc1c149afbf4c8";
    }

    private String activityJson(String name, String time, String location) {
        return """
                {"activityDate":"%s","startTime":"%s","name":%s,"activityType":"ATTRACTION",
                 "locationName":%s,"latitude":34.99,"longitude":135.78,"notes":null}
                """.formatted(DAY, time,
                name == null ? "null" : "\"" + name + "\"",
                location == null ? "null" : "\"" + location + "\"");
    }

    private void expectRejected(String body) throws Exception {
        mockMvc.perform(post("/api/trips/" + tripId + "/draft/accept")
                        .session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest());
        assertThat(activityRepository.findByTripIdOrderByActivityDateAscSortOrderAsc(tripId))
                .isEmpty();
    }

    @Test
    void anAcceptedActivityWithoutANameIsRejectedAndNothingIsWritten() throws Exception {
        // The manual form refuses this through CreateActivityRequest's own
        // annotations. Building that record in code does not run them, so
        // without cascaded validation acceptance was a way past the same check.
        expectRejected("""
                {"itineraryVersion":"%s","activities":[%s]}
                """.formatted(emptyMarker(), activityJson(null, "09:00", "Kiyomizu-dera")));
    }

    @Test
    void anAcceptedActivityWithoutALocationIsRejectedAndNothingIsWritten() throws Exception {
        expectRejected("""
                {"itineraryVersion":"%s","activities":[%s]}
                """.formatted(emptyMarker(), activityJson("Visit", "09:00", null)));
    }

    @Test
    void aNullActivityInTheListIsRejectedRatherThanFailingTheServer() throws Exception {
        expectRejected("""
                {"itineraryVersion":"%s","activities":[null]}
                """.formatted(emptyMarker()));
    }

    @Test
    void anActivityOutsideTheTripDatesIsRejectedAndNothingIsWritten() throws Exception {
        String outside = """
                {"activityDate":"2026-12-25","startTime":"09:00","name":"Too late",
                 "activityType":"ATTRACTION","locationName":"Somewhere",
                 "latitude":34.99,"longitude":135.78,"notes":null}
                """;
        mockMvc.perform(post("/api/trips/" + tripId + "/draft/accept")
                        .session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"itineraryVersion":"%s","activities":[%s]}
                                """.formatted(emptyMarker(), outside)))
                .andExpect(status().isBadRequest());

        assertThat(activityRepository.findByTripIdOrderByActivityDateAscSortOrderAsc(tripId))
                .isEmpty();
    }

    @Test
    void aBatchWhoseLaterActivityFailsWritesNoneOfIt() throws Exception {
        // Two activities sharing a start time: the second trips SCRUM-151's
        // duplicate rule after the first has already been written. The
        // transaction has to take the first one back out again, or the member
        // is left working out which half of their draft landed.
        String body = """
                {"itineraryVersion":"%s","activities":[%s,%s]}
                """.formatted(emptyMarker(),
                activityJson("Kiyomizu-dera", "09:00", "Kiyomizu-dera"),
                activityJson("Ginkaku-ji", "09:00", "Ginkaku-ji"));

        mockMvc.perform(post("/api/trips/" + tripId + "/draft/accept")
                        .session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest());

        assertThat(activityRepository.findByTripIdOrderByActivityDateAscSortOrderAsc(tripId))
                .as("the first activity must not survive the second one failing")
                .isEmpty();
    }

    @Test
    void aStaleMarkerIsRejectedAndNothingIsWritten() throws Exception {
        Activity existing = new Activity();
        existing.setTripId(tripId);
        existing.setCreatedBy(1L);
        existing.setName("Already here");
        existing.setActivityType("OTHER");
        existing.setActivityDate(DAY);
        existing.setSortOrder(0);
        activityRepository.save(existing);

        mockMvc.perform(post("/api/trips/" + tripId + "/draft/accept")
                        .session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"itineraryVersion":"%s","activities":[%s]}
                                """.formatted(emptyMarker(),
                                activityJson("Visit", "09:00", "Kiyomizu-dera"))))
                .andExpect(status().isConflict());

        assertThat(activityRepository.findByTripIdOrderByActivityDateAscSortOrderAsc(tripId))
                .hasSize(1);
    }
}

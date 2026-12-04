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

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class Sprint2ActivityIntegrationTest {
    @Autowired MockMvc mockMvc;
    @Autowired ActivityRepository activityRepository;
    @Autowired TripMemberRepository memberRepository;
    @Autowired TripRepository tripRepository;
    @Autowired UserRepository userRepository;

    private Long tripId;
    private Long activityId;
    private MockHttpSession aliceSession;
    private MockHttpSession bobSession;

    @BeforeEach
    void setUp() {
        activityRepository.deleteAll();
        memberRepository.deleteAll();
        tripRepository.deleteAll();
        userRepository.deleteAll();

        User alice = userRepository.save(new User("alice-sprint2@example.com", "hash", "Alice"));
        User bob = userRepository.save(new User("bob-sprint2@example.com", "hash", "Bob"));
        aliceSession = session(alice);
        bobSession = session(bob);

        Trip trip = new Trip();
        trip.setCreatedBy(alice.getId());
        trip.setName("Sydney weekend");
        trip.setDestination("Sydney");
        trip.setStartDate(LocalDate.parse("2026-09-20"));
        trip.setEndDate(LocalDate.parse("2026-09-22"));
        trip.setGroupSize(2);
        trip.setCreatedAt(LocalDateTime.now());
        trip.setUpdatedAt(LocalDateTime.now());
        tripId = tripRepository.save(trip).getId();

        addMember(alice.getId());
        addMember(bob.getId());

        Activity activity = new Activity();
        activity.setTripId(tripId);
        activity.setCreatedBy(alice.getId());
        activity.setName("Opera House");
        activity.setActivityType("ATTRACTION");
        activity.setActivityDate(LocalDate.parse("2026-09-20"));
        activity.setLocationName("Circular Quay");
        activity.setLatitude(new BigDecimal("-33.856784"));
        activity.setLongitude(new BigDecimal("151.215297"));
        activityId = activityRepository.saveAndFlush(activity).getId();
    }

    private MockHttpSession session(User user) {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute("authenticatedUserId", user.getId());
        return session;
    }

    private void addMember(Long userId) {
        TripMember member = new TripMember();
        member.setTripId(tripId);
        member.setUserId(userId);
        member.setPersonalBudget(BigDecimal.ZERO);
        member.setJoinedAt(LocalDateTime.now());
        memberRepository.save(member);
    }

    private String updateBody(String name, String version) {
        return """
                {"name":"%s","activityType":"ATTRACTION",
                 "activityDate":"2026-09-20","locationName":"Circular Quay",
                 "latitude":-33.856784,"longitude":151.215297,"version":%s}
                """.formatted(name, version);
    }

    @Test
    void staleEditConflictsAndMissingVersionIsRejectedAsMalformed() throws Exception {
        Long originalVersion = activityRepository.findById(activityId).orElseThrow().getVersion();

        mockMvc.perform(put("/api/trips/{tripId}/activities/{activityId}", tripId, activityId).with(csrf())
                        .session(bobSession).contentType(MediaType.APPLICATION_JSON)
                        .content(updateBody("Bob's stop", originalVersion.toString())))
                .andExpect(status().isOk());

        mockMvc.perform(put("/api/trips/{tripId}/activities/{activityId}", tripId, activityId).with(csrf())
                        .session(aliceSession).contentType(MediaType.APPLICATION_JSON)
                        .content(updateBody("Alice's stop", originalVersion.toString())))
                .andExpect(status().isConflict());

        mockMvc.perform(put("/api/trips/{tripId}/activities/{activityId}", tripId, activityId).with(csrf())
                        .session(aliceSession).contentType(MediaType.APPLICATION_JSON)
                        .content(updateBody("Alice's stop", "null")))
                .andExpect(status().isBadRequest());

        assertThat(activityRepository.findById(activityId).orElseThrow().getName())
                .isEqualTo("Bob's stop");
    }

    @Test
    void reorderRequiresEveryCurrentActivityVersion() throws Exception {
        Activity second = new Activity();
        second.setTripId(tripId);
        second.setCreatedBy((Long) aliceSession.getAttribute("authenticatedUserId"));
        second.setName("Lunch");
        second.setActivityType("DINING");
        second.setActivityDate(LocalDate.parse("2026-09-20"));
        second.setLocationName("The Rocks");
        Long secondId = activityRepository.saveAndFlush(second).getId();
        Long firstVersion = activityRepository.findById(activityId).orElseThrow().getVersion();
        Long secondVersion = activityRepository.findById(secondId).orElseThrow().getVersion();

        String staleRequest = """
                {"orderedActivityIds":[%d,%d],"versions":{"%d":%d,"%d":-1}}
                """.formatted(secondId, activityId, activityId, firstVersion, secondId);
        mockMvc.perform(put("/api/trips/{tripId}/activities/order", tripId).with(csrf())
                        .session(aliceSession).contentType(MediaType.APPLICATION_JSON)
                        .content(staleRequest))
                .andExpect(status().isConflict());
        assertThat(activityRepository.findById(activityId).orElseThrow().getSortOrder())
                .isEqualTo(0);

        String validRequest = """
                {"orderedActivityIds":[%d,%d],"versions":{"%d":%d,"%d":%d}}
                """.formatted(secondId, activityId, activityId, firstVersion,
                        secondId, secondVersion);
        mockMvc.perform(put("/api/trips/{tripId}/activities/order", tripId).with(csrf())
                        .session(aliceSession).contentType(MediaType.APPLICATION_JSON)
                        .content(validRequest))
                .andExpect(status().isOk());
        assertThat(activityRepository.findById(secondId).orElseThrow().getSortOrder())
                .isEqualTo(0);
    }

    @Test
    void presenceShowsOtherMemberAndNotifiesAfterCommittedChange() throws Exception {
        mockMvc.perform(post("/api/trips/{tripId}/presence", tripId).with(csrf()).session(aliceSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.revision").value(0));
        mockMvc.perform(post("/api/trips/{tripId}/presence", tripId).with(csrf()).session(bobSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.otherMembers[0].displayName").value("Alice"));

        Long version = activityRepository.findById(activityId).orElseThrow().getVersion();
        mockMvc.perform(put("/api/trips/{tripId}/activities/{activityId}", tripId, activityId).with(csrf())
                        .session(aliceSession).contentType(MediaType.APPLICATION_JSON)
                        .content(updateBody("Updated stop", version.toString())))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/trips/{tripId}/presence?since=0", tripId).with(csrf()).session(bobSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.changedByAnotherMember").value(true));
        mockMvc.perform(post("/api/trips/{tripId}/presence?since=0", tripId).with(csrf()).session(aliceSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.changedByAnotherMember").value(false));

        mockMvc.perform(delete("/api/trips/{tripId}/presence", tripId).with(csrf()).session(aliceSession))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/trips/{tripId}/presence", tripId).with(csrf()).session(bobSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.otherMembers.length()").value(0));
    }

    @Test
    void mapDataRequiresMembershipAndKeepsCoordinates() throws Exception {
        mockMvc.perform(get("/api/trips/{tripId}/map?date=2026-09-20", tripId)
                        .session(bobSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.activities[0].name").value("Opera House"))
                .andExpect(jsonPath("$.data.activities[0].latitude").value(-33.856784));

        User outsider = userRepository.save(new User("outsider-sprint2@example.com", "hash", "Outsider"));
        mockMvc.perform(get("/api/trips/{tripId}/map?date=2026-09-20", tripId)
                        .session(session(outsider)))
                .andExpect(status().isForbidden());
    }
}

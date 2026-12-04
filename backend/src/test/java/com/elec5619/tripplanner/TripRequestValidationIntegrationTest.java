package com.elec5619.tripplanner;

import com.elec5619.tripplanner.model.Trip;
import com.elec5619.tripplanner.model.TripMember;
import com.elec5619.tripplanner.model.User;
import com.elec5619.tripplanner.repository.TripMemberRepository;
import com.elec5619.tripplanner.repository.TripRepository;
import com.elec5619.tripplanner.repository.UserRepository;
import com.elec5619.tripplanner.service.TripInvitationService;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class TripRequestValidationIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired UserRepository users;
    @Autowired TripRepository trips;
    @Autowired TripMemberRepository members;
    @Autowired TripInvitationService invitations;
    private User owner;
    private User joiner;
    private Trip trip;
    private String token;

    @BeforeEach
    void setup() {
        owner = users.saveAndFlush(new User(UUID.randomUUID() + "@example.com", "hash", "Owner"));
        joiner = users.saveAndFlush(new User(UUID.randomUUID() + "@example.com", "hash", "Joiner"));
        trip = new Trip();
        trip.setCreatedBy(owner.getId());
        trip.setName("Validation trip");
        trip.setDestination("Sydney");
        trip.setStartDate(LocalDate.of(2026, 10, 1));
        trip.setEndDate(LocalDate.of(2026, 10, 3));
        trip.setGroupSize(2);
        trip.setCreatedAt(LocalDateTime.now());
        trip.setUpdatedAt(LocalDateTime.now());
        trip = trips.saveAndFlush(trip);
        addMember(owner);
        token = invitations.createOrGetInvitation(trip.getId(), owner.getId()).getToken();
    }

    private MockHttpSession session(User user) {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute("authenticatedUserId", user.getId());
        return session;
    }

    private void addMember(User user) {
        TripMember member = new TripMember();
        member.setTripId(trip.getId());
        member.setUserId(user.getId());
        member.setPersonalBudget(BigDecimal.ZERO);
        member.setJoinedAt(LocalDateTime.now());
        members.saveAndFlush(member);
    }

    private String createBody(String budget, String destination) {
        return "{\"name\":\"New trip\",\"destination\":\"" + destination
                + "\",\"startDate\":\"2026-10-01\",\"endDate\":\"2026-10-03\","
                + "\"groupSize\":2,\"personalBudget\":" + budget + "}";
    }

    @Test
    void invalidPersonalBudgetsRejectCreateAndRedeemWithoutWriting() throws Exception {
        long tripCount = trips.count();
        long memberCount = members.count();
        for (String budget : new String[]{"-0.01", "0.001", "10000000000", "null"}) {
            mvc.perform(post("/api/trips").with(csrf()).session(session(owner))
                    .contentType(MediaType.APPLICATION_JSON).content(createBody(budget, "Sydney")))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.success").value(false));
            mvc.perform(post("/api/invitations/{token}/redeem", token).with(csrf()).session(session(joiner))
                    .contentType(MediaType.APPLICATION_JSON).content("{\"personalBudget\":" + budget + "}"))
                    .andExpect(status().isBadRequest());
            assertThat(trips.count()).isEqualTo(tripCount);
            assertThat(members.count()).isEqualTo(memberCount);
        }
    }

    @Test
    void maximumPersonalBudgetIsStoredExactlyOnCreateAndRedeem() throws Exception {
        String budget = "9999999999.99";
        String response = mvc.perform(post("/api/trips").with(csrf()).session(session(owner))
                .contentType(MediaType.APPLICATION_JSON).content(createBody(budget, "Sydney")))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        Number createdId = com.jayway.jsonpath.JsonPath.read(response, "$.data.id");
        assertThat(members.findByTripIdAndUserId(createdId.longValue(), owner.getId()).orElseThrow()
                .getPersonalBudget()).isEqualByComparingTo(budget);
        mvc.perform(post("/api/invitations/{token}/redeem", token).with(csrf()).session(session(joiner))
                .contentType(MediaType.APPLICATION_JSON).content("{\"personalBudget\":" + budget + "}"))
                .andExpect(status().isOk());
        assertThat(members.findByTripIdAndUserId(trip.getId(), joiner.getId()).orElseThrow()
                .getPersonalBudget()).isEqualByComparingTo(budget);
    }

    @Test
    void destinationLengthIsValidatedBeforePersistence() throws Exception {
        long before = trips.count();
        mvc.perform(post("/api/trips").with(csrf()).session(session(owner))
                .contentType(MediaType.APPLICATION_JSON).content(createBody("0", "x".repeat(256))))
                .andExpect(status().isBadRequest());
        assertThat(trips.count()).isEqualTo(before);
        mvc.perform(post("/api/trips").with(csrf()).session(session(owner))
                .contentType(MediaType.APPLICATION_JSON).content(createBody("0", "x".repeat(255))))
                .andExpect(status().isCreated());
    }

    @Test
    void missingQueryParametersReturn400WithApiEnvelope() throws Exception {
        mvc.perform(get("/api/trips/{id}/map", trip.getId()).session(session(owner)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Missing required request parameter: date"));
        mvc.perform(get("/api/places/search").session(session(owner)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Missing required request parameter: q"));
    }

    @Test
    void removingASettledMemberNeedsNoRequestBody() throws Exception {
        addMember(joiner);
        // Removal carries no payload any more: whether it is allowed is read
        // from the member's own balance, not asserted by the caller.
        mvc.perform(delete("/api/trips/{id}/members/{member}", trip.getId(), joiner.getId())
                .with(csrf()).session(session(owner)))
                .andExpect(status().isNoContent());
        assertThat(members.existsByTripIdAndUserId(trip.getId(), joiner.getId())).isFalse();
    }
}

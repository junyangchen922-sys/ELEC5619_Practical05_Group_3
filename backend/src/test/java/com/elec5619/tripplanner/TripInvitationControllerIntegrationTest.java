package com.elec5619.tripplanner;

import com.elec5619.tripplanner.model.Trip;
import com.elec5619.tripplanner.model.TripMember;
import com.elec5619.tripplanner.model.TripInvitation;
import com.elec5619.tripplanner.model.User;
import com.elec5619.tripplanner.repository.TripInvitationRepository;
import com.elec5619.tripplanner.repository.TripMemberRepository;
import com.elec5619.tripplanner.repository.TripRepository;
import com.elec5619.tripplanner.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class TripInvitationControllerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private TripRepository tripRepository;

    @Autowired
    private TripMemberRepository tripMemberRepository;

    @Autowired
    private TripInvitationRepository tripInvitationRepository;

    private User user;
    private MockHttpSession authenticatedSession;

    @BeforeEach
    void setUp() {

        tripInvitationRepository.deleteAll();
        tripMemberRepository.deleteAll();
        tripRepository.deleteAll();
        userRepository.deleteAll();

        user = userRepository.save(
                new User(
                        "member@example.com",
                        "encoded-password",
                        "Trip Member"
                )
        );

        authenticatedSession = new MockHttpSession();
        authenticatedSession.setAttribute(
                "authenticatedUserId",
                user.getId()
        );
    }

    @Test
    void createInvitation_shouldReturn200_andCreateInvitation()
            throws Exception {

        Trip trip = createTrip(user.getId());

        addMember(
                trip.getId(),
                user.getId()
        );

        long memberCountBefore =
                tripMemberRepository.count();

        mockMvc.perform(
                        post(
                                "/api/trips/{tripId}/invitations",
                                trip.getId()
                        ).with(csrf())
                                .session(authenticatedSession)
                )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success")
                        .value(true))
                .andExpect(jsonPath("$.message")
                        .value(
                                "Invitation created or retrieved successfully"
                        ))
                .andExpect(jsonPath("$.data.id")
                        .exists())
                .andExpect(jsonPath("$.data.tripId")
                        .value(trip.getId()))
                .andExpect(jsonPath("$.data.token")
                        .isNotEmpty())
                .andExpect(jsonPath("$.data.revoked")
                        .value(false));

        assertThat(
                tripInvitationRepository.count()
        ).isEqualTo(1);

        assertThat(
                tripMemberRepository.count()
        ).isEqualTo(memberCountBefore);

        TripInvitation invitation =
                tripInvitationRepository
                        .findAll()
                        .get(0);

        assertThat(invitation.getTripId())
                .isEqualTo(trip.getId());

        assertThat(invitation.getCreatedBy())
                .isEqualTo(user.getId());

        assertThat(invitation.isRevoked())
                .isFalse();

        assertThat(invitation.getToken())
                .isNotBlank();

        assertThat(invitation.getExpiresAt())
                .isNull();
    }

    @Test
    void createInvitation_shouldReturnExistingInvitation_whenValidLinkAlreadyExists()
            throws Exception {

        Trip trip = createTrip(user.getId());

        addMember(
                trip.getId(),
                user.getId()
        );

        mockMvc.perform(
                        post(
                                "/api/trips/{tripId}/invitations",
                                trip.getId()
                        ).with(csrf())
                                .session(authenticatedSession)
                )
                .andExpect(status().isOk());

        assertThat(
                tripInvitationRepository.count()
        ).isEqualTo(1);

        String originalToken =
                tripInvitationRepository
                        .findAll()
                        .get(0)
                        .getToken();

        mockMvc.perform(
                        post(
                                "/api/trips/{tripId}/invitations",
                                trip.getId()
                        ).with(csrf())
                                .session(authenticatedSession)
                )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success")
                        .value(true))
                .andExpect(jsonPath("$.data.token")
                        .value(originalToken));

        assertThat(
                tripInvitationRepository.count()
        ).isEqualTo(1);
    }

    @Test
    void createInvitation_shouldReturn403_whenUserIsNotMember()
            throws Exception {

        User owner = userRepository.save(
                new User(
                        "owner@example.com",
                        "encoded-password",
                        "Trip Owner"
                )
        );

        Trip trip = createTrip(owner.getId());

        addMember(
                trip.getId(),
                owner.getId()
        );

        mockMvc.perform(
                        post(
                                "/api/trips/{tripId}/invitations",
                                trip.getId()
                        ).with(csrf())
                                .session(authenticatedSession)
                )
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success")
                        .value(false))
                .andExpect(jsonPath("$.message")
                        .value(
                                "You do not have access to this trip"
                        ));

        assertThat(
                tripInvitationRepository.count()
        ).isZero();
    }

    @Test
    void createInvitation_shouldReturn404_whenTripDoesNotExist()
            throws Exception {

        mockMvc.perform(
                        post(
                                "/api/trips/{tripId}/invitations",
                                999999L
                        ).with(csrf())
                                .session(authenticatedSession)
                )
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.success")
                        .value(false))
                .andExpect(jsonPath("$.message")
                        .value("Trip not found"));

        assertThat(
                tripInvitationRepository.count()
        ).isZero();
    }

    @Test
    void createInvitation_shouldReturn401_whenUserIsNotAuthenticated()
            throws Exception {

        mockMvc.perform(
                        post(
                                "/api/trips/{tripId}/invitations",
                                1L
                        ).with(csrf())
                )
                .andExpect(status().isUnauthorized());

        assertThat(
                tripInvitationRepository.count()
        ).isZero();
    }

    @Test
    void revokeInvitation_shouldReturn200_whenUserIsTripOwner()
            throws Exception {

        Trip trip = createTrip(user.getId());

        addMember(
                trip.getId(),
                user.getId()
        );

        TripInvitation invitation =
                createInvitation(
                        trip.getId(),
                        user.getId(),
                        "owner-token"
                );

        mockMvc.perform(
                        delete(
                                "/api/trips/{tripId}/invitations/{invitationId}",
                                trip.getId(),
                                invitation.getId()
                        ).with(csrf())
                                .session(authenticatedSession)
                )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success")
                        .value(true))
                .andExpect(jsonPath("$.message")
                        .value("Invitation revoked successfully"));

        TripInvitation savedInvitation =
                tripInvitationRepository
                        .findById(invitation.getId())
                        .orElseThrow();

        assertThat(savedInvitation.isRevoked())
                .isTrue();
    }

    @Test
    void revokeInvitation_shouldReturn403_whenUserIsNotTripOwner()
            throws Exception {

        User owner = userRepository.save(
                new User(
                        "owner@example.com",
                        "encoded-password",
                        "Trip Owner"
                )
        );

        Trip trip = createTrip(owner.getId());

        addMember(
                trip.getId(),
                owner.getId()
        );

        addMember(
                trip.getId(),
                user.getId()
        );

        TripInvitation invitation =
                createInvitation(
                        trip.getId(),
                        owner.getId(),
                        "member-cannot-revoke"
                );

        mockMvc.perform(
                        delete(
                                "/api/trips/{tripId}/invitations/{invitationId}",
                                trip.getId(),
                                invitation.getId()
                        ).with(csrf())
                                .session(authenticatedSession)
                )
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success")
                        .value(false))
                .andExpect(jsonPath("$.message")
                        .value(
                                "Only the trip owner can revoke invitations"
                        ));

        TripInvitation savedInvitation =
                tripInvitationRepository
                        .findById(invitation.getId())
                        .orElseThrow();

        assertThat(savedInvitation.isRevoked())
                .isFalse();
    }

    @Test
    void revokeInvitation_shouldReturn404_whenInvitationDoesNotExist()
            throws Exception {

        Trip trip = createTrip(user.getId());

        addMember(
                trip.getId(),
                user.getId()
        );

        mockMvc.perform(
                        delete(
                                "/api/trips/{tripId}/invitations/{invitationId}",
                                trip.getId(),
                                999999L
                        ).with(csrf())
                                .session(authenticatedSession)
                )
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.success")
                        .value(false))
                .andExpect(jsonPath("$.message")
                        .value("Invitation not found"));
    }

    @Test
    void createInvitation_shouldCreateNewToken_afterPreviousInvitationIsRevoked()
            throws Exception {

        Trip trip = createTrip(user.getId());

        addMember(
                trip.getId(),
                user.getId()
        );

        TripInvitation oldInvitation =
                createInvitation(
                        trip.getId(),
                        user.getId(),
                        "old-token"
                );

        mockMvc.perform(
                        delete(
                                "/api/trips/{tripId}/invitations/{invitationId}",
                                trip.getId(),
                                oldInvitation.getId()
                        ).with(csrf())
                                .session(authenticatedSession)
                )
                .andExpect(status().isOk());

        mockMvc.perform(
                        post(
                                "/api/trips/{tripId}/invitations",
                                trip.getId()
                        ).with(csrf())
                                .session(authenticatedSession)
                )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success")
                        .value(true))
                .andExpect(jsonPath("$.data.token")
                        .isNotEmpty())
                .andExpect(jsonPath("$.data.token")
                        .value(
                                org.hamcrest.Matchers.not("old-token")
                        ));

        assertThat(
                tripInvitationRepository.count()
        ).isEqualTo(2);

        TripInvitation revokedInvitation =
                tripInvitationRepository
                        .findById(oldInvitation.getId())
                        .orElseThrow();

        assertThat(revokedInvitation.isRevoked())
                .isTrue();

        var validInvitations =
                tripInvitationRepository
                        .findValidInvitationsByTripId(
                                trip.getId(),
                                LocalDateTime.now()
                        );

        assertThat(validInvitations)
                .hasSize(1);

        assertThat(
                validInvitations.get(0).getToken()
        ).isNotEqualTo("old-token");

        assertThat(
                validInvitations.get(0).isRevoked()
        ).isFalse();
    }

    @Test
    void revokeInvitation_shouldReturn401_whenUserIsNotAuthenticated()
            throws Exception {

        mockMvc.perform(
                        delete(
                                "/api/trips/{tripId}/invitations/{invitationId}",
                                1L,
                                1L
                        ).with(csrf())
                )
                .andExpect(status().isUnauthorized());
    }

    private Trip createTrip(Long createdBy) {

        LocalDateTime now =
                LocalDateTime.now();

        Trip trip = new Trip();

        trip.setCreatedBy(createdBy);
        trip.setName("Sydney Trip");
        trip.setDestination("Sydney");
        trip.setStartDate(
                LocalDate.of(2026, 10, 10)
        );
        trip.setEndDate(
                LocalDate.of(2026, 10, 15)
        );
        trip.setGroupSize(4);
        trip.setGroupBudget(
                new BigDecimal("3000.00")
        );
        trip.setInterests(
                "Food and nature"
        );
        trip.setCreatedAt(now);
        trip.setUpdatedAt(now);

        return tripRepository.save(trip);
    }

    private TripMember addMember(
            Long tripId,
            Long userId) {

        TripMember member =
                new TripMember();

        member.setTripId(tripId);
        member.setUserId(userId);
        member.setPersonalBudget(
                BigDecimal.ZERO
        );
        member.setJoinedAt(
                LocalDateTime.now()
        );

        return tripMemberRepository.save(member);
    }

    private TripInvitation createInvitation(
            Long tripId,
            Long createdBy,
            String token) {

        TripInvitation invitation =
                new TripInvitation();

        invitation.setTripId(tripId);
        invitation.setCreatedBy(createdBy);
        invitation.setToken(token);
        invitation.setRevoked(false);
        invitation.setExpiresAt(null);
        invitation.setCreatedAt(
                LocalDateTime.now()
        );

        return tripInvitationRepository.save(invitation);
    }
}

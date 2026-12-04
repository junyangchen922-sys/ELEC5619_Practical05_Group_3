package com.elec5619.tripplanner;

import com.elec5619.tripplanner.model.Trip;
import com.elec5619.tripplanner.model.TripInvitation;
import com.elec5619.tripplanner.model.TripMember;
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
import org.springframework.http.MediaType;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class InvitationRedeemControllerIntegrationTest {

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
                        "joiner@example.com",
                        "encoded-password",
                        "Join User"
                )
        );

        authenticatedSession = new MockHttpSession();
        authenticatedSession.setAttribute(
                "authenticatedUserId",
                user.getId()
        );
    }

    @Test
    void redeemInvitation_shouldAddUserAsMember_whenInvitationIsValid()
            throws Exception {

        User owner = createUser(
                "owner@example.com",
                "Trip Owner"
        );

        Trip trip = createTrip(owner.getId());

        addMember(
                trip.getId(),
                owner.getId()
        );

        TripInvitation invitation =
                createInvitation(
                        trip.getId(),
                        owner.getId(),
                        "valid-token",
                        false,
                        null
                );

        long memberCountBefore =
                tripMemberRepository.count();

        mockMvc.perform(
                post(
                        "/api/invitations/{token}/redeem",
                        invitation.getToken()
                ).with(csrf())
                        .session(authenticatedSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                "personalBudget": 850.50
                                }
                                """)
        )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success")
                        .value(true))
                .andExpect(jsonPath("$.message")
                        .value(
                                "Invitation redeemed successfully"
                        ))
                .andExpect(jsonPath("$.data.id")
                        .value(trip.getId()))
                .andExpect(jsonPath("$.data.name")
                        .value("Sydney Trip"));

        assertThat(
                tripMemberRepository.count()
        ).isEqualTo(memberCountBefore + 1);

        assertThat(
                tripMemberRepository
                        .existsByTripIdAndUserId(
                                trip.getId(),
                                user.getId()
                        )
        ).isTrue();

        TripMember membership =
                tripMemberRepository
                        .findByTripIdAndUserId(
                                trip.getId(),
                                user.getId()
                        )
                        .orElseThrow();

        assertThat(
                membership.getPersonalBudget()
        ).isEqualByComparingTo(
                new BigDecimal("850.50")
        );
    }

    @Test
    void redeemInvitation_shouldNotCreateDuplicateMembership_whenUserIsAlreadyMember()
            throws Exception {

        User owner = createUser(
                "owner@example.com",
                "Trip Owner"
        );

        Trip trip = createTrip(owner.getId());

        addMember(
                trip.getId(),
                owner.getId()
        );

        addMember(
                trip.getId(),
                user.getId(),
                new BigDecimal("500.00")
        );

        TripInvitation invitation =
                createInvitation(
                        trip.getId(),
                        owner.getId(),
                        "existing-member-token",
                        false,
                        null
                );

        long memberCountBefore =
                tripMemberRepository.count();

        mockMvc.perform(
                post(
                        "/api/invitations/{token}/redeem",
                        invitation.getToken()
                ).with(csrf())
                        .session(authenticatedSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                "personalBudget": 900.00
                                }
                                """)
        )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success")
                        .value(true))
                .andExpect(jsonPath("$.data.id")
                        .value(trip.getId()));

        assertThat(
                tripMemberRepository.count()
        ).isEqualTo(memberCountBefore);

        assertThat(
                tripMemberRepository.findByTripIdAndUserId(
                        trip.getId(),
                        user.getId()
                )
        ).isPresent();

        TripMember existingMembership =
                tripMemberRepository
                        .findByTripIdAndUserId(
                                trip.getId(),
                                user.getId()
                        )
                        .orElseThrow();

        assertThat(
                existingMembership.getPersonalBudget()
        ).isEqualByComparingTo(
                new BigDecimal("500.00")
        );
        }

    @Test
    void redeemInvitation_shouldReturn404_whenTokenIsInvalid()
            throws Exception {

        mockMvc.perform(
                        post(
                                "/api/invitations/{token}/redeem",
                                "invalid-token"
                        ).with(csrf())
                                .session(authenticatedSession)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {
                                        "personalBudget": 100.00
                                        }
                                        """)

                )
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.success")
                        .value(false))
                .andExpect(jsonPath("$.message")
                        .value(
                                "Invitation is invalid or no longer valid"
                        ));

        assertThat(
                tripMemberRepository.count()
        ).isZero();
    }

    @Test
    void redeemInvitation_shouldReturn404_whenInvitationIsRevoked()
            throws Exception {

        User owner = createUser(
                "owner@example.com",
                "Trip Owner"
        );

        Trip trip = createTrip(owner.getId());

        addMember(
                trip.getId(),
                owner.getId()
        );

        TripInvitation invitation =
                createInvitation(
                        trip.getId(),
                        owner.getId(),
                        "revoked-token",
                        true,
                        null
                );

        long memberCountBefore =
                tripMemberRepository.count();

        mockMvc.perform(
                        post(
                                "/api/invitations/{token}/redeem",
                                invitation.getToken()
                        ).with(csrf())
                                .session(authenticatedSession)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {
                                        "personalBudget": 100.00
                                        }
                                        """)
                )
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.success")
                        .value(false))
                .andExpect(jsonPath("$.message")
                        .value(
                                "Invitation is invalid or no longer valid"
                        ));

        assertThat(
                tripMemberRepository.count()
        ).isEqualTo(memberCountBefore);

        assertThat(
                tripMemberRepository
                        .existsByTripIdAndUserId(
                                trip.getId(),
                                user.getId()
                        )
        ).isFalse();
    }

    @Test
    void redeemInvitation_shouldReturn404_whenInvitationIsExpired()
            throws Exception {

        User owner = createUser(
                "owner@example.com",
                "Trip Owner"
        );

        Trip trip = createTrip(owner.getId());

        addMember(
                trip.getId(),
                owner.getId()
        );

        TripInvitation invitation =
                createInvitation(
                        trip.getId(),
                        owner.getId(),
                        "expired-token",
                        false,
                        LocalDateTime.now().minusDays(1)
                );

        long memberCountBefore =
                tripMemberRepository.count();

        mockMvc.perform(
                        post(
                                "/api/invitations/{token}/redeem",
                                invitation.getToken()
                        ).with(csrf())
                                .session(authenticatedSession)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {
                                        "personalBudget": 100.00
                                        }
                                        """)
                )
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.success")
                        .value(false))
                .andExpect(jsonPath("$.message")
                        .value(
                                "Invitation is invalid or no longer valid"
                        ));

        assertThat(
                tripMemberRepository.count()
        ).isEqualTo(memberCountBefore);

        assertThat(
                tripMemberRepository
                        .existsByTripIdAndUserId(
                                trip.getId(),
                                user.getId()
                        )
        ).isFalse();
    }

    @Test
    void redeemInvitation_shouldReturn401_whenUserIsNotAuthenticated()
            throws Exception {

        mockMvc.perform(
                post(
                        "/api/invitations/{token}/redeem",
                        "some-token"
                ).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                "personalBudget": 100.00
                                }
                                """)
        )
                .andExpect(status().isUnauthorized());

        assertThat(
                tripMemberRepository.count()
        ).isZero();
    }

    @Test
    void redeemInvitation_shouldAllowZeroPersonalBudget()
                throws Exception {

        User owner = createUser(
                "owner@example.com",
                "Trip Owner"
        );

        Trip trip = createTrip(owner.getId());

        addMember(
                trip.getId(),
                owner.getId()
        );

        TripInvitation invitation =
                createInvitation(
                        trip.getId(),
                        owner.getId(),
                        "zero-budget-token",
                        false,
                        null
                );

        mockMvc.perform(
                post(
                        "/api/invitations/{token}/redeem",
                        invitation.getToken()
                ).with(csrf())
                        .session(authenticatedSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                "personalBudget": 0
                                }
                                """)
        )
                .andExpect(status().isOk());

        TripMember membership =
                tripMemberRepository
                        .findByTripIdAndUserId(
                                trip.getId(),
                                user.getId()
                        )
                        .orElseThrow();

        assertThat(
                membership.getPersonalBudget()
        ).isEqualByComparingTo(BigDecimal.ZERO);
        }

    @Test
    void redeemInvitation_shouldReturn400_whenPersonalBudgetIsMissing()
                throws Exception {

        User owner = createUser(
                "owner@example.com",
                "Trip Owner"
        );

        Trip trip = createTrip(owner.getId());

        addMember(
                trip.getId(),
                owner.getId()
        );

        TripInvitation invitation =
                createInvitation(
                        trip.getId(),
                        owner.getId(),
                        "missing-budget-token",
                        false,
                        null
                );

        mockMvc.perform(
                post(
                        "/api/invitations/{token}/redeem",
                        invitation.getToken()
                ).with(csrf())
                        .session(authenticatedSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}")
        )
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success")
                        .value(false));

        assertThat(
                tripMemberRepository
                        .existsByTripIdAndUserId(
                                trip.getId(),
                                user.getId()
                        )
        ).isFalse();
    }

    @Test
    void redeemInvitation_shouldReturn400_whenPersonalBudgetIsNegative()
                throws Exception {

        User owner = createUser(
                "owner@example.com",
                "Trip Owner"
        );

        Trip trip = createTrip(owner.getId());

        addMember(
                trip.getId(),
                owner.getId()
        );

        TripInvitation invitation =
                createInvitation(
                        trip.getId(),
                        owner.getId(),
                        "negative-budget-token",
                        false,
                        null
                );

        mockMvc.perform(
                post(
                        "/api/invitations/{token}/redeem",
                        invitation.getToken()
                ).with(csrf())
                        .session(authenticatedSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                "personalBudget": -1
                                }
                                """)
        )
                .andExpect(status().isBadRequest());

        assertThat(
                tripMemberRepository
                        .existsByTripIdAndUserId(
                                trip.getId(),
                                user.getId()
                        )
        ).isFalse();
    }

    @Test
    void previewInvitation_shouldReturnTripDetails_withoutCreatingMembership()
                throws Exception {

        User owner = createUser(
                "owner@example.com",
                "Trip Owner"
        );

        Trip trip = createTrip(owner.getId());

        addMember(
                trip.getId(),
                owner.getId()
        );

        TripInvitation invitation =
                createInvitation(
                        trip.getId(),
                        owner.getId(),
                        "preview-token",
                        false,
                        null
                );

        long memberCountBefore =
                tripMemberRepository.count();

        mockMvc.perform(
                get(
                        "/api/invitations/{token}",
                        invitation.getToken()
                )
                        .session(authenticatedSession)
        )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success")
                        .value(true))
                .andExpect(jsonPath("$.data.tripId")
                        .value(trip.getId()))
                .andExpect(jsonPath("$.data.name")
                        .value("Sydney Trip"))
                .andExpect(jsonPath("$.data.destination")
                        .value("Sydney"))
                .andExpect(jsonPath("$.data.alreadyMember")
                        .value(false));

        assertThat(
                tripMemberRepository.count()
        ).isEqualTo(memberCountBefore);

        assertThat(
                tripMemberRepository
                        .existsByTripIdAndUserId(
                                trip.getId(),
                                user.getId()
                        )
        ).isFalse();
    }

    @Test
    void previewInvitation_shouldReturnAlreadyMemberTrue_withoutChangingBudget()
                throws Exception {

        User owner = createUser(
                "owner@example.com",
                "Trip Owner"
        );

        Trip trip = createTrip(owner.getId());

        addMember(
                trip.getId(),
                owner.getId()
        );

        addMember(
                trip.getId(),
                user.getId(),
                new BigDecimal("500.00")
        );

        TripInvitation invitation =
                createInvitation(
                        trip.getId(),
                        owner.getId(),
                        "existing-member-preview-token",
                        false,
                        null
                );

        long memberCountBefore =
                tripMemberRepository.count();

        mockMvc.perform(
                get(
                        "/api/invitations/{token}",
                        invitation.getToken()
                )
                        .session(authenticatedSession)
        )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success")
                        .value(true))
                .andExpect(jsonPath("$.data.tripId")
                        .value(trip.getId()))
                .andExpect(jsonPath("$.data.alreadyMember")
                        .value(true));

        assertThat(
                tripMemberRepository.count()
        ).isEqualTo(memberCountBefore);

        TripMember existingMembership =
                tripMemberRepository
                        .findByTripIdAndUserId(
                                trip.getId(),
                                user.getId()
                        )
                        .orElseThrow();

        assertThat(
                existingMembership.getPersonalBudget()
        ).isEqualByComparingTo(
                new BigDecimal("500.00")
        );
    }

    private User createUser(
            String email,
            String displayName) {

        return userRepository.save(
                new User(
                        email,
                        "encoded-password",
                        displayName
                )
        );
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

        return addMember(
                tripId,
                userId,
                BigDecimal.ZERO
        );
    }

    private TripMember addMember(
                Long tripId,
                Long userId,
                BigDecimal personalBudget) {

        TripMember member =
                new TripMember();

        member.setTripId(tripId);
        member.setUserId(userId);
        member.setPersonalBudget(
                personalBudget
        );
        member.setJoinedAt(
                LocalDateTime.now()
        );

        return tripMemberRepository.save(member);
    }

    private TripInvitation createInvitation(
            Long tripId,
            Long createdBy,
            String token,
            boolean revoked,
            LocalDateTime expiresAt) {

        TripInvitation invitation =
                new TripInvitation();

        invitation.setTripId(tripId);
        invitation.setCreatedBy(createdBy);
        invitation.setToken(token);
        invitation.setRevoked(revoked);
        invitation.setExpiresAt(expiresAt);
        invitation.setCreatedAt(
                LocalDateTime.now()
        );

        return tripInvitationRepository.save(invitation);
    }


}
package com.elec5619.tripplanner.service;

import com.elec5619.tripplanner.model.Trip;
import com.elec5619.tripplanner.model.TripInvitation;
import com.elec5619.tripplanner.model.TripMember;
import com.elec5619.tripplanner.repository.TripInvitationRepository;
import com.elec5619.tripplanner.repository.TripMemberRepository;
import com.elec5619.tripplanner.repository.TripRepository;
import java.math.BigDecimal;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class InvitationRedeemOwnerTest {
    private final TripInvitationRepository invitations = mock(TripInvitationRepository.class);
    private final TripMemberRepository members = mock(TripMemberRepository.class);
    private final TripRepository trips = mock(TripRepository.class);
    private final InvitationRedeemService service = new InvitationRedeemService(invitations, members, trips);

    @BeforeEach void setup() {
        Trip trip = new Trip();
        org.springframework.test.util.ReflectionTestUtils.setField(trip, "id", 10L);
        trip.setCreatedBy(1L);
        TripInvitation invitation = new TripInvitation();
        invitation.setTripId(10L);
        invitation.setToken("valid-token");
        invitation.setRevoked(false);
        when(invitations.findTripIdByToken("valid-token")).thenReturn(Optional.of(10L));
        when(invitations.findByTokenForUpdate("valid-token")).thenReturn(Optional.of(invitation));
        when(trips.findByIdForUpdate(10L)).thenReturn(Optional.of(trip));
    }

    @Test void ownerRedeemingOwnInvitationRetainsOwnerFlagWithoutRewritingMembership() {
        when(members.existsByTripIdAndUserId(10L, 1L)).thenReturn(true);
        var response = service.redeemInvitation("valid-token", 1L, new BigDecimal("999"));
        assertThat(response.isOwner()).isTrue();
        assertThat(response.getId()).isEqualTo(10L);
        verify(members, never()).save(any(TripMember.class));
    }

    @Test void existingOrdinaryMemberRemainsNonOwnerWithoutDuplicateMembership() {
        when(members.existsByTripIdAndUserId(10L, 2L)).thenReturn(true);
        var response = service.redeemInvitation("valid-token", 2L, new BigDecimal("999"));
        assertThat(response.isOwner()).isFalse();
        verify(members, never()).save(any(TripMember.class));
    }

    @Test void newMemberGetsNonOwnerFlagAndTheirOwnMembershipBudget() {
        when(members.existsByTripIdAndUserId(10L, 3L)).thenReturn(false);
        var response = service.redeemInvitation("valid-token", 3L, new BigDecimal("250"));
        assertThat(response.isOwner()).isFalse();
        ArgumentCaptor<TripMember> saved = ArgumentCaptor.forClass(TripMember.class);
        verify(members).save(saved.capture());
        assertThat(saved.getValue().getUserId()).isEqualTo(3L);
        assertThat(saved.getValue().getPersonalBudget()).isEqualByComparingTo("250");
    }
}

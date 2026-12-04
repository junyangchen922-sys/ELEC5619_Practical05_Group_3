package com.elec5619.tripplanner.service;

import com.elec5619.tripplanner.dto.InvitationPreviewResponse;
import com.elec5619.tripplanner.dto.TripResponse;
import com.elec5619.tripplanner.exception.InvalidInvitationException;
import com.elec5619.tripplanner.exception.TripNotFoundException;
import com.elec5619.tripplanner.model.Trip;
import com.elec5619.tripplanner.model.TripInvitation;
import com.elec5619.tripplanner.model.TripMember;
import com.elec5619.tripplanner.repository.TripInvitationRepository;
import com.elec5619.tripplanner.repository.TripMemberRepository;
import com.elec5619.tripplanner.repository.TripRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Service
public class InvitationRedeemService {

    private static final String INVALID_INVITATION_MESSAGE =
            "Invitation is invalid or no longer valid";

    private final TripInvitationRepository tripInvitationRepository;
    private final TripMemberRepository tripMemberRepository;
    private final TripRepository tripRepository;

    public InvitationRedeemService(
            TripInvitationRepository tripInvitationRepository,
            TripMemberRepository tripMemberRepository,
            TripRepository tripRepository) {

        this.tripInvitationRepository = tripInvitationRepository;
        this.tripMemberRepository = tripMemberRepository;
        this.tripRepository = tripRepository;
    }

    @Transactional(readOnly = true)
    public InvitationPreviewResponse previewInvitation(
            String token,
            Long authenticatedUserId) {

        TripInvitation invitation =
                tripInvitationRepository.findByToken(token)
                        .orElseThrow(() ->
                                new InvalidInvitationException(
                                        INVALID_INVITATION_MESSAGE
                                ));

        validateInvitation(
                invitation,
                LocalDateTime.now()
        );

        Trip trip = findTripOrThrow(invitation.getTripId());

        boolean alreadyMember =
                tripMemberRepository.existsByTripIdAndUserId(
                        trip.getId(),
                        authenticatedUserId
                );

        return new InvitationPreviewResponse(
                trip.getId(),
                trip.getName(),
                trip.getDestination(),
                trip.getStartDate(),
                trip.getEndDate(),
                alreadyMember
        );
    }

    @Transactional
    public TripResponse redeemInvitation(
            String token,
            Long authenticatedUserId,
            BigDecimal personalBudget) {

        // Read only the ID first so the locking read below cannot reuse a stale
        // invitation entity. Trip-first lock order matches deletion and revocation.
        Long tripId = tripInvitationRepository.findTripIdByToken(token)
                .orElseThrow(() -> new InvalidInvitationException(INVALID_INVITATION_MESSAGE));
        Trip trip = tripRepository.findByIdForUpdate(tripId)
                .orElseThrow(() -> new TripNotFoundException("Trip not found"));

        TripInvitation invitation =
                tripInvitationRepository.findByTokenForUpdate(token)
                        .orElseThrow(() ->
                                new InvalidInvitationException(
                                        INVALID_INVITATION_MESSAGE
                                ));

        LocalDateTime now = LocalDateTime.now();

        validateInvitation(invitation, now);

        boolean alreadyMember =
                tripMemberRepository.existsByTripIdAndUserId(
                        trip.getId(),
                        authenticatedUserId
                );

        if (!alreadyMember) {
            TripMember membership = new TripMember();

            membership.setTripId(trip.getId());
            membership.setUserId(authenticatedUserId);
            membership.setPersonalBudget(personalBudget);
            membership.setJoinedAt(now);

            tripMemberRepository.save(membership);
        }

        TripResponse response = TripResponse.from(trip, authenticatedUserId);
        response.setMemberCount(tripMemberRepository.countByTripId(trip.getId()));
        return response;
    }

    private void validateInvitation(
            TripInvitation invitation,
            LocalDateTime now) {

        boolean isExpired =
                invitation.getExpiresAt() != null
                        && !invitation.getExpiresAt().isAfter(now);

        if (invitation.isRevoked() || isExpired) {
            throw new InvalidInvitationException(
                    INVALID_INVITATION_MESSAGE
            );
        }
    }

    private Trip findTripOrThrow(Long tripId) {

        return tripRepository.findById(tripId)
                .orElseThrow(() ->
                        new TripNotFoundException("Trip not found"));
    }
}

package com.elec5619.tripplanner.service;

import com.elec5619.tripplanner.dto.TripInvitationResponse;
import com.elec5619.tripplanner.model.TripInvitation;
import com.elec5619.tripplanner.repository.TripInvitationRepository;
import com.elec5619.tripplanner.repository.TripMemberRepository;
import com.elec5619.tripplanner.repository.TripRepository;
import com.elec5619.tripplanner.model.Trip;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.elec5619.tripplanner.exception.TripAccessDeniedException;
import com.elec5619.tripplanner.exception.TripNotFoundException;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Service
public class TripInvitationService {

    private final TripRepository tripRepository;
    private final TripMemberRepository tripMemberRepository;
    private final TripInvitationRepository tripInvitationRepository;

    public TripInvitationService(
            TripRepository tripRepository,
            TripMemberRepository tripMemberRepository,
            TripInvitationRepository tripInvitationRepository) {

        this.tripRepository = tripRepository;
        this.tripMemberRepository = tripMemberRepository;
        this.tripInvitationRepository = tripInvitationRepository;
    }

    @Transactional
    public TripInvitationResponse createOrGetInvitation(
            Long tripId,
            Long authenticatedUserId) {

        // Lock the trip even when no invitation exists, so concurrent callers reuse one link.
        tripRepository.findByIdForUpdate(tripId)
                .orElseThrow(() ->
                        new TripNotFoundException(
                                "Trip not found"
                        ));

        boolean isMember =
                tripMemberRepository.existsByTripIdAndUserId(
                        tripId,
                        authenticatedUserId
                );

        if (!isMember) {
        throw new TripAccessDeniedException(
                "You do not have access to this trip"
        );
        }

        LocalDateTime now = LocalDateTime.now();

        List<TripInvitation> validInvitations =
                tripInvitationRepository
                        .findValidInvitationsByTripId(
                                tripId,
                                now
                        );

        if (!validInvitations.isEmpty()) {
            return TripInvitationResponse.from(
                    validInvitations.get(0)
            );
        }

        TripInvitation invitation = new TripInvitation();

        invitation.setTripId(tripId);
        invitation.setCreatedBy(authenticatedUserId);
        invitation.setToken(UUID.randomUUID().toString());
        invitation.setRevoked(false);
        invitation.setExpiresAt(null);
        invitation.setCreatedAt(now);

        TripInvitation savedInvitation =
                tripInvitationRepository.save(invitation);

        return TripInvitationResponse.from(savedInvitation);
    }
    
    @Transactional
    public void revokeInvitation(
            Long tripId,
            Long invitationId,
            Long authenticatedUserId) {

        Trip trip = tripRepository.findByIdForUpdate(tripId)
                .orElseThrow(() ->
                        new TripNotFoundException(
                                "Trip not found"
                        ));

        if (!trip.getCreatedBy().equals(authenticatedUserId)) {
                throw new TripAccessDeniedException(
                        "Only the trip owner can revoke invitations"
                );
        }

        TripInvitation invitation =
                tripInvitationRepository
                        .findByIdAndTripId(
                                invitationId,
                                tripId
                        )
                        .orElseThrow(() ->
                                new ResponseStatusException(
                                        HttpStatus.NOT_FOUND,
                                        "Invitation not found"
                                ));

        if (!invitation.isRevoked()) {
            invitation.setRevoked(true);
            tripInvitationRepository.save(invitation);
        }
    }
}

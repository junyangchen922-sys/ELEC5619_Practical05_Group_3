package com.elec5619.tripplanner.service;

import com.elec5619.tripplanner.account.UserAvatarRepository;
import com.elec5619.tripplanner.exception.TripAccessDeniedException;
import com.elec5619.tripplanner.exception.TripNotFoundException;
import com.elec5619.tripplanner.repository.TripMemberRepository;
import com.elec5619.tripplanner.repository.TripRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class TripMemberAvatarService {
    private final TripRepository trips;
    private final TripMemberRepository members;
    private final UserAvatarRepository avatars;

    public TripMemberAvatarService(TripRepository trips, TripMemberRepository members,
            UserAvatarRepository avatars) {
        this.trips = trips;
        this.members = members;
        this.avatars = avatars;
    }

    @Transactional(readOnly = true)
    public byte[] avatar(Long tripId, Long memberId, Long viewerId) {
        if (!trips.existsById(tripId)) throw new TripNotFoundException("Trip not found");
        if (!members.existsByTripIdAndUserId(tripId, viewerId)) {
            throw new TripAccessDeniedException("You do not have access to this trip");
        }
        // A valid avatar URL must not grant access after either membership ends.
        if (!members.existsByTripIdAndUserId(tripId, memberId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Member photo not found");
        }
        return avatars.findById(memberId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Member photo not found"))
                .getImageData();
    }
}

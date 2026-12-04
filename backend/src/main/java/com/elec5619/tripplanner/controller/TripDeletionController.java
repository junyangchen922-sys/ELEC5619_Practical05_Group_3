package com.elec5619.tripplanner.controller;

import com.elec5619.tripplanner.dto.DeleteTripRequest;
import com.elec5619.tripplanner.service.TripDeletionService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import static com.elec5619.tripplanner.controller.AuthenticationUtils.getAuthenticatedUserId;

@RestController
@RequestMapping("/api/trips")
public class TripDeletionController {
    private final TripDeletionService tripDeletionService;

    public TripDeletionController(TripDeletionService tripDeletionService) {
        this.tripDeletionService = tripDeletionService;
    }

    @DeleteMapping("/{tripId}")
    public ResponseEntity<Void> deleteTrip(
            @PathVariable Long tripId,
            @Valid @RequestBody DeleteTripRequest request,
            Authentication authentication) {
        tripDeletionService.deleteTrip(tripId, getAuthenticatedUserId(authentication), request);
        return ResponseEntity.noContent().build();
    }
}

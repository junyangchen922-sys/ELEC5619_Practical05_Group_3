package com.elec5619.tripplanner.controller;

import com.elec5619.tripplanner.dto.ApiResponse;
import com.elec5619.tripplanner.dto.TripInvitationResponse;
import com.elec5619.tripplanner.service.TripInvitationService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.DeleteMapping;

import static com.elec5619.tripplanner.controller.AuthenticationUtils
        .getAuthenticatedUserId;

@RestController
@RequestMapping("/api/trips/{tripId}/invitations")
public class TripInvitationController {

    private final TripInvitationService tripInvitationService;

    public TripInvitationController(
            TripInvitationService tripInvitationService) {

        this.tripInvitationService = tripInvitationService;
    }

    @PostMapping
    public ResponseEntity<ApiResponse<TripInvitationResponse>>
            createOrGetInvitation(
                    @PathVariable Long tripId,
                    Authentication authentication) {

        Long authenticatedUserId =
                getAuthenticatedUserId(authentication);

        TripInvitationResponse invitation =
                tripInvitationService.createOrGetInvitation(
                        tripId,
                        authenticatedUserId
                );

        return ResponseEntity.ok(
                ApiResponse.success(
                        "Invitation created or retrieved successfully",
                        invitation
                )
        );
    }

    @DeleteMapping("/{invitationId}")
    public ResponseEntity<ApiResponse<Void>> revokeInvitation(
            @PathVariable Long tripId,
            @PathVariable Long invitationId,
            Authentication authentication) {

        Long authenticatedUserId =
                getAuthenticatedUserId(authentication);

        tripInvitationService.revokeInvitation(
                tripId,
                invitationId,
                authenticatedUserId
        );

        return ResponseEntity.ok(
                ApiResponse.<Void>success(
                        "Invitation revoked successfully",
                        null
                )
        );
    }
}
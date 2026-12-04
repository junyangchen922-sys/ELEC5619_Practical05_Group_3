package com.elec5619.tripplanner.controller;

import com.elec5619.tripplanner.dto.ApiResponse;
import com.elec5619.tripplanner.dto.InvitationPreviewResponse;
import com.elec5619.tripplanner.dto.RedeemInvitationRequest;
import com.elec5619.tripplanner.dto.TripResponse;
import com.elec5619.tripplanner.service.InvitationRedeemService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import static com.elec5619.tripplanner.controller.AuthenticationUtils
        .getAuthenticatedUserId;

@RestController
@RequestMapping("/api/invitations")
public class InvitationRedeemController {

    private final InvitationRedeemService invitationRedeemService;

    public InvitationRedeemController(
            InvitationRedeemService invitationRedeemService) {

        this.invitationRedeemService = invitationRedeemService;
    }

    @GetMapping("/{token}")
    public ResponseEntity<ApiResponse<InvitationPreviewResponse>>
            previewInvitation(
                    @PathVariable("token") String token,
                    Authentication authentication) {

        Long authenticatedUserId =
                getAuthenticatedUserId(authentication);

        InvitationPreviewResponse preview =
                invitationRedeemService.previewInvitation(
                        token,
                        authenticatedUserId
                );

        return ResponseEntity
                .ok()
                .header("Cache-Control", "no-store")
                .body(
                        ApiResponse.success(
                                "Invitation retrieved successfully",
                                preview
                        )
                );
    }

    @PostMapping("/{token}/redeem")
    public ResponseEntity<ApiResponse<TripResponse>> redeemInvitation(
            @PathVariable("token") String token,
            @Valid @RequestBody RedeemInvitationRequest request,
            Authentication authentication) {

        Long authenticatedUserId =
                getAuthenticatedUserId(authentication);

        TripResponse trip =
                invitationRedeemService.redeemInvitation(
                        token,
                        authenticatedUserId,
                        request.getPersonalBudget()
                );

        return ResponseEntity
                .ok()
                .header("Cache-Control", "no-store")
                .body(
                        ApiResponse.success(
                                "Invitation redeemed successfully",
                                trip
                        )
                );
    }
}
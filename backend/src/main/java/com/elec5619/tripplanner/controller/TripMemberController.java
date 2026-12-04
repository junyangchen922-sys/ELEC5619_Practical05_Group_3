package com.elec5619.tripplanner.controller;

import com.elec5619.tripplanner.dto.ApiResponse;
import com.elec5619.tripplanner.dto.TripMemberResponse;
import com.elec5619.tripplanner.service.TripMemberService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import com.elec5619.tripplanner.dto.BalanceResponse;
import org.springframework.web.bind.annotation.DeleteMapping;

import static com.elec5619.tripplanner.controller.AuthenticationUtils.getAuthenticatedUserId;

@RestController
@RequestMapping("/api/trips/{tripId}/members")
public class TripMemberController {

    private final TripMemberService tripMemberService;

    public TripMemberController(TripMemberService tripMemberService) {
        this.tripMemberService = tripMemberService;
    }

    @GetMapping
    public ResponseEntity<ApiResponse<List<TripMemberResponse>>> getMembers(
            @PathVariable Long tripId,
            Authentication authentication
    ) {
        Long userId = getAuthenticatedUserId(authentication);

        return ResponseEntity.ok(
                ApiResponse.success(
                        "Trip members retrieved successfully",
                        tripMemberService.getMembers(tripId, userId)
                )
        );
    }

    @GetMapping("/{memberId}/removal-preview")
    public ResponseEntity<ApiResponse<BalanceResponse>> previewRemoval(
            @PathVariable Long tripId, @PathVariable Long memberId,
            Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.success("Removal preview",
                tripMemberService.previewRemoval(tripId, memberId,
                        getAuthenticatedUserId(authentication))));
    }

    @DeleteMapping("/{memberId}")
    public ResponseEntity<Void> removeMember(
            @PathVariable Long tripId, @PathVariable Long memberId,
            Authentication authentication) {
        tripMemberService.removeMember(tripId, memberId,
                getAuthenticatedUserId(authentication));
        return ResponseEntity.noContent().build();
    }
}

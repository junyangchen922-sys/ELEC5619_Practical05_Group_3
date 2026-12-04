package com.elec5619.tripplanner.controller;

import com.elec5619.tripplanner.dto.ApiResponse;
import com.elec5619.tripplanner.dto.BalanceResponse;
import com.elec5619.tripplanner.service.TripMemberService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import static com.elec5619.tripplanner.controller.AuthenticationUtils.getAuthenticatedUserId;

@RestController
@RequestMapping("/api/trips/{tripId}/membership")
public class TripLeaveController {
    private final TripMemberService tripMemberService;

    public TripLeaveController(TripMemberService tripMemberService) {
        this.tripMemberService = tripMemberService;
    }

    @GetMapping("/leave-preview")
    public ResponseEntity<ApiResponse<BalanceResponse>> preview(
            @PathVariable Long tripId, Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.success("Leave trip preview",
                tripMemberService.previewLeave(tripId, getAuthenticatedUserId(authentication))));
    }

    @DeleteMapping
    public ResponseEntity<Void> leave(
            @PathVariable Long tripId, Authentication authentication) {
        tripMemberService.leaveTrip(tripId, getAuthenticatedUserId(authentication));
        return ResponseEntity.noContent().build();
    }
}

package com.elec5619.tripplanner.controller;

import com.elec5619.tripplanner.dto.ApiResponse;
import com.elec5619.tripplanner.dto.PresenceResponse;
import com.elec5619.tripplanner.service.TripPresenceService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import static com.elec5619.tripplanner.controller.AuthenticationUtils.getAuthenticatedUserId;

@RestController
@RequestMapping("/api/trips/{tripId}/presence")
public class PresenceController {
    private final TripPresenceService presenceService;

    public PresenceController(TripPresenceService presenceService) {
        this.presenceService = presenceService;
    }

    @PostMapping
    public ResponseEntity<ApiResponse<PresenceResponse>> heartbeat(
            @PathVariable Long tripId, @RequestParam(required = false) Long since,
            Authentication authentication) {
        Long userId = getAuthenticatedUserId(authentication);
        return ResponseEntity.ok(ApiResponse.success("Presence updated",
                presenceService.heartbeat(tripId, userId, since)));
    }

    @DeleteMapping
    public ResponseEntity<ApiResponse<Void>> leave(@PathVariable Long tripId,
            Authentication authentication) {
        presenceService.leave(tripId, getAuthenticatedUserId(authentication));
        return ResponseEntity.ok(ApiResponse.success("Presence withdrawn", null));
    }
}

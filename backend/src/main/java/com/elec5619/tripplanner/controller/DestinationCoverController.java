package com.elec5619.tripplanner.controller;
import com.elec5619.tripplanner.dto.ApiResponse;
import com.elec5619.tripplanner.dto.TripResponse;
import com.elec5619.tripplanner.service.DestinationCoverService;
import org.springframework.web.bind.annotation.*;
import org.springframework.security.core.Authentication;
@RestController
@RequestMapping("/api/trips")
public class DestinationCoverController {
    private final DestinationCoverService covers;
    public DestinationCoverController(DestinationCoverService covers) { this.covers=covers; }
    @PostMapping("/{tripId}/cover/ensure")
    public ApiResponse<TripResponse> ensure(@PathVariable Long tripId,Authentication authentication) {
        return ApiResponse.success("Destination cover ready",covers.ensure(tripId,AuthenticationUtils.getAuthenticatedUserId(authentication)));
    }
    @PostMapping("/{tripId}/cover/generate")
    public ApiResponse<TripResponse> generate(@PathVariable Long tripId,Authentication authentication) {
        return ApiResponse.success("Destination cover ready",covers.prepare(tripId,AuthenticationUtils.getAuthenticatedUserId(authentication)));
    }
}

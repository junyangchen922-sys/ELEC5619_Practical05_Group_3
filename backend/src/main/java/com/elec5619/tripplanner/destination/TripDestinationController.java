package com.elec5619.tripplanner.destination;

import com.elec5619.tripplanner.dto.ApiResponse;
import jakarta.validation.Valid;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import static com.elec5619.tripplanner.controller.AuthenticationUtils.getAuthenticatedUserId;

@RestController
public class TripDestinationController {
    private final TripDestinationService service;
    public TripDestinationController(TripDestinationService service) { this.service=service; }
    @PutMapping("/api/trips/{tripId}/destination")
    public ApiResponse<DestinationLocation> update(@PathVariable Long tripId,
            @Valid @RequestBody DestinationLocation selected,Authentication authentication) {
        return ApiResponse.success("Destination updated",service.update(tripId,getAuthenticatedUserId(authentication),selected));
    }
}

package com.elec5619.tripplanner.controller;

import com.elec5619.tripplanner.dto.ApiResponse;
import com.elec5619.tripplanner.dto.TripResponse;
import com.elec5619.tripplanner.dto.UpdateTripThemeRequest;
import com.elec5619.tripplanner.service.TripService;
import jakarta.validation.Valid;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/trips")
public class TripThemeController {
    private final TripService trips;

    public TripThemeController(TripService trips) {
        this.trips = trips;
    }

    @PutMapping("/{tripId}/theme")
    public ApiResponse<TripResponse> updateTheme(@PathVariable Long tripId,
            @Valid @RequestBody UpdateTripThemeRequest request, Authentication authentication) {
        return ApiResponse.success("Trip colours saved",
                trips.updateTheme(tripId, AuthenticationUtils.getAuthenticatedUserId(authentication), request));
    }
}

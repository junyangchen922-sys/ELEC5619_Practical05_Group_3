package com.elec5619.tripplanner.destination;

import com.elec5619.tripplanner.dto.ApiResponse;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
public class DestinationLocationController {
    private final DestinationIdentityService cities;
    public DestinationLocationController(DestinationIdentityService cities) { this.cities=cities; }
    @GetMapping("/api/destinations/cities")
    public ApiResponse<List<DestinationLocation>> cities(@RequestParam String q,
            @RequestParam(required=false) String country) {
        try { return ApiResponse.success("Cities retrieved",cities.search(q,country)); }
        catch(com.elec5619.tripplanner.exception.ExternalServiceException unavailable) {
            throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE,
                    "Destination lookup is temporarily unavailable. Please try again.");
        }
    }
}

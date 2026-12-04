package com.elec5619.tripplanner.destination;

import com.elec5619.tripplanner.dto.ApiResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class DestinationController {
    private final PopularDestinationService service;
    private final DestinationRecommendationService recommendations;
    public DestinationController(PopularDestinationService service, DestinationRecommendationService recommendations) {
        this.service = service;
        this.recommendations = recommendations;
    }
    @GetMapping("/api/destinations/popular")
    public ApiResponse<PopularDestinationService.Result> popular() {
        return ApiResponse.success("Destinations retrieved", service.get());
    }
    // Availability reflects the registered recommendation adapter, not provider health.
    @GetMapping("/api/destinations/recommendations/status")
    public ApiResponse<DestinationRecommendationService.Status> status() {
        return ApiResponse.success("Recommendation availability", recommendations.status());
    }
    @PostMapping("/api/destinations/recommendations")
    public ApiResponse<DestinationRecommendationService.Result> recommend(@RequestBody RecommendationRequest request) {
        return ApiResponse.success("Destinations recommended", recommendations.recommend(request));
    }
}

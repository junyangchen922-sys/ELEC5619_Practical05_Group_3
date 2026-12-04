package com.elec5619.tripplanner.controller;

import com.elec5619.tripplanner.dto.ActivityResponse;
import com.elec5619.tripplanner.dto.ApiResponse;
import com.elec5619.tripplanner.dto.MapDayResponse;
import com.elec5619.tripplanner.dto.PlaceCandidate;
import com.elec5619.tripplanner.exception.ExternalServiceException;
import com.elec5619.tripplanner.service.ActivityService;
import com.elec5619.tripplanner.service.PlaceSearchService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.util.List;

import static com.elec5619.tripplanner.controller.AuthenticationUtils.getAuthenticatedUserId;

@RestController
public class MapController {
    private final ActivityService activityService;
    private final PlaceSearchService placeSearchService;

    public MapController(ActivityService activityService, PlaceSearchService placeSearchService) {
        this.activityService = activityService;
        this.placeSearchService = placeSearchService;
    }

    @GetMapping("/api/trips/{tripId}/map")
    public ResponseEntity<ApiResponse<MapDayResponse>> getMapDay(
            @PathVariable Long tripId, @RequestParam LocalDate date,
            Authentication authentication) {
        Long userId = getAuthenticatedUserId(authentication);
        List<ActivityResponse> activities = activityService.getActivitiesForTrip(tripId, userId)
                .stream().filter(activity -> date.equals(activity.getActivityDate()))
                .map(ActivityResponse::from).toList();
        return ResponseEntity.ok(ApiResponse.success("Map data retrieved successfully",
                new MapDayResponse(date, activities)));
    }

    @GetMapping("/api/places/search")
    public ResponseEntity<ApiResponse<List<PlaceCandidate>>> searchPlaces(
            @RequestParam("q") String query,
            @RequestParam(required = false) Double lat,
            @RequestParam(required = false) Double lon) {
        try {
            List<PlaceCandidate> candidates = lat == null && lon == null
                    ? placeSearchService.search(query)
                    : placeSearchService.searchNearby(query, lat, lon);
            return ResponseEntity.ok(ApiResponse.success("Places retrieved successfully", candidates));
        } catch (ExternalServiceException ex) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Place search is temporarily unavailable", ex);
        }
    }
}

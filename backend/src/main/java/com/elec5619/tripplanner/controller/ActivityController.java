package com.elec5619.tripplanner.controller;

import com.elec5619.tripplanner.dto.ActivityResponse;
import com.elec5619.tripplanner.dto.ApiResponse;
import com.elec5619.tripplanner.dto.CreateActivityRequest;
import com.elec5619.tripplanner.dto.ReorderActivitiesRequest;
import com.elec5619.tripplanner.dto.UpdateActivityRequest;
import com.elec5619.tripplanner.model.Activity;
import com.elec5619.tripplanner.service.ActivityService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import static com.elec5619.tripplanner.controller.AuthenticationUtils.getAuthenticatedUserId;

import java.util.List;

@RestController
@RequestMapping("/api/trips/{tripId}/activities")
public class ActivityController {

    private final ActivityService activityService;

    public ActivityController(
            ActivityService activityService
    ) {
        this.activityService = activityService;
    }

    @GetMapping(value = "/{activityId}/photo", produces = "image/jpeg")
    public ResponseEntity<byte[]> getPhoto(@PathVariable Long tripId, @PathVariable Long activityId,
            Authentication authentication) {
        return ResponseEntity.ok().header("Cache-Control", "private, no-store")
                .header("X-Content-Type-Options", "nosniff")
                .body(activityService.getPhoto(tripId, activityId, getAuthenticatedUserId(authentication)));
    }

    @PostMapping
    public ResponseEntity<ApiResponse<ActivityResponse>> createActivity(
            @PathVariable Long tripId,
            Authentication authentication,
            @Valid @RequestBody CreateActivityRequest request
    ) {
        Long userId = getAuthenticatedUserId(authentication);

        Activity activity =
                activityService.createActivity(
                        tripId,
                        userId,
                        request
                );

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(
                        ApiResponse.success(
                                "Activity created successfully",
                                ActivityResponse.from(activity)
                        )
                );
    }

    @GetMapping
    public ResponseEntity<ApiResponse<List<ActivityResponse>>> getActivities(
            @PathVariable Long tripId,
            Authentication authentication
    ) {
        Long userId = getAuthenticatedUserId(authentication);

        List<ActivityResponse> activities =
                activityService
                        .getActivitiesForTrip(
                                tripId,
                                userId
                        )
                        .stream()
                        .map(ActivityResponse::from)
                        .toList();

        return ResponseEntity.ok(
                ApiResponse.success(
                        "Activities retrieved successfully",
                        activities
                )
        );
    }

    @PutMapping("/{activityId}")
    public ResponseEntity<ApiResponse<ActivityResponse>> updateActivity(
            @PathVariable Long tripId,
            @PathVariable Long activityId,
            Authentication authentication,
            @Valid @RequestBody UpdateActivityRequest request
    ) {
        Long userId = getAuthenticatedUserId(authentication);

        Activity activity =
                activityService.updateActivity(
                        tripId,
                        activityId,
                        userId,
                        request
                );

        return ResponseEntity.ok(
                ApiResponse.success(
                        "Activity updated successfully",
                        ActivityResponse.from(activity)
                )
        );
    }

    @PutMapping("/order")
    public ResponseEntity<ApiResponse<List<ActivityResponse>>> reorderActivities(
            @PathVariable Long tripId,
            Authentication authentication,
            @Valid @RequestBody ReorderActivitiesRequest request
    ) {
        Long userId = getAuthenticatedUserId(authentication);

        List<ActivityResponse> activities =
                activityService
                        .reorderActivities(
                                tripId,
                                userId,
                                request.orderedActivityIds(),
                                request.versions()
                        )
                        .stream()
                        .map(ActivityResponse::from)
                        .toList();

        return ResponseEntity.ok(
                ApiResponse.success(
                        "Activities reordered successfully",
                        activities
                )
        );
    }

    @DeleteMapping("/{activityId}")
    public ResponseEntity<ApiResponse<Void>> deleteActivity(
            @PathVariable Long tripId,
            @PathVariable Long activityId,
            Authentication authentication,
            @RequestParam(required = false) Long version
    ) {
        Long userId = getAuthenticatedUserId(authentication);

        activityService.deleteActivity(
                tripId,
                activityId,
                userId,
                version
        );

        return ResponseEntity.ok(
                ApiResponse.<Void>success(
                        "Activity deleted successfully",
                        null
                )
        );
    }

}

package com.elec5619.tripplanner.controller;

import com.elec5619.tripplanner.dto.ApiResponse;
import com.elec5619.tripplanner.dto.ReviewReportResponse;
import com.elec5619.tripplanner.exception.ExternalServiceException;
import com.elec5619.tripplanner.service.ItineraryReviewService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import static com.elec5619.tripplanner.controller.AuthenticationUtils.getAuthenticatedUserId;

/**
 * UC-R1: reviewing an itinerary.
 *
 * Like drafting, a review is something the member asked for rather than
 * something shown alongside their itinerary, so a failure to produce one is
 * the response rather than a status inside a successful one. AC-R6 requires
 * that the itinerary stays fully usable, which it does: nothing here writes.
 */
@RestController
public class ReviewController {

    private static final String UNAVAILABLE =
            "Review is temporarily unavailable. Your itinerary is unchanged and still editable.";

    private final ItineraryReviewService reviewService;

    public ReviewController(ItineraryReviewService reviewService) {
        this.reviewService = reviewService;
    }

    /**
     * POST despite the review changing nothing, for the reason #53 made
     * concrete: an endpoint that looks safe gets prefetched, retried and
     * fired again by a double render. This one has no side effect on our own
     * data, but it spends provider quota and takes the better part of twenty
     * seconds, and neither is something a member should trigger by accident.
     * Asking again (a re-review after editing) is this same request repeated,
     * so it needs no endpoint of its own.
     */
    @PostMapping("/api/trips/{tripId}/review")
    public ResponseEntity<ApiResponse<ReviewReportResponse>> review(
            @PathVariable Long tripId,
            Authentication authentication
    ) {
        Long userId = getAuthenticatedUserId(authentication);

        try {
            return ResponseEntity.ok(ApiResponse.success(
                    "Itinerary reviewed", reviewService.review(tripId, userId)));
        } catch (ExternalServiceException ex) {
            // UC-R1 E1 and E2 leave the member in the same position: no report,
            // and an itinerary they can still edit themselves.
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, UNAVAILABLE, ex);
        }
    }
}

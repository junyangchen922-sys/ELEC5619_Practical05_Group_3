package com.elec5619.tripplanner.controller;

import com.elec5619.tripplanner.dto.AcceptDraftRequest;
import com.elec5619.tripplanner.dto.ActivityResponse;
import com.elec5619.tripplanner.dto.ApiResponse;
import com.elec5619.tripplanner.dto.DraftProposalResponse;
import com.elec5619.tripplanner.dto.GenerateDraftRequest;
import com.elec5619.tripplanner.exception.ExternalServiceException;
import com.elec5619.tripplanner.service.DraftItineraryService;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

import static com.elec5619.tripplanner.controller.AuthenticationUtils.getAuthenticatedUserId;

/**
 * UC-D1: drafting an itinerary and accepting one.
 *
 * Unlike weather, which is supplementary and reports its own failure inside a
 * successful response, a draft is something the member asked for. When it
 * cannot be produced there is nothing to show, so the failure is the response:
 * 503 with the message FR-D8 and FR-D9 call for. Both requirements insist that
 * nothing is written and that manual editing stays available, and both hold
 * here because the write only happens on acceptance, in a separate request.
 */
@RestController
public class DraftController {

    private static final Logger log = LoggerFactory.getLogger(DraftController.class);

    // Only application-owned reasons are logged: never provider bodies, prompts,
    // request URLs or exception stacks, which may carry private data.
    private static final java.util.Set<String> SAFE_REASONS = java.util.Set.of(
            "No LLM API key is configured", "LLM request failed",
            "LLM returned no response", "LLM declined the request",
            "LLM returned no candidates", "LLM returned an empty answer",
            "LLM response was incomplete (MAX_TOKENS)",
            "The response could not be read as an itinerary",
            "Could not retrieve place data for the destination",
            "Could not retrieve any place data for this destination");


    private static final String UNAVAILABLE =
            "Drafting is temporarily unavailable. You can still edit the itinerary yourself.";

    private final DraftItineraryService draftItineraryService;

    public DraftController(DraftItineraryService draftItineraryService) {
        this.draftItineraryService = draftItineraryService;
    }

    /**
     * POST rather than GET: generating is neither safe nor idempotent, it
     * spends provider quota, and the brief travels in the body. Regenerating
     * (UC-D1 A3) is this same request again, so it needs no endpoint of its
     * own, and discarding (A4) is simply not sending the next one.
     */
    @PostMapping("/api/trips/{tripId}/draft")
    public ResponseEntity<ApiResponse<DraftProposalResponse>> generate(
            @PathVariable Long tripId,
            @Valid @RequestBody(required = false) GenerateDraftRequest request,
            Authentication authentication
    ) {
        Long userId = getAuthenticatedUserId(authentication);
        // A1: a request with no body at all is a draft without a brief.
        String brief = request == null ? null : request.brief();

        try {
            DraftProposalResponse proposal =
                    request == null || request.recommendationContext() == null
                            ? draftItineraryService.generate(tripId, userId, brief)
                            : draftItineraryService.generate(tripId, userId, brief, request.recommendationContext());
            return ResponseEntity.ok(
                    ApiResponse.success("Draft itinerary generated", proposal));
        } catch (ExternalServiceException ex) {
            String reason = SAFE_REASONS.contains(ex.getMessage() == null ? "" : ex.getMessage())
                    ? ex.getMessage() : "External service failure";
            String upstreamStatus = "none";
            Throwable cause = ex;
            // Bounded traversal also handles nested place-service failures.
            for (int depth = 0; depth < 10; depth++) {
                if (cause instanceof RestClientResponseException responseError) {
                    upstreamStatus = Integer.toString(responseError.getStatusCode().value());
                }
                if (cause.getCause() == null || cause.getCause() == cause) break;
                cause = cause.getCause();
            }
            log.warn("Draft generation failed: tripId={}, reason={}, upstreamStatus={}, causeType={}",
                    tripId, reason, upstreamStatus, cause.getClass().getSimpleName());
            // Covers both a provider that could not be reached and one whose
            // answer could not be read: UC-D1 E1, E2 and E3 all leave the
            // member in the same position, with the itinerary untouched.
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, UNAVAILABLE, ex);
        }
    }

    @PostMapping("/api/trips/{tripId}/draft/accept")
    public ResponseEntity<ApiResponse<List<ActivityResponse>>> accept(
            @PathVariable Long tripId,
            @Valid @RequestBody AcceptDraftRequest request,
            Authentication authentication
    ) {
        Long userId = getAuthenticatedUserId(authentication);

        List<ActivityResponse> created =
                draftItineraryService.accept(tripId, userId, request).stream()
                        .map(ActivityResponse::from)
                        .toList();

        return ResponseEntity.status(HttpStatus.CREATED).body(
                ApiResponse.success("Draft accepted", created));
    }
}

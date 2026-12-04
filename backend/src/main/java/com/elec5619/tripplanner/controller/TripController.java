package com.elec5619.tripplanner.controller;

import com.elec5619.tripplanner.dto.ApiResponse;
import com.elec5619.tripplanner.dto.CreateTripRequest;
import com.elec5619.tripplanner.dto.TripResponse;
import com.elec5619.tripplanner.dto.UpdateTripRequest;
import com.elec5619.tripplanner.service.TripDetailsService;
import com.elec5619.tripplanner.service.TripService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.GetMapping;

import java.util.List;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import org.springframework.http.HttpHeaders;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.multipart.MultipartFile;

import static com.elec5619.tripplanner.controller.AuthenticationUtils.getAuthenticatedUserId;

@RestController
@RequestMapping("/api/trips")
public class TripController {

    private final TripService tripService;
    private final TripDetailsService tripDetailsService;

    public TripController(TripService tripService, TripDetailsService tripDetailsService) {
        this.tripService = tripService;
        this.tripDetailsService = tripDetailsService;
    }

    @PostMapping
    public ResponseEntity<ApiResponse<TripResponse>> createTrip(
            @Valid @RequestBody CreateTripRequest request,
            Authentication authentication) {

        Long authenticatedUserId = getAuthenticatedUserId(authentication);

        TripResponse trip = tripService.createTrip(
                request,
                authenticatedUserId);

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(ApiResponse.success(
                        "Trip created successfully",
                        trip));
    }

    @GetMapping
    public ResponseEntity<ApiResponse<List<TripResponse>>> getTrips(
            Authentication authentication) {

        Long authenticatedUserId = getAuthenticatedUserId(authentication);

        List<TripResponse> trips =
                tripService.getTripsForUser(authenticatedUserId);

        return ResponseEntity.ok(
                ApiResponse.success(
                        "Trips retrieved successfully",
                        trips
                )
        );
    }
    @GetMapping("/{tripId}")
    public ResponseEntity<ApiResponse<TripResponse>> getTrip(
                @PathVariable Long tripId,
                Authentication authentication) {

        Long authenticatedUserId = getAuthenticatedUserId(authentication);

        TripResponse trip = tripService.getTripForUser(
                tripId,
                authenticatedUserId
        );

        return ResponseEntity.ok(
                ApiResponse.success(
                        "Trip retrieved successfully",
                        trip
                )
        );
        }
    @PutMapping("/{tripId}")
    public ResponseEntity<ApiResponse<TripResponse>> updateTrip(
            @PathVariable Long tripId,
            @Valid @RequestBody UpdateTripRequest request,
            Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.success("Trip details saved",
                tripDetailsService.update(tripId, getAuthenticatedUserId(authentication), request)));
    }

    @PostMapping(value = "/{tripId}/cover", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ApiResponse<TripResponse>> uploadCover(
            @PathVariable Long tripId,
            @RequestParam("file") MultipartFile file,
            Authentication authentication) {
        Long userId = getAuthenticatedUserId(authentication);
        return ResponseEntity.ok(ApiResponse.success("Cover image saved",
                tripService.updateCover(tripId, userId, file)));
    }

    @GetMapping("/{tripId}/cover")
    public ResponseEntity<byte[]> getCover(
            @PathVariable Long tripId,
            @RequestHeader(value = HttpHeaders.IF_NONE_MATCH, required = false) String ifNoneMatch,
            Authentication authentication) {
        Long userId = getAuthenticatedUserId(authentication);
        TripService.CoverData data = tripService.getCover(tripId, userId);
        String etag = etag(data.bytes());
        if (ifNoneMatch != null && java.util.Arrays.stream(ifNoneMatch.split(","))
                .map(String::trim).anyMatch(tag -> tag.equals(etag))) {
            return ResponseEntity.status(HttpStatus.NOT_MODIFIED)
                    .header(HttpHeaders.ETAG, etag)
                    .header(HttpHeaders.CACHE_CONTROL, "private, must-revalidate")
                    .build();
        }
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(data.contentType()))
                .header(HttpHeaders.ETAG, etag)
                .header(HttpHeaders.CACHE_CONTROL, "private, must-revalidate")
                .body(data.bytes());
    }
    private static String etag(byte[] bytes) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(bytes);
            return "\"" + java.util.HexFormat.of().formatHex(digest) + "\"";
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 unavailable", ex);
        }
    }
}

package com.elec5619.tripplanner.controller;

import com.elec5619.tripplanner.dto.ApiResponse;
import com.elec5619.tripplanner.dto.WeatherResponse;
import com.elec5619.tripplanner.model.Trip;
import com.elec5619.tripplanner.repository.TripMemberRepository;
import com.elec5619.tripplanner.repository.TripRepository;
import com.elec5619.tripplanner.service.WeatherService;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import static com.elec5619.tripplanner.controller.AuthenticationUtils.getAuthenticatedUserId;

/**
 * UC-W1: weather for a trip, shown alongside its itinerary.
 *
 * A missing trip is reported as 404 and a non-member as 403, matching how the
 * Itinerary endpoints treat the same two cases. Everything past that returns
 * HTTP 200 with success = true, including provider failure: weather is
 * supplementary to the itinerary, so a failed forecast must not surface as a
 * failed request that the client's error handling would intercept (AC-W5). The
 * status field inside the payload says which outcome occurred.
 *
 * Access is checked here rather than in WeatherService, because the service is
 * addressed by destination and dates rather than by trip — UC-R1 will call it
 * with the same arguments, having already established the caller's access.
 */
@RestController
public class WeatherController {

    private final WeatherService weatherService;
    private final TripRepository tripRepository;
    private final TripMemberRepository tripMemberRepository;

    public WeatherController(
            WeatherService weatherService,
            TripRepository tripRepository,
            TripMemberRepository tripMemberRepository
    ) {
        this.weatherService = weatherService;
        this.tripRepository = tripRepository;
        this.tripMemberRepository = tripMemberRepository;
    }

    @GetMapping("/api/trips/{tripId}/weather")
    public ApiResponse<WeatherResponse> getWeather(
            @PathVariable Long tripId,
            Authentication authentication
    ) {
        Long userId = getAuthenticatedUserId(authentication);

        Trip trip = tripRepository
                .findById(tripId)
                .orElseThrow(() ->
                        new ResponseStatusException(
                                HttpStatus.NOT_FOUND,
                                "Trip not found"
                        )
                );

        boolean isMember =
                tripMemberRepository
                        .existsByTripIdAndUserId(tripId, userId);

        if (!isMember) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "User is not a member of this trip"
            );
        }

        var location=trip.getDestinationLocation();
        WeatherResponse weather = location!=null ? weatherService.getWeatherAt(
                trip.getDestination(),trip.getStartDate(),trip.getEndDate(),location.latitude(),location.longitude())
                : weatherService.getWeather(
                trip.getDestination(),
                trip.getStartDate(),
                trip.getEndDate()
        );

        return ApiResponse.success(
                "Weather retrieved successfully",
                weather
        );
    }

}

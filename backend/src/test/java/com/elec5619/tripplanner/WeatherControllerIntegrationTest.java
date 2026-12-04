package com.elec5619.tripplanner;

import com.elec5619.tripplanner.dto.WeatherResponse;
import com.elec5619.tripplanner.dto.WeatherStatus;
import com.elec5619.tripplanner.model.Trip;
import com.elec5619.tripplanner.repository.TripMemberRepository;
import com.elec5619.tripplanner.repository.TripRepository;
import com.elec5619.tripplanner.service.WeatherService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The two cases the Weather endpoint treats as failed requests, and the one it
 * does not.
 *
 * A missing trip and a caller who is not a member are 404 and 403, matching the
 * Itinerary endpoints. A provider failure is not: it reaches the client as 200
 * with a status inside the payload, so that the itinerary still renders (AC-W5).
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class WeatherControllerIntegrationTest {

    private static final long TRIP_ID = 7L;
    private static final long USER_ID = 3L;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private WeatherService weatherService;

    @MockitoBean
    private TripRepository tripRepository;

    @MockitoBean
    private TripMemberRepository tripMemberRepository;

    @Test
    @DisplayName("A member receives the forecast for their trip")
    void returnsTheForecastForAMember() throws Exception {
        givenTripExists();
        when(tripMemberRepository.existsByTripIdAndUserId(TRIP_ID, USER_ID)).thenReturn(true);
        when(weatherService.getWeather(eq("Sydney"), any(), any()))
                .thenReturn(WeatherResponse.of("Sydney", List.of()));

        mockMvc.perform(get("/api/trips/{tripId}/weather", TRIP_ID).with(authenticatedUser()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.status").value("OK"))
                .andExpect(jsonPath("$.data.destination").value("Sydney"));
    }

    @Test
    @DisplayName("A missing trip is 404 and the provider is not called")
    void returnsNotFoundForAMissingTrip() throws Exception {
        when(tripRepository.findById(TRIP_ID)).thenReturn(Optional.empty());

        mockMvc.perform(get("/api/trips/{tripId}/weather", TRIP_ID).with(authenticatedUser()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Trip not found"));

        verify(weatherService, never()).getWeather(any(), any(), any());
    }

    @Test
    @DisplayName("A caller who is not a member is 403 and the provider is not called")
    void returnsForbiddenForANonMember() throws Exception {
        givenTripExists();
        when(tripMemberRepository.existsByTripIdAndUserId(TRIP_ID, USER_ID)).thenReturn(false);

        mockMvc.perform(get("/api/trips/{tripId}/weather", TRIP_ID).with(authenticatedUser()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success").value(false));

        verify(weatherService, never()).getWeather(any(), any(), any());
    }

    @Test
    @DisplayName("AC-W5: an unavailable provider still returns 200 so the itinerary renders")
    void returnsOkWhenTheProviderIsUnavailable() throws Exception {
        givenTripExists();
        when(tripMemberRepository.existsByTripIdAndUserId(TRIP_ID, USER_ID)).thenReturn(true);
        when(weatherService.getWeather(any(), any(), any()))
                .thenReturn(WeatherResponse.unavailable(WeatherStatus.SERVICE_UNAVAILABLE, "Sydney"));

        mockMvc.perform(get("/api/trips/{tripId}/weather", TRIP_ID).with(authenticatedUser()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.status").value("SERVICE_UNAVAILABLE"))
                .andExpect(jsonPath("$.data.days").isEmpty());
    }

    @Test
    @DisplayName("An unauthenticated caller is 401")
    void returnsUnauthorizedWithoutASession() throws Exception {
        mockMvc.perform(get("/api/trips/{tripId}/weather", TRIP_ID))
                .andExpect(status().isUnauthorized());
    }

    private void givenTripExists() {
        Trip trip = new Trip();
        trip.setId(TRIP_ID);
        trip.setDestination("Sydney");
        trip.setStartDate(LocalDate.of(2026, 9, 5));
        trip.setEndDate(LocalDate.of(2026, 9, 8));
        when(tripRepository.findById(TRIP_ID)).thenReturn(Optional.of(trip));
    }

    /** Mirrors the session filter: the principal is the authenticated user's id. */
    private static org.springframework.test.web.servlet.request.RequestPostProcessor authenticatedUser() {
        return authentication(new UsernamePasswordAuthenticationToken(USER_ID, null, List.of()));
    }
}

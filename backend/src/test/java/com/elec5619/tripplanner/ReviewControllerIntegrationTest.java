package com.elec5619.tripplanner;

import com.elec5619.tripplanner.dto.WeatherResponse;
import com.elec5619.tripplanner.dto.WeatherStatus;
import com.elec5619.tripplanner.exception.ExternalServiceException;
import com.elec5619.tripplanner.model.Activity;
import com.elec5619.tripplanner.model.Trip;
import com.elec5619.tripplanner.model.TripMember;
import com.elec5619.tripplanner.model.User;
import com.elec5619.tripplanner.repository.ActivityRepository;
import com.elec5619.tripplanner.repository.TripMemberRepository;
import com.elec5619.tripplanner.repository.TripRepository;
import com.elec5619.tripplanner.repository.UserRepository;
import com.elec5619.tripplanner.service.LlmService;
import com.elec5619.tripplanner.service.WeatherService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * UC-R1 through the endpoint, with the provider mocked and the database real.
 *
 * The provider is mocked because a review's value is in what the application
 * does with an answer, and a test that depended on a live model would be
 * measuring the model. What is real here is the itinerary: AC-R2 is the claim
 * that a review changes nothing, and the only convincing way to test that is
 * to read the activities back afterwards.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ReviewControllerIntegrationTest {

    @Autowired MockMvc mockMvc;
    @Autowired UserRepository userRepository;
    @Autowired TripRepository tripRepository;
    @Autowired TripMemberRepository tripMemberRepository;
    @Autowired ActivityRepository activityRepository;

    @MockitoBean LlmService llmService;
    @MockitoBean WeatherService weatherService;

    private static final LocalDate DAY = LocalDate.of(2026, 12, 20);

    private Long tripId;
    private Long userId;
    private MockHttpSession session;
    private MockHttpSession outsiderSession;

    @BeforeEach
    void setUp() {
        activityRepository.deleteAll();
        tripMemberRepository.deleteAll();
        tripRepository.deleteAll();
        userRepository.deleteAll();

        User member = userRepository.save(new User("review@test.local", "hash", "Review Member"));
        User outsider = userRepository.save(new User("outsider@test.local", "hash", "Outsider"));
        userId = member.getId();

        Trip trip = new Trip();
        trip.setCreatedBy(userId);
        trip.setName("Kyoto in winter");
        trip.setDestination("Kyoto");
        trip.setStartDate(DAY);
        trip.setEndDate(DAY.plusDays(2));
        trip.setGroupSize(2);
        trip.setCreatedAt(LocalDateTime.now());
        trip.setUpdatedAt(LocalDateTime.now());
        tripId = tripRepository.save(trip).getId();

        TripMember membership = new TripMember();
        membership.setTripId(tripId);
        membership.setUserId(userId);
        membership.setPersonalBudget(new BigDecimal("500.00"));
        membership.setJoinedAt(LocalDateTime.now());
        tripMemberRepository.save(membership);

        session = new MockHttpSession();
        session.setAttribute("authenticatedUserId", userId);
        outsiderSession = new MockHttpSession();
        outsiderSession.setAttribute("authenticatedUserId", outsider.getId());

        when(weatherService.getWeather(any(), any(), any()))
                .thenReturn(WeatherResponse.unavailable(WeatherStatus.SERVICE_UNAVAILABLE, "Kyoto"));
    }

    private Activity saveActivity(String time, String name, String latitude, String longitude) {
        Activity activity = new Activity();
        activity.setTripId(tripId);
        activity.setCreatedBy(userId);
        activity.setActivityDate(DAY);
        activity.setStartTime(LocalTime.parse(time));
        activity.setName(name);
        activity.setActivityType("ATTRACTION");
        activity.setLocationName(name);
        activity.setLatitude(latitude == null ? null : new BigDecimal(latitude));
        activity.setLongitude(longitude == null ? null : new BigDecimal(longitude));
        activity.setSortOrder(0);
        activity.setCreatedAt(LocalDateTime.now());
        activity.setUpdatedAt(LocalDateTime.now());
        return activityRepository.save(activity);
    }

    private void anItinerary() {
        saveActivity("09:00", "Kiyomizu-dera", "34.9949", "135.7850");
        saveActivity("09:30", "Kinkaku-ji", "35.0394", "135.7292");
    }

    private void modelAnswers(String json) {
        when(llmService.generateJson(any(), any(), any(), any())).thenReturn(json);
    }

    @Test
    void aReviewReportsFindingsAgainstTheDayTheyAffect() throws Exception {
        anItinerary();
        modelAnswers("""
                {"findings":[{"date":"%s","category":"TRAVEL_TIME",
                "summary":"Thirty minutes is not enough to cross the city.",
                "activityNumbers":[1,2]}]}""".formatted(DAY));

        mockMvc.perform(post("/api/trips/" + tripId + "/review").session(session).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.outcome").value("FINDINGS"))
                .andExpect(jsonPath("$.data.findings[0].date").value(DAY.toString()))
                .andExpect(jsonPath("$.data.findings[0].category").value("TRAVEL_TIME"))
                .andExpect(jsonPath("$.data.findings[0].activityIds.length()").value(2));
    }

    @Test
    void aReviewLeavesTheItineraryExactlyAsItFoundIt() throws Exception {
        // AC-R2, read back from the database rather than argued from the code.
        anItinerary();
        modelAnswers("""
                {"findings":[{"date":"%s","category":"OVERLOADED_DAY","summary":"Too much."}]}"""
                .formatted(DAY));

        List<Activity> before = activityRepository.findByTripIdOrderByActivityDateAscSortOrderAsc(tripId);
        List<String> stateBefore = before.stream()
                .map(a -> a.getId() + "|" + a.getVersion() + "|" + a.getName() + "|"
                        + a.getActivityDate() + "|" + a.getStartTime() + "|" + a.getLatitude())
                .toList();

        mockMvc.perform(post("/api/trips/" + tripId + "/review").session(session).with(csrf()))
                .andExpect(status().isOk());

        List<Activity> after = activityRepository.findByTripIdOrderByActivityDateAscSortOrderAsc(tripId);
        List<String> stateAfter = after.stream()
                .map(a -> a.getId() + "|" + a.getVersion() + "|" + a.getName() + "|"
                        + a.getActivityDate() + "|" + a.getStartTime() + "|" + a.getLatitude())
                .toList();

        assertThat(stateAfter).isEqualTo(stateBefore);
    }

    @Test
    void anEmptyItineraryIsAnsweredWithoutCallingTheProvider() throws Exception {
        // AC-R7 / E4.
        mockMvc.perform(post("/api/trips/" + tripId + "/review").session(session).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.outcome").value("NOTHING_TO_REVIEW"))
                .andExpect(jsonPath("$.data.findings.length()").value(0));

        verify(llmService, never()).generateJson(any(), any(), any(), any());
    }

    @Test
    void anItineraryWithNothingWrongIsReportedAsSound() throws Exception {
        // AC-R4 / A1: not an empty report.
        anItinerary();
        modelAnswers("{\"findings\":[]}");

        mockMvc.perform(post("/api/trips/" + tripId + "/review").session(session).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.outcome").value("SOUND"));
    }

    @Test
    void anUnavailableProviderIsReportedAsTemporaryAndLeavesTheItineraryAlone() throws Exception {
        // AC-R6 / E1.
        anItinerary();
        when(llmService.generateJson(any(), any(), any(), any()))
                .thenThrow(new ExternalServiceException("Gemini LLM", "unavailable", null));

        mockMvc.perform(post("/api/trips/" + tripId + "/review").session(session).with(csrf()))
                .andExpect(status().isServiceUnavailable());

        assertThat(activityRepository.findByTripIdOrderByActivityDateAscSortOrderAsc(tripId))
                .hasSize(2);
    }

    @Test
    void anUnreadableAnswerIsAlsoATemporaryFailure() throws Exception {
        // E2: the member is in the same position either way.
        anItinerary();
        modelAnswers("{\"notAReview\":true}");

        mockMvc.perform(post("/api/trips/" + tripId + "/review").session(session).with(csrf()))
                .andExpect(status().isServiceUnavailable());
    }

    @Test
    void anActivityWithNoLocationIsNamedAsUnassessed() throws Exception {
        saveActivity("09:00", "Kiyomizu-dera", "34.9949", "135.7850");
        Activity unlocated = saveActivity("11:00", "Somewhere nobody geocoded", null, null);
        modelAnswers("{\"findings\":[]}");

        mockMvc.perform(post("/api/trips/" + tripId + "/review").session(session).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.activitiesNotAssessed[0]").value(unlocated.getId()));
    }

    @Test
    void aMemberOfAnotherTripCannotReviewThisOne() throws Exception {
        anItinerary();

        mockMvc.perform(post("/api/trips/" + tripId + "/review").session(outsiderSession).with(csrf()))
                .andExpect(status().isForbidden());

        verify(llmService, never()).generateJson(any(), any(), any(), any());
    }

    @Test
    void anUnauthenticatedRequestIsRejected() throws Exception {
        anItinerary();

        mockMvc.perform(post("/api/trips/" + tripId + "/review").with(csrf()))
                .andExpect(status().isUnauthorized());
    }
}

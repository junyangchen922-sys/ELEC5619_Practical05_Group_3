package com.elec5619.tripplanner;

import com.elec5619.tripplanner.destination.DestinationLocation;
import com.elec5619.tripplanner.dto.ReviewCategory;
import com.elec5619.tripplanner.dto.ReviewOutcome;
import com.elec5619.tripplanner.dto.ReviewReportResponse;
import com.elec5619.tripplanner.dto.WeatherDayResponse;
import com.elec5619.tripplanner.dto.WeatherResponse;
import com.elec5619.tripplanner.dto.WeatherStatus;
import com.elec5619.tripplanner.exception.ExternalServiceException;
import com.elec5619.tripplanner.model.Activity;
import com.elec5619.tripplanner.model.Trip;
import com.elec5619.tripplanner.repository.ActivityRepository;
import com.elec5619.tripplanner.repository.TripMemberRepository;
import com.elec5619.tripplanner.repository.TripRepository;
import com.elec5619.tripplanner.service.ItineraryReviewService;
import com.elec5619.tripplanner.service.LlmService;
import com.elec5619.tripplanner.service.ReviewFactsService;
import com.elec5619.tripplanner.service.WeatherService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ItineraryReviewServiceTest {

    private static final Long TRIP_ID = 1L;
    private static final Long USER_ID = 10L;
    private static final LocalDate DAY_1 = LocalDate.of(2026, 12, 20);
    private static final LocalDate DAY_2 = LocalDate.of(2026, 12, 21);

    private TripRepository tripRepository;
    private TripMemberRepository tripMemberRepository;
    private ActivityRepository activityRepository;
    private WeatherService weatherService;

    /** Records what the model was asked, so the tests can assert it was not asked at all. */
    private final AtomicInteger llmCalls = new AtomicInteger();
    private final List<String> prompts = new ArrayList<>();
    private final List<Integer> thinkingBudgets = new ArrayList<>();
    private String llmAnswer = "{\"findings\":[]}";
    private RuntimeException llmFailure;

    private ItineraryReviewService service;

    @BeforeEach
    void setUp() {
        tripRepository = mock(TripRepository.class);
        tripMemberRepository = mock(TripMemberRepository.class);
        activityRepository = mock(ActivityRepository.class);
        weatherService = mock(WeatherService.class);

        llmCalls.set(0);
        prompts.clear();
        thinkingBudgets.clear();
        llmFailure = null;
        llmAnswer = "{\"findings\":[]}";

        LlmService llm = (systemInstruction, prompt, schema, thinkingBudget) -> {
            llmCalls.incrementAndGet();
            prompts.add(prompt);
            thinkingBudgets.add(thinkingBudget);
            if (llmFailure != null) {
                throw llmFailure;
            }
            return llmAnswer;
        };

        service = new ItineraryReviewService(tripRepository, tripMemberRepository,
                activityRepository, weatherService, new ReviewFactsService(), llm, new ObjectMapper());

        when(tripRepository.findById(TRIP_ID)).thenReturn(Optional.of(trip()));
        when(tripMemberRepository.existsByTripIdAndUserId(TRIP_ID, USER_ID)).thenReturn(true);
        when(weatherService.getWeather(any(), any(), any()))
                .thenReturn(WeatherResponse.unavailable(WeatherStatus.SERVICE_UNAVAILABLE, "Kyoto"));
    }

    private Trip trip() {
        Trip trip = new Trip();
        trip.setId(TRIP_ID);
        trip.setName("Kyoto in winter");
        trip.setDestination("Kyoto");
        trip.setStartDate(DAY_1);
        trip.setEndDate(DAY_2);
        trip.setGroupSize(4);
        return trip;
    }

    private Activity activity(long id, LocalDate date, String time, String name,
                              String latitude, String longitude) {
        Activity activity = new Activity();
        activity.setId(id);
        activity.setVersion(0L);
        activity.setActivityDate(date);
        activity.setStartTime(time == null ? null : LocalTime.parse(time));
        activity.setName(name);
        activity.setActivityType("ATTRACTION");
        activity.setLocationName(name);
        activity.setLatitude(latitude == null ? null : new BigDecimal(latitude));
        activity.setLongitude(longitude == null ? null : new BigDecimal(longitude));
        return activity;
    }

    private void itinerary(Activity... activities) {
        when(activityRepository.findByTripIdOrderByActivityDateAscSortOrderAsc(TRIP_ID))
                .thenReturn(List.of(activities));
    }

    private Activity kiyomizu() {
        return activity(101L, DAY_1, "09:00", "Kiyomizu-dera", "34.9949", "135.7850");
    }

    private Activity kinkaku() {
        return activity(102L, DAY_1, "09:30", "Kinkaku-ji", "35.0394", "135.7292");
    }

    private Activity nijo() {
        return activity(103L, DAY_2, "10:00", "Nijo Castle", "35.0142", "135.7481");
    }

    /** Day 1 forecast, day 2 none: enough to test both weather paths at once. */
    private void forecastForDayOneOnly() {
        when(weatherService.getWeather(any(), any(), any())).thenReturn(WeatherResponse.of("Kyoto", List.of(
                WeatherDayResponse.of(DAY_1.toString(), 8.0, 12.0, "Rain", "heavy rain", "10d"),
                WeatherDayResponse.unavailable(DAY_2.toString()))));
    }

    @Test
    void anEmptyItineraryIsAnsweredWithoutReachingTheModel() {
        // AC-R7 / E4. The absence of the call is the requirement, so it is
        // asserted rather than assumed from an empty report coming back.
        itinerary();

        ReviewReportResponse report = service.review(TRIP_ID, USER_ID);

        assertEquals(ReviewOutcome.NOTHING_TO_REVIEW, report.outcome());
        assertTrue(report.findings().isEmpty());
        assertEquals(0, llmCalls.get(), "the LLM must not be called for an empty itinerary");
    }

    @Test
    void anItineraryWithNoProblemsIsReportedAsSoundRatherThanEmpty() {
        // AC-R4 / A1.
        itinerary(kiyomizu(), kinkaku());
        llmAnswer = "{\"findings\":[]}";

        ReviewReportResponse report = service.review(TRIP_ID, USER_ID);

        assertEquals(ReviewOutcome.SOUND, report.outcome());
        assertEquals(1, llmCalls.get());
    }

    @Test
    void findingsCarryTheirDayAndTheRealActivityIds() {
        // AC-R1. The model answers with the positions it was given; a member
        // must receive ids that exist.
        itinerary(kiyomizu(), kinkaku());
        llmAnswer = """
                {"findings":[{"date":"2026-12-20","category":"TRAVEL_TIME",
                "summary":"Thirty minutes is not enough to cross the city.",
                "activityNumbers":[1,2]}]}""";

        ReviewReportResponse report = service.review(TRIP_ID, USER_ID);

        assertEquals(ReviewOutcome.FINDINGS, report.outcome());
        assertEquals(1, report.findings().size());
        assertEquals(DAY_1, report.findings().get(0).date());
        assertEquals(ReviewCategory.TRAVEL_TIME, report.findings().get(0).category());
        assertEquals(List.of(101L, 102L), report.findings().get(0).activityIds());
    }

    @Test
    void theMeasuredDistanceAndGapReachThePrompt() {
        // The whole design rests on the model being told the numbers rather
        // than estimating them, so the prompt is asserted to contain them.
        itinerary(kiyomizu(), kinkaku());

        service.review(TRIP_ID, USER_ID);

        String prompt = prompts.get(0);
        assertTrue(prompt.contains("[1]"), "activities are numbered for the model to refer back to");
        assertTrue(prompt.contains("[2]"));
        assertTrue(prompt.contains("km straight line to the next"), prompt);
        assertTrue(prompt.contains("30 minutes between start times"), prompt);
    }

    @Test
    void theReasoningBudgetIsCappedSoTheCallStaysInsideTheClientTimeout() {
        // Measured: uncapped, this prompt reached 59 to 71 seconds against a
        // 60-second read timeout. The cap is load-bearing, not a tuning knob.
        itinerary(kiyomizu(), kinkaku());

        service.review(TRIP_ID, USER_ID);

        assertEquals(2048, thinkingBudgets.get(0));
    }

    @Test
    void aFindingForADateOutsideTheItineraryIsDropped() {
        // The schema constrains shape, not meaning: it cannot stop a date the
        // trip does not contain. A finding pointing at nothing is worse than
        // one finding fewer.
        itinerary(kiyomizu(), kinkaku());
        llmAnswer = """
                {"findings":[
                  {"date":"2027-06-01","category":"WEATHER","summary":"Invented day."},
                  {"date":"2026-12-21","category":"EMPTY_DAY","summary":"Real day, and really empty."}]}""";

        ReviewReportResponse report = service.review(TRIP_ID, USER_ID);

        assertEquals(1, report.findings().size());
        assertEquals(DAY_2, report.findings().get(0).date());
    }

    @Test
    void aFindingNamingAnActivityNumberThatWasNeverIssuedIsDroppedWhole() {
        // Stripping the unknown reference and keeping the sentence would show
        // a member a conclusion about an activity that does not exist, with
        // nothing to point at. The surviving finding proves the rest of the
        // report is unaffected.
        itinerary(kiyomizu(), kinkaku());
        llmAnswer = """
                {"findings":[
                  {"date":"2026-12-20","category":"TRAVEL_TIME",
                   "summary":"About an activity that does not exist.",
                   "activityNumbers":[1,99]},
                  {"date":"2026-12-20","category":"OVERLOADED_DAY",
                   "summary":"Two temples across the city in half an hour.",
                   "activityNumbers":[1,2]}]}""";

        ReviewReportResponse report = service.review(TRIP_ID, USER_ID);

        assertEquals(1, report.findings().size());
        assertEquals(ReviewCategory.OVERLOADED_DAY, report.findings().get(0).category());
    }

    @Test
    void aFindingNamingAnActivityFromAnotherDayIsDroppedWhole() {
        // The numbers run over the whole itinerary, so [3] is a real activity
        // -- on day 2. A day 1 finding that reasons from it has measured
        // nothing: the distance between them was never one of the facts.
        itinerary(kiyomizu(), kinkaku(), nijo());
        llmAnswer = """
                {"findings":[
                  {"date":"2026-12-20","category":"TRAVEL_TIME",
                   "summary":"Thirty minutes is not enough to reach the castle.",
                   "activityNumbers":[2,3]},
                  {"date":"2026-12-20","category":"TRAVEL_TIME",
                   "summary":"Thirty minutes is not enough to cross the city.",
                   "activityNumbers":[1,2]}]}""";

        ReviewReportResponse report = service.review(TRIP_ID, USER_ID);

        assertEquals(1, report.findings().size());
        assertEquals(List.of(101L, 102L), report.findings().get(0).activityIds());
    }

    @Test
    void aWeatherFindingForADateWithNoForecastIsDropped() {
        // The prompt says to say nothing about weather it was not given. The
        // check is here as well, because the prompt is a request and this is
        // the only place that can refuse.
        itinerary(kiyomizu(), kinkaku(), nijo());
        forecastForDayOneOnly();
        llmAnswer = """
                {"findings":[
                  {"date":"2026-12-21","category":"WEATHER",
                   "summary":"Rain is forecast for the castle.","activityNumbers":[3]},
                  {"date":"2026-12-20","category":"WEATHER",
                   "summary":"Heavy rain all day, and both temples are outdoors.",
                   "activityNumbers":[1,2]}]}""";

        ReviewReportResponse report = service.review(TRIP_ID, USER_ID);

        assertEquals(1, report.findings().size());
        assertEquals(DAY_1, report.findings().get(0).date());
        assertEquals(ReviewCategory.WEATHER, report.findings().get(0).category());
    }

    @Test
    void anEmptyDayFindingForAPopulatedDayIsDropped() {
        itinerary(kiyomizu(), kinkaku(), nijo());
        llmAnswer = """
                {"findings":[
                  {"date":"2026-12-20","category":"EMPTY_DAY","summary":"Nothing on day one."},
                  {"date":"2026-12-20","category":"OVERLOADED_DAY",
                   "summary":"Two temples across the city in half an hour.",
                   "activityNumbers":[1,2]}]}""";

        ReviewReportResponse report = service.review(TRIP_ID, USER_ID);

        assertEquals(1, report.findings().size());
        assertEquals(ReviewCategory.OVERLOADED_DAY, report.findings().get(0).category());
    }

    @Test
    void anOverloadedDayFindingForADayWithNothingScheduledIsDropped() {
        // Day 2 holds nothing, so the only true thing to say about it is that
        // it is empty.
        itinerary(kiyomizu(), kinkaku());
        llmAnswer = """
                {"findings":[
                  {"date":"2026-12-21","category":"OVERLOADED_DAY","summary":"A heavy second day."},
                  {"date":"2026-12-21","category":"EMPTY_DAY","summary":"Day two has nothing on it."}]}""";

        ReviewReportResponse report = service.review(TRIP_ID, USER_ID);

        assertEquals(1, report.findings().size());
        assertEquals(ReviewCategory.EMPTY_DAY, report.findings().get(0).category());
    }

    @Test
    void aResponseWhoseEveryFindingFailsValidationIsAFailedReviewRatherThanASoundItinerary() {
        // The regression this exists for: the model answered, every finding
        // was discarded, and the filtered-empty list came out the far end as
        // "this itinerary looks sound". A review that could not be checked is
        // E2 -- a failure the member can retry (AC-R6) -- and the one verdict
        // it must never produce is the reassuring one.
        itinerary(kiyomizu(), kinkaku());
        llmAnswer = """
                {"findings":[
                  {"date":"2027-06-01","category":"TRAVEL_TIME","summary":"A day the trip does not have."},
                  {"date":"2027-06-02","category":"EMPTY_DAY","summary":"Another one."}]}""";

        assertThrows(ExternalServiceException.class, () -> service.review(TRIP_ID, USER_ID));
    }

    @Test
    void oneDiscardedFindingDoesNotFailAReviewThatFoundSomethingElse() {
        // The failure above is specifically "nothing survived". A report that
        // still has something true in it is worth more than nothing.
        itinerary(kiyomizu(), kinkaku());
        llmAnswer = """
                {"findings":[
                  {"date":"2027-06-01","category":"TRAVEL_TIME","summary":"A day the trip does not have."},
                  {"date":"2026-12-20","category":"OVERLOADED_DAY",
                   "summary":"Two temples across the city in half an hour.",
                   "activityNumbers":[1,2]}]}""";

        ReviewReportResponse report = service.review(TRIP_ID, USER_ID);

        assertEquals(ReviewOutcome.FINDINGS, report.outcome());
        assertEquals(1, report.findings().size());
    }

    @Test
    void anUnreadableResponseIsReportedAsAFailedReview() {
        // E2. Structurally valid JSON that is not a review.
        itinerary(kiyomizu(), kinkaku());
        llmAnswer = "{\"somethingElse\":true}";

        assertThrows(ExternalServiceException.class, () -> service.review(TRIP_ID, USER_ID));
    }

    @Test
    void aProviderFailurePropagatesRatherThanProducingAnEmptyReview() {
        // E1 / AC-R6. An empty report would read as "your itinerary is fine",
        // which is the one thing a failed review must not say.
        itinerary(kiyomizu(), kinkaku());
        llmFailure = new ExternalServiceException("Gemini LLM", "unavailable", null);

        assertThrows(ExternalServiceException.class, () -> service.review(TRIP_ID, USER_ID));
    }

    @Test
    void anUnavailableForecastStillProducesAReview() {
        // E3. WeatherService answers with a status rather than throwing, and a
        // review proceeds on distance and scheduling grounds.
        itinerary(kiyomizu(), kinkaku());

        ReviewReportResponse report = service.review(TRIP_ID, USER_ID);

        assertFalse(report.weatherAssessed());
        assertTrue(report.datesWithoutForecast().isEmpty(),
                "with no forecast at all the report says so once rather than listing every date");
        assertEquals(1, llmCalls.get());
    }

    @Test
    void aPartialForecastNamesTheDatesItCouldNotAssess() {
        // A2 / AC-R5.
        itinerary(kiyomizu(), kinkaku());
        when(weatherService.getWeather(any(), any(), any())).thenReturn(WeatherResponse.of("Kyoto", List.of(
                WeatherDayResponse.of(DAY_1.toString(), 8.0, 12.0, "Rain", "heavy rain", "10d"),
                WeatherDayResponse.unavailable(DAY_2.toString()))));

        ReviewReportResponse report = service.review(TRIP_ID, USER_ID);

        assertTrue(report.weatherAssessed());
        assertEquals(List.of(DAY_2), report.datesWithoutForecast());
        assertTrue(prompts.get(0).contains("heavy rain"), prompts.get(0));
        assertTrue(prompts.get(0).contains("no forecast for this date"), prompts.get(0));
    }

    @Test
    void aChosenDestinationIsForecastAtItsCoordinatesNotItsName() {
        // The weather page reads a chosen place by its coordinates; resolving
        // the name again can land on another city called the same thing, and
        // the review would then judge a forecast nobody else is looking at.
        Trip chosen = trip();
        chosen.setDestinationLocation(new DestinationLocation(
                "Kyoto", "Kyoto", "JP", 35.0211, 135.7538, 1857910L));
        when(tripRepository.findById(TRIP_ID)).thenReturn(Optional.of(chosen));
        itinerary(kiyomizu());
        when(weatherService.getWeatherAt(any(), any(), any(), anyDouble(), anyDouble()))
                .thenReturn(WeatherResponse.of("Kyoto", List.of(
                        WeatherDayResponse.of(DAY_1.toString(), 8.0, 12.0, "Rain", "heavy rain", "10d"))));

        service.review(TRIP_ID, USER_ID);

        verify(weatherService).getWeatherAt("Kyoto", DAY_1, DAY_2, 35.0211, 135.7538);
        verify(weatherService, never()).getWeather(any(), any(), any());
        assertTrue(prompts.get(0).contains("heavy rain"), prompts.get(0));
    }

    @Test
    void anActivityWithNoLocationIsReportedAsUnassessed() {
        itinerary(kiyomizu(), activity(103L, DAY_1, "11:00", "Somewhere nobody geocoded", null, null));

        ReviewReportResponse report = service.review(TRIP_ID, USER_ID);

        assertEquals(List.of(103L), report.activitiesNotAssessed());
        assertTrue(prompts.get(0).contains("no location recorded"), prompts.get(0));
    }

    @Test
    void aNonMemberCannotReviewTheItinerary() {
        when(tripMemberRepository.existsByTripIdAndUserId(TRIP_ID, 99L)).thenReturn(false);

        ResponseStatusException failure = assertThrows(ResponseStatusException.class,
                () -> service.review(TRIP_ID, 99L));

        assertEquals(HttpStatus.FORBIDDEN, failure.getStatusCode());
        assertEquals(0, llmCalls.get());
    }

    @Test
    void anUnknownTripIsNotFound() {
        when(tripRepository.findById(404L)).thenReturn(Optional.empty());

        ResponseStatusException failure = assertThrows(ResponseStatusException.class,
                () -> service.review(404L, USER_ID));

        assertEquals(HttpStatus.NOT_FOUND, failure.getStatusCode());
    }

    @Test
    void theReportIsStampedWithTheItineraryItWasBuiltFrom() {
        itinerary(kiyomizu(), kinkaku());

        String first = service.review(TRIP_ID, USER_ID).itineraryVersion();

        Activity edited = kinkaku();
        edited.setVersion(1L);
        itinerary(kiyomizu(), edited);

        assertFalse(first.equals(service.review(TRIP_ID, USER_ID).itineraryVersion()),
                "an edit since the review must change the marker the client compares");
    }
}

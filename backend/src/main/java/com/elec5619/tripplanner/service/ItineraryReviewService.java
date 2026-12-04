package com.elec5619.tripplanner.service;

import com.elec5619.tripplanner.dto.ReviewCategory;
import com.elec5619.tripplanner.dto.ReviewFinding;
import com.elec5619.tripplanner.dto.ReviewOutcome;
import com.elec5619.tripplanner.dto.ReviewReportResponse;
import com.elec5619.tripplanner.dto.WeatherResponse;
import com.elec5619.tripplanner.dto.WeatherStatus;
import com.elec5619.tripplanner.exception.ExternalServiceException;
import com.elec5619.tripplanner.model.Activity;
import com.elec5619.tripplanner.model.Trip;
import com.elec5619.tripplanner.repository.ActivityRepository;
import com.elec5619.tripplanner.repository.TripMemberRepository;
import com.elec5619.tripplanner.repository.TripRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.time.DateTimeException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * UC-R1: reports the problems in a trip's existing itinerary.
 *
 * Reads only. There is no write path here at all, which is how AC-R2 is
 * satisfied — not by a rule that the itinerary must not be changed, but by
 * there being nothing that could change it. Nothing is stored either: the
 * report travels to the client and is gone, in the same way UC-D1's proposal
 * is, so a review cannot go stale in a table.
 *
 * The division of labour with ReviewFactsService is the design. Distances,
 * gaps, day loads and empty days are measured there and handed to the model as
 * fact; the model is asked only for the judgement that genuinely needs it —
 * whether a measured gap is a problem for these particular places, whether an
 * activity is outdoors, and what a forecast means for it. A model asked to
 * estimate the distance itself answers confidently and wrongly, which is the
 * failure UC-D1 met when it let a model produce coordinates.
 */
@Service
public class ItineraryReviewService {

    private static final Logger log = LoggerFactory.getLogger(ItineraryReviewService.class);

    private static final String SERVICE_NAME = "Gemini LLM";

    /**
     * The same ceiling drafting uses. A review's prompt is larger than a
     * draft's — a whole itinerary with its measurements and a forecast — and
     * the output is prose, so the budget matters here for the same reason it
     * did there.
     */
    private static final int MAX_REVIEW_DAYS = 30;

    /** Findings beyond this stop being a report and become a list. */
    private static final int MAX_FINDINGS = 20;

    /**
     * Measured, not guessed. Left uncapped, reviewing a six-day Kyoto itinerary
     * took 25 to 42 seconds over four runs and 59 to 71 seconds on two others,
     * because the model spent as much as 11,000 tokens reasoning about an
     * answer of under 300. The upper end of that is past the LLM client's own
     * read timeout, so the feature would have failed intermittently in a way
     * that looked like the provider being down. Capped at 2048 the same prompt
     * answered in 14 to 18 seconds and found the same problems -- the facts are
     * already measured before the model sees them, so there is less for it to
     * work out than the uncapped behaviour suggests.
     */
    private static final int THINKING_BUDGET = 2048;

    private static final String SYSTEM_INSTRUCTION = """
            You review trip itineraries and report problems with them. You do \
            not change the itinerary and you do not propose a replacement.

            Every distance and every time gap in the itinerary below has \
            already been measured for you. Use those numbers. Never estimate a \
            distance or a travel time yourself, and never contradict a number \
            you were given.

            Distances are straight-line. Real travel is longer, and how much \
            longer depends on the place: dense cities with good transport are \
            close to it, and anywhere else is not.

            Report only problems worth a member's attention:
            - A gap too short for the distance between two activities.
            - A day holding more than it reasonably can.
            - A day of the trip with nothing scheduled.
            - An activity that is outdoors and badly served by that day's \
            forecast. Decide whether an activity is outdoors from what it is; \
            the activity type is a hint, not an answer.

            Rules:
            - Every finding names the date it affects, as it appears above it.
            - Put the bracketed numbers of the activities a finding is about \
            in activityNumbers. Never use a number that is not in the itinerary.
            - Never write a bracketed number into the summary. A member reads \
            the summary and cannot see those numbers; name the activity instead.
            - A day with no forecast is not a weather finding. Say nothing \
            about weather you were not given.
            - Use only the activity numbers belonging to the day your finding \
            names. A finding about one day cannot refer to another day's \
            activities.
            - A day with nothing scheduled can only be reported as an empty \
            day. It cannot be overloaded, and nothing on it can be rained on.
            - Do not report an activity with no location as a distance problem; \
            it was never measured.
            - Report nothing you are not confident about. An itinerary with no \
            real problems should return an empty findings list.
            - Answer only with JSON matching the schema. No commentary.
            """;

    private final TripRepository tripRepository;
    private final TripMemberRepository tripMemberRepository;
    private final ActivityRepository activityRepository;
    private final WeatherService weatherService;
    private final ReviewFactsService factsService;
    private final LlmService llmService;
    private final ObjectMapper objectMapper;

    public ItineraryReviewService(TripRepository tripRepository,
                                  TripMemberRepository tripMemberRepository,
                                  ActivityRepository activityRepository,
                                  WeatherService weatherService,
                                  ReviewFactsService factsService,
                                  LlmService llmService,
                                  ObjectMapper objectMapper) {
        this.tripRepository = tripRepository;
        this.tripMemberRepository = tripMemberRepository;
        this.activityRepository = activityRepository;
        this.weatherService = weatherService;
        this.factsService = factsService;
        this.llmService = llmService;
        this.objectMapper = objectMapper;
    }

    public ReviewReportResponse review(Long tripId, Long userId) {
        Trip trip = requireMembership(tripId, userId);

        List<Activity> activities =
                activityRepository.findByTripIdOrderByActivityDateAscSortOrderAsc(tripId);
        String version = ItineraryVersions.of(activities);

        // AC-R7 / E4, before anything else: an empty itinerary is answered
        // without reaching the provider at all. Checked here rather than left
        // to produce an empty report so that the absence of the call is a
        // property of the code and not of what the model happened to return.
        if (activities.isEmpty()) {
            return ReviewReportResponse.nothingToReview(version);
        }

        if (factsDayCount(trip, activities) > MAX_REVIEW_DAYS) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "A review covers at most " + MAX_REVIEW_DAYS + " days");
        }

        // E3 is an ordinary outcome rather than a failure: WeatherService
        // already answers with a status instead of throwing, because UC-W1
        // decided that an unavailable forecast must not break the page it sits
        // on. The review inherits that and proceeds on distance and scheduling
        // grounds, saying which parts it could not assess.
        WeatherResponse weather = forecastFor(trip);
        boolean weatherAssessed = weather != null && weather.getStatus() == WeatherStatus.OK;

        ReviewFacts facts = factsService.measure(trip, activities, weather);

        String answer = llmService.generateJson(
                SYSTEM_INSTRUCTION, prompt(trip, facts), responseSchema(), THINKING_BUDGET);

        List<ReviewFinding> findings = parse(answer, facts);

        // SOUND here means the model returned an empty findings list and said
        // so. It is not reachable by a response whose findings were all
        // discarded -- parse() reports that as a failed review, because
        // "nothing is wrong with your itinerary" is the one thing a review
        // that could not be read must not say.
        return new ReviewReportResponse(
                findings.isEmpty() ? ReviewOutcome.SOUND : ReviewOutcome.FINDINGS,
                version,
                findings,
                weatherAssessed,
                weatherAssessed ? datesWithoutForecast(facts) : List.of(),
                activitiesNotAssessed(facts));
    }

    // ------------------------------------------------------------------ prompt

    /**
     * The itinerary as measured, one day at a time, with every number the model
     * is meant to reason from already present. Activities carry the bracketed
     * position the model answers with, exactly as drafting numbers its places.
     */
    private String prompt(Trip trip, ReviewFacts facts) {
        StringBuilder text = new StringBuilder();

        text.append("Trip: ").append(nullSafe(trip.getName())).append('\n');
        text.append("Destination: ").append(nullSafe(trip.getDestination())).append('\n');
        text.append("Dates: ").append(trip.getStartDate()).append(" to ").append(trip.getEndDate()).append('\n');
        if (trip.getGroupSize() != null) {
            text.append("Group size: ").append(trip.getGroupSize()).append('\n');
        }
        if (trip.getInterests() != null && !trip.getInterests().isBlank()) {
            text.append("Stated interests: ").append(trip.getInterests().trim()).append('\n');
        }
        text.append('\n');

        for (ReviewFacts.Day day : facts.days()) {
            text.append("== ").append(day.date()).append(' ').append(weatherLine(day.weather())).append('\n');

            if (day.isEmpty()) {
                text.append("   (nothing scheduled)\n\n");
                continue;
            }

            for (ReviewFacts.ScheduledActivity activity : day.activities()) {
                text.append("   [").append(activity.position()).append("] ");
                text.append(activity.startTime() == null ? "--:--" : activity.startTime());
                text.append("  ").append(nullSafe(activity.name()));
                text.append("  (").append(nullSafe(activity.activityType())).append(')');
                if (activity.locationName() != null && !activity.locationName().isBlank()
                        && !activity.locationName().equals(activity.name())) {
                    text.append(" at ").append(activity.locationName().trim());
                }
                if (!activity.hasCoordinates()) {
                    text.append("  [no location recorded, distances not measured]");
                }
                text.append('\n');

                ReviewFacts.Leg leg = activity.legToNext();
                if (leg != null) {
                    text.append("        -> ").append(leg.kilometres()).append(" km straight line to the next");
                    text.append(leg.minutesApart() == null
                            ? ", no start time to measure a gap against"
                            : ", " + leg.minutesApart() + " minutes between start times");
                    text.append('\n');
                }
            }
            text.append('\n');
        }

        return text.toString();
    }

    private String weatherLine(ReviewFacts.Weather weather) {
        if (weather == null || !weather.available()) {
            return "(no forecast for this date)";
        }
        StringBuilder line = new StringBuilder("(");
        if (weather.minTemp() != null && weather.maxTemp() != null) {
            line.append(Math.round(weather.minTemp())).append(" to ")
                    .append(Math.round(weather.maxTemp())).append("C");
        }
        if (weather.description() != null && !weather.description().isBlank()) {
            if (line.length() > 1) {
                line.append(", ");
            }
            line.append(weather.description().trim());
        }
        return line.append(')').toString();
    }

    private Map<String, Object> responseSchema() {
        return Map.of(
                "type", "object",
                "required", List.of("findings"),
                "properties", Map.of("findings", Map.of(
                        "type", "array",
                        "items", Map.of(
                                "type", "object",
                                "required", List.of("date", "category", "summary"),
                                "properties", Map.of(
                                        "date", Map.of("type", "string",
                                                "description", "ISO date, yyyy-MM-dd, exactly as given above the day"),
                                        "category", Map.of("type", "string",
                                                "enum", List.of("TRAVEL_TIME", "OVERLOADED_DAY", "EMPTY_DAY", "WEATHER")),
                                        "summary", Map.of("type", "string",
                                                "description", "One or two sentences a member can act on"),
                                        "activityNumbers", Map.of(
                                                "type", "array",
                                                "description", "Bracketed numbers of the activities this is about",
                                                "items", Map.of("type", "integer")))))));
    }

    // ------------------------------------------------------------------- parse

    /**
     * Everything the model returns is checked against the facts for the day it
     * names, not merely against the shape the schema asked for. The schema
     * constrains shape and nothing about meaning: it cannot stop a date the
     * trip does not contain, an activity number that was never issued or that
     * belongs to a different day, a weather finding for a day with no
     * forecast, or an empty-day finding for a day with four things on it.
     *
     * A finding the day's facts do not support is dropped whole. Keeping the
     * sentence after stripping an unusable reference would leave the
     * conclusion that depended on it -- "these two are too far apart" with
     * nothing to point at -- which reads to a member as a statement about
     * their itinerary while being about nothing in it.
     *
     * If the model offered findings and none of them survive, the review has
     * failed; it has not succeeded in finding no problems. That is E2, so it
     * is raised as a failure the member can retry (AC-R6). Only a findings
     * list the model deliberately returned empty means a sound itinerary.
     */
    private List<ReviewFinding> parse(String answer, ReviewFacts facts) {
        JsonNode root;
        try {
            root = objectMapper.readTree(answer);
        } catch (RuntimeException ex) {
            throw new ExternalServiceException(SERVICE_NAME,
                    "The response could not be read as a review", ex);
        }

        JsonNode items = root.path("findings");
        if (!items.isArray()) {
            // UC-R1 E2: well-formed JSON that is not a review.
            throw new ExternalServiceException(SERVICE_NAME,
                    "The response could not be read as a review", null);
        }

        Map<LocalDate, ReviewFacts.Day> daysByDate = new LinkedHashMap<>();
        for (ReviewFacts.Day day : facts.days()) {
            daysByDate.put(day.date(), day);
        }

        int offered = 0;
        List<ReviewFinding> findings = new ArrayList<>();
        for (JsonNode item : items) {
            offered++;
            if (findings.size() >= MAX_FINDINGS) {
                break;
            }
            ReviewFinding finding = supportedFinding(item, daysByDate);
            if (finding != null) {
                findings.add(finding);
            }
        }

        if (offered > 0 && findings.isEmpty()) {
            throw new ExternalServiceException(SERVICE_NAME,
                    "The review did not match the itinerary it was asked about", null);
        }

        return List.copyOf(findings);
    }

    /**
     * One finding, or null when the facts for the day it names do not support
     * it. Each rejection is logged at debug with its reason: a model that
     * starts failing one of these checks regularly is a prompt problem, and
     * silence here would hide it.
     */
    private ReviewFinding supportedFinding(JsonNode item, Map<LocalDate, ReviewFacts.Day> daysByDate) {
        LocalDate date = parseDate(item.path("date").asText(null));
        ReviewFacts.Day day = date == null ? null : daysByDate.get(date);
        if (day == null) {
            log.debug("Dropping a finding for a date that is not in the itinerary: {}",
                    item.path("date").asText(null));
            return null;
        }

        ReviewCategory category = parseCategory(item.path("category").asText(null));
        if (category == null) {
            log.debug("Dropping a finding for {} with an unknown category: {}",
                    date, item.path("category").asText(null));
            return null;
        }

        String summary = item.path("summary").asText(null);
        if (summary == null || summary.isBlank()) {
            log.debug("Dropping a {} finding for {} with no summary to show", category, date);
            return null;
        }

        if (category == ReviewCategory.WEATHER && !day.weather().available()) {
            log.debug("Dropping a weather finding for {}, a date with no forecast", date);
            return null;
        }
        if (category == ReviewCategory.EMPTY_DAY && !day.isEmpty()) {
            log.debug("Dropping an empty-day finding for {}, which has {} activities",
                    date, day.activities().size());
            return null;
        }
        if (category != ReviewCategory.EMPTY_DAY && day.isEmpty()) {
            log.debug("Dropping a {} finding for {}, a day with nothing scheduled", category, date);
            return null;
        }

        List<Long> activityIds = new ArrayList<>();
        for (JsonNode number : item.path("activityNumbers")) {
            Long activityId = activityOnDay(day, number.asInt(-1));
            if (activityId == null) {
                log.debug("Dropping a {} finding for {}: {} is not all on that day",
                        category, date, item.path("activityNumbers"));
                return null;
            }
            if (!activityIds.contains(activityId)) {
                activityIds.add(activityId);
            }
        }

        return new ReviewFinding(date, category, summary.trim(), List.copyOf(activityIds));
    }

    /**
     * The id behind a bracketed number, if that number belongs to this day.
     * Null covers both a number nobody was given and a number from another
     * day: for a finding that names this date, those are the same mistake.
     */
    private Long activityOnDay(ReviewFacts.Day day, int position) {
        for (ReviewFacts.ScheduledActivity activity : day.activities()) {
            if (activity.position() == position) {
                return activity.activityId();
            }
        }
        return null;
    }

    private LocalDate parseDate(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return LocalDate.parse(value.trim());
        } catch (DateTimeException ex) {
            return null;
        }
    }

    private ReviewCategory parseCategory(String value) {
        if (value == null) {
            return null;
        }
        try {
            return ReviewCategory.valueOf(value.trim().toUpperCase(java.util.Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    // ------------------------------------------------------------- supporting

    private WeatherResponse forecastFor(Trip trip) {
        try {
            // The place a member chose, when there is one, as UC-W1's own
            // endpoint does: a review must judge the same forecast the
            // weather page shows, and resolving the name again can land on
            // another city of the same name.
            var location = trip.getDestinationLocation();
            return location != null
                    ? weatherService.getWeatherAt(trip.getDestination(), trip.getStartDate(),
                            trip.getEndDate(), location.latitude(), location.longitude())
                    : weatherService.getWeather(trip.getDestination(), trip.getStartDate(), trip.getEndDate());
        } catch (RuntimeException ex) {
            // UC-R1 E3. UC-W1 answers with a status rather than throwing, but a
            // review must not fail because the forecast did; if that contract
            // ever changes, this keeps the review working.
            log.warn("Weather lookup failed for trip {}; reviewing without it", trip.getId(), ex);
            return null;
        }
    }

    private List<LocalDate> datesWithoutForecast(ReviewFacts facts) {
        List<LocalDate> dates = new ArrayList<>();
        for (ReviewFacts.Day day : facts.days()) {
            if (!day.weather().available()) {
                dates.add(day.date());
            }
        }
        return List.copyOf(dates);
    }

    private List<Long> activitiesNotAssessed(ReviewFacts facts) {
        Map<Integer, Long> idsByPosition = new HashMap<>();
        for (ReviewFacts.Day day : facts.days()) {
            for (ReviewFacts.ScheduledActivity activity : day.activities()) {
                idsByPosition.put(activity.position(), activity.activityId());
            }
        }

        List<Long> ids = new ArrayList<>();
        for (Integer position : facts.positionsWithoutCoordinates()) {
            Long activityId = idsByPosition.get(position);
            if (activityId != null) {
                ids.add(activityId);
            }
        }
        return List.copyOf(ids);
    }

    private long factsDayCount(Trip trip, List<Activity> activities) {
        LocalDate first = trip.getStartDate();
        LocalDate last = trip.getEndDate();
        for (Activity activity : activities) {
            LocalDate date = activity.getActivityDate();
            if (date == null) {
                continue;
            }
            if (first == null || date.isBefore(first)) {
                first = date;
            }
            if (last == null || date.isAfter(last)) {
                last = date;
            }
        }
        if (first == null || last == null || last.isBefore(first)) {
            return 0L;
        }
        return java.time.temporal.ChronoUnit.DAYS.between(first, last) + 1L;
    }

    private String nullSafe(String value) {
        return value == null ? "" : value.trim();
    }

    private Trip requireMembership(Long tripId, Long userId) {
        Trip trip = tripRepository.findById(tripId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Trip not found"));
        if (!tripMemberRepository.existsByTripIdAndUserId(tripId, userId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "User is not a member of this trip");
        }
        return trip;
    }
}

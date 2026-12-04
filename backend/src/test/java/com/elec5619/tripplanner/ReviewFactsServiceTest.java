package com.elec5619.tripplanner;

import com.elec5619.tripplanner.dto.WeatherDayResponse;
import com.elec5619.tripplanner.dto.WeatherResponse;
import com.elec5619.tripplanner.dto.WeatherStatus;
import com.elec5619.tripplanner.model.Activity;
import com.elec5619.tripplanner.model.Trip;
import com.elec5619.tripplanner.service.ReviewFacts;
import com.elec5619.tripplanner.service.ReviewFactsService;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * These measurements are what a review is built on, so they are tested without
 * a model, a repository or a network anywhere near them.
 */
class ReviewFactsServiceTest {

    private static final LocalDate DAY_1 = LocalDate.of(2026, 12, 20);
    private static final LocalDate DAY_2 = LocalDate.of(2026, 12, 21);
    private static final LocalDate DAY_3 = LocalDate.of(2026, 12, 22);

    // Real coordinates, so the distances below are checkable against a map.
    private static final BigDecimal KIYOMIZU_LAT = new BigDecimal("34.9949");
    private static final BigDecimal KIYOMIZU_LON = new BigDecimal("135.7850");
    private static final BigDecimal KINKAKU_LAT = new BigDecimal("35.0394");
    private static final BigDecimal KINKAKU_LON = new BigDecimal("135.7292");

    private final ReviewFactsService service = new ReviewFactsService();

    private Trip trip(LocalDate start, LocalDate end) {
        Trip trip = new Trip();
        trip.setId(1L);
        trip.setDestination("Kyoto");
        trip.setStartDate(start);
        trip.setEndDate(end);
        return trip;
    }

    private Activity activity(long id, LocalDate date, String time, String name,
                              BigDecimal latitude, BigDecimal longitude) {
        Activity activity = new Activity();
        activity.setId(id);
        activity.setActivityDate(date);
        activity.setStartTime(time == null ? null : LocalTime.parse(time));
        activity.setName(name);
        activity.setActivityType("ATTRACTION");
        activity.setLocationName(name);
        activity.setLatitude(latitude);
        activity.setLongitude(longitude);
        return activity;
    }

    private WeatherResponse forecast(WeatherDayResponse... days) {
        return WeatherResponse.of("Kyoto", List.of(days));
    }

    @Test
    void distanceAndTimeBetweenConsecutiveActivitiesAreMeasured() {
        // The pair the model would otherwise be asked to estimate. Kiyomizu-dera
        // to Kinkaku-ji is a little over 7 km; a model asked directly will say
        // something plausible and wrong, which is why this is measured here.
        ReviewFacts facts = service.measure(
                trip(DAY_1, DAY_1),
                List.of(activity(1L, DAY_1, "09:00", "Kiyomizu-dera", KIYOMIZU_LAT, KIYOMIZU_LON),
                        activity(2L, DAY_1, "09:30", "Kinkaku-ji", KINKAKU_LAT, KINKAKU_LON)),
                null);

        ReviewFacts.ScheduledActivity first = facts.days().get(0).activities().get(0);
        assertEquals(7.0, first.legToNext().kilometres(), 0.5);
        assertEquals(30, first.legToNext().minutesApart());

        // The last activity of a day has nowhere to travel to.
        assertNull(facts.days().get(0).activities().get(1).legToNext());
    }

    @Test
    void aDayWithNothingScheduledIsStillReported() {
        // An empty day is one of the findings UC-R1 exists to surface, so the
        // day has to reach the prompt rather than being absent from it.
        ReviewFacts facts = service.measure(
                trip(DAY_1, DAY_3),
                List.of(activity(1L, DAY_1, "09:00", "Kiyomizu-dera", KIYOMIZU_LAT, KIYOMIZU_LON)),
                null);

        assertEquals(3, facts.days().size());
        assertFalse(facts.days().get(0).isEmpty());
        assertTrue(facts.days().get(1).isEmpty());
        assertTrue(facts.days().get(2).isEmpty());
    }

    @Test
    void anActivityScheduledOutsideTheTripDatesKeepsItsDay() {
        // Dropping the day would hide the activity, and an activity outside the
        // trip's own dates is exactly the sort of thing a review should catch.
        ReviewFacts facts = service.measure(
                trip(DAY_2, DAY_2),
                List.of(activity(1L, DAY_1, "09:00", "Kiyomizu-dera", KIYOMIZU_LAT, KIYOMIZU_LON)),
                null);

        assertEquals(2, facts.days().size());
        assertEquals(DAY_1, facts.days().get(0).date());
    }

    @Test
    void anActivityWithoutCoordinatesIsCalledOutRatherThanMeasuredAsZero() {
        // Zero would read as "these are in the same place", which is the
        // opposite of what an unlocated activity means.
        ReviewFacts facts = service.measure(
                trip(DAY_1, DAY_1),
                List.of(activity(1L, DAY_1, "09:00", "Kiyomizu-dera", KIYOMIZU_LAT, KIYOMIZU_LON),
                        activity(2L, DAY_1, "11:00", "Somewhere nobody geocoded", null, null)),
                null);

        assertNull(facts.days().get(0).activities().get(0).legToNext());
        assertEquals(List.of(2), facts.positionsWithoutCoordinates());
    }

    @Test
    void positionsAreAssignedInScheduleOrderAcrossTheWholeItinerary() {
        // The prompt numbers activities with these and the model answers with
        // them, so they must not depend on the order the repository returned.
        ReviewFacts facts = service.measure(
                trip(DAY_1, DAY_2),
                List.of(activity(7L, DAY_2, "09:00", "Later day", KINKAKU_LAT, KINKAKU_LON),
                        activity(3L, DAY_1, "14:00", "Afternoon", KINKAKU_LAT, KINKAKU_LON),
                        activity(5L, DAY_1, "09:00", "Morning", KIYOMIZU_LAT, KIYOMIZU_LON)),
                null);

        assertEquals(1, facts.days().get(0).activities().get(0).position());
        assertEquals(5L, facts.days().get(0).activities().get(0).activityId());
        assertEquals(2, facts.days().get(0).activities().get(1).position());
        assertEquals(3L, facts.days().get(0).activities().get(1).activityId());
        assertEquals(3, facts.days().get(1).activities().get(0).position());
        assertEquals(7L, facts.days().get(1).activities().get(0).activityId());
    }

    @Test
    void anActivityWithNoStartTimeHasNoMeasurableGap() {
        ReviewFacts facts = service.measure(
                trip(DAY_1, DAY_1),
                List.of(activity(1L, DAY_1, "09:00", "Kiyomizu-dera", KIYOMIZU_LAT, KIYOMIZU_LON),
                        activity(2L, DAY_1, null, "Kinkaku-ji", KINKAKU_LAT, KINKAKU_LON)),
                null);

        ReviewFacts.Leg leg = facts.days().get(0).activities().get(0).legToNext();
        assertEquals(7.0, leg.kilometres(), 0.5);
        assertNull(leg.minutesApart(), "a gap cannot be measured against a missing start time");
    }

    @Test
    void weatherIsAttachedPerDayAndMissingDaysAreMarkedUnavailable() {
        // AC-R5: the review proceeds, and the dates it could not assess for
        // weather are the ones the report has to name.
        ReviewFacts facts = service.measure(
                trip(DAY_1, DAY_2),
                List.of(activity(1L, DAY_1, "09:00", "Kiyomizu-dera", KIYOMIZU_LAT, KIYOMIZU_LON)),
                forecast(WeatherDayResponse.of(DAY_1.toString(), 8.0, 12.0, "Rain", "heavy rain", "10d"),
                        WeatherDayResponse.unavailable(DAY_2.toString())));

        ReviewFacts.Weather first = facts.days().get(0).weather();
        assertTrue(first.available());
        assertEquals("Rain", first.condition());
        assertEquals(12.0, first.maxTemp());

        assertFalse(facts.days().get(1).weather().available());
    }

    @Test
    void anUnavailableWeatherServiceLeavesEveryDayUnassessed() {
        // E3: the review still runs on distance and scheduling grounds.
        ReviewFacts facts = service.measure(
                trip(DAY_1, DAY_2),
                List.of(activity(1L, DAY_1, "09:00", "Kiyomizu-dera", KIYOMIZU_LAT, KIYOMIZU_LON)),
                WeatherResponse.unavailable(WeatherStatus.SERVICE_UNAVAILABLE, "Kyoto"));

        assertEquals(2, facts.days().size());
        assertTrue(facts.days().stream().noneMatch(day -> day.weather().available()));
        // Distance work is unaffected by the forecast failing.
        assertEquals(1, facts.days().get(0).activities().size());
    }

    @Test
    void anEmptyItineraryProducesNoDaysToReview() {
        // AC-R7 is enforced by the service above, but the facts should not
        // invent a review's worth of empty days to go with it.
        ReviewFacts facts = service.measure(trip(DAY_1, DAY_1), List.of(), null);

        assertEquals(1, facts.days().size());
        assertTrue(facts.days().get(0).isEmpty());
        assertTrue(facts.positionsWithoutCoordinates().isEmpty());
    }
}

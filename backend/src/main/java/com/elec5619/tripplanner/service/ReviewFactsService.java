package com.elec5619.tripplanner.service;

import com.elec5619.tripplanner.dto.WeatherDayResponse;
import com.elec5619.tripplanner.dto.WeatherResponse;
import com.elec5619.tripplanner.dto.WeatherStatus;
import com.elec5619.tripplanner.model.Activity;
import com.elec5619.tripplanner.model.Trip;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Measures an itinerary so that UC-R1's review is grounded in facts rather
 * than in what a model believes about geography (FR-R1, FR-R3).
 *
 * Deliberately has no dependencies beyond the data handed to it: no
 * repository, no clock, no network. That is what makes it testable on its own,
 * and the measurements are where the quality of a review actually comes from —
 * a model given the right numbers writes a useful report, and a model left to
 * invent them writes a confident and wrong one.
 */
@Service
public class ReviewFactsService {

    /**
     * Days in the trip's range are reported even when nothing is scheduled on
     * them, because an empty day is one of the findings UC-R1 exists to
     * surface. Capped so that a mistakenly long trip cannot produce a prompt
     * that will not fit; 60 days is far beyond anything this project plans
     * for, and a trip longer than that already has bigger problems than the
     * review can describe.
     */
    private static final int MAX_DAYS = 60;

    public ReviewFacts measure(Trip trip, List<Activity> activities, WeatherResponse weather) {
        List<Activity> ordered = new ArrayList<>(activities == null ? List.of() : activities);
        ordered.removeIf(activity -> activity == null || activity.getActivityDate() == null);
        ordered.sort(Comparator
                .comparing(Activity::getActivityDate)
                .thenComparing(Activity::getStartTime, Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparing(activity -> activity.getSortOrder() == null ? 0 : activity.getSortOrder())
                .thenComparing(Activity::getId, Comparator.nullsLast(Comparator.naturalOrder())));

        Map<LocalDate, WeatherDayResponse> forecast = forecastByDate(weather);

        // Positions are assigned over the whole itinerary in the order above,
        // so the number the model sees against an activity is stable and maps
        // back to exactly one activity id.
        Map<Long, Integer> positions = new HashMap<>();
        for (int index = 0; index < ordered.size(); index++) {
            positions.put(ordered.get(index).getId(), index + 1);
        }

        List<Integer> withoutCoordinates = new ArrayList<>();
        Map<LocalDate, List<Activity>> byDate = new HashMap<>();
        for (Activity activity : ordered) {
            byDate.computeIfAbsent(activity.getActivityDate(), date -> new ArrayList<>()).add(activity);
            if (!hasCoordinates(activity)) {
                withoutCoordinates.add(positions.get(activity.getId()));
            }
        }

        List<ReviewFacts.Day> days = new ArrayList<>();
        for (LocalDate date : datesToReport(trip, byDate.keySet())) {
            List<Activity> onDate = byDate.getOrDefault(date, List.of());
            days.add(new ReviewFacts.Day(date, describe(onDate, positions), weatherFor(forecast, date)));
        }

        return new ReviewFacts(List.copyOf(days), List.copyOf(withoutCoordinates));
    }

    /**
     * The trip's own range, extended to cover any activity scheduled outside
     * it. An activity on a date the trip does not cover is itself worth
     * reviewing, and dropping the day would hide it.
     */
    private List<LocalDate> datesToReport(Trip trip, Iterable<LocalDate> scheduled) {
        LocalDate first = trip == null ? null : trip.getStartDate();
        LocalDate last = trip == null ? null : trip.getEndDate();

        for (LocalDate date : scheduled) {
            if (first == null || date.isBefore(first)) {
                first = date;
            }
            if (last == null || date.isAfter(last)) {
                last = date;
            }
        }

        if (first == null || last == null || last.isBefore(first)) {
            return List.of();
        }

        List<LocalDate> dates = new ArrayList<>();
        for (LocalDate date = first; !date.isAfter(last) && dates.size() < MAX_DAYS; date = date.plusDays(1)) {
            dates.add(date);
        }
        return dates;
    }

    private List<ReviewFacts.ScheduledActivity> describe(List<Activity> onDate, Map<Long, Integer> positions) {
        List<ReviewFacts.ScheduledActivity> described = new ArrayList<>();

        for (int index = 0; index < onDate.size(); index++) {
            Activity activity = onDate.get(index);
            Activity next = index + 1 < onDate.size() ? onDate.get(index + 1) : null;

            described.add(new ReviewFacts.ScheduledActivity(
                    positions.get(activity.getId()),
                    activity.getId(),
                    activity.getName(),
                    activity.getActivityType(),
                    activity.getLocationName(),
                    activity.getStartTime() == null ? null : activity.getStartTime().toString().substring(0, 5),
                    hasCoordinates(activity),
                    legBetween(activity, next)));
        }

        return List.copyOf(described);
    }

    /**
     * Null when the distance cannot be measured, rather than zero. A zero
     * would read as "these are in the same place", which is the opposite of
     * what an unlocated activity means.
     */
    private ReviewFacts.Leg legBetween(Activity from, Activity to) {
        if (to == null || !hasCoordinates(from) || !hasCoordinates(to)) {
            return null;
        }

        double kilometres = Distances.kilometresBetween(
                from.getLatitude().doubleValue(), from.getLongitude().doubleValue(),
                to.getLatitude().doubleValue(), to.getLongitude().doubleValue());

        return new ReviewFacts.Leg(round(kilometres), minutesBetween(from.getStartTime(), to.getStartTime()));
    }

    private Integer minutesBetween(LocalTime from, LocalTime to) {
        if (from == null || to == null) {
            return null;
        }
        return (int) ChronoUnit.MINUTES.between(from, to);
    }

    private double round(double kilometres) {
        return Math.round(kilometres * 10.0) / 10.0;
    }

    private boolean hasCoordinates(Activity activity) {
        return activity.getLatitude() != null && activity.getLongitude() != null;
    }

    private Map<LocalDate, WeatherDayResponse> forecastByDate(WeatherResponse weather) {
        Map<LocalDate, WeatherDayResponse> byDate = new HashMap<>();
        if (weather == null || weather.getStatus() != WeatherStatus.OK || weather.getDays() == null) {
            return byDate;
        }
        for (WeatherDayResponse day : weather.getDays()) {
            if (day == null || day.getDate() == null) {
                continue;
            }
            try {
                byDate.put(LocalDate.parse(day.getDate()), day);
            } catch (RuntimeException ignored) {
                // A date the provider formatted unexpectedly is one day without
                // a forecast, which AC-R5 already covers. It is not a reason to
                // fail the whole review.
            }
        }
        return byDate;
    }

    private ReviewFacts.Weather weatherFor(Map<LocalDate, WeatherDayResponse> forecast, LocalDate date) {
        WeatherDayResponse day = forecast.get(date);
        if (day == null || !day.isAvailable()) {
            return ReviewFacts.Weather.unavailable();
        }
        return new ReviewFacts.Weather(true, day.getMinTemp(), day.getMaxTemp(),
                day.getCondition(), day.getDescription());
    }
}

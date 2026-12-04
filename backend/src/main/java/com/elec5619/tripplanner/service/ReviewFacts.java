package com.elec5619.tripplanner.service;

import java.time.LocalDate;
import java.util.List;

/**
 * Everything about an itinerary that can be established by calculation rather
 * than judgement (FR-R1).
 *
 * The split this record embodies is the point of it. A model asked how far
 * Kiyomizu-dera is from Kinkaku-ji will answer with a number, and the number
 * will be wrong — the same failure that made UC-D1 take coordinates from the
 * retrieved place rather than from the answer. So distances, gaps, day loads
 * and empty days are measured here and handed over as fact, and the model is
 * left with what actually needs judgement: whether a measured gap is a problem
 * for these particular places, whether an activity is outdoors, and what a
 * forecast means for it.
 *
 * Positions are 1-based indices into the activity list the facts were built
 * from. The prompt numbers activities with them and the model answers with
 * them, so a finding can be mapped back to a real activity id and cannot refer
 * to an activity that does not exist.
 */
public record ReviewFacts(

        List<Day> days,

        /**
         * Activities with no coordinates, which no distance can be measured
         * against. Reported for the same reason AC-R5 reports dates with no
         * forecast: a gap in what was assessed should be visible rather than
         * silently absent.
         */
        List<Integer> positionsWithoutCoordinates
) {

    /** One day of the trip, including days with nothing scheduled. */
    public record Day(
            LocalDate date,
            List<ScheduledActivity> activities,
            Weather weather
    ) {
        public boolean isEmpty() {
            return activities.isEmpty();
        }
    }

    /**
     * @param position        1-based index used to refer to this activity in
     *                        the prompt and in the model's answer
     * @param legToNext       travel to the next activity of the same day, or
     *                        null for the last activity of a day and for any
     *                        activity whose distance cannot be measured
     */
    public record ScheduledActivity(
            int position,
            Long activityId,
            String name,
            String activityType,
            String locationName,
            String startTime,
            boolean hasCoordinates,
            Leg legToNext
    ) {}

    /**
     * The measured gap between two consecutive activities on a day.
     *
     * @param kilometres    straight-line distance, which understates real
     *                      travel; the prompt says so, because a model told
     *                      only "8.2 km" would judge against a walking pace
     * @param minutesApart  difference between the two start times, or null
     *                      when either activity has no start time
     */
    public record Leg(double kilometres, Integer minutesApart) {}

    /**
     * @param available false when this date is outside the forecast window or
     *                  the Weather Service could not be reached (AC-R5, E3)
     */
    public record Weather(
            boolean available,
            Double minTemp,
            Double maxTemp,
            String condition,
            String description
    ) {
        public static Weather unavailable() {
            return new Weather(false, null, null, null, null);
        }
    }
}

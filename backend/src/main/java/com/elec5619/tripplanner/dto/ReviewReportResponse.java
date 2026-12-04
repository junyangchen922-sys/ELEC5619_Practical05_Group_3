package com.elec5619.tripplanner.dto;

import java.time.LocalDate;
import java.util.List;

/**
 * The report UC-R1 presents. Nothing here is stored: a review reads the
 * itinerary and says what it found, and AC-R2 is satisfied by there being no
 * write path at all rather than by a rule that one is not taken.
 *
 * @param itineraryVersion  the state of the itinerary this review was produced
 *                          against: the same marker UC-D1 uses, so a report
 *                          and a draft proposal of the same itinerary carry
 *                          the same value. Not required by any acceptance
 *                          criterion, and <em>our own client does not read
 *                          it</em>. The review panel computes its own marker
 *                          from the activity ids and versions it already has
 *                          and compares that, because reproducing a SHA-256
 *                          in JavaScript would mean two implementations of
 *                          one marker that have to agree forever — the
 *                          reasoning is in {@code review/reviewReport.js} and
 *                          it is the right one. What this field is for is a
 *                          reader that is not that panel: a report is about
 *                          one state of a shared itinerary, and without this
 *                          a report kept, logged or fetched by another client
 *                          has nothing saying which state. It is descriptive
 *                          here, unlike in UC-D1, where the same value is
 *                          sent back on accept and decides FR-D10's conflict
 *                          check.
 * @param weatherAssessed   false when the Weather Service could not be reached
 *                          at all (E3). The review still ran on distance and
 *                          scheduling grounds.
 * @param datesWithoutForecast dates the forecast did not cover (A2, AC-R5).
 *                          Empty when weatherAssessed is false, because then
 *                          the report says so once rather than listing every
 *                          date of the trip.
 * @param activitiesNotAssessed activities with no coordinates, which no
 *                          distance could be measured against. The counterpart
 *                          of datesWithoutForecast: AC-R5 makes a gap in what
 *                          was assessed something the report states, and the
 *                          same reasoning applies to location.
 */
public record ReviewReportResponse(
        ReviewOutcome outcome,
        String itineraryVersion,
        List<ReviewFinding> findings,
        boolean weatherAssessed,
        List<LocalDate> datesWithoutForecast,
        List<Long> activitiesNotAssessed
) {

    public static ReviewReportResponse nothingToReview(String itineraryVersion) {
        return new ReviewReportResponse(ReviewOutcome.NOTHING_TO_REVIEW, itineraryVersion,
                List.of(), false, List.of(), List.of());
    }
}

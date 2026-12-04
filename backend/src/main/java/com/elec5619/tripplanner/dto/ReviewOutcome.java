package com.elec5619.tripplanner.dto;

/**
 * What a review concluded (UC-R1).
 *
 * Carried explicitly rather than inferred from an empty finding list, because
 * AC-R4 makes "the itinerary appears sound" and "here is an empty report" two
 * different things to the member, and a client deciding between them from
 * list.length would be deciding something the API should have said.
 */
public enum ReviewOutcome {

    /** Problems were identified. */
    FINDINGS,

    /** The review ran and found nothing wrong (AC-R4, A1). */
    SOUND,

    /** The itinerary has no activities, so no request was made (AC-R7, E4). */
    NOTHING_TO_REVIEW
}

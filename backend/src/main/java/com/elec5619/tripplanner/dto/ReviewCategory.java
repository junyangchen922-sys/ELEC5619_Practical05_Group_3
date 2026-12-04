package com.elec5619.tripplanner.dto;

/**
 * The kind of problem a finding describes (FR-R1).
 *
 * A closed set rather than free text, so that the client can group and style
 * findings without reading the wording, and so that a model cannot invent a
 * category the interface has no way to present.
 */
public enum ReviewCategory {

    /** Not enough time to get from one activity to the next. */
    TRAVEL_TIME,

    /** More scheduled in a day than the day can hold. */
    OVERLOADED_DAY,

    /** A day of the trip with nothing scheduled. */
    EMPTY_DAY,

    /** An activity scheduled against an unfavourable forecast (AC-R3). */
    WEATHER
}

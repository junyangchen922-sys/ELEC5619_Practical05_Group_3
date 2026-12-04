package com.elec5619.tripplanner.dto;

/**
 * Outcome of a weather lookup.
 *
 * Weather is supplementary to the itinerary, so an unavailable forecast is an
 * ordinary result rather than a failed request (AC-W5). All four values are
 * returned with HTTP 200 and success = true; the client decides what to render
 * from this field.
 */
public enum WeatherStatus {

    /** Forecast data was retrieved. Individual days may still be unavailable. */
    OK,

    /** The trip has no destination recorded, so no request was made (AC-W4). */
    DESTINATION_NOT_SET,

    /** The destination could not be resolved to a location (AC-W6). */
    DESTINATION_UNRESOLVED,

    /** The Weather Service could not be reached or returned an error (AC-W5). */
    SERVICE_UNAVAILABLE
}

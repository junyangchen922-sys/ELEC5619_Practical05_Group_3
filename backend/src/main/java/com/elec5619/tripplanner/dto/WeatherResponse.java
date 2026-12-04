package com.elec5619.tripplanner.dto;

import java.util.Collections;
import java.util.List;

/**
 * Weather for a trip, mapped to its itinerary days.
 *
 * The days list covers every date in the trip's range when status is OK, so the
 * client can render one entry per itinerary day without gaps. For every other
 * status the list is empty and the status alone tells the client what to show.
 */
public class WeatherResponse {

    private WeatherStatus status;
    private String destination;
    private List<WeatherDayResponse> days;

    public static WeatherResponse of(String destination, List<WeatherDayResponse> days) {
        WeatherResponse response = new WeatherResponse();
        response.status = WeatherStatus.OK;
        response.destination = destination;
        response.days = days;
        return response;
    }

    public static WeatherResponse unavailable(WeatherStatus status, String destination) {
        WeatherResponse response = new WeatherResponse();
        response.status = status;
        response.destination = destination;
        response.days = Collections.emptyList();
        return response;
    }

    public WeatherStatus getStatus() {
        return status;
    }

    public String getDestination() {
        return destination;
    }

    public List<WeatherDayResponse> getDays() {
        return days;
    }
}

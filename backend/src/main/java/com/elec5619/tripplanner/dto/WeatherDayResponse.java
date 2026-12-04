package com.elec5619.tripplanner.dto;

/**
 * Weather for one day of the itinerary.
 *
 * Days beyond the provider's forecast window are still returned, with available
 * set to false and the remaining fields null, so the client can show an explicit
 * no-forecast state against that day (AC-W2).
 */
public class WeatherDayResponse {

    private String date;
    private boolean available;
    private Double minTemp;
    private Double maxTemp;
    private String condition;
    private String description;
    private String icon;

    public static WeatherDayResponse unavailable(String date) {
        WeatherDayResponse day = new WeatherDayResponse();
        day.date = date;
        day.available = false;
        return day;
    }

    public static WeatherDayResponse of(String date, double minTemp, double maxTemp,
                                        String condition, String description, String icon) {
        WeatherDayResponse day = new WeatherDayResponse();
        day.date = date;
        day.available = true;
        day.minTemp = minTemp;
        day.maxTemp = maxTemp;
        day.condition = condition;
        day.description = description;
        day.icon = icon;
        return day;
    }

    public String getDate() {
        return date;
    }

    public boolean isAvailable() {
        return available;
    }

    public Double getMinTemp() {
        return minTemp;
    }

    public Double getMaxTemp() {
        return maxTemp;
    }

    public String getCondition() {
        return condition;
    }

    public String getDescription() {
        return description;
    }

    public String getIcon() {
        return icon;
    }
}

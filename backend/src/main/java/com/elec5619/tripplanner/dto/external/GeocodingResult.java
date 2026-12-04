package com.elec5619.tripplanner.dto.external;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * One entry from the OpenWeatherMap geocoding response.
 *
 * The upstream payload also carries a large local_names block and other fields
 * we do not use; ignoreUnknown keeps this class limited to what Weather needs.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public class GeocodingResult {

    private String name;
    private Double lat;
    private Double lon;
    private String country;
    private String state;

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public Double getLat() {
        return lat;
    }

    public void setLat(Double lat) {
        this.lat = lat;
    }

    public Double getLon() {
        return lon;
    }

    public void setLon(Double lon) {
        this.lon = lon;
    }

    public String getCountry() {
        return country;
    }

    public void setCountry(String country) {
        this.country = country;
    }

    public String getState() {
        return state;
    }

    public void setState(String state) {
        this.state = state;
    }
}

package com.elec5619.tripplanner.dto.external;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.List;

/**
 * The OpenWeatherMap 5 day / 3 hour forecast response.
 *
 * Only the fields Weather aggregates are declared. Field names are fixed by the
 * upstream JSON; the class names are ours.
 *
 * Note that dt is a UTC epoch second and city.timezone is the destination's
 * offset in seconds. The two are combined to derive the local date, because the
 * upstream dt_txt is UTC and would put the day boundary in the wrong place.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public class ForecastResponse {

    private List<ForecastEntry> list;
    private CityInfo city;

    public List<ForecastEntry> getList() {
        return list;
    }

    public void setList(List<ForecastEntry> list) {
        this.list = list;
    }

    public CityInfo getCity() {
        return city;
    }

    public void setCity(CityInfo city) {
        this.city = city;
    }

    /** One three-hour forecast slot. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class ForecastEntry {

        private Long dt;
        private Temperature main;
        private List<Condition> weather;

        public Long getDt() {
            return dt;
        }

        public void setDt(Long dt) {
            this.dt = dt;
        }

        public Temperature getMain() {
            return main;
        }

        public void setMain(Temperature main) {
            this.main = main;
        }

        public List<Condition> getWeather() {
            return weather;
        }

        public void setWeather(List<Condition> weather) {
            this.weather = weather;
        }
    }

    /**
     * Temperature block of a slot.
     *
     * Only temp is declared. The upstream temp_min and temp_max describe the
     * three-hour window rather than the day, so daily extremes are derived from
     * temp across all of a day's slots instead.
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Temperature {

        private Double temp;

        public Double getTemp() {
            return temp;
        }

        public void setTemp(Double temp) {
            this.temp = temp;
        }
    }

    /** Weather condition of a slot. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Condition {

        private String main;
        private String description;
        private String icon;

        public String getMain() {
            return main;
        }

        public void setMain(String main) {
            this.main = main;
        }

        public String getDescription() {
            return description;
        }

        public void setDescription(String description) {
            this.description = description;
        }

        public String getIcon() {
            return icon;
        }

        public void setIcon(String icon) {
            this.icon = icon;
        }
    }

    /** Resolved city, including the offset used to derive local dates. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class CityInfo {

        private String name;
        private Integer timezone;

        public String getName() {
            return name;
        }

        public void setName(String name) {
            this.name = name;
        }

        public Integer getTimezone() {
            return timezone;
        }

        public void setTimezone(Integer timezone) {
            this.timezone = timezone;
        }
    }
}

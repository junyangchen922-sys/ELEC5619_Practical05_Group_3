package com.elec5619.tripplanner.service;

import com.elec5619.tripplanner.dto.WeatherDayResponse;
import com.elec5619.tripplanner.dto.WeatherResponse;
import com.elec5619.tripplanner.dto.WeatherStatus;
import com.elec5619.tripplanner.dto.external.ForecastResponse;
import com.elec5619.tripplanner.exception.ExternalServiceException;
import com.elec5619.tripplanner.model.Coordinates;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriComponentsBuilder;

import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.cache.annotation.Cacheable;
/**
 * Produces the weather shown alongside a trip's itinerary.
 *
 * The provider returns three-hourly slots for roughly five days. This service
 * aggregates them into one entry per itinerary day, and reports the four
 * outcomes the client needs to distinguish (see WeatherStatus).
 */
@Service
public class WeatherService {

    private static final Logger log = LoggerFactory.getLogger(WeatherService.class);

    private static final String SERVICE_NAME = "OpenWeatherMap Forecast";
    private static final String BASE_URL = "https://api.openweathermap.org/data/2.5/forecast";


    private com.elec5619.tripplanner.destination.DestinationIdentityService destinationIdentities;
    @org.springframework.beans.factory.annotation.Autowired
    public void setDestinationIdentities(com.elec5619.tripplanner.destination.DestinationIdentityService value) {
        destinationIdentities=value;
    }
    private final RestClient restClient;
    private final GeocodingService geocodingService;
    private final String apiKey;

    public WeatherService(RestClient externalServiceRestClient,
                          GeocodingService geocodingService,
                          @Value("${weather.api.key}") String apiKey) {
        this.restClient = externalServiceRestClient;
        this.geocodingService = geocodingService;
        this.apiKey = apiKey;
    }
    @Cacheable(value = "weather",
            key = "#destination + ':' + #startDate + ':' + #endDate",
            unless = "#result.status != T(com.elec5619.tripplanner.dto.WeatherStatus).OK")
    public WeatherResponse getWeather(String destination, LocalDate startDate, LocalDate endDate) {
        if (destination == null || destination.isBlank()) {
            return WeatherResponse.unavailable(WeatherStatus.DESTINATION_NOT_SET, destination);
        }

        try {
            Optional<Coordinates> resolved;
            if(destinationIdentities!=null) {
                try {
                    var location=destinationIdentities.legacy(destination);
                    resolved=Optional.of(new Coordinates(location.latitude(),location.longitude()));
                } catch(org.springframework.web.server.ResponseStatusException unresolved) {
                    return WeatherResponse.unavailable(WeatherStatus.DESTINATION_UNRESOLVED,destination);
                }
            } else resolved=geocodingService.resolve(destination);
            if (resolved.isEmpty()) {
                return WeatherResponse.unavailable(WeatherStatus.DESTINATION_UNRESOLVED, destination);
            }

            ForecastResponse forecast = fetchForecast(resolved.get());
            Map<LocalDate, WeatherDayResponse> byDate = aggregateByLocalDate(forecast);
            List<WeatherDayResponse> days = mapToTripDates(byDate, startDate, endDate);

            return WeatherResponse.of(destination, days);

        } catch (ExternalServiceException e) {
            log.warn("Weather unavailable for {}: {}", destination, e.getMessage());
            return WeatherResponse.unavailable(WeatherStatus.SERVICE_UNAVAILABLE, destination);
        }
    }

    @Cacheable(value="weather", key="'coords:' + #latitude + ':' + #longitude + ':' + #destination + ':' + #startDate + ':' + #endDate",
            unless="#result.status != T(com.elec5619.tripplanner.dto.WeatherStatus).OK")
    public WeatherResponse getWeatherAt(String destination, LocalDate startDate, LocalDate endDate,
                                        double latitude, double longitude) {
        try {
            ForecastResponse forecast=fetchForecast(new Coordinates(latitude,longitude));
            return WeatherResponse.of(destination,mapToTripDates(aggregateByLocalDate(forecast),startDate,endDate));
        } catch(ExternalServiceException e) {
            log.warn("Weather unavailable for {}: {}",destination,e.getMessage());
            return WeatherResponse.unavailable(WeatherStatus.SERVICE_UNAVAILABLE,destination);
        }
    }

    private ForecastResponse fetchForecast(Coordinates coordinates) {
        log.info("Requesting forecast for {},{}", coordinates.latitude(), coordinates.longitude());
        String uri = UriComponentsBuilder.fromUriString(BASE_URL)
                .queryParam("lat", coordinates.latitude())
                .queryParam("lon", coordinates.longitude())
                .queryParam("units", "metric")
                .queryParam("appid", apiKey)
                .toUriString();

        try {
            ForecastResponse response = restClient.get()
                    .uri(uri)
                    .retrieve()
                    .body(ForecastResponse.class);

            if (response == null || response.getList() == null || response.getCity() == null) {
                throw new ExternalServiceException(SERVICE_NAME,
                        "Forecast response was empty or malformed", null);
            }
            return response;

        } catch (ExternalServiceException e) {
            throw e;
        } catch (Exception e) {
            throw new ExternalServiceException(SERVICE_NAME, "Forecast request failed", e);
        }
    }

    /**
     * Groups three-hourly slots into days.
     *
     * The slot timestamp is a UTC epoch second, so it is shifted by the
     * destination's offset before the date is taken — using the provider's
     * dt_txt directly would place the day boundary in UTC and attribute early
     * local mornings to the previous day.
     *
     * Daily extremes come from each slot's temp rather than its temp_min and
     * temp_max, which describe the three-hour window rather than the day.
     *
     * Slots without a main block are skipped rather than dereferenced, so a
     * partially malformed payload costs those slots instead of failing the
     * request. A payload with no usable slot at all is an external-service
     * failure, and reaches the client as SERVICE_UNAVAILABLE like any other.
     */
    private Map<LocalDate, WeatherDayResponse> aggregateByLocalDate(ForecastResponse forecast) {
        ZoneOffset offset = offsetOf(forecast.getCity());

        Map<LocalDate, List<ForecastResponse.ForecastEntry>> grouped = new LinkedHashMap<>();
        for (ForecastResponse.ForecastEntry entry : forecast.getList()) {
            if (!isUsable(entry)) {
                continue;
            }
            LocalDate date = Instant.ofEpochSecond(entry.getDt())
                    .atOffset(offset)
                    .toLocalDate();
            grouped.computeIfAbsent(date, d -> new ArrayList<>()).add(entry);
        }

        if (grouped.isEmpty()) {
            throw new ExternalServiceException(SERVICE_NAME,
                    "Forecast response contained no usable slots", null);
        }

        Map<LocalDate, WeatherDayResponse> result = new LinkedHashMap<>();
        grouped.forEach((date, slots) -> result.put(date, summarise(date, slots, offset)));
        return result;
    }

    /**
     * The destination's offset, from the provider's city block.
     *
     * The field is required, and a value outside the range of a valid offset
     * makes every date in the payload meaningless rather than just one slot, so
     * both cases are an external-service failure rather than something to skip.
     */
    private ZoneOffset offsetOf(ForecastResponse.CityInfo city) {
        Integer timezone = city.getTimezone();
        if (timezone == null) {
            throw new ExternalServiceException(SERVICE_NAME,
                    "Forecast response carried no timezone for the destination", null);
        }
        try {
            return ZoneOffset.ofTotalSeconds(timezone);
        } catch (DateTimeException e) {
            throw new ExternalServiceException(SERVICE_NAME,
                    "Forecast response carried an invalid timezone offset", e);
        }
    }

    /**
     * Whether a slot carries the two fields a day summary is built from.
     *
     * The provider's numeric fields are modelled as wrappers rather than
     * primitives so that an absent dt or temp is null here instead of silently
     * becoming epoch zero or a reading of 0 degrees.
     */
    private boolean isUsable(ForecastResponse.ForecastEntry entry) {
        return entry != null
                && entry.getDt() != null
                && entry.getMain() != null
                && entry.getMain().getTemp() != null;
    }

    /**
     * Reduces one day's slots to a single entry.
     *
     * The condition shown is the one nearest local midday, so that the icon
     * reflects daytime rather than a night slot that happens to sort first.
     */
    private WeatherDayResponse summarise(LocalDate date,
                                         List<ForecastResponse.ForecastEntry> slots,
                                         ZoneOffset offset) {
        double min = slots.stream()
                .mapToDouble(s -> s.getMain().getTemp())
                .min()
                .orElseThrow();
        double max = slots.stream()
                .mapToDouble(s -> s.getMain().getTemp())
                .max()
                .orElseThrow();

        ForecastResponse.ForecastEntry midday = slots.stream()
                .min(Comparator.comparingLong(s -> distanceFromMidday(s, offset)))
                .orElseThrow();

        ForecastResponse.Condition condition = midday.getWeather() == null || midday.getWeather().isEmpty()
                ? null
                : midday.getWeather().get(0);

        return WeatherDayResponse.of(
                date.toString(),
                round(min),
                round(max),
                condition == null ? null : condition.getMain(),
                condition == null ? null : condition.getDescription(),
                condition == null ? null : condition.getIcon());
    }

    private long distanceFromMidday(ForecastResponse.ForecastEntry entry, ZoneOffset offset) {
        LocalTime localTime = Instant.ofEpochSecond(entry.getDt())
                .atOffset(offset)
                .toLocalTime();
        return Math.abs(localTime.toSecondOfDay() - LocalTime.NOON.toSecondOfDay());
    }

    /**
     * Produces one entry per trip date, in order.
     *
     * Dates the provider does not cover are returned as unavailable rather than
     * omitted, so the client renders an explicit no-forecast state against that
     * itinerary day.
     */
    private List<WeatherDayResponse> mapToTripDates(Map<LocalDate, WeatherDayResponse> byDate,
                                                    LocalDate startDate,
                                                    LocalDate endDate) {
        List<WeatherDayResponse> days = new ArrayList<>();
        for (LocalDate date = startDate; !date.isAfter(endDate); date = date.plusDays(1)) {
            WeatherDayResponse day = byDate.get(date);
            days.add(day != null ? day : WeatherDayResponse.unavailable(date.toString()));
        }
        return days;
    }

    private double round(double value) {
        return Math.round(value * 10) / 10.0;
    }
}

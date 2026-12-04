package com.elec5619.tripplanner;

import com.elec5619.tripplanner.service.GeocodingService;
import com.elec5619.tripplanner.service.WeatherService;
import com.elec5619.tripplanner.dto.WeatherDayResponse;
import com.elec5619.tripplanner.dto.WeatherResponse;
import com.elec5619.tripplanner.dto.WeatherStatus;
import com.elec5619.tripplanner.exception.ExternalServiceException;
import com.elec5619.tripplanner.model.Coordinates;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;
import static org.springframework.http.MediaType.APPLICATION_JSON;

/**
 * UC-W1 acceptance criteria, exercised against a stubbed provider.
 *
 * The provider is replaced by MockRestServiceServer rather than called, so these
 * tests are deterministic and cost no quota. The destination is resolved through
 * a stubbed GeocodingService for the same reason.
 *
 * AC-W3 is not covered here: caching is applied by a Spring proxy and cannot be
 * observed on a directly constructed instance. See WeatherCachingTest.
 */
class WeatherServiceTest {

    /** The offset the fixtures claim, matching Sydney's +10:00. */
    private static final ZoneOffset DESTINATION_OFFSET = ZoneOffset.ofHours(10);

    private static final Coordinates SYDNEY = new Coordinates(-33.87, 151.21);

    private MockRestServiceServer provider;
    private GeocodingService geocodingService;
    private WeatherService weatherService;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        provider = MockRestServiceServer.bindTo(builder).ignoreExpectOrder(true).build();

        geocodingService = mock(GeocodingService.class);
        when(geocodingService.resolve(any())).thenReturn(Optional.of(SYDNEY));

        weatherService = new WeatherService(builder.build(), geocodingService, "test-key");
    }

    @Test void storedCoordinatesBypassNameGeocoding() {
        LocalDate day=LocalDate.of(2026,9,5);
        provider.expect(requestTo(org.hamcrest.Matchers.containsString("lat=46.14&lon=-60.19")))
                .andRespond(withSuccess(forecast(slot(day,12,19.0,"Clear","clear sky","01d")), APPLICATION_JSON));
        assertThat(weatherService.getWeatherAt("Sydney, Nova Scotia, Canada",day,day,46.14,-60.19).getStatus())
                .isEqualTo(WeatherStatus.OK);
        verify(geocodingService,never()).resolve(any());
    }

    @Test
    @DisplayName("AC-W1: every itinerary day carries the forecast for that date")
    void mapsForecastOntoEachItineraryDay() {
        LocalDate day1 = LocalDate.of(2026, 9, 5);
        LocalDate day2 = day1.plusDays(1);

        respondWith(forecast(
                slot(day1, 9, 12.0, "Clear", "clear sky", "01d"),
                slot(day1, 12, 19.0, "Clear", "clear sky", "01d"),
                slot(day2, 12, 22.0, "Clouds", "broken clouds", "04d")
        ));

        WeatherResponse response = weatherService.getWeather("Sydney", day1, day2);

        assertThat(response.getStatus()).isEqualTo(WeatherStatus.OK);
        assertThat(response.getDestination()).isEqualTo("Sydney");
        assertThat(response.getDays())
                .extracting(WeatherDayResponse::getDate)
                .containsExactly("2026-09-05", "2026-09-06");
        assertThat(response.getDays())
                .allSatisfy(day -> assertThat(day.isAvailable()).isTrue());
    }

    @Test
    @DisplayName("AC-W2: dates the provider does not cover are present but unavailable")
    void marksDatesBeyondTheForecastWindowAsUnavailable() {
        LocalDate start = LocalDate.of(2026, 9, 5);
        LocalDate end = start.plusDays(3);

        respondWith(forecast(
                slot(start, 12, 19.0, "Clear", "clear sky", "01d")
        ));

        List<WeatherDayResponse> days =
                weatherService.getWeather("Sydney", start, end).getDays();

        assertThat(days).hasSize(4);
        assertThat(days.get(0).isAvailable()).isTrue();
        assertThat(days.subList(1, 4))
                .allSatisfy(day -> {
                    assertThat(day.isAvailable()).isFalse();
                    assertThat(day.getMinTemp()).isNull();
                    assertThat(day.getMaxTemp()).isNull();
                    assertThat(day.getCondition()).isNull();
                });
    }

    @Test
    @DisplayName("Daily extremes come from each slot's temp, not the slot's own window")
    void derivesDailyExtremesAcrossAllOfADaysSlots() {
        LocalDate date = LocalDate.of(2026, 9, 5);

        respondWith(forecast(
                slot(date, 3, 8.4, "Clear", "clear sky", "01n"),
                slot(date, 12, 21.7, "Clear", "clear sky", "01d"),
                slot(date, 21, 14.2, "Clear", "clear sky", "01n")
        ));

        WeatherDayResponse day =
                weatherService.getWeather("Sydney", date, date).getDays().get(0);

        assertThat(day.getMinTemp()).isEqualTo(8.4);
        assertThat(day.getMaxTemp()).isEqualTo(21.7);
    }

    @Test
    @DisplayName("Slots are grouped by the destination's local date, not by UTC")
    void groupsSlotsByLocalDate() {
        LocalDate date = LocalDate.of(2026, 9, 5);

        // 01:00 local on the 5th is 15:00 UTC on the 4th. Grouping by the
        // provider's UTC timestamp would file this slot under the previous day.
        respondWith(forecast(
                slot(date, 1, 11.0, "Clear", "clear sky", "01n"),
                slot(date, 12, 20.0, "Clear", "clear sky", "01d")
        ));

        WeatherResponse response = weatherService.getWeather("Sydney", date, date);

        assertThat(response.getDays()).hasSize(1);
        assertThat(response.getDays().get(0).getDate()).isEqualTo("2026-09-05");
        assertThat(response.getDays().get(0).getMinTemp()).isEqualTo(11.0);
    }

    @Test
    @DisplayName("The condition shown is the one nearest local midday")
    void reportsTheConditionNearestLocalMidday() {
        LocalDate date = LocalDate.of(2026, 9, 5);

        respondWith(forecast(
                slot(date, 0, 10.0, "Clouds", "overcast clouds", "04n"),
                slot(date, 12, 20.0, "Clear", "clear sky", "01d"),
                slot(date, 21, 15.0, "Rain", "light rain", "10n")
        ));

        WeatherDayResponse day =
                weatherService.getWeather("Sydney", date, date).getDays().get(0);

        assertThat(day.getCondition()).isEqualTo("Clear");
        assertThat(day.getIcon()).isEqualTo("01d");
    }

    @Test
    @DisplayName("AC-W4: a trip with no destination is reported without calling the provider")
    void reportsDestinationNotSetWithoutCallingOut() {
        LocalDate date = LocalDate.of(2026, 9, 5);

        WeatherResponse nullDestination = weatherService.getWeather(null, date, date);
        WeatherResponse blankDestination = weatherService.getWeather("   ", date, date);

        assertThat(nullDestination.getStatus()).isEqualTo(WeatherStatus.DESTINATION_NOT_SET);
        assertThat(nullDestination.getDays()).isEmpty();
        assertThat(blankDestination.getStatus()).isEqualTo(WeatherStatus.DESTINATION_NOT_SET);

        verify(geocodingService, never()).resolve(any());
        provider.verify();
    }

    @Test
    @DisplayName("AC-W6: a destination the provider cannot resolve is reported as such")
    void reportsUnresolvedDestination() {
        LocalDate date = LocalDate.of(2026, 9, 5);
        when(geocodingService.resolve("qwertyuiopasdfgh")).thenReturn(Optional.empty());

        WeatherResponse response =
                weatherService.getWeather("qwertyuiopasdfgh", date, date);

        assertThat(response.getStatus()).isEqualTo(WeatherStatus.DESTINATION_UNRESOLVED);
        assertThat(response.getDestination()).isEqualTo("qwertyuiopasdfgh");
        assertThat(response.getDays()).isEmpty();
        provider.verify();
    }

    @Test
    @DisplayName("AC-W5: a geocoding failure degrades rather than propagating")
    void degradesWhenGeocodingFails() {
        LocalDate date = LocalDate.of(2026, 9, 5);
        when(geocodingService.resolve("Sydney"))
                .thenThrow(new ExternalServiceException("Geocoding", "unreachable", null));

        WeatherResponse response = weatherService.getWeather("Sydney", date, date);

        assertThat(response.getStatus()).isEqualTo(WeatherStatus.SERVICE_UNAVAILABLE);
        assertThat(response.getDays()).isEmpty();
    }

    @Test
    @DisplayName("AC-W5: a forecast failure degrades rather than propagating")
    void degradesWhenTheForecastRequestFails() {
        LocalDate date = LocalDate.of(2026, 9, 5);

        provider.expect(requestTo(org.hamcrest.Matchers.startsWith(
                        "https://api.openweathermap.org/data/2.5/forecast")))
                .andRespond(withServerError());

        WeatherResponse response = weatherService.getWeather("Sydney", date, date);

        assertThat(response.getStatus()).isEqualTo(WeatherStatus.SERVICE_UNAVAILABLE);
        assertThat(response.getDestination()).isEqualTo("Sydney");
        assertThat(response.getDays()).isEmpty();
    }

    @Test
    @DisplayName("AC-W5: a malformed forecast payload degrades rather than propagating")
    void degradesWhenTheForecastPayloadIsUnusable() {
        LocalDate date = LocalDate.of(2026, 9, 5);

        respondWith("{}");

        WeatherResponse response = weatherService.getWeather("Sydney", date, date);

        assertThat(response.getStatus()).isEqualTo(WeatherStatus.SERVICE_UNAVAILABLE);
    }

    // ---------------------------------------------------------------- helpers

    private void respondWith(String body) {
        provider.expect(requestTo(org.hamcrest.Matchers.startsWith(
                        "https://api.openweathermap.org/data/2.5/forecast")))
                .andRespond(withSuccess(body, APPLICATION_JSON));
    }

    /**
     * A forecast payload declaring the destination's offset, so that the local
     * date the service derives can be asserted.
     */
    @Test
    void skipsSlotsWithoutATemperatureBlockRatherThanFailing() {
        LocalDate date = LocalDate.of(2026, 9, 5);

        respondWith(forecast(
                slotWithoutMain(date, 9),
                slot(date, 12, 20.0, "Clear", "clear sky", "01d")
        ));

        WeatherResponse response = weatherService.getWeather("Sydney", date, date);

        assertThat(response.getStatus()).isEqualTo(WeatherStatus.OK);
        assertThat(response.getDays()).hasSize(1);
        assertThat(response.getDays().get(0).isAvailable()).isTrue();
        assertThat(response.getDays().get(0).getMaxTemp()).isEqualTo(20.0);
    }

    @Test
    void degradesWhenNoSlotCarriesATemperatureBlock() {
        LocalDate date = LocalDate.of(2026, 9, 5);

        respondWith(forecast(
                slotWithoutMain(date, 9),
                slotWithoutMain(date, 12)
        ));

        WeatherResponse response = weatherService.getWeather("Sydney", date, date);

        assertThat(response.getStatus()).isEqualTo(WeatherStatus.SERVICE_UNAVAILABLE);
        assertThat(response.getDays()).isEmpty();
    }

    private static String slotWithoutMain(LocalDate localDate, int localHour) {
        long epochSecond = localDate.atTime(localHour, 0).toEpochSecond(DESTINATION_OFFSET);
        return """
                {
                  "dt": %d,
                  "weather": [{"main": "Clear", "description": "clear sky", "icon": "01d"}]
                }
                """.formatted(epochSecond);
    }

    @Test
    void degradesWhenTheDestinationTimezoneIsMissing() {
        LocalDate date = LocalDate.of(2026, 9, 5);

        respondWith(forecastWithCity(
                "{\"name\": \"Sydney\"}",
                slot(date, 12, 20.0, "Clear", "clear sky", "01d")));

        WeatherResponse response = weatherService.getWeather("Sydney", date, date);

        assertThat(response.getStatus()).isEqualTo(WeatherStatus.SERVICE_UNAVAILABLE);
        assertThat(response.getDays()).isEmpty();
    }

    @Test
    void degradesWhenTheDestinationTimezoneIsOutOfRange() {
        LocalDate date = LocalDate.of(2026, 9, 5);

        respondWith(forecastWithCity(
                "{\"name\": \"Sydney\", \"timezone\": 999999}",
                slot(date, 12, 20.0, "Clear", "clear sky", "01d")));

        WeatherResponse response = weatherService.getWeather("Sydney", date, date);

        assertThat(response.getStatus()).isEqualTo(WeatherStatus.SERVICE_UNAVAILABLE);
        assertThat(response.getDays()).isEmpty();
    }

    @Test
    void skipsSlotsWithoutATimestamp() {
        LocalDate date = LocalDate.of(2026, 9, 5);

        respondWith(forecast(
                """
                {"main": {"temp": 5.0}, "weather": [{"main": "Clear", "description": "clear sky", "icon": "01d"}]}
                """,
                slot(date, 12, 20.0, "Clear", "clear sky", "01d")));

        WeatherResponse response = weatherService.getWeather("Sydney", date, date);

        assertThat(response.getStatus()).isEqualTo(WeatherStatus.OK);
        assertThat(response.getDays()).hasSize(1);
        assertThat(response.getDays().get(0).getMinTemp()).isEqualTo(20.0);
    }

    @Test
    void skipsSlotsWhoseTemperatureBlockIsEmpty() {
        LocalDate date = LocalDate.of(2026, 9, 5);
        long nine = date.atTime(9, 0).toEpochSecond(DESTINATION_OFFSET);

        respondWith(forecast(
                """
                {"dt": %d, "main": {}, "weather": [{"main": "Clear", "description": "clear sky", "icon": "01d"}]}
                """.formatted(nine),
                slot(date, 12, 20.0, "Clear", "clear sky", "01d")));

        WeatherResponse response = weatherService.getWeather("Sydney", date, date);

        assertThat(response.getStatus()).isEqualTo(WeatherStatus.OK);
        assertThat(response.getDays()).hasSize(1);
        assertThat(response.getDays().get(0).getMinTemp()).isEqualTo(20.0);
    }

    private static String forecastWithCity(String cityJson, String... slots) {
        return """
                {
                  "city": %s,
                  "list": [%s]
                }
                """.formatted(cityJson, String.join(",", slots));
    }

    private static String forecast(String... slots) {
        return """
                {
                  "city": {"name": "Sydney", "timezone": %d},
                  "list": [%s]
                }
                """.formatted(
                DESTINATION_OFFSET.getTotalSeconds(),
                String.join(",", slots));
    }

    /** One three-hourly slot, given as a local date and hour at the destination. */
    private static String slot(LocalDate localDate, int localHour, double temp,
                               String condition, String description, String icon) {
        long epochSecond = localDate.atTime(localHour, 0).toEpochSecond(DESTINATION_OFFSET);
        return """
                {
                  "dt": %d,
                  "main": {"temp": %s, "temp_min": 0, "temp_max": 0},
                  "weather": [{"main": "%s", "description": "%s", "icon": "%s"}]
                }
                """.formatted(epochSecond, temp, condition, description, icon);
    }
}

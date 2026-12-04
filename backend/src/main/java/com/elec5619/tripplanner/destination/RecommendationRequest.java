package com.elec5619.tripplanner.destination;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** Budget is the whole group's AUD limit, not the amount per traveller. */
public record RecommendationRequest(String departure, @tools.jackson.databind.annotation.JsonDeserialize(using = TravellerCountDeserializer.class) Integer groupSize,
        LocalDate startDate, LocalDate endDate, BigDecimal budget,
        String country, String currency) {
    public RecommendationRequest validated() {
        require(departure != null && !departure.isBlank() && departure.strip().length() <= 120,
                "Enter a departure city (up to 120 characters).");
        require(groupSize != null && groupSize >= 1 && groupSize <= 100,
                "Choose 1 to 100 travellers.");
        require(startDate != null && endDate != null, "Start and end dates are required.");
        long days = ChronoUnit.DAYS.between(startDate, endDate) + 1;
        require(days >= 1 && days <= 14, "Choose a trip lasting 1 to 14 days.");
        require(budget != null && budget.signum() > 0 && budget.scale() <= 2
                && budget.compareTo(new BigDecimal("9999999999.99")) <= 0,
                "Enter a positive group budget with at most two decimal places.");
        require(country == null || country.strip().length() <= 80,
                "Keep the country filter under 80 characters.");
        require(country == null || country.isBlank() || DestinationCountries.countryCode(country) != null,
                "Enter a recognised country name or two-letter country code.");
        require("AUD".equals(currency), "Recommendations currently use AUD.");
        return new RecommendationRequest(departure.strip(), groupSize, startDate, endDate,
                budget, country == null || country.isBlank() ? null : country.strip(), currency);
    }
    private static void require(boolean condition, String message) {
        if (!condition) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }
}

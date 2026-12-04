package com.elec5619.tripplanner.destination;

import com.elec5619.tripplanner.dto.PlaceCandidate;
import com.elec5619.tripplanner.exception.ExternalServiceException;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriComponentsBuilder;
import tools.jackson.databind.JsonNode;
import java.util.*;

/** City verification only. Location data: Open-Meteo / GeoNames. */
@Service
public class CityFallbackService {
    private final RestClient client;
    private final String baseUrl;
    public CityFallbackService(@Qualifier("externalServiceRestClient") RestClient client,
            @Value("${destinations.geocoding.base-url:https://geocoding-api.open-meteo.com/v1/search}") String baseUrl) {
        this.client = client;
        this.baseUrl = baseUrl;
    }
    /** A supplied province/state disambiguates same-name cities; never silently take the first. */
    public List<PlaceCandidate> resolveDestination(String destination) {
        if (destination == null || destination.isBlank()) return List.of();
        String[] parts = destination.split(",");
        if (parts.length < 2 || parts.length > 3) return List.of();
        String country = DestinationCountries.countryCode(parts[parts.length - 1]);
        if (country == null) return List.of();
        String region = parts.length == 3 ? parts[1].trim() : null;
        if (region != null && region.isEmpty()) return List.of();
        List<PlaceCandidate> matches = region == null ? search(parts[0].trim(), country) : search(parts[0].trim(), country, region);
        if (matches.size() > 1) {
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.UNPROCESSABLE_ENTITY,
                    "Several cities match this destination. Specify City, State/Province, Country before generating a draft.");
        }
        if (region != null && matches.isEmpty()) {
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.UNPROCESSABLE_ENTITY,
                    "No city matched the stated province/state. Check the destination before generating a draft.");
        }
        return matches;
    }

    public List<PlaceCandidate> search(String city, String country) {
        return search(city, country, null);
    }

    private List<PlaceCandidate> search(String city, String country, String region) {
        try {
            var uri = UriComponentsBuilder.fromUriString(baseUrl).queryParam("name", city)
                    .queryParam("countryCode", country).queryParam("language", "en")
                    .queryParam("count", 10).build().encode().toUri();
            JsonNode root = client.get().uri(uri).header("User-Agent", "ELEC5619-TripPlanner/1.0")
                    .retrieve().body(JsonNode.class);
            if (root == null || !root.isObject() || root.path("error").asBoolean(false))
                throw new IllegalArgumentException("Invalid city response");
            JsonNode results = root.get("results");
            if (results == null) return List.of();
            if (!results.isArray()) throw new IllegalArgumentException("Invalid city results");
            List<PlaceCandidate> verified = new ArrayList<>();
            for (JsonNode row : results) {
                String code = row.path("country_code").asText("").toUpperCase(Locale.ROOT);
                String feature = row.path("feature_code").asText("");
                // Reject airports, hotels, administrative regions, historical/abandoned settlements.
                if (!Set.of("PPL", "PPLA", "PPLA2", "PPLA3", "PPLA4", "PPLA5", "PPLC", "PPLG").contains(feature)
                        || !country.equals(code) || !row.path("name").isTextual()
                        || !row.path("latitude").isNumber() || !row.path("longitude").isNumber()) continue;
                if (region != null && !region.equalsIgnoreCase(row.path("admin1").asText("").trim())) continue;
                var candidate = new PlaceCandidate(row.path("name").asText(), code,
                        row.path("latitude").doubleValue(), row.path("longitude").doubleValue());
                if (LlmDestinationRecommendationGateway.matches(candidate, city, country)) verified.add(candidate);
            }
            return List.copyOf(verified);
        } catch (Exception ex) {
            throw new ExternalServiceException("Open-Meteo Geocoding", "City verification unavailable", ex);
        }
    }
}

package com.elec5619.tripplanner.service;

import com.elec5619.tripplanner.dto.PlaceCandidate;
import com.elec5619.tripplanner.exception.ExternalServiceException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.util.UriComponentsBuilder;
import tools.jackson.databind.JsonNode;
import java.util.*;

/** Optional keyed POI provider; the key stays in the backend process. */
@Service
public class GeoapifyPlaceService {
    private static final Logger log = LoggerFactory.getLogger(GeoapifyPlaceService.class);
    private static final Set<String> ALLOWED = Set.of("tourism.sights", "tourism.attraction",
            "tourism.attraction.viewpoint", "leisure.park", "entertainment.museum",
            "entertainment.culture.gallery", "religion.place_of_worship", "catering.restaurant");
    private final RestClient client;
    private final String key;
    private final String baseUrl;
    public GeoapifyPlaceService(@Qualifier("placeSearchRestClient") RestClient client,
            @Value("${GEOAPIFY_API_KEY:}") String key,
            @Value("${map.geoapify.base-url:https://api.geoapify.com/v2/places}") String baseUrl) {
        this.client = client;
        this.key = key == null ? "" : key.trim();
        this.baseUrl = baseUrl;
    }
    public boolean enabled() { return !key.isBlank(); }

    @Cacheable(value = "places", key = "'geoapify:' + #latitude + ',' + #longitude + ':' + #categories")
    public List<PlaceCandidate> search(double latitude, double longitude, List<String> categories) {
        if (!enabled()) throw new ExternalServiceException("Geoapify", "Place API key is not configured", null);
        if (!valid(latitude, longitude) || categories.isEmpty() || !ALLOWED.containsAll(categories))
            throw new IllegalArgumentException("Invalid place search");
        try {
            var uri = UriComponentsBuilder.fromUriString(baseUrl)
                    .queryParam("categories", String.join(",", categories))
                    .queryParam("filter", "circle:" + longitude + "," + latitude + ",25000")
                    .queryParam("bias", "proximity:" + longitude + "," + latitude)
                    .queryParam("limit", 20).queryParam("lang", "en").queryParam("apiKey", key)
                    .build().encode().toUri();
            JsonNode root = client.get().uri(uri).retrieve().body(JsonNode.class);
            if (root == null || !root.path("features").isArray())
                throw new IllegalArgumentException("Invalid place response");
            Map<String, PlaceCandidate> found = new LinkedHashMap<>();
            for (JsonNode feature : root.path("features")) {
                JsonNode properties = feature.path("properties");
                String name = properties.path("name").asText("").trim();
                if (name.isEmpty() || !properties.path("lat").isNumber()
                        || !properties.path("lon").isNumber() || !properties.path("categories").isArray()) continue;
                boolean matches = false;
                for (JsonNode c : properties.path("categories")) {
                    String actual = c.asText("");
                    if (categories.stream().anyMatch(wanted -> actual.equals(wanted) || actual.startsWith(wanted + ".")))
                        matches = true;
                }
                double lat = properties.path("lat").doubleValue(), lon = properties.path("lon").doubleValue();
                if (!matches || !valid(lat, lon) || distance(latitude, longitude, lat, lon) > 25) continue;
                found.putIfAbsent(name.toLowerCase(Locale.ROOT), new PlaceCandidate(name,
                        properties.path("formatted").asText("Geoapify / OpenStreetMap"), lat, lon));
                if (found.size() == 20) break;
            }
            return List.copyOf(found.values());
        } catch (Exception ex) {
            String status = ex instanceof RestClientResponseException response
                    ? Integer.toString(response.getStatusCode().value()) : "none";
            log.warn("Geoapify lookup failed: upstreamStatus={}, causeType={}", status, ex.getClass().getSimpleName());
            // HTTP exceptions can include the API-key URL. Never propagate those messages or causes.
            throw new ExternalServiceException("Geoapify", "Could not retrieve place data", null);
        }
    }
    private static boolean valid(double lat, double lon) {
        return Double.isFinite(lat) && Double.isFinite(lon) && Math.abs(lat) <= 90 && Math.abs(lon) <= 180;
    }
    private static double distance(double a, double b, double c, double d) {
        double x = Math.pow(Math.sin(Math.toRadians(c-a)/2), 2)
                + Math.cos(Math.toRadians(a))*Math.cos(Math.toRadians(c))
                * Math.pow(Math.sin(Math.toRadians(d-b)/2), 2);
        return 12742 * Math.asin(Math.min(1, Math.sqrt(x)));
    }
}

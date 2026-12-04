package com.elec5619.tripplanner.service;

import com.elec5619.tripplanner.dto.PlaceCandidate;
import com.elec5619.tripplanner.exception.ExternalServiceException;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;
import java.util.*;

/** Shared real-POI lookup. All coordinates come from OpenStreetMap, never the model. */
@Service
public class OverpassPlaceService {
    private static final Set<String> ALLOWED = Set.of("tourism:attraction", "amenity:restaurant",
            "tourism:museum", "tourism:gallery", "tourism:viewpoint", "leisure:park",
            "amenity:place_of_worship");
    private final RestClient client;
    private final String baseUrl;
    public OverpassPlaceService(@Qualifier("overpassRestClient") RestClient client,
            @Value("${map.overpass.base-url:https://overpass-api.de/api/interpreter}") String baseUrl) {
        this.client = client;
        this.baseUrl = baseUrl;
    }

    @Cacheable(value = "places", key = "'overpass:' + #latitude + ',' + #longitude + ':' + #tags")
    public List<PlaceCandidate> search(double latitude, double longitude, List<String> tags) {
        if (!valid(latitude, longitude) || tags.isEmpty() || tags.size() > 5
                || !ALLOWED.containsAll(tags)) throw new IllegalArgumentException("Invalid POI query");
        // One request, at most 20 named results per category. Categories cannot inject query text.
        StringBuilder query = new StringBuilder("[out:json][timeout:20][maxsize:16777216];");
        for (String tag : new LinkedHashSet<>(tags)) {
            String[] pair = tag.split(":");
            query.append("nwr[\"name\"][\"").append(pair[0]).append("\"=\"").append(pair[1])
                    .append("\"](around:25000,").append(latitude).append(',').append(longitude)
                    .append(");out center 20;");
        }
        var form = new LinkedMultiValueMap<String, String>();
        form.add("data", query.toString());
        try {
            JsonNode root = client.post().uri(baseUrl).contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .header("User-Agent", "ELEC5619-TripPlanner/1.0").body(form)
                    .retrieve().body(JsonNode.class);
            // Overpass can return partial data with a runtime-error remark and HTTP 200.
            if (root == null || root.has("remark") || !root.path("elements").isArray())
                throw new IllegalArgumentException("Incomplete POI response");
            Map<String, PlaceCandidate> places = new LinkedHashMap<>();
            for (JsonNode row : root.path("elements")) {
                JsonNode properties = row.path("tags");
                boolean matched = tags.stream().anyMatch(tag -> {
                    String[] pair = tag.split(":");
                    return pair[1].equals(properties.path(pair[0]).asText(""));
                });
                String name = properties.path("name:en").asText(properties.path("name").asText("")).trim();
                JsonNode coords = "node".equals(row.path("type").asText()) ? row : row.path("center");
                if (!matched || name.isEmpty() || !coords.path("lat").isNumber()
                        || !coords.path("lon").isNumber()) continue;
                double lat = coords.path("lat").doubleValue(), lon = coords.path("lon").doubleValue();
                if (!valid(lat, lon) || distance(latitude, longitude, lat, lon) > 25) continue;
                places.putIfAbsent(name.toLowerCase(Locale.ROOT),
                        new PlaceCandidate(name, "OpenStreetMap", lat, lon));
                if (places.size() == 100) break;
            }
            return List.copyOf(places.values());
        } catch (Exception ex) {
            throw new ExternalServiceException("Overpass", "Could not retrieve backup place data", ex);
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

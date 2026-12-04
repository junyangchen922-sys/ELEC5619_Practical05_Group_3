package com.elec5619.tripplanner.service;

import com.elec5619.tripplanner.dto.PlaceCandidate;
import com.elec5619.tripplanner.dto.external.PhotonResponse;
import com.elec5619.tripplanner.exception.ExternalServiceException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@Service
public class PlaceSearchService {
    private static final String SERVICE_NAME = "Photon Place Search";
    private final RestClient restClient;
    private final String baseUrl;

    public PlaceSearchService(
            @org.springframework.beans.factory.annotation.Qualifier("placeSearchRestClient") RestClient externalServiceRestClient,
            @Value("${map.poi.base-url}") String baseUrl) {
        this.restClient = externalServiceRestClient;
        this.baseUrl = baseUrl;
    }

    @Cacheable(value = "places", key = "#query.trim().toLowerCase()")
    public List<PlaceCandidate> search(String query) {
        return fetch(query, null, null, null, 8);
    }

    @Cacheable(value = "places",
            key = "'nearby:' + #query.trim().toLowerCase() + '@' + #latitude + ',' + #longitude")
    public List<PlaceCandidate> searchNearby(String query, Double latitude, Double longitude) {
        if (latitude == null || longitude == null
                || !Double.isFinite(latitude) || !Double.isFinite(longitude)
                || Math.abs(latitude) > 90 || Math.abs(longitude) > 180) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "A valid latitude and longitude are required for nearby search");
        }
        List<PlaceCandidate> candidates = fetch(query, latitude, longitude, null, 20);
        String compactQuery = compactName(query);
        List<PlaceCandidate> nameMatches = candidates.stream()
                .filter(place -> compactName(place.name()).contains(compactQuery))
                .toList();
        // Photon includes similarly named streets. Keep them only when no named
        // place matches, then rank the remaining choices by actual distance.
        return (nameMatches.isEmpty() ? candidates : nameMatches).stream()
                .sorted(Comparator.comparingDouble(place -> Distances.kilometresBetween(
                        latitude, longitude, place.latitude(), place.longitude())))
                .limit(8).toList();
    }

    private static String compactName(String value) {
        return value.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]", "");
    }

    /**
     * The same search, biased towards a point and narrowed to a category.
     *
     * Without these, the provider matches on name alone: "Kyoto temples"
     * returns whatever happens to be called that, which in practice is a
     * boundary stone, while "temple" near Kyoto's coordinates tagged
     * amenity:place_of_worship returns Kiyomizu-dera and Ginkaku-ji. FR-M6
     * makes place resolution one shared capability serving both place search
     * and AI drafting, so drafting asks for what it needs here rather than
     * reaching the provider a second way.
     *
     * Kept as a separate cached method rather than having the single-argument
     * form delegate to it: an internal call would bypass the caching proxy and
     * quietly stop caching the search the map page depends on.
     *
     * @param latitude  bias centre, or null for an unbiased search
     * @param longitude bias centre, or null for an unbiased search
     * @param osmTag    an OSM key:value such as tourism:museum, or null for any
     */
    @Cacheable(value = "places",
            key = "#query.trim().toLowerCase() + '@' + #latitude + ',' + #longitude + '#' + #osmTag")
    public List<PlaceCandidate> search(String query, Double latitude, Double longitude,
                                       String osmTag) {
        return fetch(query, latitude, longitude, osmTag, 8);
    }

    private List<PlaceCandidate> fetch(String query, Double latitude, Double longitude,
                                       String osmTag, int limit) {
        String term = query == null ? "" : query.trim();
        if (term.length() < 2 || term.length() > 120) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Search term must contain 2 to 120 characters");
        }
        // Photon indexes names such as McDonald's without their apostrophe.
        String providerTerm = term.replaceAll("(?<=\\p{L})['’](?=\\p{L})", "");
        if (providerTerm.length() < 2) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Search term must contain 2 to 120 characters");
        }

        // Handed to RestClient as a URI, not a String: RestClient encodes a
        // String uri again, which turned the space in a multi-word search into
        // %2520 and made Photon return nothing for "Sydney Opera House".
        UriComponentsBuilder builder = UriComponentsBuilder.fromUriString(baseUrl)
                .queryParam("q", providerTerm)
                .queryParam("limit", limit)
                .queryParam("lang", "en");
        if (latitude != null && longitude != null) {
            builder.queryParam("lat", latitude).queryParam("lon", longitude);
        }
        if (osmTag != null && !osmTag.isBlank()) {
            builder.queryParam("osm_tag", osmTag);
        }
        URI uri = builder.build().encode().toUri();

        PhotonResponse response;
        try {
            response = restClient.get()
                    .uri(uri)
                    .header("User-Agent", "ELEC5619-TripPlanner/1.0")
                    .retrieve()
                    .body(PhotonResponse.class);
        } catch (Exception ex) {
            throw new ExternalServiceException(SERVICE_NAME,
                    "Place search request failed", ex);
        }

        if (response == null || response.features() == null) {
            throw new ExternalServiceException(SERVICE_NAME,
                    "Place search returned an invalid response", null);
        }

        List<PlaceCandidate> candidates = new ArrayList<>();
        for (PhotonResponse.Feature feature : response.features()) {
            if (feature == null || feature.properties() == null
                    || feature.geometry() == null
                    || feature.geometry().coordinates() == null
                    || feature.geometry().coordinates().size() < 2) {
                continue;
            }
            List<Double> coordinates = feature.geometry().coordinates();
            Double placeLongitude = coordinates.get(0);
            Double placeLatitude = coordinates.get(1);
            if (placeLatitude == null || placeLongitude == null
                    || !Double.isFinite(placeLatitude) || !Double.isFinite(placeLongitude)
                    || placeLatitude < -90 || placeLatitude > 90
                    || placeLongitude < -180 || placeLongitude > 180) {
                continue;
            }
            PhotonResponse.Properties properties = feature.properties();
            String name = properties.name();
            if (name == null || name.isBlank()) {
                name = Stream.of(properties.street(), properties.city())
                        .filter(value -> value != null && !value.isBlank())
                        .findFirst().orElse("Place");
            }
            String description = Stream.of(properties.street(), properties.city(),
                            properties.country())
                    .filter(value -> value != null && !value.isBlank())
                    .distinct().collect(Collectors.joining(", "));
            candidates.add(new PlaceCandidate(name, description, placeLatitude, placeLongitude));
        }

        if (!response.features().isEmpty() && candidates.isEmpty()) {
            throw new ExternalServiceException(SERVICE_NAME,
                    "Place search returned locations without coordinates", null);
        }
        return List.copyOf(candidates);
    }
}

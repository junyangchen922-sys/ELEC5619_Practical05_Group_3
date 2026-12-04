package com.elec5619.tripplanner.service;

import com.elec5619.tripplanner.dto.PlaceCandidate;
import com.elec5619.tripplanner.exception.ExternalServiceException;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriComponentsBuilder;
import tools.jackson.databind.JsonNode;
import java.text.Normalizer;
import java.util.*;

/** Named searches are evidence of existence, not popularity, opening hours or admission prices. */
@Service
public class DraftPlaceVerification {
    private final RestClient client;
    private final String key, geocodeUrl, routingUrl;
    public DraftPlaceVerification(@Qualifier("placeSearchRestClient") RestClient client,
            @Value("${GEOAPIFY_API_KEY:}") String key,
            @Value("${map.geoapify.geocode-url:https://api.geoapify.com/v1/geocode/search}") String geocodeUrl,
            @Value("${map.geoapify.routing-url:https://api.geoapify.com/v1/routing}") String routingUrl) {
        this.client = client; this.key = key == null ? "" : key.trim();
        this.geocodeUrl = geocodeUrl; this.routingUrl = routingUrl;
    }
    public boolean enabled() { return !key.isBlank(); }

    @Cacheable(value="places", key="'draft-named:' + #name + ':' + #alias + ':' + #destination + ':' + #country + ':' + #centre + ':' + #radiusKm")
    public Optional<PlaceCandidate> find(String name, String alias, String destination, String country,
                                       PlaceCandidate centre, int radiusKm) {
        try {
            var uri = UriComponentsBuilder.fromUriString(geocodeUrl)
                    .queryParam("text", name + ", " + destination)
                    .queryParam("filter", "circle:" + centre.longitude() + "," + centre.latitude() + "," + radiusKm * 1000)
                    .queryParam("limit", 5).queryParam("format", "json").queryParam("apiKey", key)
                    .build().encode().toUri();
            JsonNode root = client.get().uri(uri).retrieve().body(JsonNode.class);
            if (root == null || !root.path("results").isArray()) throw new IllegalArgumentException();
            for (JsonNode p : root.path("results")) {
                String actual = p.path("name").asText("").trim();
                if (actual.isEmpty()) actual = p.path("address_line1").asText("").trim();
                String type = p.path("result_type").asText("");
                if (Set.of("country", "state", "county", "city", "postcode").contains(type)) continue;
                if (!same(actual, name) && !same(actual, alias)) continue;
                if (country != null && !country.equalsIgnoreCase(p.path("country_code").asText(""))) continue;
                if (!p.path("lat").isNumber() || !p.path("lon").isNumber()) continue;
                double lat=p.path("lat").doubleValue(), lon=p.path("lon").doubleValue();
                if (!Double.isFinite(lat) || !Double.isFinite(lon) || Math.abs(lat)>90 || Math.abs(lon)>180) continue;
                PlaceCandidate found = new PlaceCandidate(actual, p.path("formatted").asText(destination), lat, lon);
                if (distance(centre,found) <= radiusKm) return Optional.of(found);
            }
            return Optional.empty();
        } catch (Exception ex) {
            // Never retain RestClient exceptions: their URI can contain apiKey.
            throw new ExternalServiceException("Geoapify", "Named place verification is temporarily unavailable", null);
        }
    }

    /** Estimated road time, in seconds, for each consecutive pair; coordinates remain provider-owned. */
    public List<Double> drivingSeconds(List<PlaceCandidate> stops) {
        if (stops.size()<2) return List.of();
        try {
            String waypoints = stops.stream().map(p -> p.latitude()+","+p.longitude())
                    .collect(java.util.stream.Collectors.joining("|"));
            var uri = UriComponentsBuilder.fromUriString(routingUrl)
                    .queryParam("waypoints", waypoints).queryParam("mode", "drive")
                    .queryParam("format", "json").queryParam("apiKey", key).build().encode().toUri();
            JsonNode root = client.get().uri(uri).retrieve().body(JsonNode.class);
            JsonNode legs = root == null ? null : root.path("results").path(0).path("legs");
            if (legs==null || !legs.isArray() || legs.size()!=stops.size()-1) throw new IllegalArgumentException();
            List<Double> times = new ArrayList<>();
            for (JsonNode leg:legs) {
                double time=leg.path("time").asDouble(-1);
                if (!Double.isFinite(time) || time<0) throw new IllegalArgumentException();
                times.add(time);
            }
            return List.copyOf(times);
        } catch (Exception ex) {
            throw new ExternalServiceException("Geoapify", "Regional driving times could not be verified; no activities were added", null);
        }
    }
    private static boolean same(String a,String b) { return !normalize(a).isEmpty() && normalize(a).equals(normalize(b)); }
    private static String normalize(String s) {
        return Normalizer.normalize(s==null?"":s,Normalizer.Form.NFKD)
                .replaceAll("\\p{M}","").replaceAll("[^\\p{L}\\p{N}]","").toLowerCase(Locale.ROOT);
    }
    private static double distance(PlaceCandidate a,PlaceCandidate b) {
        double x=Math.pow(Math.sin(Math.toRadians(b.latitude()-a.latitude())/2),2)
                +Math.cos(Math.toRadians(a.latitude()))*Math.cos(Math.toRadians(b.latitude()))
                *Math.pow(Math.sin(Math.toRadians(b.longitude()-a.longitude())/2),2);
        return 12742*Math.asin(Math.min(1,Math.sqrt(x)));
    }
}

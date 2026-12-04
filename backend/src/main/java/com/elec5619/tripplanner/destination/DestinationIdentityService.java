package com.elec5619.tripplanner.destination;

import com.elec5619.tripplanner.exception.ExternalServiceException;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.util.UriComponentsBuilder;
import tools.jackson.databind.JsonNode;
import java.text.Normalizer;
import java.util.*;

@Service
public class DestinationIdentityService {
    private final RestClient client;
    private final String baseUrl;
    public DestinationIdentityService(@Qualifier("externalServiceRestClient") RestClient client,
            @Value("${destinations.geocoding.base-url:https://geocoding-api.open-meteo.com/v1/search}") String baseUrl) {
        this.client=client; this.baseUrl=baseUrl;
    }
    @Cacheable(value="places", key="'city-identity:' + #query + ':' + #country")
    public List<DestinationLocation> search(String query, String country) {
        if(query==null || query.strip().length()<2 || query.length()>120)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Enter a city name of 2 to 120 characters.");
        if(country!=null && !Arrays.asList(Locale.getISOCountries()).contains(country))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Use a valid two-letter country code.");
        try {
            var builder=UriComponentsBuilder.fromUriString(baseUrl).queryParam("name",query.strip())
                    .queryParam("language","en").queryParam("count",10);
            if(country!=null) builder.queryParam("countryCode",country);
            JsonNode root=client.get().uri(builder.build().encode().toUri()).retrieve().body(JsonNode.class);
            if(root==null || !root.isObject() || root.path("error").asBoolean(false)) throw new IllegalArgumentException();
            JsonNode rows=root.get("results");
            if(rows==null) return List.of();
            if(!rows.isArray()) throw new IllegalArgumentException();
            Map<Long,DestinationLocation> found=new LinkedHashMap<>();
            for(JsonNode row:rows) {
                String code=row.path("country_code").asText("").toUpperCase(Locale.ROOT);
                if(!Set.of("PPL","PPLA","PPLA2","PPLA3","PPLA4","PPLA5","PPLC","PPLG")
                        .contains(row.path("feature_code").asText(""))
                        || !Arrays.asList(Locale.getISOCountries()).contains(code)
                        || (country!=null && !country.equals(code)) || !row.path("id").isIntegralNumber()
                        || row.path("id").longValue()<=0 || !row.path("latitude").isNumber()
                        || !row.path("longitude").isNumber()) continue;
                String name=row.path("name").asText("").strip(), region=row.path("admin1").asText("").strip();
                double lat=row.path("latitude").doubleValue(),lon=row.path("longitude").doubleValue();
                if(name.isEmpty() || name.length()>100 || region.length()>120 || !Double.isFinite(lat)
                        || !Double.isFinite(lon) || Math.abs(lat)>90 || Math.abs(lon)>180) continue;
                var location=new DestinationLocation(name,region,code,lat,lon,row.path("id").longValue());
                if(location.label().length()<=255) found.putIfAbsent(location.providerId(),location);
            }
            return List.copyOf(found.values());
        } catch(Exception e) {
            throw new ExternalServiceException("Open-Meteo Geocoding","City lookup unavailable",e);
        }
    }
    /** Re-read provider data at the write boundary; ignore client coordinates and region. */
    public DestinationLocation verify(DestinationLocation selected) {
        if(selected==null || selected.providerId()==null || selected.countryCode()==null)
            throw unresolved();
        try {
            return search(selected.name(),selected.countryCode()).stream()
                    .filter(p -> p.providerId().equals(selected.providerId())).findFirst().orElseThrow(DestinationIdentityService::unresolved);
        } catch(ExternalServiceException unavailable) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,"Destination lookup is temporarily unavailable. Please try again.");
        }
    }
    /** Model text is a search hint only. Ambiguity is never resolved by provider ordering. */
    public DestinationLocation unique(String city,String country,String region) {
        var found=search(city,country);
        var sameName=found.stream().filter(p -> nameKey(p.name()).equals(nameKey(city))).toList();
        var matches=sameName.stream()
                .filter(p -> region==null || region.isBlank()
                        || regionKey(p.region(),country).equals(regionKey(region,country))).toList();
        if(matches.size()!=1) {
            String reason=matches.size()>1 ? "AMBIGUOUS_CITY"
                    : sameName.isEmpty() ? "CITY_NOT_FOUND" : "REGION_MISMATCH";
            throw new ResolutionException(reason,correctionCandidates(found,city,country));
        }
        return matches.get(0);
    }
    /** Suggestions for a new model option, never a substitute for the failed identity. */
    private static List<DestinationLocation> correctionCandidates(List<DestinationLocation> found,
                                                                 String city,String country) {
        Map<CandidateIdentity,List<DestinationLocation>> groups=new LinkedHashMap<>();
        Map<CityName,Integer> nameCounts=new HashMap<>();
        for(var location:found) {
            if(country!=null && !country.equals(location.countryCode())) continue;
            var key=new CandidateIdentity(nameKey(location.name()),
                    regionKey(location.region(),location.countryCode()),location.countryCode());
            groups.computeIfAbsent(key,ignored -> new ArrayList<>()).add(location);
            nameCounts.merge(new CityName(key.name(),key.country()),1,Integer::sum);
        }
        String requestedName=nameKey(city);
        return groups.values().stream()
                // Two provider IDs sharing a label remain ambiguous even in correction feedback.
                .filter(group -> group.size()==1)
                .map(group -> group.get(0))
                // An empty region means no region filter in unique(), not "match an empty admin1".
                .filter(location -> !location.region().isBlank()
                        || nameCounts.get(new CityName(nameKey(location.name()),location.countryCode()))==1)
                .sorted(Comparator.comparingInt(location -> nameKey(location.name()).equals(requestedName) ? 0 : 1))
                .limit(5).toList();
    }
    private record CandidateIdentity(String name,String region,String country) {}
    private record CityName(String name,String country) {}

    /** Carries already-read provider alternatives to the recommendation's single correction pass. */
    public static final class ResolutionException extends ResponseStatusException {
        private final String resolutionReason;
        private final List<DestinationLocation> candidates;
        public ResolutionException(String reason,List<DestinationLocation> candidates) {
            super(HttpStatus.UNPROCESSABLE_ENTITY,UNRESOLVED_MESSAGE);
            this.resolutionReason=Objects.requireNonNull(reason);
            this.candidates=List.copyOf(candidates);
        }
        public String reason() { return resolutionReason; }
        public List<DestinationLocation> candidates() { return candidates; }
    }
    private static String nameKey(String value) {
        // The provider may use another apostrophe or a localized diacritic.
        // Keep word boundaries: a prefix or nearby place is not the same city.
        return Normalizer.normalize(value.strip(),Normalizer.Form.NFKD)
                .replaceAll("\\p{M}+", "")
                .replaceAll("['\u2018\u2019\u02bc]", "")
                .replaceAll("\\s+", " ")
                .toLowerCase(Locale.ROOT);
    }
    private static String regionKey(String value,String country) {
        String key=nameKey(value);
        // Open-Meteo returns "Beijing Municipality" / "Shanghai Municipality",
        // while model text commonly uses just the administrative area's name.
        // Only remove explicit CN administrative labels, never another region.
        if("CN".equals(country)) {
            key=key.replaceFirst("^(province|municipality) of ", "")
                    .replaceFirst(" (province|municipality)$", "");
        }
        return key;
    }
    public DestinationLocation legacy(String label) {
        String[] parts=label.split(",");
        if(parts.length<2 || parts.length>3) throw unresolved();
        String code=DestinationCountries.countryCode(parts[parts.length-1]);
        if(code==null) throw unresolved();
        return unique(parts[0].strip(),code,parts.length==3?parts[1].strip():null);
    }
    private static final String UNRESOLVED_MESSAGE=
            "Choose a specific city with its state/province and country from the destination search results.";
    private static ResponseStatusException unresolved() {
        return new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,UNRESOLVED_MESSAGE);
    }
}

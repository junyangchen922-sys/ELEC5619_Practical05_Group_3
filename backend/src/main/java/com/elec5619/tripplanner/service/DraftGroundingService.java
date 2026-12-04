package com.elec5619.tripplanner.service;

import com.elec5619.tripplanner.dto.PlaceCandidate;
import com.elec5619.tripplanner.destination.CityFallbackService;
import org.springframework.beans.factory.annotation.Autowired;
import com.elec5619.tripplanner.exception.ExternalServiceException;
import com.elec5619.tripplanner.model.Trip;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * FR-D2: retrieves the place data a draft is grounded in, before the LLM is
 * ever called.
 *
 * Photon remains the primary shared lookup. On failure, the shared city
 * resolver and Overpass POI service supply independently retrieved coordinates.
 * No city centre is ever presented as an attraction.
 *
 * What it asks for matters as much as where it asks. The provider matches on
 * name, so "Kyoto temples" returns whatever is called that -- measured once, a
 * boundary stone -- while the term "temple", biased to Kyoto's coordinates and
 * narrowed to amenity:place_of_worship, returns Kiyomizu-dera, Ginkaku-ji and
 * Nanzen-ji. A draft is only as good as the places it has to choose between,
 * and a model given administrative areas will propose a walk around a
 * prefecture.
 *
 * Two outcomes are deliberately different, drawing the same line
 * GeocodingService draws:
 *
 *   - the provider failed        -> ExternalServiceException. The caller must
 *                                   not call the LLM (FR-D8, UC-D1 E3).
 *   - the provider found nothing -> an empty list. An ordinary outcome for a
 *                                   destination that is not in the index.
 */
@Service
public class DraftGroundingService {

    private static final Logger log = LoggerFactory.getLogger(DraftGroundingService.class);

    private static final String SERVICE_NAME = "Place grounding";

    /** A search term paired with the OSM tag that makes it mean something. */
    private record Category(String term, String osmTag) {}

    private static final Category ATTRACTIONS = new Category("attraction", "tourism:attraction");
    private static final Category DINING = new Category("restaurant", "amenity:restaurant");
    private static final Category MUSEUMS = new Category("museum", "tourism:museum");

    private record InterestCategory(String keyword, Category category) {}

    /**
     * Read against the trip's stated interests, which FR-D1 names as part of
     * the context a draft works from. A member types prose, so the match is on
     * a keyword appearing anywhere in it.
     *
     * An ordered list rather than a map: iteration order decides which
     * categories survive the cap and in what order the prompt lists them, and
     * Map.of does not promise one. The same trip has to produce the same prompt
     * twice running for regeneration (UC-D1 A3) to mean anything.
     */
    private static final List<InterestCategory> INTEREST_CATEGORIES = List.of(
            new InterestCategory("templ", new Category("temple", "amenity:place_of_worship")),
            new InterestCategory("shrine", new Category("shrine", "amenity:place_of_worship")),
            new InterestCategory("church", new Category("church", "amenity:place_of_worship")),
            new InterestCategory("food", DINING),
            new InterestCategory("din", DINING),
            new InterestCategory("museum", MUSEUMS),
            new InterestCategory("art", new Category("gallery", "tourism:gallery")),
            new InterestCategory("park", new Category("park", "leisure:park")),
            new InterestCategory("garden", new Category("garden", "leisure:park")),
            new InterestCategory("view", new Category("viewpoint", "tourism:viewpoint")));

    /** Used when the trip records no interests, so a draft is still grounded. */
    private static final List<Category> DEFAULT_CATEGORIES =
            List.of(ATTRACTIONS, DINING, MUSEUMS);

    /**
     * At most five categories. After a primary failure, one bounded backup
     * batch replaces further sequential primary calls.
     */
    private static final int MAX_CATEGORIES = 5;

    /**
     * Candidates further than this from the destination centre are dropped.
     * Biasing a search towards a point moves the near results up; it does not
     * remove the far ones, and a category search for one city still answers
     * with places in another.
     *
     * 25 km rather than a day-trip radius. At 50 km a Kyoto draft put two
     * dinners in Nara, 36 km away: inside the range, and absurd for a trip
     * planned around walking. A destination's own sights sit well inside this
     * -- every temple in that draft was within 15 km of the centre -- and the
     * project put multi-city out of scope, so a place an hour's travel away is
     * a different trip rather than a generous suggestion.
     */
    private static final double RADIUS_KM = 25.0;

    /** Keeps the prompt built from this a bounded size. */
    private static final int MAX_CANDIDATES = 40;

    private com.elec5619.tripplanner.destination.DestinationIdentityService destinationIdentities;
    @Autowired
    public void setDestinationIdentities(com.elec5619.tripplanner.destination.DestinationIdentityService value) {
        destinationIdentities=value;
    }
    private final PlaceSearchService placeSearchService;
    private final CityFallbackService cityFallback;
    private final OverpassPlaceService poiFallback;
    private volatile long photonRetryAfter;
    private final GeoapifyPlaceService geoapify;

    @Autowired
    public DraftGroundingService(PlaceSearchService places, CityFallbackService cities,
                                 OverpassPlaceService pois, GeoapifyPlaceService geoapify) {
        this.placeSearchService = places;
        this.cityFallback = cities;
        this.poiFallback = pois;
        this.geoapify = geoapify;
    }

    public DraftGroundingService(PlaceSearchService places, CityFallbackService cities,
                                 OverpassPlaceService pois) {
        this(places, cities, pois, null);
    }

    public DraftGroundingService(PlaceSearchService placeSearchService) {
        this(placeSearchService, null, null);
    }

    /**
     * Returns the candidate places a draft for this trip should be grounded in.
     *
     * @throws ExternalServiceException when place data cannot be retrieved at
     *         all, which is the condition FR-D8 turns into a refusal to call
     *         the LLM.
     */
    public List<PlaceCandidate> retrievePlaces(Trip trip) {
        String destination = trip == null ? null : trip.getDestination();
        if (destination == null || destination.isBlank()) {
            return List.of();
        }
        String place = destination.trim();
        if (geoapify != null && geoapify.enabled()) return retrieveWithGeoapify(trip, place);

        // The destination query does double duty: it establishes the centre the
        // category searches are biased towards and filtered against, and its
        // failure is the signal that grounding is not possible at all.
        List<PlaceCandidate> centreMatches = knownCentre(trip);
        boolean skipPhoton = poiFallback != null && System.currentTimeMillis() < photonRetryAfter;
        ExternalServiceException primaryFailure = null;
        if (!skipPhoton && centreMatches.isEmpty()) {
            try {
                centreMatches = placeSearchService.search(place);
            } catch (ExternalServiceException ex) {
                primaryFailure = ex;
                skipPhoton = true;
                photonRetryAfter = System.currentTimeMillis() + 60_000;
            }
        }
        if (centreMatches.isEmpty() && cityFallback != null) {
            log.info("Draft grounding: stage=CITY_FALLBACK");
            centreMatches = cityFallback.resolveDestination(place);
        }
        if (centreMatches.isEmpty() && (primaryFailure != null || skipPhoton)) {
            throw new ExternalServiceException(SERVICE_NAME,
                    "Could not retrieve place data for the destination", primaryFailure);
        }
        if (centreMatches.isEmpty()) {
            log.info("No place data for destination '{}'; a draft cannot be grounded", place);
            return List.of();
        }
        // The centre anchors the searches but is not itself a candidate. It is
        // the city, the municipality or the prefecture, and a model handed one
        // of those will propose an afternoon spent walking around a prefecture
        // -- which is what it did before the categories below existed.
        PlaceCandidate centre = centreMatches.get(0);

        Map<String, PlaceCandidate> byName = new LinkedHashMap<>();
        List<Category> categories = categoriesFor(trip);
        int failures = 0;
        for (Category category : categories) {
            if (skipPhoton) break;
            try {
                collect(byName, placeSearchService.search(category.term(),
                        centre.latitude(), centre.longitude(), category.osmTag()), centre);
            } catch (ExternalServiceException ex) {
                // One category failing must not sink a draft the others can
                // still ground. Only a total failure reaches the caller, and
                // the destination query above has already succeeded by here.
                failures++;
                if (poiFallback != null) {
                    skipPhoton = true;
                    photonRetryAfter = System.currentTimeMillis() + 60_000;
                }
                log.warn("Place lookup for '{}' near {} failed: {}",
                        category.term(), place, ex.getMessage());
            }
        }
        if (poiFallback != null && (skipPhoton || byName.isEmpty())) {
            log.info("Draft grounding: stage=POI_FALLBACK");
            try {
                collect(byName, poiFallback.search(centre.latitude(), centre.longitude(),
                        categories.stream().map(Category::osmTag).distinct().toList()), centre);
            } catch (ExternalServiceException ex) {
                // Keep already verified primary candidates, but never invent replacements.
                if (byName.isEmpty()) throw ex;
                log.warn("Draft backup POIs unavailable; retaining verified primary places");
            }
        }
        if (byName.isEmpty() && (failures == categories.size() || skipPhoton)) {
            throw new ExternalServiceException(SERVICE_NAME,
                    "Could not retrieve any place data for this destination", null);
        }

        List<PlaceCandidate> candidates = new ArrayList<>(byName.values());
        // Sorted so that the same trip produces the same prompt twice running,
        // which keeps regeneration (UC-D1 A3) comparable and tests stable.
        candidates.sort(Comparator.comparing(PlaceCandidate::name, String.CASE_INSENSITIVE_ORDER));
        if (candidates.size() > MAX_CANDIDATES) {
            candidates = candidates.subList(0, MAX_CANDIDATES);
        }
        log.info("Draft grounding completed: candidates={}", candidates.size());
        return List.copyOf(candidates);
    }

    private List<PlaceCandidate> knownCentre(Trip trip) {
        var selected=trip.getDestinationLocation();
        if(selected!=null) return List.of(selected.candidate());
        if(destinationIdentities!=null) return List.of(destinationIdentities.legacy(trip.getDestination()).candidate());
        return List.of();
    }

    private List<PlaceCandidate> retrieveWithGeoapify(Trip trip, String destination) {
        log.info("Draft grounding: stage=CITY_FALLBACK provider=OPEN_METEO");
        List<PlaceCandidate> centres = knownCentre(trip);
        if(centres.isEmpty()) centres = cityFallback.resolveDestination(destination);
        // Non-country-qualified manual trip labels still use the original geocoder.
        if (centres.isEmpty()) centres = placeSearchService.search(destination);
        if (centres.isEmpty()) return List.of();
        PlaceCandidate centre = centres.get(0);
        LinkedHashSet<String> sightseeing = new LinkedHashSet<>();
        boolean dining = false;
        for (Category category : categoriesFor(trip)) {
            switch (category.osmTag()) {
                case "tourism:attraction" -> {
                    sightseeing.add("tourism.sights");
                    sightseeing.add("tourism.attraction");
                    sightseeing.add("leisure.park");
                }
                case "tourism:museum" -> sightseeing.add("entertainment.museum");
                case "tourism:gallery" -> sightseeing.add("entertainment.culture.gallery");
                case "tourism:viewpoint" -> sightseeing.add("tourism.attraction.viewpoint");
                case "leisure:park" -> sightseeing.add("leisure.park");
                case "amenity:place_of_worship" -> sightseeing.add("religion.place_of_worship");
                case "amenity:restaurant" -> dining = true;
                default -> { }
            }
        }
        log.info("Draft grounding: stage=GEOAPIFY_POIS");
        Map<String, PlaceCandidate> found = new LinkedHashMap<>();
        // Separate requests prevent nearby restaurants crowding every sight out of the result.
        collect(found, geoapify.search(centre.latitude(), centre.longitude(), List.copyOf(sightseeing)), centre);
        if (dining) {
            collect(found, geoapify.search(centre.latitude(), centre.longitude(), List.of("catering.restaurant")), centre);
        }
        List<PlaceCandidate> result = found.values().stream()
                .sorted(Comparator.comparing(PlaceCandidate::name, String.CASE_INSENSITIVE_ORDER))
                .limit(MAX_CANDIDATES).toList();
        log.info("Draft grounding completed: provider=GEOAPIFY candidates={}", result.size());
        return result;
    }

    /**
     * Attractions are always asked for, so that a draft has something general
     * to build a day around whatever else the member said they wanted.
     */
    private List<Category> categoriesFor(Trip trip) {
        String interests = trip.getInterests();
        if (interests == null || interests.isBlank()) {
            return DEFAULT_CATEGORIES;
        }
        String text = interests.toLowerCase(Locale.ROOT);

        LinkedHashSet<Category> categories = new LinkedHashSet<>();
        categories.add(ATTRACTIONS);
        for (InterestCategory entry : INTEREST_CATEGORIES) {
            if (text.contains(entry.keyword())) {
                categories.add(entry.category());
            }
            if (categories.size() == MAX_CATEGORIES) {
                break;
            }
        }
        // Interests that match nothing -- "nightlife", "shopping" -- still
        // leave attractions, and a general search is a better answer than an
        // unrecognised word sent to a provider that matches on name.
        return categories.size() == 1 ? DEFAULT_CATEGORIES : List.copyOf(categories);
    }

    private void collect(Map<String, PlaceCandidate> byName,
                         List<PlaceCandidate> found,
                         PlaceCandidate centre) {
        for (PlaceCandidate candidate : found) {
            if (distanceKm(centre, candidate) > RADIUS_KM) {
                continue;
            }
            // The same place surfaces under several categories; the first match
            // wins, which keeps ordering deterministic before the sort above.
            byName.putIfAbsent(candidate.name().trim().toLowerCase(Locale.ROOT), candidate);
        }
    }

    private double distanceKm(PlaceCandidate from, PlaceCandidate to) {
        return Distances.kilometresBetween(from.latitude(), from.longitude(),
                to.latitude(), to.longitude());
    }
}

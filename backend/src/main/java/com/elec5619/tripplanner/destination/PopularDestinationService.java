package com.elec5619.tripplanner.destination;

import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriComponentsBuilder;
import java.time.Instant;
import java.time.Clock;
import org.springframework.beans.factory.annotation.Autowired;
import java.util.*;

/** Ranks a declared city shortlist by seven complete common days of page views.
 * Provider failures never turn the curated list into a claimed ranking. */
@Service
public class PopularDestinationService {
    public record City(String name, String country, String theme) {}
    public record Destination(String name, String country, String theme, Long views,
                              String imageUrl, String imageCreditUrl, String articleUrl) {}
    public record Result(boolean ranked, boolean stale, String source, String fromDate,
                         String toDate, List<Destination> destinations) {}
    public record Thumbnail(String source) {}
    public record Page(String title, Map<String, Long> pageviews, Thumbnail thumbnail, String pageimage) {}
    public record Redirect(String from, String to) {}
    public record Query(List<Page> pages, List<Redirect> redirects) {
        public Query(List<Page> pages) { this(pages, List.of()); }
    }
    public record WikiResponse(Query query) {}
    // Keep this shortlist small: prop=pageviews paginates for larger batches.
    // Before expanding it, implement continuation; never rank a partial response.
    private static final List<City> CITIES = List.of(
        new City("Sydney", "Australia", "Harbour & coast"),
        new City("Melbourne", "Australia", "Culture & food"),
        new City("Kyoto", "Japan", "Culture & gardens"),
        new City("Singapore", "Singapore", "City & food"),
        new City("Lisbon", "Portugal", "Coast & culture"),
        new City("Paris", "France", "Art & neighbourhoods"));
    private final RestClient client;
    private final Clock clock;
    private final Object cacheLock = new Object();
    // All mutable cache state is guarded by cacheLock; HTTP never holds it.
    private Result cached;
    private Instant expires = Instant.EPOCH;
    private Instant lastSuccess = Instant.EPOCH;
    private boolean refreshing;

    @Autowired
    public PopularDestinationService(@org.springframework.beans.factory.annotation.Qualifier("destinationDiscoveryRestClient") RestClient externalServiceRestClient) {
        this(externalServiceRestClient, Clock.systemUTC());
    }
    PopularDestinationService(RestClient client, Clock clock) {
        this.client = client;
        this.clock = clock;
    }
    public Result get() {
        synchronized (cacheLock) {
            Instant now = clock.instant();
            if (cached != null && now.isBefore(expires)) return cached;
            // One caller refreshes; concurrent visitors get a labelled fallback
            // immediately, rather than queuing or starting duplicate requests.
            if (refreshing) return fallback(now);
            refreshing = true;
        }
        try {
            Result fresh = fetchRanking();
            synchronized (cacheLock) {
                Instant completed = clock.instant();
                cached = fresh;
                lastSuccess = completed;
                expires = completed.plusSeconds(10800);
                return cached;
            }
        } catch (RuntimeException ex) {
            synchronized (cacheLock) {
                Instant completed = clock.instant();
                cached = fallback(completed);
                expires = completed.plusSeconds(60);
                // A failure cache must not prolong a ranking beyond 24 hours.
                if (cached.ranked() && expires.isAfter(lastSuccess.plusSeconds(86400))) {
                    expires = lastSuccess.plusSeconds(86400);
                }
                return cached;
            }
        } finally {
            synchronized (cacheLock) { refreshing = false; }
        }
    }
    // Called only while cacheLock is held. Does not extend the last success age.
    private Result fallback(Instant now) {
        if (cached != null && cached.ranked() && now.isBefore(lastSuccess.plusSeconds(86400))) {
            return new Result(true, true, cached.source(), cached.fromDate(), cached.toDate(), cached.destinations());
        }
        return new Result(false, false, "Curated destinations", null, null,
                CITIES.stream().map(city -> destination(city, null, null)).toList());
    }
    private Result fetchRanking() {
        var uri = UriComponentsBuilder.fromUriString("https://en.wikipedia.org/w/api.php")
            .queryParam("action", "query").queryParam("format", "json").queryParam("formatversion", 2)
            .queryParam("redirects", 1)
            .queryParam("prop", "pageviews|pageimages").queryParam("pvipdays", 10)
            .queryParam("piprop", "thumbnail|name").queryParam("pilicense", "free")
            .queryParam("pithumbsize", 800)
            .queryParam("titles", String.join("|", CITIES.stream().map(City::name).toList()))
            .build().encode().toUri();
        WikiResponse response = client.get().uri(uri)
            .header("User-Agent", "ELEC5619-TripPlanner/1.0 (educational destination discovery)")
            .retrieve().body(WikiResponse.class);
        return rank(response);
    }
    static Result rank(WikiResponse response) {
        if (response == null || response.query() == null || response.query().pages() == null) throw new IllegalArgumentException("Missing pages");
        Map<String, Page> pages = new HashMap<>();
        response.query().pages().forEach(page -> { if (page != null) pages.put(page.title(), page); });
        // The provider returns canonical titles, which may differ from our labels.
        Map<String, String> redirects = new HashMap<>();
        if (response.query().redirects() != null) {
            for (Redirect redirect : response.query().redirects()) {
                if (redirect != null && redirect.from() != null && redirect.to() != null) {
                    redirects.put(redirect.from(), redirect.to());
                }
            }
        }
        for (City city : CITIES) {
            String title = city.name();
            Set<String> visited = new HashSet<>();
            while (redirects.containsKey(title) && visited.add(title)) {
                title = redirects.get(title);
            }
            Page resolved = pages.get(title);
            if (resolved != null) pages.put(city.name(), resolved);
        }
        TreeSet<String> common = null;
        for (City city : CITIES) {
            Page page = pages.get(city.name());
            if (page == null || page.pageviews() == null) throw new IllegalArgumentException("Incomplete shortlist");
            TreeSet<String> dates = new TreeSet<>();
            page.pageviews().forEach((date, views) -> { if (date.matches("\\d{4}-\\d{2}-\\d{2}") && views != null && views >= 0) dates.add(date); });
            if (common == null) common = dates; else common.retainAll(dates);
        }
        if (common == null || common.size() < 7) throw new IllegalArgumentException("Incomplete observation period");
        List<String> days = common.descendingSet().stream().limit(7).sorted().toList();
        List<Destination> result = CITIES.stream().map(city -> {
            Page page = pages.get(city.name());
            long sum = 0;
            for (String day : days) sum = Math.addExact(sum, page.pageviews().get(day));
            return destination(city, sum, page);
        }).sorted(Comparator.comparing(Destination::views).reversed().thenComparing(Destination::name)).toList();
        return new Result(true, false, "Wikipedia page views · selected cities", days.get(0), days.get(6), result);
    }
    private static Destination destination(City city, Long views, Page page) {
        String image = page != null && page.thumbnail() != null ? page.thumbnail().source() : null;
        if (image != null && !image.startsWith("https://upload.wikimedia.org/") && !image.startsWith("https://thumb.wikimedia.org/")) image = null;
        String credit = page != null && page.pageimage() != null ? "https://commons.wikimedia.org/wiki/File:" + encode(page.pageimage()) : null;
        if (credit == null) image = null;
        return new Destination(city.name(), city.country(), city.theme(), views, image, credit,
            "https://en.wikipedia.org/wiki/" + encode(city.name()));
    }
    private static String encode(String text) { return java.net.URLEncoder.encode(text, java.nio.charset.StandardCharsets.UTF_8).replace("+", "%20"); }
}

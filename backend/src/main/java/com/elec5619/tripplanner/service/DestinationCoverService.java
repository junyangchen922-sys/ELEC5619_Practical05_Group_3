package com.elec5619.tripplanner.service;

import com.elec5619.tripplanner.dto.TripResponse;
import com.elec5619.tripplanner.exception.TripAccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.util.UriComponentsBuilder;
import tools.jackson.databind.JsonNode;
import java.net.URI;
import java.net.http.HttpClient;
import java.time.Duration;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Set;

/** Bounded public Wikipedia lookup. No network request holds a database transaction. */
@Service
public class DestinationCoverService {
    private static final String USER_AGENT="ELEC5619-TripPlanner/1.0 (destination cover lookup)";
    private final TripService trips;
    private final RestClient client;
    private final com.elec5619.tripplanner.destination.DestinationIdentityService cities;
    @org.springframework.beans.factory.annotation.Autowired
    public DestinationCoverService(TripService trips, com.elec5619.tripplanner.destination.DestinationIdentityService cities) {
        this.trips=trips; this.cities=cities;
        var transport=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3))
            .followRedirects(HttpClient.Redirect.NEVER).build();
        var factory=new JdkClientHttpRequestFactory(transport); factory.setReadTimeout(Duration.ofSeconds(6));
        this.client=RestClient.builder().requestFactory(factory).build();
    }
    DestinationCoverService(TripService trips, com.elec5619.tripplanner.destination.DestinationIdentityService cities, RestClient client) {this.trips=trips;this.cities=cities;this.client=client;}
    public TripResponse prepare(Long tripId,Long userId) {
        TripResponse trip=trips.getTripForUser(tripId,userId);
        if(!trip.isOwner()) throw new TripAccessDeniedException("Only the trip owner can prepare its cover");
        return prepareMissing(trip,tripId,userId);
    }
    /** Members can repair missing data, but this path never replaces an existing cover. */
    public TripResponse ensure(Long tripId,Long userId) {
        return prepareMissing(trips.getTripForUser(tripId,userId),tripId,userId);
    }
    private TripResponse prepareMissing(TripResponse trip,Long tripId,Long userId) {
        if(trip.getHasCoverImage()) return trips.ensureCoverTheme(tripId,userId);
        // Capture persisted identity before enriching legacy destinations for lookup.
        var snapshot = DestinationCoverSnapshot.from(trip);
        try {
            if(trip.getDestinationLocation()==null && trip.getDestination().contains(",")) {
                trip.setDestinationLocation(cities.legacy(trip.getDestination()));
            }
            JsonNode page=findPage(trip);
            if(page==null) throw unavailable("No suitable destination photograph was found. Retry, or upload your own photo.");
            URI image=URI.create(page.path("thumbnail").path("source").asString());
            if(!allowedImage(image)) throw unavailable("The photo provider returned an unsupported image source.");
            String filename=page.path("pageimage").asString();
            if(filename.isBlank()) throw unavailable("The photograph has no source information. Please retry.");
            // Attribution must accompany a downloaded image; fail if licence data cannot be obtained.
            var creditUri=UriComponentsBuilder.fromUriString("https://commons.wikimedia.org/w/api.php")
                .queryParam("action","query").queryParam("format","json").queryParam("formatversion",2)
                .queryParam("prop","imageinfo").queryParam("iiprop","extmetadata")
                .queryParam("titles","File:"+filename).build().encode().toUri();
            JsonNode creditData=get(creditUri),meta=null;
            for(JsonNode p:creditData.path("query").path("pages")) {
                if(p.path("imageinfo").isArray() && !p.path("imageinfo").isEmpty()) meta=p.path("imageinfo").get(0).path("extmetadata");
            }
            if(meta==null || meta.path("LicenseShortName").path("value").asString().isBlank())
                throw unavailable("The photo licence could not be confirmed. Please retry or upload a photo.");
            String credit=plain(meta.path("Artist").path("value").asString())+" · "+plain(meta.path("LicenseShortName").path("value").asString());
            byte[] bytes=client.get().uri(image).header("User-Agent",USER_AGENT).exchange((request,response)-> {
                if(!response.getStatusCode().is2xxSuccessful()) throw unavailable("The destination photo could not be downloaded. Please retry.");
                byte[] body=response.getBody().readNBytes(2*1024*1024+1);
                if(body.length>2*1024*1024) throw unavailable("The destination photograph is too large. Please upload a smaller photo.");
                return body;
            });
            return trips.saveGeneratedCover(tripId,userId,snapshot,bytes,
                "https://commons.wikimedia.org/wiki/File:"+URLEncoder.encode(filename,StandardCharsets.UTF_8).replace("+","%20"),credit);
        } catch(ResponseStatusException ex) { throw ex; }
        catch(Exception ex) { throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,
            "The photo service is currently unavailable. Your trip is saved; retry the cover without creating another trip.",ex); }
    }
    private JsonNode findPage(TripResponse trip) {
        var location=trip.getDestinationLocation();
        String title=location==null?trip.getDestination():location.name();
        var query=base().queryParam("titles",title).build().encode().toUri();
        JsonNode candidate=choose(get(query),trip);
        if(candidate!=null) return candidate;
        if(location==null) return null; // Never guess a similarly named destination.
        URI nearby=base().queryParam("generator","geosearch").queryParam("ggscoord",location.latitude()+"|"+location.longitude())
            .queryParam("ggsradius",10000).queryParam("ggslimit",10).queryParam("ggsnamespace",0).build().encode().toUri();
        return choose(get(nearby),trip);
    }
    private UriComponentsBuilder base() {
        return UriComponentsBuilder.fromUriString("https://en.wikipedia.org/w/api.php")
            .queryParam("action","query").queryParam("format","json").queryParam("formatversion",2)
            .queryParam("redirects",1).queryParam("prop","pageimages|coordinates|pageprops")
            .queryParam("piprop","thumbnail|name").queryParam("pilicense","free").queryParam("pithumbsize",1200)
            .queryParam("ppprop","disambiguation");
    }
    private JsonNode choose(JsonNode root,TripResponse trip) {
        JsonNode best=null;double closest=Double.MAX_VALUE;
        for(JsonNode p:root.path("query").path("pages")) {
            if(!isPhotograph(p.path("pageimage").asString()) || p.path("thumbnail").path("source").asString().isBlank() || p.path("pageprops").has("disambiguation")) continue;
            var coords=p.path("coordinates"); if(!coords.isArray()||coords.isEmpty()) continue;
            double distance=0;
            if(trip.getDestinationLocation()!=null) {
                var l=trip.getDestinationLocation(); var c=coords.get(0);
                double lat=Math.toRadians(l.latitude()),other=Math.toRadians(c.path("lat").asDouble());
                double a=Math.pow(Math.sin((other-lat)/2),2)+Math.cos(lat)*Math.cos(other)*Math.pow(Math.sin(Math.toRadians(c.path("lon").asDouble()-l.longitude())/2),2);
                distance=6371*2*Math.asin(Math.sqrt(Math.min(1,a)));
                if(distance>35) continue;
            }
            if(distance<closest) { best=p;closest=distance; }
        }
        return best;
    }
    // PageImages can choose a country's flag or coat of arms rather than a photo.
    // Reject those candidates so the existing nearby-place lookup can continue.
    static boolean isPhotograph(String filename) {
        String normalized=filename.toLowerCase(java.util.Locale.ROOT).replace('_',' ');
        return !normalized.isBlank() && !normalized.contains(".svg")
            && !java.util.regex.Pattern.compile("\\b(flag|flags|logo|logos|coat of arms|locator|map|emblem|seal)\\b")
                .matcher(normalized).find();
    }
    private JsonNode get(URI uri) { return client.get().uri(uri).header("User-Agent",USER_AGENT).retrieve().body(JsonNode.class); }
    static boolean allowedImage(URI uri) { return "https".equals(uri.getScheme()) && uri.getUserInfo()==null && (uri.getPort()==-1||uri.getPort()==443)
        && Set.of("upload.wikimedia.org","thumb.wikimedia.org").contains(uri.getHost()); }
    private static String plain(String text) { String clean=text.replaceAll("<[^>]*>","").replace("&amp;","&").replace("&quot;","\""); return clean.substring(0,Math.min(clean.length(),900)); }
    private static ResponseStatusException unavailable(String message) { return new ResponseStatusException(HttpStatus.BAD_GATEWAY,message); }
}

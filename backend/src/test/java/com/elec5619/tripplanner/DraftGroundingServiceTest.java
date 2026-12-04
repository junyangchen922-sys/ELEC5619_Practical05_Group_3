package com.elec5619.tripplanner;

import com.elec5619.tripplanner.dto.PlaceCandidate;
import com.elec5619.tripplanner.exception.ExternalServiceException;
import com.elec5619.tripplanner.model.Trip;
import com.elec5619.tripplanner.service.DraftGroundingService;
import com.elec5619.tripplanner.service.PlaceSearchService;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.ExpectedCount.once;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

/**
 * FR-D2 / UC-D1 step 4 and E3.
 *
 * PlaceSearchService is built directly rather than through a context, so its
 * @Cacheable is inert and every call reaches the mock server — which is what
 * lets these tests assert on the exact queries the grounding issues.
 */
class DraftGroundingServiceTest {

    private static final String BASE = "https://example.test/api";

    /** Kyoto, the centre every category search below is biased towards. */
    private static final double LAT = 35.0116;
    private static final double LON = 135.7681;

    /** Photon's shape: coordinates are [longitude, latitude]. */
    private static String feature(String name, double latitude, double longitude) {
        return "{\"geometry\":{\"coordinates\":[" + longitude + "," + latitude + "]},"
                + "\"properties\":{\"name\":\"" + name + "\"}}";
    }

    private static String features(String... entries) {
        return "{\"features\":[" + String.join(",", entries) + "]}";
    }

    private static final String EMPTY = "{\"features\":[]}";

    private static Trip trip(String destination, String interests) {
        Trip trip = new Trip();
        trip.setDestination(destination);
        trip.setInterests(interests);
        return trip;
    }

    /** The unbiased query that establishes the centre. */
    private static String centreUri(String query) {
        return BASE + "?q=" + query + "&limit=8&lang=en";
    }

    private static String categoryUri(String term, String osmTag) {
        // The colon stays as it is: it is legal in a query value, and the
        // provider matches the tag only when it arrives unescaped.
        return BASE + "?q=" + term + "&limit=8&lang=en&lat=" + LAT + "&lon=" + LON
                + "&osm_tag=" + osmTag;
    }

    private static DraftGroundingService grounding(RestClient.Builder builder) {
        return new DraftGroundingService(new PlaceSearchService(builder.build(), BASE));
    }

    private static void expectCentre(MockRestServiceServer server) {
        server.expect(once(), requestTo(centreUri("Kyoto")))
                .andRespond(withSuccess(features(feature("Kyoto", LAT, LON)),
                        MediaType.APPLICATION_JSON));
    }

    // ------------------------------------------------------------------ search

    @Test
    void interestsChooseTheCategoriesAndEachIsBiasedToTheDestination() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        expectCentre(server);

        // Attractions are always asked for; "temples, food" adds the other two.
        // A bare name search returns whatever is called that -- measured once,
        // a boundary stone -- so the tag is what makes the term mean something.
        server.expect(once(), requestTo(categoryUri("attraction", "tourism:attraction")))
                .andRespond(withSuccess(features(feature("Nijo Castle", 35.0142, 135.7481)),
                        MediaType.APPLICATION_JSON));
        server.expect(once(), requestTo(categoryUri("temple", "amenity:place_of_worship")))
                .andRespond(withSuccess(features(feature("Kiyomizu-dera", 34.9949, 135.7850)),
                        MediaType.APPLICATION_JSON));
        server.expect(once(), requestTo(categoryUri("restaurant", "amenity:restaurant")))
                .andRespond(withSuccess(features(feature("Nishiki Market", 35.0050, 135.7649)),
                        MediaType.APPLICATION_JSON));

        assertThat(grounding(builder).retrievePlaces(trip("Kyoto", "temples, food")))
                .extracting(PlaceCandidate::name)
                .containsExactly("Kiyomizu-dera", "Nijo Castle", "Nishiki Market");
        server.verify();
    }

    @Test
    void aTripWithoutInterestsFallsBackToDefaultCategories() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        expectCentre(server);

        for (String[] category : new String[][] {
                {"attraction", "tourism:attraction"},
                {"restaurant", "amenity:restaurant"},
                {"museum", "tourism:museum"}}) {
            server.expect(once(), requestTo(categoryUri(category[0], category[1])))
                    .andRespond(withSuccess(EMPTY, MediaType.APPLICATION_JSON));
        }

        // AC-D4: a draft is still produced when the member supplied nothing.
        // Nothing came back here, so nothing is grounded and the caller treats
        // it as FR-D8; what this asserts is which three searches were issued.
        assertThat(grounding(builder).retrievePlaces(trip("Kyoto", "  "))).isEmpty();
        server.verify();
    }

    @Test
    void interestsThatMatchNoCategoryStillGetAGeneralSearch() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        expectCentre(server);

        // "nightlife" names nothing the provider can be narrowed to, and
        // sending the word itself to a name-matching search answers nothing.
        for (String[] category : new String[][] {
                {"attraction", "tourism:attraction"},
                {"restaurant", "amenity:restaurant"},
                {"museum", "tourism:museum"}}) {
            server.expect(once(), requestTo(categoryUri(category[0], category[1])))
                    .andRespond(withSuccess(EMPTY, MediaType.APPLICATION_JSON));
        }

        assertThat(grounding(builder).retrievePlaces(trip("Kyoto", "nightlife"))).isEmpty();
        server.verify();
    }

    // ------------------------------------------------------------------ filter

    @Test
    void aBiasedSearchStillReturnsDistantPlacesAndThoseAreDropped() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        expectCentre(server);

        server.expect(once(), requestTo(categoryUri("attraction", "tourism:attraction")))
                .andRespond(withSuccess(features(
                        feature("Nijo Castle", 35.0142, 135.7481),
                        // Biasing moves the near results up; it does not
                        // remove the far ones. Nara is 36 km from Kyoto, which
                        // a draft once used for dinner on a walking holiday.
                        feature("Nara Restaurant", 34.6858, 135.7222)),
                        MediaType.APPLICATION_JSON));
        server.expect(once(), requestTo(categoryUri("museum", "tourism:museum")))
                .andRespond(withSuccess(EMPTY, MediaType.APPLICATION_JSON));

        assertThat(grounding(builder).retrievePlaces(trip("Kyoto", "museums")))
                .extracting(PlaceCandidate::name)
                .containsExactly("Nijo Castle");
        server.verify();
    }

    @Test
    void theSamePlaceFoundUnderSeveralCategoriesIsListedOnce() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        expectCentre(server);

        server.expect(once(), requestTo(categoryUri("attraction", "tourism:attraction")))
                .andRespond(withSuccess(features(feature("Kiyomizu-dera", 34.9949, 135.7850)),
                        MediaType.APPLICATION_JSON));
        server.expect(once(), requestTo(categoryUri("temple", "amenity:place_of_worship")))
                .andRespond(withSuccess(features(feature("kiyomizu-dera", 34.9949, 135.7850)),
                        MediaType.APPLICATION_JSON));

        assertThat(grounding(builder).retrievePlaces(trip("Kyoto", "temples")))
                .extracting(PlaceCandidate::name)
                .containsExactly("Kiyomizu-dera");
        server.verify();
    }

    // --------------------------------------------------------------- FR-D8 / E3

    @Test
    void aFailedDestinationLookupIsReportedSoTheCallerCannotReachTheLlm() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();

        server.expect(once(), requestTo(centreUri("Kyoto"))).andRespond(withServerError());

        assertThatThrownBy(() -> grounding(builder).retrievePlaces(trip("Kyoto", "temples")))
                .isInstanceOf(ExternalServiceException.class);
        server.verify();
    }

    @Test
    void everyCategoryFailingIsAlsoAFailureToRetrievePlaceData() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        expectCentre(server);

        // The destination resolved, but nothing was learned about it, so a
        // draft would be grounded in a single administrative point.
        server.expect(once(), requestTo(categoryUri("attraction", "tourism:attraction")))
                .andRespond(withServerError());
        server.expect(once(), requestTo(categoryUri("temple", "amenity:place_of_worship")))
                .andRespond(withServerError());

        assertThatThrownBy(() -> grounding(builder).retrievePlaces(trip("Kyoto", "temples")))
                .isInstanceOf(ExternalServiceException.class);
        server.verify();
    }

    @Test
    void oneFailedCategoryStillLeavesTheDraftGrounded() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        expectCentre(server);

        server.expect(once(), requestTo(categoryUri("attraction", "tourism:attraction")))
                .andRespond(withServerError());
        server.expect(once(), requestTo(categoryUri("temple", "amenity:place_of_worship")))
                .andRespond(withSuccess(features(feature("Kiyomizu-dera", 34.9949, 135.7850)),
                        MediaType.APPLICATION_JSON));

        assertThat(grounding(builder).retrievePlaces(trip("Kyoto", "temples")))
                .extracting(PlaceCandidate::name)
                .containsExactly("Kiyomizu-dera");
        server.verify();
    }

    @Test
    void anUnknownDestinationIsAnOrdinaryEmptyResultAndAsksTheProviderNothingElse() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();

        server.expect(once(), requestTo(centreUri("Atlantis")))
                .andRespond(withSuccess(EMPTY, MediaType.APPLICATION_JSON));

        // With no centre there is nothing to bias a category search towards,
        // so no category search is issued.
        assertThat(grounding(builder).retrievePlaces(trip("Atlantis", "temples, food"))).isEmpty();
        server.verify();
    }

    @Test
    void aTripWithoutADestinationAsksTheProviderNothing() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();

        assertThat(grounding(builder).retrievePlaces(trip("  ", "temples"))).isEmpty();
        assertThat(grounding(builder).retrievePlaces(null)).isEmpty();
        server.verify();
    }

    // ------------------------------------------------------------------- order

    @Test
    void theSameTripProducesTheSameListTwiceRunning() {
        List<String> first = null;
        for (int run = 0; run < 2; run++) {
            RestClient.Builder builder = RestClient.builder();
            MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
            expectCentre(server);
            server.expect(once(), requestTo(categoryUri("attraction", "tourism:attraction")))
                    .andRespond(withSuccess(features(feature("Nijo Castle", 35.0142, 135.7481)),
                            MediaType.APPLICATION_JSON));
            server.expect(once(), requestTo(categoryUri("temple", "amenity:place_of_worship")))
                    .andRespond(withSuccess(features(feature("Kiyomizu-dera", 34.9949, 135.7850)),
                            MediaType.APPLICATION_JSON));
            server.expect(once(), requestTo(categoryUri("restaurant", "amenity:restaurant")))
                    .andRespond(withSuccess(features(feature("Nishiki Market", 35.0050, 135.7649)),
                            MediaType.APPLICATION_JSON));

            List<String> names = grounding(builder).retrievePlaces(trip("Kyoto", "temples, food"))
                    .stream().map(PlaceCandidate::name).toList();
            if (first == null) {
                first = names;
            } else {
                // Regeneration (UC-D1 A3) only means something if the prompt is
                // the same, so the category order must not depend on hashing.
                assertThat(names).isEqualTo(first);
            }
            server.verify();
        }
    }
}

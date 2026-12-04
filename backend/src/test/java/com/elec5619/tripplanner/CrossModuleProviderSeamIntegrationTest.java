package com.elec5619.tripplanner;

import com.elec5619.tripplanner.destination.DestinationIdentityService;
import com.elec5619.tripplanner.destination.DestinationLocation;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.web.client.RestClient;

import java.time.LocalDate;

import static org.hamcrest.Matchers.startsWith;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.queryParam;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * [INFRA-10] The seam that crosses a provider boundary.
 *
 * CrossModuleFlowIntegrationTest mocks nothing, which is what makes it
 * trustworthy and also what stops it reaching here: this seam ends outside
 * the application, and a test cannot both refuse to stub the outside world
 * and run without it.
 *
 * So the outside world is stubbed and nothing else is — and the outside
 * world means the HTTP call, not WeatherService. That class is ours and
 * holds the branch under test, the aggregation and the mapping to trip
 * dates; mocking it would prove only that the controller prefers one of its
 * methods, not that the forecast is fetched anywhere in particular. The
 * provider is replaced with MockRestServiceServer instead, so the request
 * the application actually sends can be read.
 *
 * The geocoder is a Mockito stub because it answers a different question —
 * where a name resolves to — and the contrast between its answer and the
 * stored one is the whole point of these two tests.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(CrossModuleProviderSeamIntegrationTest.StubbedProviderConfig.class)
class CrossModuleProviderSeamIntegrationTest {

    private static final LocalDate START = LocalDate.of(2027, 4, 1);
    private static final LocalDate END = LocalDate.of(2027, 4, 8);

    /** The place the member picked from the suggestions. */
    private static final DestinationLocation CHOSEN =
            new DestinationLocation("Kyoto", "Kyoto Prefecture", "JP", 35.0211, 135.7538, 1857910L);

    /**
     * What resolving the typed name gives instead — the wrong Kyoto, standing
     * in for the measured case where "Osaka" was answered with Osaka,
     * Virginia. Deliberately nowhere near the chosen one, so an assertion
     * cannot pass by coincidence.
     */
    private static final DestinationLocation RESOLVED_BY_NAME =
            new DestinationLocation("Kyoto", "Virginia", "US", 37.2710, -79.9414, 4776222L);

    @Autowired private MockMvc mockMvc;
    @Autowired private MockRestServiceServer provider;

    @MockitoBean private DestinationIdentityService destinationIdentities;

    private MockHttpSession alice;

    @BeforeEach
    void setUp() throws Exception {
        // The server is a context bean, so it carries the previous test's
        // requests and would refuse new expectations after them.
        provider.reset();

        alice = signUp("alice-" + Long.toHexString(System.nanoTime()) + "@example.com");

        when(destinationIdentities.verify(any())).thenReturn(CHOSEN);
        when(destinationIdentities.legacy(any())).thenReturn(RESOLVED_BY_NAME);
    }

    @Test
    @DisplayName("Destination to Weather: a chosen place is forecast where it is, not where its name resolves")
    void aChosenDestination_shouldBeForecastAtItsStoredCoordinates() throws Exception {
        Long tripId = createTrip("""
                ,"destinationLocation":{"name":"Kyoto","region":"Kyoto Prefecture",
                 "countryCode":"JP","latitude":35.0211,"longitude":135.7538,
                 "providerId":1857910}
                """);

        expectForecastAt(CHOSEN);

        mockMvc.perform(get("/api/trips/" + tripId + "/weather").session(alice))
                .andExpect(status().isOk());

        // Resolving the name would have given Virginia. Storing the choice is
        // what stops a second resolution answering differently from the first.
        provider.verify();
    }

    @Test
    @DisplayName("Destination to Weather: a typed destination still falls back to resolving the name")
    void aTypedDestination_shouldStillBeForecastByName() throws Exception {
        // Trips whose destination was typed rather than chosen, and trips
        // created before the coordinates existed, have none. They must keep
        // working, which is why the fallback is asserted rather than assumed.
        Long tripId = createTrip("");

        expectForecastAt(RESOLVED_BY_NAME);

        mockMvc.perform(get("/api/trips/" + tripId + "/weather").session(alice))
                .andExpect(status().isOk());

        provider.verify();
    }

    /** Expects exactly one forecast request, and only at these coordinates. */
    private void expectForecastAt(DestinationLocation where) {
        provider.expect(requestTo(startsWith("https://api.openweathermap.org/data/2.5/forecast")))
                .andExpect(queryParam("lat", String.valueOf(where.latitude())))
                .andExpect(queryParam("lon", String.valueOf(where.longitude())))
                .andRespond(withSuccess("""
                        {"city": {"name": "Kyoto", "timezone": 32400}, "list": []}
                        """, MediaType.APPLICATION_JSON));
    }

    private Long createTrip(String destinationLocation) throws Exception {
        String body = """
                {"name":"Kyoto","destination":"Kyoto, Japan","startDate":"%s","endDate":"%s",
                 "groupSize":2,"groupBudget":600.00,"personalBudget":300.00%s}
                """.formatted(START, END, destinationLocation);

        MvcResult created = mockMvc.perform(post("/api/trips").session(alice).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().is2xxSuccessful()).andReturn();

        return ((Number) JsonPath.read(created.getResponse().getContentAsString(), "$.data.id"))
                .longValue();
    }

    private MockHttpSession signUp(String email) throws Exception {
        MockHttpSession session = new MockHttpSession();

        mockMvc.perform(post("/api/auth/register").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email
                                + "\",\"password\":\"Password123\",\"displayName\":\"Alice\"}"))
                .andExpect(status().is2xxSuccessful());

        mockMvc.perform(post("/api/auth/login").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"Password123\"}"))
                .andExpect(status().isOk());

        return session;
    }

    /**
     * The same shape as WeatherCachingIntegrationTest's: a distinct bean name
     * plus @Primary, because bean overriding is disabled and registering a
     * second externalServiceRestClient would be rejected.
     */
    static class StubbedProviderConfig {

        @Bean
        RestClient.Builder stubbedBuilder() {
            return RestClient.builder();
        }

        @Bean
        MockRestServiceServer stubbedProvider(RestClient.Builder stubbedBuilder) {
            return MockRestServiceServer.bindTo(stubbedBuilder).build();
        }

        @Bean
        @Primary
        RestClient stubbedRestClient(RestClient.Builder stubbedBuilder,
                                     MockRestServiceServer stubbedProvider) {
            return stubbedBuilder.build();
        }
    }
}

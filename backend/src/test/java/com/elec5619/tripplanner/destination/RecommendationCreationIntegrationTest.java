package com.elec5619.tripplanner.destination;

import com.elec5619.tripplanner.model.User;
import com.elec5619.tripplanner.repository.TripMemberRepository;
import com.elec5619.tripplanner.repository.TripRepository;
import com.elec5619.tripplanner.repository.UserRepository;
import com.elec5619.tripplanner.service.LlmService;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Real HTTP controller, recommendation/identity services and persistence flow.
 * Only AI output and the external geocoder HTTP endpoint are controlled fixtures.
 */
@SpringBootTest(properties = {"llm.claude.api-key=test-only-recommendation-key", "llm.gemini.api-key="})
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class RecommendationCreationIntegrationTest {
    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final List<String> LOOKUPS = new CopyOnWriteArrayList<>();
    private static final HttpServer GEOCODER = startGeocoder();
    private static final String BRIEF = """
            {"departure":"Sydney, Australia","groupSize":5,"startDate":"2026-12-01",
             "endDate":"2026-12-06","budget":15000,"country":"China","currency":"AUD"}
            """;
    private static final String ANYWHERE_BRIEF = """
            {"departure":"Sydney, Australia","groupSize":5,"startDate":"2026-12-01",
             "endDate":"2026-12-05","budget":15000,"country":"","currency":"AUD"}
            """;

    @Autowired MockMvc mvc;
    @Autowired UserRepository users;
    @Autowired TripRepository trips;
    @Autowired TripMemberRepository members;
    @MockitoBean LlmService llm;
    private MockHttpSession session;

    @DynamicPropertySource
    static void geocoderUrl(DynamicPropertyRegistry registry) {
        registry.add("destinations.geocoding.base-url",
                () -> "http://127.0.0.1:" + GEOCODER.getAddress().getPort() + "/search");
    }

    @BeforeEach
    void ownerSession() {
        LOOKUPS.clear();
        User owner = users.saveAndFlush(new User(UUID.randomUUID() + "@recommendation-flow.test",
                "unused-test-password", "Trip owner"));
        session = new MockHttpSession();
        session.setAttribute("authenticatedUserId", owner.getId());
        session.setAttribute("authVersion", owner.getAuthVersion());
    }

    @AfterAll
    static void stopGeocoder() {
        GEOCODER.stop(0);
    }

    @Test
    void chinaBriefProducesThreeVerifiedOptionsAndSelectedIdentitySurvivesCreationAndReadback() throws Exception {
        when(llm.generateJson(anyString(), anyString(), anyMap(), isNull()))
                .thenReturn(answer(option("Beijing", "Beijing"), option("Shanghai", "Shanghai"),
                        option("Xi'an", "Shaanxi Province")));

        JsonNode options = recommend();
        assertThat(options.size()).isEqualTo(3);
        assertLocation(options.get(0), "Beijing", "Beijing Municipality", 1816670L, 39.9075, 116.39723);
        assertLocation(options.get(1), "Shanghai", "Shanghai Municipality", 1796236L, 31.22222, 121.45806);
        assertLocation(options.get(2), "Xi'an", "Shaanxi", 1790630L, 34.25833, 108.92861);
        for (JsonNode option : options) {
            assertThat(option.path("days").size()).isEqualTo(6);
            assertThat(option.path("costs").size()).isEqualTo(5);
            assertThat(option.path("currency").asText()).isEqualTo("AUD");
        }
        verify(llm).generateJson(anyString(), anyString(), anyMap(), isNull());

        createAndRead(options.get(0));
        assertThat(LOOKUPS).contains("Beijing", "Shanghai", "Xi'an");
        // Creation re-verifies the selected provider identity at the write boundary.
        assertThat(LOOKUPS.stream().filter("Beijing"::equals).count()).isGreaterThanOrEqualTo(2);
    }

    @Test
    void incompleteModelResultIsCompletedOnceWithoutReplacingVerifiedOptionsAndCanCreateATrip() throws Exception {
        when(llm.generateJson(anyString(), anyString(), anyMap(), isNull()))
                .thenReturn(answer(option("Beijing", "Beijing"), option("Shanghai", "Shanghai")),
                        answer(option("Xi'an", "Shaanxi Province")));

        JsonNode options = recommend();
        assertThat(options.size()).isEqualTo(3);
        assertThat(options.get(0).path("reason").asText()).isEqualTo("Original Beijing recommendation");
        assertThat(options.get(1).path("reason").asText()).isEqualTo("Original Shanghai recommendation");
        assertLocation(options.get(2), "Xi'an", "Shaanxi", 1790630L, 34.25833, 108.92861);
        verify(llm, times(2)).generateJson(anyString(), anyString(), anyMap(), isNull());
        createAndRead(options.get(2));
    }

    @Test
    void anywhereFiveDayBriefUsesProviderCanonicalHintsToRepairRegionsThenPersistsTheSelectedCity() throws Exception {
        AtomicInteger generations = new AtomicInteger();
        when(llm.generateJson(anyString(), anyString(), anyMap(), isNull())).thenAnswer(call -> {
            JsonNode prompt = JSON.readTree((String) call.getArgument(1));
            assertThat(prompt.path("countryCode").asText()).isEqualTo("ANY");
            assertThat(prompt.path("travelDays").intValue()).isEqualTo(5);
            assertThat(prompt.path("travellers").intValue()).isEqualTo(5);
            assertThat(prompt.path("groupBudgetAUD").decimalValue()).isEqualByComparingTo("15000");
            int generation = generations.incrementAndGet();
            if (generation == 1) {
                return answer(option("Singapore", "Central Singapore", "SG", 5),
                        option("Wellington", "Wellington", "NZ", 5), option("Hobart", "Tasmania", "AU", 5));
            }
            assertThat(generation).as("Only one correction is allowed").isEqualTo(2);
            assertThat(prompt.path("requiredOptionCount").intValue()).isEqualTo(2);
            assertThat(prompt.path("alreadyVerifiedDestinations").size()).isEqualTo(1);
            assertThat(prompt.path("alreadyVerifiedDestinations").get(0).path("city").asText()).isEqualTo("Hobart");
            JsonNode feedback = prompt.path("validationFeedback");
            assertThat(feedback.size()).isEqualTo(2);
            assertCanonicalHint(feedback.get(0), "Singapore", "SG", "");
            assertCanonicalHint(feedback.get(1), "Wellington", "NZ", "Wellington Region");
            // The model sees canonical names from the failed lookups, not invented IDs/coordinates.
            return answer(option("Singapore", "", "SG", 5), option("Wellington", "Wellington Region", "NZ", 5));
        });

        JsonNode options = recommend(ANYWHERE_BRIEF);

        assertThat(options.size()).isEqualTo(3);
        assertLocation(options.get(0), "Hobart", "Tasmania", "AU", 2163355L, -42.87936, 147.32941);
        assertLocation(options.get(1), "Singapore", "", "SG", 1880252L, 1.28967, 103.85007);
        assertLocation(options.get(2), "Wellington", "Wellington Region", "NZ", 2179537L, -41.28664, 174.77557);
        assertThat(options.get(0).path("reason").asText()).isEqualTo("Original Hobart recommendation");
        for (JsonNode option : options) {
            assertThat(option.path("days").size()).isEqualTo(5);
            assertThat(option.path("costs").size()).isEqualTo(5);
        }
        verify(llm, times(2)).generateJson(anyString(), anyString(), anyMap(), isNull());
        // One failed lookup and one corrected lookup each; no separate lookup to build feedback.
        assertThat(LOOKUPS.stream().filter("Singapore"::equals).count()).isEqualTo(2);
        assertThat(LOOKUPS.stream().filter("Wellington"::equals).count()).isEqualTo(2);
        assertThat(LOOKUPS.stream().filter("Hobart"::equals).count()).isEqualTo(1);

        createAndRead(options.get(2), "Anywhere after exams", "2026-12-05");
        assertThat(LOOKUPS.stream().filter("Wellington"::equals).count()).isEqualTo(3);
    }

    private static void assertCanonicalHint(JsonNode rejected, String city, String country, String region) {
        assertThat(rejected.path("check").asText()).isEqualTo("CITY_NOT_VERIFIED");
        assertThat(rejected.path("verificationReason").asText()).isEqualTo("REGION_MISMATCH");
        JsonNode candidates = rejected.path("candidateHints");
        assertThat(candidates.size()).isEqualTo(1);
        JsonNode candidate = candidates.get(0);
        assertThat(candidate.path("city").asText()).isEqualTo(city);
        assertThat(candidate.path("countryCode").asText()).isEqualTo(country);
        assertThat(candidate.path("region").asText()).isEqualTo(region);
        assertThat(candidate.has("providerId")).isFalse();
        assertThat(candidate.has("latitude")).isFalse();
        assertThat(candidate.has("longitude")).isFalse();
    }

    private JsonNode recommend() throws Exception {
        return recommend(BRIEF);
    }

    private JsonNode recommend(String brief) throws Exception {
        String response = mvc.perform(post("/api/destinations/recommendations")
                        .with(csrf()).session(session).contentType(MediaType.APPLICATION_JSON).content(brief))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        JsonNode payload = JSON.readTree(response);
        assertThat(payload.path("success").asBoolean()).isTrue();
        return payload.path("data").path("options");
    }

    private void createAndRead(JsonNode selected) throws Exception {
        createAndRead(selected, "China after exams", "2026-12-06");
    }

    private void createAndRead(JsonNode selected, String name, String endDate) throws Exception {
        JsonNode location = selected.path("destinationLocation");
        String body = JSON.writeValueAsString(Map.of(
                "name", name,
                "destination", selected.path("destination").asText(),
                "destinationLocation", location,
                "startDate", "2026-12-01", "endDate", endDate,
                "groupSize", 5, "groupBudget", 15000, "personalBudget", 3000,
                "interests", "Food, Nature, Culture"));
        String created = mvc.perform(post("/api/trips").with(csrf()).session(session)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        JsonNode saved = JSON.readTree(created).path("data");
        long id = saved.path("id").longValue();
        assertThat(saved.path("destinationLocation")).isEqualTo(location);
        assertThat(saved.path("destination").asText()).isEqualTo(selected.path("destination").asText());

        String read = mvc.perform(get("/api/trips/" + id).session(session))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        JsonNode stored = JSON.readTree(read).path("data");
        assertThat(stored.path("destinationLocation")).isEqualTo(location);
        assertThat(stored.path("startDate").asText()).isEqualTo("2026-12-01");
        assertThat(stored.path("endDate").asText()).isEqualTo(endDate);
        assertThat(stored.path("groupSize").intValue()).isEqualTo(5);
        assertThat(stored.path("groupBudget").decimalValue()).isEqualByComparingTo("15000");
        assertThat(trips.findById(id).orElseThrow().getDestinationLocation().providerId())
                .isEqualTo(location.path("providerId").longValue());
        assertThat(members.findByTripIdAndUserId(id, (Long) session.getAttribute("authenticatedUserId"))
                .orElseThrow().getPersonalBudget()).isEqualByComparingTo("3000");
    }

    private static void assertLocation(JsonNode option, String name, String region, long id,
                                       double latitude, double longitude) {
        assertLocation(option, name, region, "CN", id, latitude, longitude);
    }

    private static void assertLocation(JsonNode option, String name, String region, String country, long id,
                                       double latitude, double longitude) {
        JsonNode location = option.path("destinationLocation");
        assertThat(location.path("name").asText()).isEqualTo(name);
        assertThat(location.path("region").asText()).isEqualTo(region);
        assertThat(location.path("countryCode").asText()).isEqualTo(country);
        assertThat(location.path("providerId").longValue()).isEqualTo(id);
        assertThat(location.path("latitude").doubleValue()).isEqualTo(latitude);
        assertThat(location.path("longitude").doubleValue()).isEqualTo(longitude);
    }

    private static Map<String, Object> option(String city, String region) {
        return option(city, region, "CN", 6);
    }

    private static Map<String, Object> option(String city, String region, String country, int travelDays) {
        return Map.of("city", city, "region", region, "countryCode", country,
                "reason", "Original " + city + " recommendation",
                "route", List.of(city + " city centre", city + " museum"),
                "days", IntStream.rangeClosed(1, travelDays)
                        .mapToObj(day -> Map.of("day", day, "summary", "Explore " + city + " on day " + day)).toList(),
                "costs", List.of(
                        cost("RETURN_TRANSPORT", 5000, 6000), cost("ACCOMMODATION", 2500, 3500),
                        cost("MEALS", 1200, 1800), cost("LOCAL_TRANSPORT", 500, 700),
                        cost("ACTIVITIES", 800, 1000)));
    }

    private static Map<String, Object> cost(String category, int min, int max) {
        return Map.of("category", category, "min", min, "max", max, "basis", "Estimate for all five travellers");
    }

    @SafeVarargs
    private static String answer(Map<String, Object>... options) {
        Map<String, Object> slots = new LinkedHashMap<>();
        for (int index = 0; index < options.length; index++) slots.put("option" + (index + 1), options[index]);
        return JSON.writeValueAsString(Map.of("options", slots));
    }

    private static HttpServer startGeocoder() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.createContext("/search", exchange -> {
                Map<String, String> query = Arrays.stream(exchange.getRequestURI().getRawQuery().split("&"))
                        .map(part -> part.split("=", 2))
                        .collect(java.util.stream.Collectors.toMap(
                                part -> URLDecoder.decode(part[0], StandardCharsets.UTF_8),
                                part -> URLDecoder.decode(part[1], StandardCharsets.UTF_8)));
                String name = query.get("name");
                LOOKUPS.add(name);
                Map<String, Object> row = switch (name) {
                    case "Beijing" -> city(1816670L, "Beijing", "Beijing Municipality", 39.9075, 116.39723);
                    case "Shanghai" -> city(1796236L, "Shanghai", "Shanghai Municipality", 31.22222, 121.45806);
                    case "Xi'an" -> city(1790630L, "Xi'an", "Shaanxi", 34.25833, 108.92861);
                    case "Singapore" -> city(1880252L, "Singapore", "", "SG", 1.28967, 103.85007);
                    case "Wellington" -> city(2179537L, "Wellington", "Wellington Region", "NZ", -41.28664, 174.77557);
                    case "Hobart" -> city(2163355L, "Hobart", "Tasmania", "AU", -42.87936, 147.32941);
                    default -> null;
                };
                List<Map<String, Object>> rows = row != null && row.get("country_code").equals(query.get("countryCode"))
                        ? List.of(row) : List.of();
                byte[] response = JSON.writeValueAsBytes(Map.of("results", rows));
                exchange.getResponseHeaders().add("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, response.length);
                exchange.getResponseBody().write(response);
                exchange.close();
            });
            server.start();
            return server;
        } catch (IOException failure) {
            throw new ExceptionInInitializerError(failure);
        }
    }

    private static Map<String, Object> city(long id, String name, String region, double latitude, double longitude) {
        return city(id, name, region, "CN", latitude, longitude);
    }

    private static Map<String, Object> city(long id, String name, String region, String country, double latitude, double longitude) {
        return Map.of("id", id, "name", name, "admin1", region, "country_code", country,
                "feature_code", "PPLA", "latitude", latitude, "longitude", longitude);
    }
}

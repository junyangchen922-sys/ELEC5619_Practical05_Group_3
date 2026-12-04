package com.elec5619.tripplanner.destination;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.anthropic.client.AnthropicClient;
import com.elec5619.tripplanner.service.ClaudeLlmService;
import com.elec5619.tripplanner.service.LlmProviderSettings;
import com.elec5619.tripplanner.service.PlaceSearchService;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.IntStream;

import static com.elec5619.tripplanner.destination.DestinationRecommendationGateway.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * Exercises the real SDK HTTP payload, not just an LlmService mock. Claude's
 * schema conversion removes most array-length constraints. Required option
 * slots must survive that conversion, while the application must still reject
 * incomplete day/cost arrays. Expanding every day/cost into a required object
 * made the previous provider grammar too large; keep that wire footprint small.
 * The local provider returns fixtures; this is not a live model-quality test.
 */
class RecommendationClaudeContractTest {
    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final String TEST_KEY = "local-contract-key-not-a-real-credential";
    private static final String PRIVATE_TEXT = "private-provider-reason-marker";
    private static final List<String> CATEGORIES = List.of(
            "RETURN_TRANSPORT", "ACCOMMODATION", "MEALS", "LOCAL_TRANSPORT", "ACTIVITIES");
    private static final RecommendationRequest BRIEF = new RecommendationRequest("Sydney, Australia", 5,
            LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 6), new BigDecimal("15000"), "China", "AUD");

    private final List<JsonNode> requests = new CopyOnWriteArrayList<>();
    private final Queue<String> answers = new ConcurrentLinkedQueue<>();
    private final DestinationIdentityService identities = mock(DestinationIdentityService.class);
    private final PlaceSearchService places = mock(PlaceSearchService.class);
    private final CityFallbackService fallback = mock(CityFallbackService.class);
    private final ListAppender<ILoggingEvent> logEntries = new ListAppender<>();
    private final Logger gatewayLogger = (Logger) LoggerFactory.getLogger(LlmDestinationRecommendationGateway.class);
    private final Logger adapterLogger = (Logger) LoggerFactory.getLogger(ClaudeLlmService.class);
    private HttpServer provider;
    private AnthropicClient client;
    private LlmDestinationRecommendationGateway gateway;
    private volatile int responseStatus = 200;

    @BeforeEach
    void startLocalProvider() throws IOException {
        logEntries.start();
        gatewayLogger.addAppender(logEntries);
        adapterLogger.addAppender(logEntries);
        provider = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        provider.createContext("/v1/messages", exchange -> {
            requests.add(JSON.readTree(exchange.getRequestBody()));
            String next = answers.poll();
            ObjectNode response = JSON.createObjectNode();
            int status;
            if (responseStatus != 200) {
                status = responseStatus;
                response.put("type", "error").putObject("error")
                        .put("type", "invalid_request_error")
                        .put("message", PRIVATE_TEXT + ": compiled grammar is too large");
            } else if (next == null) {
                status = 500;
                response.put("type", "error").putObject("error")
                        .put("type", "api_error").put("message", "Unexpected extra provider call");
            } else {
                status = 200;
                response.put("id", "msg_contract").put("type", "message").put("role", "assistant")
                        .put("model", "contract-model").put("stop_reason", "end_turn").putNull("stop_sequence");
                response.putArray("content").addObject().put("type", "text").put("text", next);
                response.putObject("usage").put("input_tokens", 100).put("output_tokens", 100);
            }
            byte[] body = JSON.writeValueAsBytes(response);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        provider.start();
        client = ClaudeLlmService.client(TEST_KEY, "http://127.0.0.1:" + provider.getAddress().getPort());
        gateway = new LlmDestinationRecommendationGateway(new ClaudeLlmService(client, "contract-model"),
                places, fallback, new LlmProviderSettings(TEST_KEY, "", ""));
        gateway.setDestinationIdentities(identities);
        when(identities.unique(anyString(), eq("CN"), anyString())).thenAnswer(call -> {
            String name = call.getArgument(0);
            return switch (name) {
                case "Beijing" -> new DestinationLocation(name, "Beijing Municipality", "CN",
                        39.9075, 116.39723, 1816670L);
                case "Shanghai" -> new DestinationLocation(name, "Shanghai Municipality", "CN",
                        31.22222, 121.45806, 1796236L);
                case "Xi'an" -> new DestinationLocation(name, "Shaanxi", "CN",
                        34.25833, 108.92861, 1790630L);
                default -> throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,
                        "Cannot uniquely verify this city");
            };
        });
    }

    @AfterEach
    void closeLocalProvider() {
        if (client != null) client.close();
        if (provider != null) provider.stop(0);
        gatewayLogger.detachAppender(logEntries);
        adapterLogger.detachAppender(logEntries);
        logEntries.stop();
    }

    @Test
    void requiredOptionsAndCompactPlanArraysSurviveRealClaudeSerializationAtHighEffort() throws Exception {
        answers.add(answer(option("Beijing"), option("Shanghai"), option("Xi'an")));

        List<Option> result = gateway.recommend(BRIEF);

        assertThreePublicOptions(result);
        assertThat(requests).hasSize(1);
        assertWireContract(requests.get(0), 3);
        assertThat(result).extracting(option -> option.destinationLocation().providerId())
                .containsExactly(1816670L, 1796236L, 1790630L);
        assertThat(result.get(0).reason()).isEqualTo(PRIVATE_TEXT + " Beijing");
        assertThat(result.get(0).budgetMin()).isEqualByComparingTo("5000.00");
        assertThat(result.get(0).budgetMax()).isEqualByComparingTo("10000.00");
        verifyNoInteractions(places, fallback);
        assertProviderDetailsAreNotLogged();
    }

    @Test
    void oneCorrectionKeepsTheOriginalsAndUsesOneRequiredOptionSlotThroughTheSdk() throws Exception {
        answers.add(answer(option("Beijing"), option("Shanghai"), option("Chengdu")));
        answers.add(answer(option("Xi'an")));

        List<Option> result = gateway.recommend(BRIEF);

        assertThreePublicOptions(result);
        assertThat(requests).hasSize(2);
        assertWireContract(requests.get(0), 3);
        assertWireContract(requests.get(1), 1);
        assertThat(result).extracting(Option::reason).containsExactly(
                PRIVATE_TEXT + " Beijing", PRIVATE_TEXT + " Shanghai", PRIVATE_TEXT + " Xi'an");
        verify(identities, times(1)).unique("Beijing", "CN", "Beijing");
        verify(identities, times(1)).unique("Shanghai", "CN", "Shanghai");
        JsonNode repair = prompt(requests.get(1));
        assertThat(repair.path("requiredOptionCount").intValue()).isEqualTo(1);
        assertThat(repair.path("alreadyVerifiedDestinations").size()).isEqualTo(2);
        assertThat(repair.path("groupBudgetAUD").decimalValue()).isEqualByComparingTo("15000");
        assertProviderDetailsAreNotLogged();
    }

    @Test
    void missingDaysAreNeverInventedAndAnInvalidCorrectionStopsAfterTwoHttpCalls() {
        ObjectNode incomplete = option("Beijing");
        ((ArrayNode) incomplete.path("days")).remove(5);
        answers.add(answer(incomplete, option("Shanghai"), option("Xi'an")));
        answers.add(answer(incomplete));

        assertThatThrownBy(() -> gateway.recommend(BRIEF)).isInstanceOfSatisfying(Failure.class,
                failure -> assertThat(failure.kind()).isEqualTo(FailureKind.INVALID_RESPONSE));

        assertThat(requests).hasSize(2);
        assertWireContract(requests.get(0), 3);
        assertWireContract(requests.get(1), 1);
        verify(identities, never()).unique(eq("Beijing"), anyString(), anyString());
        assertProviderDetailsAreNotLogged();
    }

    @Test
    void serializedSchemaFootprintDoesNotGrowWithTripDuration() throws Exception {
        List<List<Integer>> footprints = new ArrayList<>();
        for (int travelDays : List.of(1, 6, 14)) {
            answers.add(answer(option("Beijing", travelDays), option("Shanghai", travelDays), option("Xi'an", travelDays)));
            RecommendationRequest brief = new RecommendationRequest(BRIEF.departure(), BRIEF.groupSize(),
                    BRIEF.startDate(), BRIEF.startDate().plusDays(travelDays - 1L), BRIEF.budget(), BRIEF.country(), BRIEF.currency());

            assertThreePublicOptions(gateway.recommend(brief), travelDays);

            JsonNode sent = requests.get(requests.size() - 1);
            assertWireContract(sent, 3, travelDays);
            JsonNode schema = sent.at("/output_config/format/schema");
            List<Integer> footprint = schemaFootprint(schema);
            footprints.add(footprint);
            // These are measured v2 baselines, not claimed provider limits.
            assertThat(footprint.get(0)).as("properties compared with the old six-day schema").isLessThan(121);
            assertThat(footprint.get(1)).as("object nodes compared with the old six-day schema").isLessThan(44);
            assertThat(JSON.writeValueAsBytes(schema).length).as("serialized schema bytes against v2").isLessThan(12112);
            assertThat(footprint.get(2)).as("five enum values in each option's shared cost-item schema").isEqualTo(15);
            assertThat(footprint.get(3)).as("optional parameters").isZero();
        }
        assertThat(requests).hasSize(3);
        assertThat(footprints.stream().distinct().count()).isEqualTo(1L);
    }

    @Test
    void aProvider400IsLoggedAs400WithoutExposingItsBodyOrStartingCorrection() {
        responseStatus = 400;

        assertThatThrownBy(() -> gateway.recommend(BRIEF)).isInstanceOfSatisfying(Failure.class, failure -> {
            assertThat(failure.kind()).isEqualTo(FailureKind.UNAVAILABLE);
            assertThat(failure.diagnostic()).isEqualTo("LLM_GENERATION");
            assertThat(failure.getMessage()).doesNotContain(PRIVATE_TEXT, TEST_KEY);
        });

        assertThat(requests).hasSize(1);
        assertThat(logEntries.list).extracting(ILoggingEvent::getFormattedMessage)
                .anyMatch(message -> message.contains("upstreamStatus=400"));
        verifyNoInteractions(identities, places, fallback);
        assertProviderDetailsAreNotLogged();
    }

    private void assertWireContract(JsonNode sent, int optionCount) {
        assertWireContract(sent, optionCount, 6);
    }

    private void assertWireContract(JsonNode sent, int optionCount, int travelDays) {
        assertThat(sent.path("model").asText()).isEqualTo("contract-model");
        assertThat(sent.path("max_tokens").longValue()).isEqualTo(16000L);
        assertThat(sent.at("/output_config/effort").asText()).isEqualTo("high");
        assertThat(sent.at("/output_config/format/type").asText()).isEqualTo("json_schema");
        JsonNode schema = sent.at("/output_config/format/schema");
        assertStrictObjects(schema);
        JsonNode options = schema.at("/properties/options");
        assertRequiredObject(options, IntStream.rangeClosed(1, optionCount)
                .mapToObj(number -> "option" + number).toList());
        for (int number = 1; number <= optionCount; number++) {
            JsonNode optionSchema = options.path("properties").path("option" + number);
            assertRequiredObject(optionSchema,
                    List.of("city", "region", "countryCode", "reason", "days", "costs", "route"));
            JsonNode days = optionSchema.at("/properties/days");
            assertThat(days.path("type").asText()).isEqualTo("array");
            assertRequiredObject(days.path("items"), List.of("day", "summary"));
            assertThat(days.at("/items/properties/day/type").asText()).isEqualTo("integer");
            assertThat(days.at("/items/properties/summary/type").asText()).isEqualTo("string");
            assertThat(days.path("description").asText()).contains("maxItems " + travelDays);
            assertThat(days.has("maxItems")).isFalse();
            if (travelDays > 1) assertThat(days.has("minItems")).isFalse();
            JsonNode costs = optionSchema.at("/properties/costs");
            assertThat(costs.path("type").asText()).isEqualTo("array");
            JsonNode cost = costs.path("items");
            assertRequiredObject(cost, List.of("category", "min", "max", "basis"));
            assertThat(cost.at("/properties/min/type").asText()).isEqualTo("number");
            assertThat(cost.at("/properties/max/type").asText()).isEqualTo("number");
            List<String> categories = new ArrayList<>();
            for (JsonNode category : cost.at("/properties/category/enum")) categories.add(category.asText());
            assertThat(categories).containsExactlyInAnyOrderElementsOf(CATEGORIES);
            assertThat(costs.path("description").asText()).contains("minItems 5", "maxItems 5");
            assertThat(costs.has("minItems")).isFalse();
            assertThat(costs.has("maxItems")).isFalse();
        }
        assertThat(prompt(sent).path("travellers").intValue()).isEqualTo(5);
        assertThat(prompt(sent).path("travelDays").intValue()).isEqualTo(travelDays);
    }

    private void assertRequiredObject(JsonNode schema, List<String> fields) {
        assertThat(schema.path("type").asText()).isEqualTo("object");
        assertThat(schema.path("additionalProperties").isBoolean()).isTrue();
        assertThat(schema.path("additionalProperties").asBoolean()).isFalse();
        assertThat(schema.path("properties").size()).isEqualTo(fields.size());
        List<String> required = new ArrayList<>();
        for (JsonNode name : schema.path("required")) required.add(name.asText());
        assertThat(required).containsExactlyInAnyOrderElementsOf(fields);
        for (String field : fields) assertThat(schema.path("properties").has(field)).isTrue();
    }

    private void assertStrictObjects(JsonNode schema) {
        if ("object".equals(schema.path("type").asText())) {
            assertThat(schema.path("additionalProperties").isBoolean()).isTrue();
            assertThat(schema.path("additionalProperties").asBoolean()).isFalse();
            for (JsonNode child : schema.path("properties")) assertStrictObjects(child);
        }
        if (schema.has("items")) assertStrictObjects(schema.path("items"));
    }

    private JsonNode prompt(JsonNode request) {
        JsonNode content = request.at("/messages/0/content");
        return JSON.readTree(content.isTextual() ? content.asText() : content.path(0).path("text").asText());
    }

    private void assertThreePublicOptions(List<Option> options) {
        assertThreePublicOptions(options, 6);
    }

    private void assertThreePublicOptions(List<Option> options, int travelDays) {
        assertThat(options).hasSize(3);
        assertThat(options).extracting(Option::destination).doesNotHaveDuplicates();
        for (Option option : options) {
            assertThat(option.verifiedCountryCode()).isEqualTo("CN");
            assertThat(option.currency()).isEqualTo("AUD");
            assertThat(option.destinationLocation()).isNotNull();
            assertThat(option.days()).extracting(DayPlan::day)
                    .containsExactlyElementsOf(IntStream.rangeClosed(1, travelDays).boxed().toList());
            assertThat(option.days()).extracting(DayPlan::summary)
                    .allMatch(summary -> summary != null && !summary.isBlank());
            assertThat(option.costs()).extracting(CostEstimate::category)
                    .containsExactlyInAnyOrderElementsOf(CATEGORIES);
        }
    }

    private void assertProviderDetailsAreNotLogged() {
        assertThat(logEntries.list).extracting(ILoggingEvent::getFormattedMessage)
                .allMatch(message -> !message.contains(PRIVATE_TEXT) && !message.contains(TEST_KEY));
    }

    private ObjectNode option(String city) {
        return option(city, 6);
    }

    private ObjectNode option(String city, int travelDays) {
        String region = switch (city) {
            case "Beijing", "Shanghai" -> city;
            case "Xi'an" -> "Shaanxi Province";
            default -> "Sichuan";
        };
        ObjectNode value = JSON.createObjectNode().put("city", city).put("region", region)
                .put("countryCode", "CN").put("reason", PRIVATE_TEXT + " " + city);
        value.putArray("route").add("City museum").add("Old town");
        ArrayNode days = value.putArray("days");
        for (int day = 1; day <= travelDays; day++) days.addObject().put("day", day).put("summary", "Explore on day " + day);
        ArrayNode costs = value.putArray("costs");
        for (String category : CATEGORIES) costs.addObject().put("category", category).put("min", 1000).put("max", 2000)
                .put("basis", "Whole-group estimate for five travellers in AUD");
        return value;
    }

    private String answer(ObjectNode... options) {
        ObjectNode result = JSON.createObjectNode();
        ObjectNode slots = result.putObject("options");
        for (int index = 0; index < options.length; index++) slots.set("option" + (index + 1), options[index]);
        return JSON.writeValueAsString(result);
    }

    private List<Integer> schemaFootprint(JsonNode schema) {
        int properties = schema.path("properties").size();
        int objects = "object".equals(schema.path("type").asText()) ? 1 : 0;
        int enums = schema.path("enum").size();
        int optional = Math.max(0, properties - schema.path("required").size());
        List<JsonNode> children = new ArrayList<>();
        for (JsonNode child : schema.path("properties")) children.add(child);
        if (schema.has("items")) children.add(schema.path("items"));
        for (JsonNode child : children) {
            List<Integer> nested = schemaFootprint(child);
            properties += nested.get(0);
            objects += nested.get(1);
            enums += nested.get(2);
            optional += nested.get(3);
        }
        return List.of(properties, objects, enums, optional);
    }
}

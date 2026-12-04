package com.elec5619.tripplanner.destination;

import com.elec5619.tripplanner.exception.ExternalServiceException;
import com.elec5619.tripplanner.service.LlmProviderSettings;
import com.elec5619.tripplanner.service.LlmService;
import com.elec5619.tripplanner.service.PlaceSearchService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

import java.math.BigDecimal;
import java.net.SocketTimeoutException;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static com.elec5619.tripplanner.destination.DestinationRecommendationGateway.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** Covers the six-day China brief and five-day ANY-country brief from the live failure reports. */
class RecommendationRepairTest {
    private final JsonMapper json = JsonMapper.builder().build();
    private final LlmService llm = mock(LlmService.class);
    private final PlaceSearchService places = mock(PlaceSearchService.class);
    private final CityFallbackService fallback = mock(CityFallbackService.class);
    private final DestinationIdentityService identities = mock(DestinationIdentityService.class);
    private final LlmDestinationRecommendationGateway gateway = new LlmDestinationRecommendationGateway(
            llm, places, fallback, new LlmProviderSettings("test-key", "", ""));
    private final RecommendationRequest request = new RecommendationRequest("Sydney, Australia", 5,
            LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 6), new BigDecimal("15000"), "China", "AUD");

    @BeforeEach void knownCities() {
        gateway.setDestinationIdentities(identities);
        when(identities.unique(anyString(), eq("CN"), anyString())).thenAnswer(call -> {
            String name = call.getArgument(0);
            return switch (name) {
                case "Beijing" -> location("Beijing", "Beijing Municipality", 1816670L);
                case "Shanghai" -> location("Shanghai", "Shanghai Municipality", 1796236L);
                case "Xi'an" -> location("Xi'an", "Shaanxi", 1790630L);
                case "Hangzhou" -> location("Hangzhou", "Zhejiang", 1808926L);
                default -> throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,
                        "The city could not be verified uniquely.");
            };
        });
    }

    @AfterEach void clearAuthentication() { SecurityContextHolder.clearContext(); }

    @Test void twoValidOptionsAreKeptAndOnlyTheMissingSixDayOptionIsRequested() throws Exception {
        when(llm.generateJson(anyString(), anyString(), anyMap(), isNull()))
                .thenReturn(answer(option("Beijing"), option("Shanghai")), answer(option("Xi'an")));

        List<Option> result = gateway.recommend(request);

        assertThreeChinaOptions(result);
        assertThat(result).extracting(Option::reason).containsExactly("Original Beijing", "Original Shanghai", "Original Xi'an");
        assertThat(result.get(0).destinationLocation().providerId()).isEqualTo(1816670L);
        assertThat(result.get(0).budgetMax()).isEqualByComparingTo("10000.00");
        verify(identities, times(1)).unique("Beijing", "CN", "Beijing");
        verify(identities, times(1)).unique("Shanghai", "CN", "Shanghai");

        ArgumentCaptor<String> prompts = ArgumentCaptor.forClass(String.class);
        @SuppressWarnings("rawtypes") ArgumentCaptor<Map> schemas = ArgumentCaptor.forClass(Map.class);
        verify(llm, times(2)).generateJson(anyString(), prompts.capture(), schemas.capture(), isNull());
        JsonNode repair = json.readTree(prompts.getAllValues().get(1));
        assertThat(repair.path("requiredOptionCount").intValue()).isEqualTo(1);
        assertThat(repair.path("groupBudgetAUD").decimalValue()).isEqualByComparingTo("15000");
        assertThat(repair.path("travellers").intValue()).isEqualTo(5);
        assertThat(repair.path("travelDays").intValue()).isEqualTo(6);
        assertThat(repair.path("alreadyVerifiedDestinations").toString())
                .contains("Beijing Municipality", "Shanghai Municipality", "CN");
        JsonNode firstSchema = json.valueToTree(schemas.getAllValues().get(0));
        JsonNode repairSchema = json.valueToTree(schemas.getAllValues().get(1));
        assertThat(firstSchema.at("/properties/options/properties").size()).isEqualTo(3);
        assertThat(repairSchema.at("/properties/options/properties").size()).isEqualTo(1);
        assertThat(repairSchema.at("/properties/options/required").toString()).isEqualTo("[\"option1\"]");
        JsonNode daysSchema = repairSchema.at("/properties/options/properties/option1/properties/days");
        assertThat(daysSchema.path("type").asText()).isEqualTo("ARRAY");
        assertThat(daysSchema.path("minItems").intValue()).isEqualTo(6);
        assertThat(daysSchema.path("maxItems").intValue()).isEqualTo(6);
        assertThat(daysSchema.at("/items/properties/day/type").asText()).isEqualTo("INTEGER");
        assertThat(daysSchema.at("/items/properties/summary/type").asText()).isEqualTo("STRING");
        verifyNoInteractions(places, fallback);
    }

    @Test void anUnverifiedCityDoesNotDiscardTheOtherTwoVerifiedOptions() throws Exception {
        when(llm.generateJson(anyString(), anyString(), anyMap(), isNull()))
                .thenReturn(answer(option("Beijing"), option("Chengdu"), option("Shanghai")), answer(option("Xi'an")));

        List<Option> result = gateway.recommend(request);

        assertThreeChinaOptions(result);
        assertThat(result).extracting(Option::reason).containsExactly("Original Beijing", "Original Shanghai", "Original Xi'an");
        ArgumentCaptor<String> prompts = ArgumentCaptor.forClass(String.class);
        verify(llm, times(2)).generateJson(anyString(), prompts.capture(), anyMap(), isNull());
        JsonNode repair = json.readTree(prompts.getAllValues().get(1));
        JsonNode rejected = repair.path("validationFeedback").get(0);
        assertThat(rejected.path("optionIndex").intValue()).isEqualTo(2);
        assertThat(rejected.path("check").asText()).isEqualTo("CITY_NOT_VERIFIED");
        assertThat(rejected.path("city").asText()).isEqualTo("Chengdu");
        assertThat(rejected.path("region").asText()).isEqualTo("Sichuan");
        assertThat(rejected.path("countryCode").asText()).isEqualTo("CN");
    }

    @Test void extraOptionsAreTrimmedAfterThreeCompleteVerifiedDestinations() throws Exception {
        when(llm.generateJson(anyString(), anyString(), anyMap(), isNull())).thenReturn(
                answer(option("Beijing"), option("Shanghai"), option("Xi'an"), option("Hangzhou")));

        assertThreeChinaOptions(gateway.recommend(request));

        verify(llm, times(1)).generateJson(anyString(), anyString(), anyMap(), isNull());
        verify(identities, never()).unique(eq("Hangzhou"), anyString(), anyString());
    }

    @Test void repeatedOriginalsInCorrectionCannotOverwriteVerifiedCostsAndReasons() throws Exception {
        ObjectNode changed = option("Beijing");
        changed.put("reason", "Replacement that must be ignored");
        ((ObjectNode) changed.path("costs").get(0)).put("max", 999999);
        when(llm.generateJson(anyString(), anyString(), anyMap(), isNull())).thenReturn(
                answer(option("Beijing"), option("Shanghai")), answer(changed, option("Shanghai"), option("Xi'an")));

        List<Option> result = gateway.recommend(request);

        assertThreeChinaOptions(result);
        assertThat(result.get(0).reason()).isEqualTo("Original Beijing");
        assertThat(result.get(0).budgetMax()).isEqualByComparingTo("10000.00");
        verify(identities, times(1)).unique("Beijing", "CN", "Beijing");
    }

    @Test void duplicateDestinationsAreReplacedInsteadOfCountingAsThreeOptions() throws Exception {
        when(llm.generateJson(anyString(), anyString(), anyMap(), isNull())).thenReturn(
                answer(option("Beijing"), option("Beijing"), option("Shanghai")), answer(option("Xi'an")));

        List<Option> result = gateway.recommend(request);

        assertThreeChinaOptions(result);
        verify(llm, times(2)).generateJson(anyString(), anyString(), anyMap(), isNull());
    }

    @Test void invalidDayAndCostDataMustBeReplacedWithACompleteValidOption() throws Exception {
        ObjectNode invalidDays = option("Beijing");
        invalidDays.putArray("days").addObject().put("day", 1).put("summary", "Missing five days");
        when(llm.generateJson(anyString(), anyString(), anyMap(), isNull())).thenReturn(
                answer(invalidDays, option("Shanghai"), option("Xi'an")), answer(option("Beijing")));

        assertThreeChinaOptions(gateway.recommend(request));

        verify(identities, times(1)).unique("Beijing", "CN", "Beijing");
        ArgumentCaptor<String> prompts = ArgumentCaptor.forClass(String.class);
        verify(llm, times(2)).generateJson(anyString(), prompts.capture(), anyMap(), isNull());
        assertThat(prompts.getAllValues().get(1)).contains("DAY_OR_COST_COUNT");
    }

    @Test void failedCorrectionDoesNotTriggerAnEndlessGenerationLoop() {
        when(llm.generateJson(anyString(), anyString(), anyMap(), isNull())).thenReturn(
                answer(option("Beijing"), option("Shanghai")), answer(option("Chengdu")));

        assertThatThrownBy(() -> gateway.recommend(request)).isInstanceOfSatisfying(Failure.class, failure -> {
            assertThat(failure.kind()).isEqualTo(FailureKind.INVALID_RESPONSE);
            assertThat(failure.diagnostic()).isEqualTo("CITY_NOT_VERIFIED");
        });

        verify(llm, times(2)).generateJson(anyString(), anyString(), anyMap(), isNull());
    }

    @Test void emptyCorrectionDoesNotReturnAPartialRecommendationSet() {
        when(llm.generateJson(anyString(), anyString(), anyMap(), isNull())).thenReturn(
                answer(option("Beijing"), option("Shanghai")), answer());

        assertThatThrownBy(() -> gateway.recommend(request)).isInstanceOfSatisfying(Failure.class,
                failure -> assertThat(failure.diagnostic()).isEqualTo("OPTION_COUNT"));

        verify(llm, times(2)).generateJson(anyString(), anyString(), anyMap(), isNull());
    }

    @Test void correctionCannotRelaxTheHardCountryFilter() {
        ObjectNode wrongCountry = option("Xi'an");
        wrongCountry.put("countryCode", "AU");
        when(llm.generateJson(anyString(), anyString(), anyMap(), isNull())).thenReturn(
                answer(option("Beijing"), option("Shanghai")), answer(wrongCountry));

        assertThatThrownBy(() -> gateway.recommend(request)).isInstanceOfSatisfying(Failure.class,
                failure -> assertThat(failure.diagnostic()).isEqualTo("COUNTRY_MISMATCH"));

        verify(llm, times(2)).generateJson(anyString(), anyString(), anyMap(), isNull());
        verify(identities, never()).unique(anyString(), eq("AU"), anyString());
    }

    @Test void bothGenerationsConsumeTheExistingPerUserQuota() throws Exception {
        authenticate();
        when(llm.generateJson(anyString(), anyString(), anyMap(), isNull())).thenAnswer(call ->
                json.readTree((String) call.getArgument(1)).path("correction").asBoolean(false)
                        ? answer(option("Xi'an")) : answer(option("Beijing"), option("Shanghai")));

        for (int i = 0; i < 3; i++) assertThreeChinaOptions(gateway.recommend(request));
        assertThatThrownBy(() -> gateway.recommend(request)).isInstanceOfSatisfying(Failure.class,
                failure -> assertThat(failure.kind()).isEqualTo(FailureKind.RATE_LIMITED));

        verify(llm, times(6)).generateJson(anyString(), anyString(), anyMap(), isNull());
    }

    @Test void quotaCanStopCorrectionBeforeAnySeventhPaidCall() throws Exception {
        authenticate();
        when(llm.generateJson(anyString(), anyString(), anyMap(), isNull())).thenReturn(
                answer(option("Beijing"), option("Shanghai"), option("Xi'an")));
        for (int i = 0; i < 5; i++) gateway.recommend(request);
        doReturn(answer(option("Beijing"), option("Shanghai"))).when(llm)
                .generateJson(anyString(), anyString(), anyMap(), isNull());

        assertThatThrownBy(() -> gateway.recommend(request)).isInstanceOfSatisfying(Failure.class,
                failure -> assertThat(failure.kind()).isEqualTo(FailureKind.RATE_LIMITED));

        verify(llm, times(6)).generateJson(anyString(), anyString(), anyMap(), isNull());
    }

    @Test void transientInitialVerificationFailureReusesAnswerWithoutPaidCorrection() throws Exception {
        authenticate();
        when(llm.generateJson(anyString(), anyString(), anyMap(), isNull())).thenReturn(
                answer(option("Beijing"), option("Shanghai"), option("Xi'an")));
        doThrow(timeout()).doReturn(location("Beijing", "Beijing Municipality", 1816670L))
                .when(identities).unique("Beijing", "CN", "Beijing");

        assertThatThrownBy(() -> gateway.recommend(request)).isInstanceOfSatisfying(Failure.class,
                failure -> assertThat(failure.kind()).isEqualTo(FailureKind.TIMEOUT));
        assertThreeChinaOptions(gateway.recommend(request));

        verify(llm, times(1)).generateJson(anyString(), anyString(), anyMap(), isNull());
    }

    @Test void transientCorrectionVerificationRetainsOriginalsAndResumesWithoutThirdGeneration() throws Exception {
        authenticate();
        when(llm.generateJson(anyString(), anyString(), anyMap(), isNull())).thenReturn(
                answer(option("Beijing"), option("Chengdu"), option("Shanghai")),
                answer(option("Beijing"), option("Shanghai"), option("Xi'an")));
        doThrow(timeout()).doReturn(location("Xi'an", "Shaanxi", 1790630L))
                .when(identities).unique("Xi'an", "CN", "Shaanxi");

        assertThatThrownBy(() -> gateway.recommend(request)).isInstanceOfSatisfying(Failure.class,
                failure -> assertThat(failure.kind()).isEqualTo(FailureKind.TIMEOUT));
        List<Option> result = gateway.recommend(request);

        assertThreeChinaOptions(result);
        assertThat(result).extracting(Option::reason).containsExactly("Original Beijing", "Original Shanghai", "Original Xi'an");
        verify(llm, times(2)).generateJson(anyString(), anyString(), anyMap(), isNull());
        verify(identities, times(1)).unique("Chengdu", "CN", "Sichuan");
    }

    @Test void anUnverifiedCachedCorrectionStillCannotGenerateAThirdAnswer() {
        authenticate();
        when(llm.generateJson(anyString(), anyString(), anyMap(), isNull())).thenReturn(
                answer(option("Beijing"), option("Shanghai")), answer(option("Xi'an")));
        doThrow(timeout()).doThrow(new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY))
                .when(identities).unique("Xi'an", "CN", "Shaanxi");

        assertThatThrownBy(() -> gateway.recommend(request)).isInstanceOfSatisfying(Failure.class,
                failure -> assertThat(failure.kind()).isEqualTo(FailureKind.TIMEOUT));
        assertThatThrownBy(() -> gateway.recommend(request)).isInstanceOfSatisfying(Failure.class,
                failure -> assertThat(failure.diagnostic()).isEqualTo("CITY_NOT_VERIFIED"));

        verify(llm, times(2)).generateJson(anyString(), anyString(), anyMap(), isNull());
    }

    @Test void malformedCorrectionClearsAnOlderPendingAnswerInsteadOfRepeatedlyRepairingIt() throws Exception {
        authenticate();
        when(llm.generateJson(anyString(), anyString(), anyMap(), isNull())).thenReturn(
                answer(option("Beijing"), option("Shanghai")), "not valid JSON",
                answer(option("Beijing"), option("Shanghai"), option("Xi'an")));
        doThrow(timeout()).doReturn(location("Beijing", "Beijing Municipality", 1816670L))
                .when(identities).unique("Beijing", "CN", "Beijing");

        assertThatThrownBy(() -> gateway.recommend(request)).isInstanceOfSatisfying(Failure.class,
                failure -> assertThat(failure.kind()).isEqualTo(FailureKind.TIMEOUT));
        assertThatThrownBy(() -> gateway.recommend(request)).isInstanceOfSatisfying(Failure.class,
                failure -> assertThat(failure.diagnostic()).isEqualTo("JSON_OR_PROCESSING_ERROR"));
        assertThreeChinaOptions(gateway.recommend(request));

        ArgumentCaptor<String> prompts = ArgumentCaptor.forClass(String.class);
        verify(llm, times(3)).generateJson(anyString(), prompts.capture(), anyMap(), isNull());
        assertThat(json.readTree(prompts.getAllValues().get(1)).path("correction").asBoolean(false)).isTrue();
        // A later explicit retry starts a new generation; it cannot spend another repair on the old answer.
        assertThat(json.readTree(prompts.getAllValues().get(2)).has("correction")).isFalse();
        assertThat(json.readTree(prompts.getAllValues().get(2)).path("requiredOptionCount").intValue()).isEqualTo(3);
    }

    @Test void fixedOptionKeysWithCompactArraysProduceTheExistingDayAndCostContract() throws Exception {
        when(llm.generateJson(anyString(), anyString(), anyMap(), isNull())).thenReturn(
                fixedSlotAnswer(option("Beijing"), option("Shanghai"), option("Xi'an")));

        List<Option> result = gateway.recommend(request);

        assertThreeChinaOptions(result);
        assertThat(result.get(0).budgetMin()).isEqualByComparingTo("5000.00");
        assertThat(result.get(0).budgetMax()).isEqualByComparingTo("10000.00");
        assertThat(result.get(0).days().get(5).summary()).isEqualTo("Outline for day 6");
        assertThat(result.get(0).costs().get(0).category()).isEqualTo("RETURN_TRANSPORT");
        verify(llm, times(1)).generateJson(anyString(), anyString(), anyMap(), isNull());
    }

    @Test void largeDayNumbersCannotOverflowIntoAnOtherwiseValidDailyPlan() {
        ObjectNode invalidDay = option("Beijing");
        ((ObjectNode) invalidDay.get("days").get(0)).put("day", 4294967297L);
        when(llm.generateJson(anyString(), anyString(), anyMap(), isNull())).thenReturn(
                fixedSlotAnswer(invalidDay, option("Shanghai"), option("Xi'an")), fixedSlotAnswer(invalidDay));

        assertThatThrownBy(() -> gateway.recommend(request)).isInstanceOfSatisfying(Failure.class,
                failure -> assertThat(failure.diagnostic()).isEqualTo("DAY_NUMBERING"));

        verify(identities, never()).unique(eq("Beijing"), anyString(), anyString());
        verify(llm, times(2)).generateJson(anyString(), anyString(), anyMap(), isNull());
    }

    @Test void incompleteKeyedDaysAreReplacedWithoutInventingMissingSummaries() throws Exception {
        ObjectNode incomplete = keyedOption(option("Beijing"));
        ((ObjectNode) incomplete.get("days")).remove("day6");
        when(llm.generateJson(anyString(), anyString(), anyMap(), isNull())).thenReturn(
                keyedAnswer(incomplete, option("Shanghai"), option("Xi'an")), keyedAnswer(option("Beijing")));

        List<Option> result = gateway.recommend(request);

        assertThreeChinaOptions(result);
        assertThat(result.get(2).days().get(5).summary()).isEqualTo("Outline for day 6");
        verify(identities, times(1)).unique("Beijing", "CN", "Beijing");
        verify(llm, times(2)).generateJson(anyString(), anyString(), anyMap(), isNull());
    }

    @Test void incompleteKeyedCostsDoNotReceiveDefaultAmountsOrCategories() {
        ObjectNode incomplete = keyedOption(option("Beijing"));
        ((ObjectNode) incomplete.get("costs").get("MEALS")).remove("max");
        when(llm.generateJson(anyString(), anyString(), anyMap(), isNull())).thenReturn(
                keyedAnswer(incomplete, option("Shanghai"), option("Xi'an")), keyedAnswer(incomplete));

        assertThatThrownBy(() -> gateway.recommend(request)).isInstanceOfSatisfying(Failure.class,
                failure -> assertThat(failure.diagnostic()).isEqualTo("COST_CATEGORY_OR_RANGE"));

        verify(identities, never()).unique(eq("Beijing"), anyString(), anyString());
        verify(llm, times(2)).generateJson(anyString(), anyString(), anyMap(), isNull());
    }

    @Test void keyedResponseCannotUseEmptyCityOrReasonAsAPlaceholder() {
        ObjectNode emptyReason = option("Beijing").put("reason", " ");
        ObjectNode emptyCity = option("Beijing").put("city", "");
        when(llm.generateJson(anyString(), anyString(), anyMap(), isNull())).thenReturn(
                keyedAnswer(emptyReason, option("Shanghai"), option("Xi'an")), keyedAnswer(emptyCity));

        assertThatThrownBy(() -> gateway.recommend(request)).isInstanceOfSatisfying(Failure.class,
                failure -> assertThat(failure.diagnostic()).isEqualTo("TEXT_FIELD_city"));

        verify(identities, never()).unique(eq("Beijing"), anyString(), anyString());
        verify(llm, times(2)).generateJson(anyString(), anyString(), anyMap(), isNull());
    }

    @Test void keyedCorrectionPendingAnswerKeepsVerifiedOriginalsAndNeverRegeneratesOnLookupRetry() throws Exception {
        authenticate();
        when(llm.generateJson(anyString(), anyString(), anyMap(), isNull())).thenReturn(
                keyedAnswer(option("Beijing"), option("Chengdu"), option("Shanghai")), keyedAnswer(option("Xi'an")));
        doThrow(timeout()).doReturn(location("Xi'an", "Shaanxi", 1790630L))
                .when(identities).unique("Xi'an", "CN", "Shaanxi");

        assertThatThrownBy(() -> gateway.recommend(request)).isInstanceOfSatisfying(Failure.class,
                failure -> assertThat(failure.kind()).isEqualTo(FailureKind.TIMEOUT));
        List<Option> result = gateway.recommend(request);

        assertThreeChinaOptions(result);
        assertThat(result).extracting(Option::reason).containsExactly("Original Beijing", "Original Shanghai", "Original Xi'an");
        verify(llm, times(2)).generateJson(anyString(), anyString(), anyMap(), isNull());
        verify(identities, times(1)).unique("Chengdu", "CN", "Sichuan");
    }

    @Test void keyedOptionNamesMustBeTheRequiredSlotsInsteadOfArbitraryFields() {
        ObjectNode root = json.createObjectNode();
        root.putObject("options").set("someDestination", keyedOption(option("Beijing")));
        when(llm.generateJson(anyString(), anyString(), anyMap(), isNull())).thenReturn(json.writeValueAsString(root));

        assertThatThrownBy(() -> gateway.recommend(request)).isInstanceOfSatisfying(Failure.class,
                failure -> assertThat(failure.diagnostic()).isEqualTo("OPTIONS_SHAPE"));

        verifyNoInteractions(identities);
    }

    @Test void anyCountryFiveDayRepairUsesCanonicalRegionsFromTheFailedLookups() throws Exception {
        stubAnyCountryCities();
        when(llm.generateJson(anyString(), anyString(), anyMap(), isNull())).thenReturn(
                fixedSlotAnswer(fiveDayOption("Singapore", "SG", "Central Singapore"),
                        fiveDayOption("Wellington", "NZ", "Wellington"), fiveDayOption("Hobart", "AU", "Tasmania")),
                fixedSlotAnswer(fiveDayOption("Singapore", "SG", ""), fiveDayOption("Wellington", "NZ", "Wellington Region")));

        List<Option> result = gateway.recommend(anyCountryRequest());

        assertThat(result).hasSize(3);
        assertThat(result).extracting(option -> option.destinationLocation().name())
                .containsExactly("Hobart", "Singapore", "Wellington");
        assertThat(result.get(0).reason()).isEqualTo("Original Hobart");
        assertThat(result.get(1).destinationLocation().region()).isEmpty();
        assertThat(result.get(2).destinationLocation().region()).isEqualTo("Wellington Region");
        for (Option option : result) {
            assertThat(option.days()).extracting(DayPlan::day).containsExactly(1, 2, 3, 4, 5);
            assertThat(option.costs()).hasSize(5);
        }
        ArgumentCaptor<String> prompts = ArgumentCaptor.forClass(String.class);
        verify(llm, times(2)).generateJson(anyString(), prompts.capture(), anyMap(), isNull());
        JsonNode repair = json.readTree(prompts.getAllValues().get(1));
        assertThat(repair.path("countryCode").asText()).isEqualTo("ANY");
        assertThat(repair.path("requiredOptionCount").intValue()).isEqualTo(2);
        JsonNode singapore = repair.path("validationFeedback").get(0);
        assertThat(singapore.path("verificationReason").asText()).isEqualTo("REGION_MISMATCH");
        assertThat(singapore.at("/candidateHints/0/city").asText()).isEqualTo("Singapore");
        assertThat(singapore.at("/candidateHints/0/countryCode").asText()).isEqualTo("SG");
        assertThat(singapore.at("/candidateHints/0/region").asText()).isEmpty();
        assertThat(singapore.at("/candidateHints/0").size()).isEqualTo(3); // No IDs or coordinates.
        assertThat(repair.at("/validationFeedback/1/candidateHints/0/region").asText()).isEqualTo("Wellington Region");
        verify(identities, times(1)).unique("Hobart", "AU", "Tasmania");
        verify(identities, times(1)).unique("Singapore", "SG", "");
        verify(identities, times(1)).unique("Wellington", "NZ", "Wellington Region");
        verify(identities, never()).search(anyString(), anyString());
    }

    @Test void foreignProviderHintsCannotRelaxTheCountryFilterDuringCorrection() {
        var foreign = new DestinationLocation("Sydney", "New South Wales", "AU", -33.86, 151.20, 2147714L);
        doThrow(new DestinationIdentityService.ResolutionException("CITY_NOT_FOUND", List.of(foreign)))
                .when(identities).unique("Chengdu", "CN", "Sichuan");
        when(llm.generateJson(anyString(), anyString(), anyMap(), isNull())).thenReturn(
                fixedSlotAnswer(option("Beijing"), option("Shanghai"), option("Chengdu")),
                fixedSlotAnswer(option("Sydney").put("countryCode", "AU").put("region", "New South Wales")));

        assertThatThrownBy(() -> gateway.recommend(request)).isInstanceOfSatisfying(Failure.class,
                failure -> assertThat(failure.diagnostic()).isEqualTo("COUNTRY_MISMATCH"));

        ArgumentCaptor<String> prompts = ArgumentCaptor.forClass(String.class);
        verify(llm, times(2)).generateJson(anyString(), prompts.capture(), anyMap(), isNull());
        JsonNode repair = json.readTree(prompts.getAllValues().get(1));
        assertThat(repair.at("/validationFeedback/0/candidateHints").size()).isZero();
        verify(identities, never()).unique(anyString(), eq("AU"), anyString());
    }

    @Test void anAmbiguousCityRemainsRejectedWhenTheModelRepeatsItAfterGroundedFeedback() {
        stubAnyCountryCities();
        when(identities.unique("Hanoi", "VN", "Hanoi")).thenThrow(
                new DestinationIdentityService.ResolutionException("AMBIGUOUS_CITY", List.of()));
        when(llm.generateJson(anyString(), anyString(), anyMap(), isNull())).thenReturn(
                fixedSlotAnswer(fiveDayOption("Hanoi", "VN", "Hanoi"), fiveDayOption("Hobart", "AU", "Tasmania"),
                        fiveDayOption("Wellington", "NZ", "Wellington Region")),
                fixedSlotAnswer(fiveDayOption("Hanoi", "VN", "Hanoi")));

        assertThatThrownBy(() -> gateway.recommend(anyCountryRequest())).isInstanceOfSatisfying(Failure.class,
                failure -> assertThat(failure.diagnostic()).isEqualTo("CITY_NOT_VERIFIED"));

        ArgumentCaptor<String> prompts = ArgumentCaptor.forClass(String.class);
        verify(llm, times(2)).generateJson(anyString(), prompts.capture(), anyMap(), isNull());
        JsonNode repair = json.readTree(prompts.getAllValues().get(1));
        assertThat(repair.at("/validationFeedback/0/verificationReason").asText()).isEqualTo("AMBIGUOUS_CITY");
        assertThat(repair.at("/validationFeedback/0/candidateHints").size()).isZero();
        verify(identities, times(2)).unique("Hanoi", "VN", "Hanoi");
    }

    private RecommendationRequest anyCountryRequest() {
        return new RecommendationRequest("Sydney, Australia", 5, LocalDate.of(2026, 12, 1),
                LocalDate.of(2026, 12, 5), new BigDecimal("15000"), null, "AUD");
    }

    private ObjectNode fiveDayOption(String city, String country, String region) {
        ObjectNode value = option(city).put("countryCode", country).put("region", region);
        var days = value.putArray("days");
        for (int day = 1; day <= 5; day++) days.addObject().put("day", day).put("summary", "Outline for day " + day);
        return value;
    }

    private void stubAnyCountryCities() {
        var singapore = new DestinationLocation("Singapore", "", "SG", 1.29, 103.85, 1880252L);
        var wellington = new DestinationLocation("Wellington", "Wellington Region", "NZ", -41.29, 174.78, 2179537L);
        var hobart = new DestinationLocation("Hobart", "Tasmania", "AU", -42.88, 147.32, 2163355L);
        when(identities.unique(eq("Singapore"), eq("SG"), anyString())).thenAnswer(call -> {
            if (((String) call.getArgument(2)).isEmpty()) return singapore;
            throw new DestinationIdentityService.ResolutionException("REGION_MISMATCH", List.of(singapore));
        });
        when(identities.unique(eq("Wellington"), eq("NZ"), anyString())).thenAnswer(call -> {
            if ("Wellington Region".equals(call.getArgument(2))) return wellington;
            throw new DestinationIdentityService.ResolutionException("REGION_MISMATCH", List.of(wellington));
        });
        when(identities.unique("Hobart", "AU", "Tasmania")).thenReturn(hobart);
    }

    private static void authenticate() {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("traveller", null, List.of()));
    }

    private static ExternalServiceException timeout() {
        return new ExternalServiceException("city lookup", "provider detail must stay private", new SocketTimeoutException());
    }

    private static DestinationLocation location(String city, String region, long id) {
        return new DestinationLocation(city, region, "CN", 34.2, 108.9, id);
    }

    private ObjectNode option(String city) {
        String region = switch (city) {
            case "Beijing", "Shanghai" -> city;
            case "Xi'an" -> "Shaanxi";
            case "Hangzhou" -> "Zhejiang";
            default -> "Sichuan";
        };
        ObjectNode option = json.createObjectNode().put("city", city).put("region", region)
                .put("countryCode", "CN").put("reason", "Original " + city);
        option.putArray("route").add("City museum").add("Old town");
        var days = option.putArray("days");
        for (int day = 1; day <= 6; day++) days.addObject().put("day", day).put("summary", "Outline for day " + day);
        var costs = option.putArray("costs");
        for (String category : DestinationRecommendationService.COST_CATEGORIES)
            costs.addObject().put("category", category).put("min", 1000).put("max", 2000)
                    .put("basis", "Whole-group AUD estimate with stated local price assumptions");
        return option;
    }

    private String answer(ObjectNode... options) {
        ObjectNode root = json.createObjectNode();
        var values = root.putArray("options");
        for (ObjectNode option : options) values.add(option);
        return json.writeValueAsString(root);
    }

    private String keyedAnswer(ObjectNode... options) {
        ObjectNode root = json.createObjectNode();
        var values = root.putObject("options");
        for (int index = 0; index < options.length; index++) values.set("option" + (index + 1), keyedOption(options[index]));
        return json.writeValueAsString(root);
    }

    private String fixedSlotAnswer(ObjectNode... options) {
        ObjectNode root = json.createObjectNode();
        var values = root.putObject("options");
        for (int index = 0; index < options.length; index++) values.set("option" + (index + 1), options[index]);
        return json.writeValueAsString(root);
    }

    private ObjectNode keyedOption(ObjectNode source) {
        ObjectNode copy = source.deepCopy();
        if (source.get("days").isArray()) {
            var days = copy.putObject("days");
            for (JsonNode day : source.get("days"))
                days.putObject("day" + day.get("day").intValue()).set("summary", day.get("summary"));
        }
        if (source.get("costs").isArray()) {
            var costs = copy.putObject("costs");
            for (JsonNode cost : source.get("costs")) {
                ObjectNode value = ((ObjectNode) cost).deepCopy();
                value.remove("category");
                costs.set(cost.get("category").asText(), value);
            }
        }
        return copy;
    }

    private static void assertThreeChinaOptions(List<Option> options) {
        assertThat(options).hasSize(3);
        assertThat(options).extracting(Option::destination).doesNotHaveDuplicates();
        for (Option option : options) {
            assertThat(option.verifiedCountryCode()).isEqualTo("CN");
            assertThat(option.destinationLocation()).isNotNull();
            assertThat(option.days()).extracting(DayPlan::day).containsExactly(1, 2, 3, 4, 5, 6);
            assertThat(option.costs()).extracting(CostEstimate::category)
                    .containsExactlyInAnyOrderElementsOf(DestinationRecommendationService.COST_CATEGORIES);
        }
    }
}

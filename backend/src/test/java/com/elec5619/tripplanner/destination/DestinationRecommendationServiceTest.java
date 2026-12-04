package com.elec5619.tripplanner.destination;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;
import static com.elec5619.tripplanner.destination.DestinationRecommendationGateway.*;
import static org.assertj.core.api.Assertions.*;

class DestinationRecommendationServiceTest {
    private List<DayPlan> days() {
        return java.util.stream.IntStream.rangeClosed(1, 4).mapToObj(day -> new DayPlan(day, "Explore gardens and neighbourhoods")).toList();
    }
    private List<CostEstimate> costs(BigDecimal low, BigDecimal high) {
        return java.util.stream.IntStream.range(0, 5).mapToObj(i -> new CostEstimate(
                DestinationRecommendationService.COST_CATEGORIES.get(i), i == 0 ? low : BigDecimal.ZERO,
                i == 0 ? high : BigDecimal.ZERO, "Fixture estimate for the group")).toList();
    }
    private RecommendationRequest brief() {
        return new RecommendationRequest(" Sydney ", 3, LocalDate.of(2026,11,1),
                LocalDate.of(2026,11,4), new BigDecimal("3000.00"), " Japan ", "AUD");
    }
    private Option option(String name) {
        return new Option(name, "A compact route with gardens.", new BigDecimal("1500.00"),
                new BigDecimal("2400.00"), "AUD", List.of("Centre", "Gardens"), "JP", days(), costs(new BigDecimal("1500.00"), new BigDecimal("2400.00")));
    }
    private List<Option> options() { return List.of(option("Kyoto"), option("Osaka"), option("Tokyo")); }
    private DestinationRecommendationGateway gateway(List<Option> output, AtomicInteger calls) {
        return new DestinationRecommendationGateway() {
            public boolean available() { return true; }
            public List<Option> recommend(RecommendationRequest request) {
                calls.incrementAndGet();
                assertThat(request.departure()).isEqualTo("Sydney");
                assertThat(request.country()).isEqualTo("Japan");
                assertThat(request.budget()).isEqualByComparingTo("3000.00");
                return output;
            }
        };
    }
    private void status(Runnable action, int expected) {
        assertThatThrownBy(action::run).isInstanceOfSatisfying(ResponseStatusException.class,
                failure -> assertThat(failure.getStatusCode().value()).isEqualTo(expected));
    }
    @Test void missingAdapterHasExplicitUnavailableStatusAndRejectsGeneration() {
        var service = new DestinationRecommendationService(List.of());
        assertThat(service.status().available()).isFalse();
        status(() -> service.recommend(brief()), 503);
    }
    @Test void validatesInputBeforeCallingAnyProvider() {
        AtomicInteger calls = new AtomicInteger();
        var service = new DestinationRecommendationService(List.of(gateway(options(), calls)));
        var valid = brief();
        for (var invalid : List.of(
                new RecommendationRequest(" ", valid.groupSize(), valid.startDate(), valid.endDate(), valid.budget(), null, "AUD"),
                new RecommendationRequest("Sydney", 0, valid.startDate(), valid.endDate(), valid.budget(), null, "AUD"),
                new RecommendationRequest("Sydney", valid.groupSize(), valid.endDate(), valid.startDate(), valid.budget(), null, "AUD"),
                new RecommendationRequest("Sydney", valid.groupSize(), valid.startDate(), valid.startDate().plusDays(30), valid.budget(), null, "AUD"),
                new RecommendationRequest("Sydney", valid.groupSize(), valid.startDate(), valid.endDate(), new BigDecimal("1.001"), null, "AUD"),
                new RecommendationRequest("Sydney", valid.groupSize(), valid.startDate(), valid.endDate(), valid.budget(), null, "USD"))) {
            status(() -> service.recommend(invalid), 400);
        }
        status(() -> service.recommend(null), 400);
        assertThat(calls).hasValue(0);
    }
    @Test void returnsThreeOptionsAndDoesNotMutateEnteredBudget() {
        AtomicInteger calls = new AtomicInteger();
        var service = new DestinationRecommendationService(List.of(gateway(options(), calls)));
        var input = brief();
        assertThat(service.recommend(input).options()).hasSize(3);
        assertThat(input.budget()).isEqualByComparingTo("3000.00");
        assertThat(calls).hasValue(1);
    }
    @Test void rejectsDuplicateIncompleteAndInvalidEstimatesWithoutReturningPartialResults() {
        List<List<Option>> invalid = new ArrayList<>();
        invalid.add(List.of(option("Kyoto")));
        invalid.add(List.of(option("Kyoto"), option(" kyoto "), option("Tokyo")));
        invalid.add(List.of(option("Kyoto"), option("Osaka"),
                new Option("Tokyo", "Reason", new BigDecimal("2400"), new BigDecimal("1500"), "AUD", List.of("Centre"), "JP", days(), costs(new BigDecimal("2400"), new BigDecimal("1500")))));
        invalid.add(List.of(option("Kyoto"), option("Osaka"),
                new Option("Tokyo", "Reason", BigDecimal.ONE, BigDecimal.TEN, "AUD", List.of(), "JP", days(), costs(BigDecimal.ONE, BigDecimal.TEN))));
        for (var output : invalid) {
            var service = new DestinationRecommendationService(List.of(gateway(output, new AtomicInteger())));
            status(() -> service.recommend(brief()), 502);
        }
    }
    @Test void mapsProviderFailuresWithoutRetryingOrExposingProviderDetails() {
        for (FailureKind kind : FailureKind.values()) {
            AtomicInteger calls = new AtomicInteger();
            DestinationRecommendationGateway provider = new DestinationRecommendationGateway() {
                public boolean available() { return true; }
                public List<Option> recommend(RecommendationRequest request) throws Failure {
                    calls.incrementAndGet(); throw new Failure(kind);
                }
            };
            var service = new DestinationRecommendationService(List.of(provider));
            int expected = switch (kind) { case TIMEOUT -> 504; case RATE_LIMITED -> 429;
                case UNAVAILABLE -> 503; case INVALID_RESPONSE -> 502; case NO_MATCHES -> 422; };
            status(() -> service.recommend(brief()), expected);
            assertThat(calls).hasValue(1);
        }
    }
    @Test void ambiguousAdaptersFailClosedRatherThanPickingOneByChance() {
        var provider = gateway(options(), new AtomicInteger());
        var service = new DestinationRecommendationService(List.of(provider, provider));
        assertThat(service.status().available()).isFalse();
        status(() -> service.recommend(brief()), 503);
    }
    private DestinationRecommendationService serviceReturning(List<Option> output) {
        return new DestinationRecommendationService(List.of(new DestinationRecommendationGateway() {
            public boolean available() { return true; }
            public List<Option> recommend(RecommendationRequest request) { return output; }
        }));
    }
    private RecommendationRequest countryBrief(String country) {
        var input = brief();
        return new RecommendationRequest(input.departure(), input.groupSize(), input.startDate(),
                input.endDate(), input.budget(), country, input.currency());
    }
    private Option changed(Option option, String max, String countryCode) {
        return new Option(option.destination(), option.reason(), option.budgetMin(),
                new BigDecimal(max), option.currency(), option.route(), countryCode, days(), costs(option.budgetMin(), new BigDecimal(max)));
    }
    @Test void withinBudgetOptionsComeFirstAndExcessIsSortedWithoutChangingCosts() {
        var original = options();
        var output = List.of(changed(original.get(0), "3400", "JP"),
                changed(original.get(1), "2900", "JP"), changed(original.get(2), "3100", "JP"));
        var input = brief();
        var result = serviceReturning(output).recommend(input).options();
        assertThat(result).extracting(Option::destination).containsExactly(
                original.get(1).destination(), original.get(2).destination(), original.get(0).destination());
        assertThat(result.get(2).budgetMax()).isEqualByComparingTo("3400");
        assertThat(input.budget()).isEqualByComparingTo("3000");
    }
    @Test void allOverBudgetOptionsAreStillReturnedClosestFirst() {
        var original = options();
        var output = List.of(changed(original.get(0), "3400", "JP"),
                changed(original.get(1), "3200", "JP"), changed(original.get(2), "3100", "JP"));
        assertThat(serviceReturning(output).recommend(brief()).options())
                .extracting(Option::destination).containsExactly(
                        original.get(2).destination(), original.get(1).destination(), original.get(0).destination());
    }
    @Test void acceptsAnUpperEstimateExactlyEqualToTheGroupBudget() {
        var output = options().stream().map(option -> changed(option, "3000.00", "JP")).toList();
        assertThat(serviceReturning(output).recommend(brief()).options()).hasSize(3);
    }
    @Test void rejectsWrongCountryMetadataRatherThanTrustingDestinationText() {
        var output = new ArrayList<>(options());
        output.set(2, new Option("Tokyo, Japan", "Reason", new BigDecimal("1500"),
                new BigDecimal("2400"), "AUD", List.of("Centre"), "AU", days(), costs(new BigDecimal("1500"), new BigDecimal("2400"))));
        status(() -> serviceReturning(output).recommend(brief()), 502);
    }
    @Test void missingOrInvalidCountryMetadataFailsClosedWithoutAFilterToo() {
        for (String code : java.util.Arrays.asList(null, "", "ZZ", "Japan")) {
            var output = new ArrayList<>(options());
            output.set(2, changed(output.get(2), "2400.00", code));
            status(() -> serviceReturning(output).recommend(brief()), 502);
            status(() -> serviceReturning(output).recommend(countryBrief(null)), 502);
        }
    }
    @Test void equivalentCountryNamesAndCodesMatchAndAnAbsentFilterAllowsMixedCountries() {
        var service = serviceReturning(options());
        for (String country : List.of("Japan", "JP", "jpn", "日本", " Japan ")) {
            assertThat(service.recommend(countryBrief(country)).options()).hasSize(3);
        }
        var mixed = new ArrayList<>(options());
        mixed.set(2, new Option("Sydney, Australia", "Reason", new BigDecimal("1500"),
                new BigDecimal("2400"), "AUD", List.of("Harbour"), "AU", days(), costs(new BigDecimal("1500"), new BigDecimal("2400"))));
        assertThat(serviceReturning(mixed).recommend(countryBrief(null)).options()).hasSize(3);
    }
    @Test void invalidCountryIsRejectedBeforeAnyAdapterCall() {
        var calls = new AtomicInteger();
        var service = new DestinationRecommendationService(List.of(gateway(options(), calls)));
        status(() -> service.recommend(countryBrief("Atlantis")), 400);
        assertThat(calls).hasValue(0);
    }
    @Test void countryVerificationMetadataNeverChangesThePublicDisplayContract() {
        var result = serviceReturning(options()).recommend(brief());
        var mapper = tools.jackson.databind.json.JsonMapper.builder().build();
        var first = mapper.readTree(mapper.writeValueAsString(result)).get("options").get(0);
        assertThat(first.size()).isEqualTo(9);
        for (String field : List.of("destination", "reason", "budgetMin", "budgetMax", "currency", "route", "days", "costs", "destinationLocation")) {
            assertThat(first.has(field)).as(field).isTrue();
        }
        assertThat(first.has("verifiedCountryCode")).isFalse();
    }

    @Test void rejectsMissingDayDuplicateCategoryAndUnreconciledTotal() {
        Option valid = option("Kyoto");
        var duplicate = new ArrayList<>(valid.costs()); duplicate.set(4, duplicate.get(0));
        for (Option invalid : List.of(
                new Option(valid.destination(), valid.reason(), valid.budgetMin(), valid.budgetMax(), "AUD", valid.route(), "JP", days().subList(0, 3), valid.costs()),
                new Option(valid.destination(), valid.reason(), valid.budgetMin(), valid.budgetMax(), "AUD", valid.route(), "JP", days(), duplicate),
                new Option(valid.destination(), valid.reason(), valid.budgetMin(), new BigDecimal("2401"), "AUD", valid.route(), "JP", days(), valid.costs()))) {
            status(() -> serviceReturning(List.of(invalid, option("Osaka"), option("Tokyo"))).recommend(brief()), 502);
        }
    }
}

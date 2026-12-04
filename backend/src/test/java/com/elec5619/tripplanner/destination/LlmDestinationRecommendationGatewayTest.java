package com.elec5619.tripplanner.destination;

import com.elec5619.tripplanner.dto.PlaceCandidate;
import com.elec5619.tripplanner.exception.ExternalServiceException;
import com.elec5619.tripplanner.service.LlmService;
import com.elec5619.tripplanner.service.LlmProviderSettings;
import com.elec5619.tripplanner.service.PlaceSearchService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.web.server.ResponseStatusException;
import java.math.BigDecimal;
import java.net.SocketTimeoutException;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;
import static com.elec5619.tripplanner.destination.DestinationRecommendationGateway.*;

class LlmDestinationRecommendationGatewayTest {
    private final LlmService llm = mock(LlmService.class);
    private final PlaceSearchService places = mock(PlaceSearchService.class);
    private final CityFallbackService fallback = mock(CityFallbackService.class);
    private final LlmDestinationRecommendationGateway gateway = new LlmDestinationRecommendationGateway(llm, places, fallback,
            new LlmProviderSettings("", "test-key", ""));
    private RecommendationRequest request(String country) {
        return new RecommendationRequest("Sydney", 2, LocalDate.of(2026, 11, 1),
                LocalDate.of(2026, 11, 4), new BigDecimal("5000.00"), country, "AUD");
    }
    private String answer() {
        String raw = """
            {"options":[
            {"city":"Kyoto","countryCode":"JP","reason":"Gardens and culture","budgetMin":3000,"budgetMax":4500,"route":["Gion","Arashiyama"]},
            {"city":"Osaka","countryCode":"JP","reason":"Food and city walks","budgetMin":3100,"budgetMax":4600,"route":["Namba","Castle"]},
            {"city":"Tokyo","countryCode":"JP","reason":"Museums and neighbourhoods","budgetMin":3200,"budgetMax":4800,"route":["Asakusa","Ueno"]}]}
            """;
        var mapper = tools.jackson.databind.json.JsonMapper.builder().build();
        var root = mapper.readTree(raw);
        for (var option : root.get("options")) {
            var object = (tools.jackson.databind.node.ObjectNode) option;
            var days = object.putArray("days");
            for (int i = 1; i <= 4; i++) days.addObject().put("day", i).put("summary", "Day " + i + " gardens and city walks");
            var costs = object.putArray("costs");
            for (int i = 0; i < 5; i++) costs.addObject()
                    .put("category", DestinationRecommendationService.COST_CATEGORIES.get(i))
                    .put("min", i == 0 ? object.get("budgetMin").intValue() : 0)
                    .put("max", i == 0 ? object.get("budgetMax").intValue() : 0)
                    .put("basis", "Whole group estimate");
            object.remove("budgetMin"); object.remove("budgetMax");
        }
        return mapper.writeValueAsString(root);
    }
    private void stubPlaces() {
        for (String city : List.of("Kyoto", "Osaka", "Tokyo")) {
            when(places.search(city + ", Japan")).thenReturn(List.of(new PlaceCandidate(city, city + ", Japan", 35.0, 135.0)));
        }
    }
    private void rejects(String answer, FailureKind kind) {
        when(llm.generateJson(anyString(), anyString(), anyMap(), isNull())).thenReturn(answer);
        assertThatThrownBy(() -> gateway.recommend(request("Japan"))).isInstanceOfSatisfying(Failure.class,
                error -> assertThat(error.kind()).isEqualTo(kind));
    }
    @Test void productionIdentityPathCarriesProviderCoordinatesInsteadOfModelData() throws Exception {
        var identities=mock(DestinationIdentityService.class);
        gateway.setDestinationIdentities(identities);
        for(String name:List.of("Kyoto","Osaka","Tokyo"))
            when(identities.unique(eq(name),eq("JP"),anyString())).thenReturn(
                new DestinationLocation(name,"Verified region","JP",35.0,135.0,(long)name.hashCode()));
        when(llm.generateJson(anyString(),anyString(),anyMap(),isNull())).thenReturn(answer());
        var options=gateway.recommend(request("Japan"));
        assertThat(options.get(0).destinationLocation().latitude()).isEqualTo(35.0);
        assertThat(options.get(0).destination()).isEqualTo("Kyoto, Verified region, Japan");
        verifyNoInteractions(places,fallback);
    }

    @Test void configuredAdapterCallsSharedLlmAndReturnsThreeVerifiedOptions() throws Exception {
        stubPlaces(); when(llm.generateJson(anyString(), anyString(), anyMap(), isNull())).thenReturn(answer());
        List<Option> result = gateway.recommend(request("日本"));
        assertThat(result).hasSize(3);
        assertThat(result.get(0).destination()).isEqualTo("Kyoto, Japan");
        assertThat(result.get(0).verifiedCountryCode()).isEqualTo("JP");
        assertThat(result.get(0).budgetMax()).isEqualByComparingTo("4500");
        assertThat(result.get(0).route()).containsExactly("Gion", "Arashiyama");
        ArgumentCaptor<String> prompt = ArgumentCaptor.forClass(String.class);
        verify(llm).generateJson(anyString(), prompt.capture(), anyMap(), isNull());
        assertThat(prompt.getValue()).contains("Sydney", "2026-11-01", "2026-11-04", "5000", "JP");
    }
    @Test void noKeyDisablesAdapterWithoutCallingProviders() {
        var disabled = new LlmDestinationRecommendationGateway(llm, places, fallback,
                new LlmProviderSettings("", " ", ""));
        assertThat(disabled.available()).isFalse();
        assertThatThrownBy(() -> disabled.recommend(request(null))).isInstanceOf(Failure.class);
        verifyNoInteractions(llm, places);
    }
    @Test void countryIsOptionalButUnknownCountryDoesNotReachModel() throws Exception {
        stubPlaces(); when(llm.generateJson(anyString(), anyString(), anyMap(), isNull())).thenReturn(answer());
        assertThat(gateway.recommend(request(null))).hasSize(3);
        clearInvocations(llm, places);
        assertThatThrownBy(() -> gateway.recommend(request("Atlantis"))).isInstanceOf(ResponseStatusException.class);
        verifyNoInteractions(llm, places);
    }
    @Test void countryFilterIsEnforcedOnReturnedOptions() {
        rejects(answer().replace("\"JP\"", "\"AU\""), FailureKind.INVALID_RESPONSE);
        verifyNoInteractions(places);
    }
    @Test void correctCountryFromModelDoesNotOverrideWrongProviderCountry() {
        when(places.search("Kyoto, Japan")).thenReturn(List.of(new PlaceCandidate("Kyoto", "Australia", -33.0, 151.0)));
        rejects(answer(), FailureKind.INVALID_RESPONSE);
    }
    @Test void unrelatedPlaceAndUnverifiedCityAreNotSubstituted() {
        when(places.search("Kyoto, Japan")).thenReturn(List.of(new PlaceCandidate("Kyoto Hotel", "Japan", 35.0, 135.0)));
        rejects(answer(), FailureKind.INVALID_RESPONSE);
    }
    @Test void refusesMalformedResponses() {
        rejects("not json", FailureKind.INVALID_RESPONSE);
        rejects("{\"options\":null}", FailureKind.INVALID_RESPONSE);
        verifyNoInteractions(places);
    }
    @Test void noFeasibleOptionsHasDistinctFailure() {
        rejects("{\"options\":[]}", FailureKind.NO_MATCHES);
    }
    @Test void rejectsDuplicatesAndPartialResults() {
        stubPlaces(); rejects(answer().replace("Osaka", "Kyoto"), FailureKind.INVALID_RESPONSE);
        rejects("{\"options\":[{}]}", FailureKind.INVALID_RESPONSE);
    }
    @Test void timeoutIsSanitisedAndSlotIsReleasedAfterFailure() throws Exception {
        when(llm.generateJson(anyString(), anyString(), anyMap(), isNull())).thenThrow(
                new ExternalServiceException("provider", "sensitive detail", new SocketTimeoutException()));
        for (int i = 0; i < 3; i++) {
            assertThatThrownBy(() -> gateway.recommend(request(null))).isInstanceOfSatisfying(Failure.class,
                    error -> { assertThat(error.kind()).isEqualTo(FailureKind.TIMEOUT);
                        assertThat(error.getMessage()).doesNotContain("sensitive"); });
        }
        stubPlaces(); doReturn(answer()).when(llm).generateJson(anyString(), anyString(), anyMap(), isNull());
        assertThat(gateway.recommend(request(null))).hasSize(3);
    }
    @Test void authenticatedUserQuotaStopsSeventhGeneration() {
        var context = org.springframework.security.core.context.SecurityContextHolder.getContext();
        context.setAuthentication(new org.springframework.security.authentication.UsernamePasswordAuthenticationToken(
                "member-1", null, List.of()));
        try {
            for (int i = 0; i < 6; i++) rejects("{\"options\":[]}", FailureKind.NO_MATCHES);
            assertThatThrownBy(() -> gateway.recommend(request(null))).isInstanceOfSatisfying(Failure.class,
                    error -> assertThat(error.kind()).isEqualTo(FailureKind.RATE_LIMITED));
            verify(llm, times(6)).generateJson(anyString(), anyString(), anyMap(), isNull());
        } finally { org.springframework.security.core.context.SecurityContextHolder.clearContext(); }
    }
    @Test void processQuotaPreventsExtraLlmCalls() {
        when(llm.generateJson(anyString(), anyString(), anyMap(), isNull())).thenReturn("{\"options\":[]}");
        for (int i = 0; i < 20; i++) rejects("{\"options\":[]}", FailureKind.NO_MATCHES);
        assertThatThrownBy(() -> gateway.recommend(request(null))).isInstanceOfSatisfying(Failure.class,
                error -> assertThat(error.kind()).isEqualTo(FailureKind.RATE_LIMITED));
        verify(llm, times(20)).generateJson(anyString(), anyString(), anyMap(), isNull());
    }

    @Test void rejectsMissingDayAndDuplicateCostCategoryBeforePlaceSearch() {
        rejects(answer().replace("\"day\":4", "\"day\":3"), FailureKind.INVALID_RESPONSE);
        rejects(answer().replace("ACTIVITIES", "MEALS"), FailureKind.INVALID_RESPONSE);
        verifyNoInteractions(places);
    }
    @Test void totalIsComputedFromEveryCostRatherThanModelTotal() throws Exception {
        stubPlaces();
        // Add a cost to each formerly-zero category: the upper sum is now 4540.
        when(llm.generateJson(anyString(), anyString(), anyMap(), isNull())).thenReturn(answer().replace("\"max\":0", "\"max\":10"));
        assertThat(gateway.recommend(request("Japan")).get(0).budgetMax()).isEqualByComparingTo("4540");
    }

    @Test void diagnosticDistinguishesCountryAndCityVerification() {
        when(llm.generateJson(anyString(), anyString(), anyMap(), isNull()))
                .thenReturn(answer().replace("\"JP\"", "\"AU\""));
        assertThatThrownBy(() -> gateway.recommend(request("Japan")))
                .isInstanceOfSatisfying(Failure.class,
                        ex -> assertThat(ex.diagnostic()).isEqualTo("COUNTRY_MISMATCH"));

        when(llm.generateJson(anyString(), anyString(), anyMap(), isNull())).thenReturn(answer());
        when(places.search("Kyoto, Japan")).thenReturn(List.of());
        assertThatThrownBy(() -> gateway.recommend(request("Japan")))
                .isInstanceOfSatisfying(Failure.class,
                        ex -> assertThat(ex.diagnostic()).isEqualTo("CITY_NOT_VERIFIED"));
    }
    @Test void overBudgetOptionsRetainActualCostsWithoutAnExtraGeneration() throws Exception {
        stubPlaces();
        when(llm.generateJson(anyString(), anyString(), anyMap(), isNull()))
                .thenReturn(answer().replace("4500", "5001"));
        var result = gateway.recommend(request("Japan"));
        assertThat(result).hasSize(3);
        assertThat(result.get(0).budgetMax()).isEqualByComparingTo("5001");
        verify(llm, times(1)).generateJson(anyString(), anyString(), anyMap(), isNull());
        verify(places).search("Kyoto, Japan");
    }

    @Test void overBudgetDoesNotRelaxCountryValidation() {
        rejects(answer().replace("4500", "5001").replace("\"JP\"", "\"AU\""),
                FailureKind.INVALID_RESPONSE);
        verify(llm, times(1)).generateJson(anyString(), anyString(), anyMap(), isNull());
        verifyNoInteractions(places);
    }

    @Test void costBriefUsesCalendarDaysRoomNightsAndSharedRooms() throws Exception {
        stubPlaces();
        when(llm.generateJson(anyString(), anyString(), anyMap(), isNull())).thenReturn(answer());
        gateway.recommend(request("Japan"));
        ArgumentCaptor<String> prompt = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<String> system = ArgumentCaptor.forClass(String.class);
        verify(llm).generateJson(system.capture(), prompt.capture(), anyMap(), isNull());
        var brief = tools.jackson.databind.json.JsonMapper.builder().build().readTree(prompt.getValue());
        assertThat(brief.get("travelDays").intValue()).isEqualTo(4);
        assertThat(brief.get("accommodationNights").intValue()).isEqualTo(3);
        assertThat(brief.get("suggestedTwinRooms").intValue()).isEqualTo(1);
        assertThat(system.getValue()).contains("Never multiply this room total by traveller count again",
                "Numeric min/max must remain AUD", "no live pricing data is supplied");
    }

    @Test void oddGroupRoundsRoomsUpAndSingleDayNeedsNoNight() {
        when(llm.generateJson(anyString(), anyString(), anyMap(), isNull())).thenReturn("{\"options\":[]}");
        var singleDay = new RecommendationRequest("Sydney", 3,
                LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 1),
                new BigDecimal("3000"), "Japan", "AUD");
        assertThatThrownBy(() -> gateway.recommend(singleDay)).isInstanceOf(Failure.class);
        ArgumentCaptor<String> prompt = ArgumentCaptor.forClass(String.class);
        verify(llm).generateJson(anyString(), prompt.capture(), anyMap(), isNull());
        var brief = tools.jackson.databind.json.JsonMapper.builder().build().readTree(prompt.getValue());
        assertThat(brief.get("travelDays").intValue()).isEqualTo(1);
        assertThat(brief.get("accommodationNights").intValue()).isZero();
        assertThat(brief.get("suggestedTwinRooms").intValue()).isEqualTo(2);
    }

    @Test void photonTimeoutFallsBackToVerifiedCitiesWithoutAnotherLlmCall() throws Exception {
        when(llm.generateJson(anyString(), anyString(), anyMap(), isNull())).thenReturn(answer());
        when(places.search(anyString())).thenThrow(new ExternalServiceException("Photon", "unavailable", new SocketTimeoutException()));
        for (String city : List.of("Kyoto", "Osaka", "Tokyo"))
            when(fallback.search(city, "JP")).thenReturn(List.of(new PlaceCandidate(city, "JP", 35.0, 135.0)));
        assertThat(gateway.recommend(request("Japan"))).hasSize(3);
        verify(llm, times(1)).generateJson(anyString(), anyString(), anyMap(), isNull());
        verify(fallback, times(3)).search(anyString(), eq("JP"));
        verify(places, times(1)).search(anyString());
    }

    @Test void pendingAnswerIsReusedOnlyBySameUserAndBriefThenRemovedOnSuccess() throws Exception {
        var context = org.springframework.security.core.context.SecurityContextHolder.getContext();
        context.setAuthentication(new org.springframework.security.authentication.UsernamePasswordAuthenticationToken("owner", null, List.of()));
        try {
            when(llm.generateJson(anyString(), anyString(), anyMap(), isNull())).thenReturn(answer());
            when(places.search(anyString())).thenThrow(new ExternalServiceException("Photon", "unavailable", new SocketTimeoutException()));
            when(fallback.search(anyString(), anyString())).thenThrow(new ExternalServiceException("Fallback", "unavailable", new SocketTimeoutException()));
            assertThatThrownBy(() -> gateway.recommend(request("Japan"))).isInstanceOf(Failure.class);
            assertThatThrownBy(() -> gateway.recommend(request("Japan"))).isInstanceOf(Failure.class);
            verify(llm, times(1)).generateJson(anyString(), anyString(), anyMap(), isNull());
            // A different brief must not reuse that answer.
            assertThatThrownBy(() -> gateway.recommend(request(null))).isInstanceOf(Failure.class);
            verify(llm, times(2)).generateJson(anyString(), anyString(), anyMap(), isNull());
            context.setAuthentication(new org.springframework.security.authentication.UsernamePasswordAuthenticationToken("other", null, List.of()));
            assertThatThrownBy(() -> gateway.recommend(request("Japan"))).isInstanceOf(Failure.class);
            verify(llm, times(3)).generateJson(anyString(), anyString(), anyMap(), isNull());
            context.setAuthentication(new org.springframework.security.authentication.UsernamePasswordAuthenticationToken("owner", null, List.of()));
            for (String city : List.of("Kyoto", "Osaka", "Tokyo"))
                doReturn(List.of(new PlaceCandidate(city, "JP", 35.0, 135.0))).when(fallback).search(city, "JP");
            assertThat(gateway.recommend(request("Japan"))).hasSize(3);
            verify(llm, times(3)).generateJson(anyString(), anyString(), anyMap(), isNull());
            assertThat(gateway.recommend(request("Japan"))).hasSize(3);
            verify(llm, times(4)).generateJson(anyString(), anyString(), anyMap(), isNull());
        } finally { org.springframework.security.core.context.SecurityContextHolder.clearContext(); }
    }

    @Test void fallbackDoesNotAllowWrongCountryThrough() {
        when(llm.generateJson(anyString(), anyString(), anyMap(), isNull())).thenReturn(answer());
        when(places.search(anyString())).thenReturn(List.of());
        when(fallback.search("Kyoto", "JP")).thenReturn(List.of(new PlaceCandidate("Kyoto", "AU", 35.0, 135.0)));
        assertThatThrownBy(() -> gateway.recommend(request("Japan")))
                .isInstanceOfSatisfying(Failure.class, e -> assertThat(e.diagnostic()).isEqualTo("CITY_NOT_VERIFIED"));
    }

}

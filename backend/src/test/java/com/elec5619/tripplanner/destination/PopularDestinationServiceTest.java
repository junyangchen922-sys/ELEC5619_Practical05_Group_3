package com.elec5619.tripplanner.destination;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import java.util.*;
import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.anything;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class PopularDestinationServiceTest {
    private PopularDestinationService.WikiResponse sample() {
        List<PopularDestinationService.Page> pages = new ArrayList<>();
        int count = 1;
        for (String title : List.of("Sydney", "Melbourne", "Kyoto", "Singapore", "Lisbon", "Paris")) {
            Map<String, Long> views = new HashMap<>();
            for (int day = 1; day <= 9; day++) views.put("2026-10-0" + day, (long) count);
            views.put("2026-10-10", null);
            pages.add(new PopularDestinationService.Page(title, views, new PopularDestinationService.Thumbnail("https://untrusted.example/image"), "photo.jpg"));
            count++;
        }
        return new PopularDestinationService.WikiResponse(new PopularDestinationService.Query(pages));
    }
    @Test void redirectResponseStillRanksUnderTheCuratedCityLabel() {
        var input = sample();
        var pages = new ArrayList<>(input.query().pages());
        var original = pages.get(0);
        pages.set(0, new PopularDestinationService.Page("Sydney canonical",
                original.pageviews(), original.thumbnail(), original.pageimage()));
        var response = new PopularDestinationService.WikiResponse(
                new PopularDestinationService.Query(pages,
                        List.of(new PopularDestinationService.Redirect("Sydney", "Sydney canonical"))));
        var builder = RestClient.builder();
        var server = MockRestServiceServer.bindTo(builder).build();
        server.expect(org.springframework.test.web.client.match.MockRestRequestMatchers.queryParam("redirects", "1"))
                .andRespond(withSuccess(tools.jackson.databind.json.JsonMapper.builder().build()
                        .writeValueAsString(response), MediaType.APPLICATION_JSON));
        var result = new PopularDestinationService(builder.build()).get();
        assertThat(result.ranked()).isTrue();
        assertThat(result.destinations()).anySatisfy(city -> {
            assertThat(city.name()).isEqualTo("Sydney");
            assertThat(city.views()).isEqualTo(7L);
        });
        server.verify();
    }
    @Test void unresolvedRedirectCannotProduceAPartialRanking() {
        var input = sample();
        input.query().pages().remove(0);
        var response = new PopularDestinationService.WikiResponse(
                new PopularDestinationService.Query(input.query().pages(),
                        List.of(new PopularDestinationService.Redirect("Sydney", "Missing title"))));
        assertThatThrownBy(() -> PopularDestinationService.rank(response))
                .isInstanceOf(IllegalArgumentException.class);
    }
    @Test void ranksCompleteCommonDaysAndDropsUntrustedImages() {
        var result = PopularDestinationService.rank(sample());
        assertThat(result.ranked()).isTrue();
        assertThat(result.fromDate()).isEqualTo("2026-10-03");
        assertThat(result.toDate()).isEqualTo("2026-10-09");
        assertThat(result.destinations().get(0).name()).isEqualTo("Paris");
        assertThat(result.destinations().get(0).views()).isEqualTo(42L);
        assertThat(result.destinations()).allMatch(city -> city.imageUrl() == null);
    }
    @Test void incompleteCityDataCannotBecomeAPartialMisleadingRanking() {
        var input = sample();
        input.query().pages().get(0).pageviews().clear();
        assertThatThrownBy(() -> PopularDestinationService.rank(input)).isInstanceOf(IllegalArgumentException.class);
    }
    @Test void upstreamFailureReturnsUnrankedChoicesAndCachesFailureBriefly() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(anything()).andRespond(withServerError());
        var service = new PopularDestinationService(builder.build());
        var result = service.get();
        assertThat(result.ranked()).isFalse();
        assertThat(result.destinations()).hasSize(6).allMatch(city -> city.views() == null);
        assertThat(service.get()).isSameAs(result);
        server.verify();
    }
    @Test void emptyResponseDoesNotCrashHome() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(anything()).andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));
        assertThat(new PopularDestinationService(builder.build()).get().ranked()).isFalse();
        server.verify();
    }
    private static class TestClock extends java.time.Clock {
        private volatile java.time.Instant now = java.time.Instant.parse("2026-10-14T00:00:00Z");
        void advance(long seconds) { now = now.plusSeconds(seconds); }
        @Override public java.time.Instant instant() { return now; }
        @Override public java.time.ZoneId getZone() { return java.time.ZoneOffset.UTC; }
        @Override public java.time.Clock withZone(java.time.ZoneId zone) { return this; }
    }
    private String sampleJson() {
        return tools.jackson.databind.json.JsonMapper.builder().build().writeValueAsString(sample());
    }
    private org.springframework.test.web.client.ResponseCreator blocked(
            java.util.concurrent.CountDownLatch entered, java.util.concurrent.CountDownLatch release,
            org.springframework.test.web.client.ResponseCreator response) {
        return request -> {
            entered.countDown();
            try {
                if (!release.await(5, java.util.concurrent.TimeUnit.SECONDS)) {
                    throw new AssertionError("Test did not release the provider request");
                }
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                throw new java.io.IOException(ex);
            }
            return response.createResponse(request);
        };
    }
    @Test void concurrentColdVisitorsDoNotWaitForProviderOrStartDuplicateRefreshes() throws Exception {
        var builder = RestClient.builder();
        var server = MockRestServiceServer.bindTo(builder).build();
        var entered = new java.util.concurrent.CountDownLatch(1);
        var release = new java.util.concurrent.CountDownLatch(1);
        server.expect(anything()).andRespond(blocked(entered, release,
                withSuccess(sampleJson(), MediaType.APPLICATION_JSON)));
        var service = new PopularDestinationService(builder.build(), new TestClock());
        var pool = java.util.concurrent.Executors.newFixedThreadPool(2);
        try {
            var refreshing = pool.submit(service::get);
            assertThat(entered.await(2, java.util.concurrent.TimeUnit.SECONDS)).isTrue();
            for (int visitor = 0; visitor < 3; visitor++) {
                var fallback = pool.submit(service::get).get(1, java.util.concurrent.TimeUnit.SECONDS);
                assertThat(fallback.ranked()).isFalse();
                assertThat(fallback.destinations()).allMatch(city -> city.views() == null);
            }
            assertThat(refreshing.isDone()).isFalse();
            release.countDown();
            var ranked = refreshing.get(2, java.util.concurrent.TimeUnit.SECONDS);
            assertThat(ranked.ranked()).isTrue();
            assertThat(service.get()).isSameAs(ranked);
            server.verify();
        } finally { release.countDown(); pool.shutdownNow(); }
    }
    @Test void visitorsReceiveStaleDataDuringRefreshButNeverBeyondTwentyFourHours() throws Exception {
        var builder = RestClient.builder();
        var server = MockRestServiceServer.bindTo(builder).build();
        var entered = new java.util.concurrent.CountDownLatch(1);
        var release = new java.util.concurrent.CountDownLatch(1);
        server.expect(anything()).andRespond(withSuccess(sampleJson(), MediaType.APPLICATION_JSON));
        server.expect(anything()).andRespond(blocked(entered, release, withServerError()));
        var clock = new TestClock();
        var service = new PopularDestinationService(builder.build(), clock);
        var original = service.get();
        clock.advance(10800);
        var pool = java.util.concurrent.Executors.newFixedThreadPool(2);
        try {
            var refreshing = pool.submit(service::get);
            assertThat(entered.await(2, java.util.concurrent.TimeUnit.SECONDS)).isTrue();
            var stale = pool.submit(service::get).get(1, java.util.concurrent.TimeUnit.SECONDS);
            assertThat(stale.ranked()).isTrue();
            assertThat(stale.stale()).isTrue();
            assertThat(stale.destinations()).isEqualTo(original.destinations());
            clock.advance(86400 - 10800);
            var tooOld = pool.submit(service::get).get(1, java.util.concurrent.TimeUnit.SECONDS);
            assertThat(tooOld.ranked()).isFalse();
            release.countDown();
            assertThat(refreshing.get(2, java.util.concurrent.TimeUnit.SECONDS).ranked()).isFalse();
            server.verify();
        } finally { release.countDown(); pool.shutdownNow(); }
    }
    @Test void failedRefreshNearAgeLimitCannotExtendRankingAndCanRecover() {
        var builder = RestClient.builder();
        var server = MockRestServiceServer.bindTo(builder).build();
        var clock = new TestClock();
        server.expect(anything()).andRespond(withSuccess(sampleJson(), MediaType.APPLICATION_JSON));
        server.expect(anything()).andRespond(withServerError());
        server.expect(anything()).andRespond(withServerError());
        server.expect(anything()).andRespond(request -> {
            clock.advance(20); // cache lifetime starts after the request finishes
            return withSuccess(sampleJson(), MediaType.APPLICATION_JSON).createResponse(request);
        });
        var service = new PopularDestinationService(builder.build(), clock);
        assertThat(service.get().ranked()).isTrue();
        clock.advance(86390);
        assertThat(service.get().stale()).isTrue();
        clock.advance(10);
        var curated = service.get();
        assertThat(curated.ranked()).isFalse();
        clock.advance(59);
        assertThat(service.get()).isSameAs(curated);
        clock.advance(1);
        var recovered = service.get();
        assertThat(recovered.ranked()).isTrue();
        assertThat(recovered.stale()).isFalse();
        clock.advance(10799);
        assertThat(service.get()).isSameAs(recovered);
        server.verify();
    }
}

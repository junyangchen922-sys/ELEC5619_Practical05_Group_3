package com.elec5619.tripplanner;

import com.elec5619.tripplanner.dto.AcceptDraftRequest;
import com.elec5619.tripplanner.dto.DraftProposalResponse;
import com.elec5619.tripplanner.dto.PlaceCandidate;
import com.elec5619.tripplanner.dto.ProposedActivity;
import com.elec5619.tripplanner.exception.ExternalServiceException;
import com.elec5619.tripplanner.model.Activity;
import com.elec5619.tripplanner.model.Trip;
import com.elec5619.tripplanner.repository.ActivityRepository;
import com.elec5619.tripplanner.repository.TripMemberRepository;
import com.elec5619.tripplanner.repository.TripRepository;
import com.elec5619.tripplanner.service.ActivityService;
import com.elec5619.tripplanner.service.DraftGroundingService;
import com.elec5619.tripplanner.service.DraftItineraryService;
import com.elec5619.tripplanner.service.LlmService;
import org.junit.jupiter.api.BeforeEach;
import org.mockito.InOrder;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * UC-D1, the parts that decide whether a proposal is trustworthy.
 *
 * The provider constrains the response shape, so what is worth asserting here
 * is meaning: that the LLM is not reached without place data, that a location
 * the retrieval never returned does not reach the member, and that coordinates
 * come from the retrieved data rather than from the model.
 */
class DraftItineraryServiceTest {

    /** Keeps the JSON fixtures below readable where they carry a note. */
    private static final String QUOTE = String.valueOf((char) 34);

    private static final Long TRIP_ID = 1L;
    private static final Long USER_ID = 10L;

    private static final PlaceCandidate SENSOJI =
            new PlaceCandidate("Senso-ji", "Asakusa, Tokyo", 35.7148, 139.7967);
    private static final PlaceCandidate TSUKIJI =
            new PlaceCandidate("Tsukiji Market", "Chuo, Tokyo", 35.6654, 139.7707);

    private TripRepository tripRepository;
    private TripMemberRepository tripMemberRepository;
    private ActivityRepository activityRepository;
    private ActivityService activityService;
    private DraftGroundingService groundingService;
    private LlmService llmService;
    private DraftItineraryService service;

    @BeforeEach
    void setUp() {
        tripRepository = mock(TripRepository.class);
        tripMemberRepository = mock(TripMemberRepository.class);
        activityRepository = mock(ActivityRepository.class);
        activityService = mock(ActivityService.class);
        groundingService = mock(DraftGroundingService.class);
        llmService = mock(LlmService.class);

        service = new DraftItineraryService(tripRepository, tripMemberRepository,
                activityRepository, activityService, groundingService, llmService,
                JsonMapper.builder().build());

        when(tripRepository.findById(TRIP_ID)).thenReturn(Optional.of(trip()));
        when(tripRepository.findByIdForUpdate(TRIP_ID)).thenReturn(Optional.of(trip()));
        when(tripMemberRepository.existsByTripIdAndUserId(TRIP_ID, USER_ID)).thenReturn(true);
        when(activityRepository.findByTripIdOrderByActivityDateAscSortOrderAsc(TRIP_ID))
                .thenReturn(List.of());
    }

    private static Trip trip() {
        Trip trip = new Trip();
        trip.setId(TRIP_ID);
        trip.setDestination("Tokyo");
        trip.setStartDate(LocalDate.of(2026, 10, 1));
        trip.setEndDate(LocalDate.of(2026, 10, 3));
        trip.setGroupSize(3);
        trip.setInterests("temples, food");
        return trip;
    }

    private void grounded(PlaceCandidate... places) {
        when(groundingService.retrievePlaces(any(Trip.class))).thenReturn(List.of(places));
    }

    private void answers(String json) {
        when(llmService.generateJson(anyString(), anyString(), any())).thenReturn(json);
    }

    private static String day(String date, String activities) {
        return "{\"days\":[{\"date\":\"" + date + "\",\"activities\":[" + activities + "]}]}";
    }

    /** placeId is one-based, matching how the prompt numbers the list. */
    private static String activity(String name, int placeId) {
        return "{\"name\":\"" + name + "\",\"startTime\":\"09:30\","
                + "\"activityType\":\"ATTRACTION\",\"placeId\":" + placeId + "}";
    }

    // ------------------------------------------------------------------ FR-D8

    @Test
    void changingDatesInvalidatesADraftEvenWhenTheItineraryIsEmpty() {
        grounded(SENSOJI);
        answers(day("2026-10-01", activity("Visit Senso-ji", 1)));
        DraftProposalResponse proposal = service.generate(TRIP_ID, USER_ID, null);
        Trip changed = trip();
        // The proposed first day still fits; the changed trip context must
        // nevertheless require a fresh proposal rather than silently accept.
        changed.setEndDate(changed.getEndDate().plusDays(1));
        when(tripRepository.findByIdForUpdate(TRIP_ID)).thenReturn(Optional.of(changed));
        assertThatThrownBy(() -> service.accept(TRIP_ID, USER_ID,
                new AcceptDraftRequest(proposal.itineraryVersion(), proposal.activities())))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        error -> assertThat(error.getStatusCode()).isEqualTo(HttpStatus.CONFLICT));
        verify(activityService, never()).createActivity(anyLong(), anyLong(), any());
    }

    @Test void changingDestinationInvalidatesAnAlreadyGeneratedPreview() {
        grounded(SENSOJI);
        answers(day("2026-10-01", activity("Visit Senso-ji", 1)));
        DraftProposalResponse proposal=service.generate(TRIP_ID,USER_ID,null);
        Trip changed=trip();
        changed.setDestinationLocation(new com.elec5619.tripplanner.destination.DestinationLocation(
                "Sydney","New South Wales","AU",-33.87,151.21,4L));
        when(tripRepository.findByIdForUpdate(TRIP_ID)).thenReturn(Optional.of(changed));
        assertThatThrownBy(() -> service.accept(TRIP_ID,USER_ID,new AcceptDraftRequest(
                proposal.itineraryVersion(),proposal.activities()))).isInstanceOf(ResponseStatusException.class);
        verify(activityService,never()).createActivity(anyLong(),anyLong(),any());
    }

    @Test
    void placeDataFailingMeansTheLlmIsNeverReached() {
        when(groundingService.retrievePlaces(any(Trip.class)))
                .thenThrow(new ExternalServiceException("Place grounding", "down", null));

        assertThatThrownBy(() -> service.generate(TRIP_ID, USER_ID, "relaxed pace"))
                .isInstanceOf(ExternalServiceException.class);

        // The requirement is not that the call fails, but that it never happens:
        // an ungrounded draft must not be produced, and quota is not spent on one.
        verify(llmService, never()).generateJson(anyString(), anyString(), any());
    }

    @Test
    void anUnknownDestinationStopsBeforeTheLlmAndSaysSoInItsOwnWords() {
        grounded();

        // Not reported as temporarily unavailable: no amount of retrying makes
        // a destination the map service has never heard of resolvable, and
        // saying otherwise leaves the member waiting for it to come good.
        assertThatThrownBy(() -> service.generate(TRIP_ID, USER_ID, null))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(ex -> ((ResponseStatusException) ex).getStatusCode())
                .isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY);
        verify(llmService, never()).generateJson(anyString(), anyString(), any());
    }

    @Test
    void anUnknownDestinationIsNamedSoTheMemberKnowsWhatToChange() {
        grounded();

        assertThatThrownBy(() -> service.generate(TRIP_ID, USER_ID, null))
                .hasMessageContaining("Tokyo");
    }

    // ------------------------------------------------------------------ FR-D2

    @Test
    void coordinatesComeFromTheRetrievedPlaceRatherThanTheModel() {
        grounded(SENSOJI);
        answers(day("2026-10-01", activity("Visit Senso-ji", 1)));

        ProposedActivity proposed =
                service.generate(TRIP_ID, USER_ID, null).activities().get(0);

        assertThat(proposed.name()).isEqualTo("Visit Senso-ji");
        assertThat(proposed.latitude()).isEqualByComparingTo(BigDecimal.valueOf(35.7148));
        assertThat(proposed.longitude()).isEqualByComparingTo(BigDecimal.valueOf(139.7967));
        assertThat(proposed.activityDate()).isEqualTo(LocalDate.of(2026, 10, 1));
    }

    @Test
    void anActivityAtAPlaceThatWasNeverRetrievedIsDropped() {
        grounded(SENSOJI, TSUKIJI);
        answers(day("2026-10-01",
                activity("Visit Senso-ji", 1) + ","
                        + activity("Sky Tower Lunch", 99)));

        List<ProposedActivity> activities =
                service.generate(TRIP_ID, USER_ID, null).activities();

        // A model can name a place convincingly; showing it on a map at
        // coordinates nobody verified is what FR-D2 exists to prevent.
        assertThat(activities).extracting(ProposedActivity::locationName)
                .containsExactly("Senso-ji");
    }

    @Test
    void aPlaceNumberResolvesToTheRetrievedPlaceWhateverTheModelCallsIt() {
        grounded(SENSOJI, TSUKIJI);
        // The model writes its own wording for the activity; the place comes
        // from the list. Asking it to echo a name back does not survive a
        // destination whose places are not named in English.
        answers(day("2026-10-02", activity("Breakfast somewhere lively", 2)));

        assertThat(service.generate(TRIP_ID, USER_ID, null).activities())
                .extracting(ProposedActivity::locationName)
                .containsExactly("Tsukiji Market");
    }

    @Test
    void aPlaceNumberEchoedIntoTheNameIsStrippedOut() {
        grounded(SENSOJI);
        // Observed live: the model was told the number identifies the place and
        // still wrote "Kiyomizu-dera Temple [13]". A member should not read an
        // internal index off their own itinerary.
        answers(day("2026-10-01",
                "{\"name\":\"Visit Senso-ji [1]\",\"startTime\":\"09:30\","
                        + "\"activityType\":\"ATTRACTION\",\"placeId\":1}"));

        assertThat(service.generate(TRIP_ID, USER_ID, null).activities())
                .extracting(ProposedActivity::name)
                .containsExactly("Visit Senso-ji");
    }

    @Test
    void aPlaceNumberWrittenIntoANoteIsStrippedOutToo() {
        // Observed live, in every note of a Beijing draft: "Visit the iconic
        // Tian'anmen Gate [13] at the northern end of the square". Mid-sentence
        // rather than at the end, which is why the name's trailing rule was not
        // enough. A member should not read an internal index off their own
        // itinerary, wherever it lands.
        grounded(SENSOJI);
        answers(day("2026-10-01",
                "{" + QUOTE + "name" + QUOTE + ":" + QUOTE + "Visit Senso-ji" + QUOTE + ","
                        + QUOTE + "startTime" + QUOTE + ":" + QUOTE + "09:30" + QUOTE + ","
                        + QUOTE + "activityType" + QUOTE + ":" + QUOTE + "ATTRACTION" + QUOTE + ","
                        + QUOTE + "placeId" + QUOTE + ":1,"
                        + QUOTE + "notes" + QUOTE + ":" + QUOTE
                        + "See the temple [1] at the end of Nakamise street." + QUOTE + "}"));

        assertThat(service.generate(TRIP_ID, USER_ID, null).activities())
                .extracting(ProposedActivity::notes)
                .containsExactly("See the temple at the end of Nakamise street.");
    }

    @Test
    void aNoteThatIsNothingButAPlaceNumberBecomesNoNote() {
        grounded(SENSOJI);
        answers(day("2026-10-01",
                "{" + QUOTE + "name" + QUOTE + ":" + QUOTE + "Visit Senso-ji" + QUOTE + ","
                        + QUOTE + "startTime" + QUOTE + ":" + QUOTE + "09:30" + QUOTE + ","
                        + QUOTE + "activityType" + QUOTE + ":" + QUOTE + "ATTRACTION" + QUOTE + ","
                        + QUOTE + "placeId" + QUOTE + ":1,"
                        + QUOTE + "notes" + QUOTE + ":" + QUOTE + "[1]" + QUOTE + "}"));

        assertThat(service.generate(TRIP_ID, USER_ID, null).activities())
                .extracting(ProposedActivity::notes)
                .containsOnlyNulls();
    }

    @Test
    void aPlaceNumberOfZeroOrBelowIsDropped() {
        grounded(SENSOJI);
        // asInt() answers 0 for a missing or non-numeric field, so the lower
        // bound has to be checked as carefully as the upper one.
        answers(day("2026-10-01", activity("Nowhere", 0)));

        assertThatThrownBy(() -> service.generate(TRIP_ID, USER_ID, null))
                .isInstanceOf(ExternalServiceException.class);
    }

    @Test
    void aDayOutsideTheTripIsDropped() {
        grounded(SENSOJI);
        answers("{\"days\":["
                + "{\"date\":\"2026-10-01\",\"activities\":["
                + activity("Visit Senso-ji", 1) + "]},"
                + "{\"date\":\"2026-10-09\",\"activities\":["
                + activity("Late extra", 1) + "]}]}");

        assertThat(service.generate(TRIP_ID, USER_ID, null).activities())
                .extracting(ProposedActivity::activityDate)
                .containsExactly(LocalDate.of(2026, 10, 1));
    }

    // ------------------------------------------------------------------ FR-D9

    @Test
    void anAnswerThatIsNotJsonIsReportedAsUnusable() {
        grounded(SENSOJI);
        answers("Sorry, I cannot help with that.");

        assertThatThrownBy(() -> service.generate(TRIP_ID, USER_ID, null))
                .isInstanceOf(ExternalServiceException.class);
    }

    @Test
    void anAnswerWithNothingThisTripCouldHoldIsReportedAsUnusable() {
        grounded(SENSOJI);
        // Valid JSON, valid shape, every location invented: an empty preview
        // would look like a plan with nothing in it rather than a failure.
        answers(day("2026-10-01", activity("Somewhere", 7)));

        assertThatThrownBy(() -> service.generate(TRIP_ID, USER_ID, null))
                .isInstanceOf(ExternalServiceException.class);
    }

    // ----------------------------------------------------------- FR-D3 / FR-D5

    @Test
    void generatingWritesNothingToTheSharedItinerary() {
        grounded(SENSOJI);
        answers(day("2026-10-01", activity("Visit Senso-ji", 1)));

        service.generate(TRIP_ID, USER_ID, "relaxed pace");

        verify(activityService, never()).createActivity(anyLong(), anyLong(), any());
    }

    @Test
    void acceptingWritesOnlyTheActivitiesHandedBack() {
        grounded(SENSOJI, TSUKIJI);
        answers(day("2026-10-01",
                activity("Visit Senso-ji", 1) + ","
                        + activity("Breakfast", 2)));
        when(activityService.createActivity(anyLong(), anyLong(), any()))
                .thenReturn(new Activity());

        DraftProposalResponse proposal = service.generate(TRIP_ID, USER_ID, null);
        assertThat(proposal.activities()).hasSize(2);

        // FR-D5: the member keeps one and discards the other.
        service.accept(TRIP_ID, USER_ID, new AcceptDraftRequest(
                proposal.itineraryVersion(), List.of(proposal.activities().get(0))));

        verify(activityService, times(1)).createActivity(eq(TRIP_ID), eq(USER_ID), any());
    }

    // ----------------------------------------------------------------- FR-D10

    @Test
    void acceptingAgainstAChangedItineraryIsRejectedRatherThanApplied() {
        grounded(SENSOJI);
        answers(day("2026-10-01", activity("Visit Senso-ji", 1)));

        DraftProposalResponse proposal = service.generate(TRIP_ID, USER_ID, null);

        // Another member added an activity while this proposal was being read.
        Activity added = new Activity();
        added.setId(99L);
        added.setVersion(0L);
        when(activityRepository.findByTripIdOrderByActivityDateAscSortOrderAsc(TRIP_ID))
                .thenReturn(List.of(added));

        assertThatThrownBy(() -> service.accept(TRIP_ID, USER_ID,
                new AcceptDraftRequest(proposal.itineraryVersion(), proposal.activities())))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(ex -> ((ResponseStatusException) ex).getStatusCode())
                .isEqualTo(HttpStatus.CONFLICT);

        verify(activityService, never()).createActivity(anyLong(), anyLong(), any());
    }

    @Test
    void anEditToAnExistingActivityAlsoCountsAsAChange() {
        Activity existing = new Activity();
        existing.setId(7L);
        existing.setVersion(0L);
        when(activityRepository.findByTripIdOrderByActivityDateAscSortOrderAsc(TRIP_ID))
                .thenReturn(List.of(existing));

        grounded(SENSOJI);
        answers(day("2026-10-01", activity("Visit Senso-ji", 1)));
        DraftProposalResponse proposal = service.generate(TRIP_ID, USER_ID, null);

        // Same activity, same count: only the optimistic-locking version moved.
        existing.setVersion(1L);

        assertThatThrownBy(() -> service.accept(TRIP_ID, USER_ID,
                new AcceptDraftRequest(proposal.itineraryVersion(), proposal.activities())))
                .isInstanceOf(ResponseStatusException.class);
    }

    // ------------------------------------------------------------------ access

    @Test
    void aNonMemberCannotDraftForTheTrip() {
        when(tripMemberRepository.existsByTripIdAndUserId(TRIP_ID, USER_ID)).thenReturn(false);

        assertThatThrownBy(() -> service.generate(TRIP_ID, USER_ID, null))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(ex -> ((ResponseStatusException) ex).getStatusCode())
                .isEqualTo(HttpStatus.FORBIDDEN);
        verify(groundingService, never()).retrievePlaces(any());
    }

    @Test
    void aMissingTripIsNotFound() {
        when(tripRepository.findById(TRIP_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.generate(TRIP_ID, USER_ID, null))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(ex -> ((ResponseStatusException) ex).getStatusCode())
                .isEqualTo(HttpStatus.NOT_FOUND);
    }

    // ------------------------------------------------- review findings, PR #45

    @Test
    void acceptLocksTheTripBeforeComparingTheMarker() {
        grounded(SENSOJI);
        answers(day("2026-10-01", activity("Visit Senso-ji", 1)));
        when(activityService.createActivity(anyLong(), anyLong(), any()))
                .thenReturn(new Activity());

        DraftProposalResponse proposal = service.generate(TRIP_ID, USER_ID, null);
        service.accept(TRIP_ID, USER_ID,
                new AcceptDraftRequest(proposal.itineraryVersion(), proposal.activities()));

        // Without the lock two acceptances carrying the same marker both pass
        // the comparison and both commit: a transaction gives rollback, not
        // serialisation, and an empty itinerary has no shared versioned row for
        // them to collide on. Ordering matters -- the row has to be held before
        // the marker is read, or the window is merely narrower.
        InOrder order = inOrder(tripRepository, activityRepository, activityService);
        order.verify(tripRepository).findByIdForUpdate(TRIP_ID);
        order.verify(activityRepository).findByTripIdOrderByActivityDateAscSortOrderAsc(TRIP_ID);
        order.verify(activityService).createActivity(anyLong(), anyLong(), any());
    }

    @Test
    void aMissingTripIsNotFoundWhenTheLockIsTaken() {
        when(tripRepository.findByIdForUpdate(TRIP_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.accept(TRIP_ID, USER_ID,
                new AcceptDraftRequest("whatever", List.of(
                        new ProposedActivity(LocalDate.of(2026, 10, 1), null, "x", "OTHER",
                                "y", null, null, null)))))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(ex -> ((ResponseStatusException) ex).getStatusCode())
                .isEqualTo(HttpStatus.NOT_FOUND);
        verify(activityService, never()).createActivity(anyLong(), anyLong(), any());
    }

    @Test
    void theMarkerDescribesTheItineraryTheProposalWasBuiltFrom() {
        Activity before = new Activity();
        before.setId(7L);
        before.setVersion(0L);
        when(activityRepository.findByTripIdOrderByActivityDateAscSortOrderAsc(TRIP_ID))
                .thenReturn(List.of(before));

        grounded(SENSOJI);
        // The itinerary changes while the provider is answering, which takes
        // around twenty seconds in practice.
        when(llmService.generateJson(anyString(), anyString(), any())).thenAnswer(call -> {
            Activity added = new Activity();
            added.setId(99L);
            added.setVersion(0L);
            when(activityRepository.findByTripIdOrderByActivityDateAscSortOrderAsc(TRIP_ID))
                    .thenReturn(List.of(before, added));
            return day("2026-10-01", activity("Visit Senso-ji", 1));
        });

        DraftProposalResponse proposal = service.generate(TRIP_ID, USER_ID, null);

        // Stamping the newer state would describe an itinerary the proposal was
        // never built against, and FR-D10 would wave the change through.
        assertThatThrownBy(() -> service.accept(TRIP_ID, USER_ID,
                new AcceptDraftRequest(proposal.itineraryVersion(), proposal.activities())))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(ex -> ((ResponseStatusException) ex).getStatusCode())
                .isEqualTo(HttpStatus.CONFLICT);
    }

    @Test
    void aTripSpanningAMonthBoundaryIsMeasuredInDays() {
        Trip longTrip = trip();
        longTrip.setStartDate(LocalDate.of(2026, 10, 1));
        longTrip.setEndDate(LocalDate.of(2026, 11, 1));
        when(tripRepository.findById(TRIP_ID)).thenReturn(Optional.of(longTrip));

        // Period.getDays() reads this as one month and zero days, so the guard
        // saw a one-day trip and let thirty-two through.
        assertThatThrownBy(() -> service.generate(TRIP_ID, USER_ID, null))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(ex -> ((ResponseStatusException) ex).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);
        verify(groundingService, never()).retrievePlaces(any());
    }

    @Test
    void aFortnightIsStillAllowed() {
        Trip fortnight = trip();
        fortnight.setStartDate(LocalDate.of(2026, 10, 1));
        fortnight.setEndDate(LocalDate.of(2026, 10, 14));
        when(tripRepository.findById(TRIP_ID)).thenReturn(Optional.of(fortnight));
        grounded(SENSOJI);
        answers(day("2026-10-01", activity("Visit Senso-ji", 1)));

        assertThat(service.generate(TRIP_ID, USER_ID, null).activities()).hasSize(1);
    }

    @Test
    void recommendationDraftMustCoverEveryTravelDayWithoutWritingAnything() {
        grounded(SENSOJI);
        answers(day("2026-10-01", activity("Visit Senso-ji", 1)));
        assertThatThrownBy(() -> service.generate(TRIP_ID, USER_ID, null, "Selected daily outline"))
                .isInstanceOfSatisfying(ResponseStatusException.class, ex -> {
                    assertThat(ex.getStatusCode().value()).isEqualTo(422);
                    assertThat(ex.getReason()).contains("2026-10-02", "2026-10-03",
                            "Your trip is saved", "no draft activities were added")
                            .doesNotContain("2026-10-01");
                });
        verify(activityService, never()).createActivity(anyLong(), anyLong(), any());
        // Existing manual drafting behaviour is unchanged.
        assertThat(service.generate(TRIP_ID, USER_ID, null).activities()).hasSize(1);
    }

    @Test
    void recommendationContextIsPassedAlongsideAuthoritativeTripAndGroundedPlaces() {
        grounded(SENSOJI, TSUKIJI);
        String days = java.util.stream.IntStream.rangeClosed(1, 3).mapToObj(i ->
                "{\"date\":\"2026-10-0" + i + "\",\"activities\":[" + activity("Visit " + i, 1) + "]}")
                .collect(java.util.stream.Collectors.joining(","));
        answers("{\"days\":[" + days + "]}");
        assertThat(service.generate(TRIP_ID, USER_ID, null, "Day 1 gardens; transport estimate AUD 200").activities()).hasSize(3);
        var prompt = org.mockito.ArgumentCaptor.forClass(String.class);
        verify(llmService).generateJson(anyString(), prompt.capture(), any());
        assertThat(prompt.getValue()).contains("Tokyo", "2026-10-01", "Senso-ji", "Day 1 gardens", "authoritative");
        verify(activityService, never()).createActivity(anyLong(), anyLong(), any());
    }
}

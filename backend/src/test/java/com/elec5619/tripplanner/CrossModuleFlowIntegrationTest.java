package com.elec5619.tripplanner;

import com.elec5619.tripplanner.service.ItineraryVersions;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * [INFRA-10] The seams between modules.
 *
 * Every other integration test in this package builds its fixture by saving
 * entities straight to the repositories and then exercises one module. That
 * is the right shape for testing a module, and the wrong shape for testing a
 * seam: a repository write cannot show that recording an expense is what
 * moves the budget, because no expense was ever recorded.
 *
 * So nothing here touches a repository. Members are registered, logged in and
 * invited over HTTP, expenses are recorded over HTTP, and each test asserts
 * that an action in one module changed what a *different* module reports.
 * What is under test is the join, not either side of it.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class CrossModuleFlowIntegrationTest {

    private static final String PASSWORD = "Password123";

    @Autowired private MockMvc mockMvc;

    private MockHttpSession alice;
    private MockHttpSession bob;
    private MockHttpSession stranger;
    private Long aliceId;
    private Long bobId;
    private Long tripId;

    @BeforeEach
    void setUp() throws Exception {
        // Unique addresses rather than wiping tables: the run has to be
        // repeatable, and nothing here depends on an empty database.
        String run = Long.toHexString(System.nanoTime());

        alice = signUp("alice-" + run + "@example.com", "Alice");
        bob = signUp("bob-" + run + "@example.com", "Bob");
        stranger = signUp("stranger-" + run + "@example.com", "Stranger");

        aliceId = currentUserId(alice);
        bobId = currentUserId(bob);

        tripId = createTrip(alice);
        joinByInvitation(bob);
    }

    @Test
    @DisplayName("Expenses to Budget: recording an expense moves the budget the trip was created with")
    void recordingAnExpense_shouldMoveTheBudgetTotals() throws Exception {
        budget(alice)
                .andExpect(jsonPath("$.data.totalSpent").value(0))
                .andExpect(jsonPath("$.data.remainingBudget").value(600.00));

        recordExpense(alice, "120.00", "Hotel", "Accommodation", aliceId, List.of(aliceId, bobId));

        // The budget module never hears about the expense directly; it reads
        // the same rows the expenses module wrote.
        MvcResult spent = budget(alice)
                .andExpect(jsonPath("$.data.totalSpent").value(120.00))
                .andExpect(jsonPath("$.data.remainingBudget").value(480.00))
                .andReturn();

        // It lands in the category the expense was filed under, and in no
        // other: a total that moved could still be filed in the wrong place.
        assertThat(theOne(spent, "$.data.categories[?(@.category == 'Accommodation')].spent"))
                .isEqualByComparingTo("120.00");
        assertThat(theOne(spent, "$.data.categories[?(@.category == 'Transport')].spent"))
                .isEqualByComparingTo("0");
    }

    @Test
    @DisplayName("Expenses to Settlement: the balances an expense creates become the transfers proposed")
    void recordingAnExpense_shouldProposeTheTransferThatClearsIt() throws Exception {
        settlement(alice).andExpect(jsonPath("$.data.nothingToSettle").value(true));

        recordExpense(alice, "120.00", "Hotel", "Accommodation", aliceId, List.of(aliceId, bobId));

        // Alice paid for both, so Bob owes her half. The settlement module
        // derives that from the expense split, not from anything it stores.
        settlement(alice)
                .andExpect(jsonPath("$.data.nothingToSettle").value(false))
                .andExpect(jsonPath("$.data.transfers.length()").value(1))
                .andExpect(jsonPath("$.data.transfers[0].payerId").value(bobId))
                .andExpect(jsonPath("$.data.transfers[0].recipientId").value(aliceId))
                .andExpect(jsonPath("$.data.transfers[0].amount").value(60.00));
    }

    @Test
    @DisplayName("Settlement to Expenses: confirming a transfer clears the debt without rewriting the ledger")
    void confirmingATransfer_shouldChangeWhatIsOwedButNotWhatWasSpent() throws Exception {
        recordExpense(alice, "120.00", "Hotel", "Accommodation", aliceId, List.of(aliceId, bobId));
        settleTheOnlyTransfer();

        // Two different facts, and the seam is that settlement moves one of
        // them and must not move the other: Bob's share of the hotel is still
        // $60 and always will be, but he no longer owes it.
        Map<String, Object> bobsBalance = balanceOf(bobId);
        assertThat(amount(bobsBalance, "totalShare")).isEqualByComparingTo("60.00");
        assertThat(amount(bobsBalance, "netBalance")).isEqualByComparingTo("-60.00");
        assertThat(amount(bobsBalance, "outstandingBalance")).isEqualByComparingTo("0");

        Map<String, Object> alicesBalance = balanceOf(aliceId);
        assertThat(amount(alicesBalance, "netBalance")).isEqualByComparingTo("60.00");
        assertThat(amount(alicesBalance, "outstandingBalance")).isEqualByComparingTo("0");

        // And the expense itself is untouched, so the budget does not move.
        budget(alice).andExpect(jsonPath("$.data.totalSpent").value(120.00));
    }

    @Test
    @DisplayName("Settlement to Membership: settling up is what lets a member who owed money leave")
    void settlingUp_shouldBeWhatUnblocksLeavingTheTrip() throws Exception {
        recordExpense(alice, "120.00", "Hotel", "Accommodation", aliceId, List.of(aliceId, bobId));

        leavePreview(bob).andExpect(jsonPath("$.data.outstandingBalance").value(-60.00));

        // Owing money is the whole reason the departure is refused. There is
        // nothing the caller can send to get past it — the server reads the
        // balance itself.
        leave(bob).andExpect(status().isConflict());

        // Still a member while all of that was being refused — which is also
        // what makes the emptiness check below mean anything.
        assertThat(matches(members(alice).andReturn(), "$.data[?(@.userId == " + bobId + ")]"))
                .as("Bob's membership before leaving").hasSize(1);

        settleTheOnlyTransfer();

        // The membership module asked settlement nothing. What changed is the
        // answer it gets from the balances, which is now zero.
        leavePreview(bob).andExpect(jsonPath("$.data.outstandingBalance").value(0));
        leave(bob).andExpect(status().isNoContent());

        assertThat(matches(members(alice).andReturn(), "$.data[?(@.userId == " + bobId + ")]"))
                .as("Bob's membership after leaving").isEmpty();
    }

    @Test
    @DisplayName("Membership to Expenses: a member who joined by invitation is in the next split")
    void joiningByInvitation_shouldPutTheNewMemberIntoTheNextSplit() throws Exception {
        recordExpense(alice, "120.00", "Hotel", "Accommodation", aliceId, List.of(aliceId, bobId));

        String run = Long.toHexString(System.nanoTime());
        MockHttpSession carol = signUp("carol-" + run + "@example.com", "Carol");
        Long carolId = currentUserId(carol);
        joinByInvitation(carol);

        // Carol was not on the trip when the hotel was paid for, so she owes
        // nothing towards it — joining does not backdate a split.
        assertThat(amount(balanceOf(carolId), "totalShare")).isEqualByComparingTo("0");

        recordExpense(alice, "90.00", "Dinner", "Food & Dining", aliceId,
                List.of(aliceId, bobId, carolId));

        // But she is in the next one, and the settlement proposed for her
        // follows from that split alone.
        assertThat(amount(balanceOf(carolId), "outstandingBalance")).isEqualByComparingTo("-30.00");
        assertThat(theOne(settlement(alice).andReturn(),
                "$.data.transfers[?(@.payerId == " + carolId + ")].amount"))
                .isEqualByComparingTo("30.00");
    }

    @Test
    @DisplayName("Draft to Itinerary to Expenses: an accepted draft becomes ordinary activities")
    void acceptingADraft_shouldProduceActivitiesTheRestOfTheTripCanUse() throws Exception {
        // The draft module's own tests cover everything acceptance refuses.
        // What none of them say is what acceptance produces, which is the
        // only part the other modules see.
        MvcResult accepted = acceptDraft("""
                {"activityDate":"2027-04-02","startTime":"09:00","name":"Fushimi Inari",
                 "activityType":"ATTRACTION","locationName":"Fushimi","latitude":34.96,
                 "longitude":135.77,"notes":null}
                """, """
                {"activityDate":"2027-04-02","startTime":"14:00","name":"Nishiki Market",
                 "activityType":"ATTRACTION","locationName":"Nakagyo","latitude":35.00,
                 "longitude":135.76,"notes":null}
                """);

        Long first = number(accepted, "$.data[0].id");

        // They are on the itinerary, in the order they were planned, and
        // reached through the itinerary module rather than the draft's reply.
        MvcResult itinerary = mockMvc.perform(get("/api/trips/" + tripId + "/activities")
                .session(alice)).andExpect(status().isOk()).andReturn();

        assertThat(this.<String>column(itinerary, "$.data[*].name"))
                .containsExactly("Fushimi Inari", "Nishiki Market");

        // And they are ordinary activities afterwards: an expense records
        // against one exactly as it would against a hand-entered activity,
        // and the money it creates reaches the balances like any other.
        recordExpense(alice, "80.00", "Entry tickets", "Activities", aliceId,
                List.of(aliceId, bobId), first);

        assertThat(theOne(expenses(alice).andReturn(),
                "$.data[?(@.description == 'Entry tickets')].activityId"))
                .isEqualByComparingTo(BigDecimal.valueOf(first));
        assertThat(amount(balanceOf(bobId), "outstandingBalance")).isEqualByComparingTo("-40.00");
    }

    @Test
    @DisplayName("Itinerary to Expenses: deleting an activity does not delete what it cost")
    void deletingAnActivity_shouldNotTakeTheExpenseWithIt() throws Exception {
        Long activityId = createActivity();

        recordExpense(alice, "75.00", "Tea ceremony", "Activities", aliceId,
                List.of(aliceId, bobId), activityId);

        assertThat(theOne(expenses(alice).andReturn(),
                "$.data[?(@.description == 'Tea ceremony')].activityId"))
                .isEqualByComparingTo(BigDecimal.valueOf(activityId));

        deleteActivity(activityId);

        // An itinerary is a plan and can be rewritten; money that was spent
        // cannot. The expense, its split and the balance it created all
        // outlive the activity it was recorded against.
        assertThat(matches(expenses(alice).andReturn(),
                "$.data[?(@.description == 'Tea ceremony')]")).hasSize(1);
        assertThat(amount(balanceOf(bobId), "outstandingBalance"))
                .isEqualByComparingTo("-37.50");

        // What the link becomes is deliberately not asserted. The real schema
        // declares expenses.activity_id as ON DELETE SET NULL, but these tests
        // run on H2 built from the entities, and every association in this
        // codebase is a plain Long rather than a mapped relation, so no
        // foreign key exists here to apply it. Asserting either value would be
        // asserting the test database's behaviour, not the application's.
    }

    @Test
    @DisplayName("Membership to everything: a signed-in stranger is refused by every module on the trip")
    void aStranger_shouldBeRefusedByEveryModuleOnTheTrip() throws Exception {
        // Authentication is not authorisation, and each module decides for
        // itself. One module forgetting to ask is the seam that leaks, so
        // every read on a trip is listed here rather than a representative one.
        // Each status is asserted exactly rather than as "some 4xx". A 404
        // satisfies a 4xx check just as well as a refusal does, so a path
        // renamed or mistyped here would stop testing anything and say
        // nothing about it.
        for (String path : List.of("", "/expenses", "/balances", "/budget", "/settlement",
                "/members", "/activities", "/album")) {
            mockMvc.perform(get("/api/trips/" + tripId + path).session(stranger))
                    .andExpect(status().isForbidden());
        }

        // The exception, and it is a real one rather than a missing route: a
        // non-member has no membership, so there is nothing to preview.
        mockMvc.perform(get("/api/trips/" + tripId + "/membership/leave-preview").session(stranger))
                .andExpect(status().isNotFound());

        // And writing, which is the half an authorisation check is likeliest
        // to be missing from. Presence has no read at all, so it is only
        // reachable here.
        mockMvc.perform(post("/api/trips/" + tripId + "/expenses").session(stranger).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(expenseBody("10.00", "Sneaky", "Transport", aliceId, List.of(aliceId))))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/trips/" + tripId + "/presence").session(stranger).with(csrf()))
                .andExpect(status().isForbidden());

        // The trip is untouched by any of it.
        budget(alice).andExpect(jsonPath("$.data.totalSpent").value(0));
    }







    // ---- driving the application, never the repositories ----

    private MockHttpSession signUp(String email, String displayName) throws Exception {
        MockHttpSession session = new MockHttpSession();

        mockMvc.perform(post("/api/auth/register").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + PASSWORD
                                + "\",\"displayName\":\"" + displayName + "\"}"))
                .andExpect(status().is2xxSuccessful());

        mockMvc.perform(post("/api/auth/login").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + PASSWORD + "\"}"))
                .andExpect(status().isOk());

        return session;
    }

    private Long currentUserId(MockHttpSession session) throws Exception {
        return number(mockMvc.perform(get("/api/auth/me").session(session))
                .andExpect(status().isOk()).andReturn(), "$.data.id");
    }

    private Long createTrip(MockHttpSession session) throws Exception {
        String body = """
                {"name":"Kyoto","destination":"Kyoto, Japan","startDate":"2027-04-01",
                 "endDate":"2027-04-08","groupSize":3,"groupBudget":600.00,"personalBudget":300.00}
                """;

        return number(mockMvc.perform(post("/api/trips").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().is2xxSuccessful()).andReturn(), "$.data.id");
    }

    private void joinByInvitation(MockHttpSession joiner) throws Exception {
        MvcResult invitation = mockMvc.perform(
                        post("/api/trips/" + tripId + "/invitations").session(alice).with(csrf()))
                .andExpect(status().isOk()).andReturn();

        String token = JsonPath.read(invitation.getResponse().getContentAsString(), "$.data.token");

        // Joining sets the member's own personal budget, which is why the
        // redeem carries a body rather than being a bare POST.
        mockMvc.perform(post("/api/invitations/" + token + "/redeem").session(joiner).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"personalBudget\":200.00}"))
                .andExpect(status().is2xxSuccessful());
    }

    private void recordExpense(MockHttpSession session, String amount, String description,
            String category, Long payerId, List<Long> participantIds) throws Exception {

        recordExpense(session, amount, description, category, payerId, participantIds, null);
    }

    private void recordExpense(MockHttpSession session, String amount, String description,
            String category, Long payerId, List<Long> participantIds, Long activityId)
            throws Exception {

        mockMvc.perform(post("/api/trips/" + tripId + "/expenses").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(expenseBody(amount, description, category, payerId,
                                participantIds, activityId)))
                .andExpect(status().is2xxSuccessful());
    }

    private String expenseBody(String amount, String description, String category,
            Long payerId, List<Long> participantIds) {

        return expenseBody(amount, description, category, payerId, participantIds, null);
    }

    private String expenseBody(String amount, String description, String category,
            Long payerId, List<Long> participantIds, Long activityId) {

        String participants = participantIds.stream().map(String::valueOf)
                .reduce((left, right) -> left + "," + right).orElse("");

        return "{\"amount\":" + amount + ",\"description\":\"" + description + "\",\"category\":\""
                + category + "\",\"payerId\":" + payerId + ",\"participantIds\":["
                + participants + "]"
                + (activityId == null ? "" : ",\"activityId\":" + activityId) + "}";
    }

    /**
     * Accepts activities as a member would after reading a proposal. No model
     * is involved: acceptance takes the activities back from the client, so
     * the seam into the itinerary can be driven without a provider at all.
     *
     * The marker includes the current trip dates as well as the itinerary
     * fingerprint. This fixture has no chosen city, so it has no additional
     * destination identity prefix. Read the dates through HTTP to keep the
     * seam independent of repositories and hard-coded fixture dates.
     */
    private MvcResult acceptDraft(String... activities) throws Exception {
        MvcResult details = mockMvc.perform(get("/api/trips/" + tripId).session(alice))
                .andExpect(status().isOk()).andReturn();
        String start = JsonPath.read(details.getResponse().getContentAsString(), "$.data.startDate");
        String end = JsonPath.read(details.getResponse().getContentAsString(), "$.data.endDate");
        String body = "{\"itineraryVersion\":\"" + start + ":" + end + ":" + ItineraryVersions.of(List.of())
                + "\",\"activities\":[" + String.join(",", activities) + "]}";

        return mockMvc.perform(post("/api/trips/" + tripId + "/draft/accept")
                        .session(alice).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated()).andReturn();
    }

    /** One field from every element a path selects, in the order returned. */
    private <T> List<T> column(MvcResult result, String path) throws Exception {
        return JsonPath.read(result.getResponse().getContentAsString(), path);
    }

    private Long createActivity() throws Exception {
        String body = """
                {"name":"Tea ceremony","activityType":"Experience","activityDate":"2027-04-02",
                 "startTime":"10:00:00","locationName":"Gion"}
                """;

        return number(mockMvc.perform(post("/api/trips/" + tripId + "/activities")
                        .session(alice).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().is2xxSuccessful()).andReturn(), "$.data.id");
    }

    private void deleteActivity(Long activityId) throws Exception {
        MvcResult current = mockMvc.perform(get("/api/trips/" + tripId + "/activities")
                .session(alice)).andExpect(status().isOk()).andReturn();

        Number version = ((List<Number>) JsonPath.read(current.getResponse().getContentAsString(),
                "$.data[?(@.id == " + activityId + ")].version")).get(0);

        mockMvc.perform(delete("/api/trips/" + tripId + "/activities/" + activityId)
                        .session(alice).with(csrf()).param("version", String.valueOf(version)))
                .andExpect(status().is2xxSuccessful());
    }

    private ResultActions expenses(MockHttpSession session) throws Exception {
        return mockMvc.perform(get("/api/trips/" + tripId + "/expenses").session(session))
                .andExpect(status().isOk());
    }

    /** Marks sent and confirms the one transfer the settlement proposes. */
    private void settleTheOnlyTransfer() throws Exception {
        MvcResult proposed = settlement(alice).andReturn();
        Integer transferId = JsonPath.read(
                proposed.getResponse().getContentAsString(), "$.data.transfers[0].id");

        String base = "/api/trips/" + tripId + "/settlement/transfers/" + transferId;

        mockMvc.perform(post(base + "/sent").session(bob).with(csrf()))
                .andExpect(status().isOk());
        mockMvc.perform(post(base + "/confirm").session(alice).with(csrf()))
                .andExpect(status().isOk());
    }

    private ResultActions budget(MockHttpSession session) throws Exception {
        return mockMvc.perform(get("/api/trips/" + tripId + "/budget").session(session))
                .andExpect(status().isOk());
    }

    private ResultActions settlement(MockHttpSession session) throws Exception {
        return mockMvc.perform(get("/api/trips/" + tripId + "/settlement").session(session))
                .andExpect(status().isOk());
    }

    private ResultActions members(MockHttpSession session) throws Exception {
        return mockMvc.perform(get("/api/trips/" + tripId + "/members").session(session))
                .andExpect(status().isOk());
    }

    private ResultActions leavePreview(MockHttpSession session) throws Exception {
        return mockMvc.perform(get("/api/trips/" + tripId + "/membership/leave-preview")
                        .session(session))
                .andExpect(status().isOk());
    }

    private ResultActions leave(MockHttpSession session) throws Exception {
        return mockMvc.perform(delete("/api/trips/" + tripId + "/membership")
                .session(session).with(csrf()));
    }

    /**
     * One member's row out of the balances list, looked up by id: indexing by
     * position would tie every assertion to an ordering none of these
     * endpoints promises.
     */
    private Map<String, Object> balanceOf(Long userId) throws Exception {
        MvcResult result = mockMvc.perform(get("/api/trips/" + tripId + "/balances").session(alice))
                .andExpect(status().isOk()).andReturn();

        String body = result.getResponse().getContentAsString();
        List<Map<String, Object>> rows =
                JsonPath.read(body, "$.data[?(@.userId == " + userId + ")]");

        assertThat(rows).as("balance rows for user %s in %s", userId, body).hasSize(1);
        return rows.get(0);
    }

    private static BigDecimal amount(Map<String, Object> row, String field) {
        return new BigDecimal(String.valueOf(row.get(field)));
    }

    /**
     * Filter expressions are read here rather than asserted with jsonPath(),
     * because these assertions are about how many rows a filter selects as
     * well as what is in them, and a matcher states only the second.
     *
     * The matchers themselves are fine on a filter: .value(120.00) on one
     * that selects a single value passes, and isEmpty(), doesNotExist() and
     * exists() all behave. The one thing to avoid is a List as the expected
     * value — it is compared against null and fails against correct data.
     */
    private List<Object> matches(MvcResult result, String path) throws Exception {
        return JsonPath.read(result.getResponse().getContentAsString(), path);
    }

    /** The single value a filter was expected to select, as a comparable number. */
    private BigDecimal theOne(MvcResult result, String path) throws Exception {
        List<Object> values = matches(result, path);

        assertThat(values).as("values selected by %s in %s", path,
                result.getResponse().getContentAsString()).hasSize(1);

        return new BigDecimal(String.valueOf(values.get(0)));
    }

    private Long number(MvcResult result, String path) throws Exception {
        Number value = JsonPath.read(result.getResponse().getContentAsString(), path);
        return value.longValue();
    }
}

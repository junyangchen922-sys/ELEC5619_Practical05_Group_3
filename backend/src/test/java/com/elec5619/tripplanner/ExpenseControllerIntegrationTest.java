package com.elec5619.tripplanner;

import com.elec5619.tripplanner.model.Activity;
import com.elec5619.tripplanner.model.Trip;
import com.elec5619.tripplanner.model.TripMember;
import com.elec5619.tripplanner.model.User;
import com.elec5619.tripplanner.repository.ActivityRepository;
import com.elec5619.tripplanner.repository.ExpenseRepository;
import com.elec5619.tripplanner.repository.ExpenseSplitRepository;
import com.elec5619.tripplanner.repository.TripMemberRepository;
import com.elec5619.tripplanner.repository.TripRepository;
import com.elec5619.tripplanner.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ExpenseControllerIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private UserRepository userRepository;
    @Autowired private TripRepository tripRepository;
    @Autowired private TripMemberRepository tripMemberRepository;
    @Autowired private ActivityRepository activityRepository;
    @Autowired private ExpenseRepository expenseRepository;
    @Autowired private ExpenseSplitRepository expenseSplitRepository;

    private User alice;
    private User bob;
    private User carol;
    private User outsider;
    private Trip trip;
    private MockHttpSession aliceSession;

    @BeforeEach
    void setUp() {
        expenseSplitRepository.deleteAll();
        expenseRepository.deleteAll();
        activityRepository.deleteAll();
        tripMemberRepository.deleteAll();
        tripRepository.deleteAll();
        userRepository.deleteAll();

        alice = userRepository.save(new User("alice@example.com", "hash", "Alice"));
        bob = userRepository.save(new User("bob@example.com", "hash", "Bob"));
        carol = userRepository.save(new User("carol@example.com", "hash", "Carol"));
        outsider = userRepository.save(new User("outsider@example.com", "hash", "Outsider"));

        trip = createTrip(new BigDecimal("150.00"));
        addMember(alice);
        addMember(bob);
        addMember(carol);

        aliceSession = sessionFor(alice);
    }

    @Test
    void recordExpense_shouldReturn201_andStoreEvenSplits_whenRequestIsValid() throws Exception {
        record(aliceSession, body("100.00", "Dinner", "Food & Dining", alice.getId(),
                "[" + alice.getId() + "," + bob.getId() + "," + carol.getId() + "]", null))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.id").exists())
                .andExpect(jsonPath("$.data.description").value("Dinner"))
                .andExpect(jsonPath("$.data.category").value("Food & Dining"))
                .andExpect(jsonPath("$.data.payerId").value(alice.getId()))
                .andExpect(jsonPath("$.data.participantIds.length()").value(3))
                .andExpect(jsonPath("$.data.shares[0].shareAmount").value(33.34))
                .andExpect(jsonPath("$.data.shares[1].shareAmount").value(33.33))
                .andExpect(jsonPath("$.data.budgetExceeded").value(false));

        assertThat(expenseRepository.count()).isEqualTo(1);
        assertThat(expenseSplitRepository.findAll().stream()
                .map(split -> split.getShareAmount())
                .reduce(BigDecimal.ZERO, BigDecimal::add))
                .isEqualByComparingTo("100.00");
    }

    @Test
    void recordExpense_shouldLinkActivity_whenActivityBelongsToTrip() throws Exception {
        Activity activity = createActivity();

        record(aliceSession, body("20.00", "Tickets", "Activities", bob.getId(),
                "[" + bob.getId() + "]", activity.getId()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.activityId").value(activity.getId()));
    }

    @Test
    void recordExpense_shouldReturnAmountWithTwoDecimals_whenSubmittedAsWholeNumber() throws Exception {
        String response = record(aliceSession, body("30", "Tickets", "Activities", alice.getId(),
                "[" + alice.getId() + "]", null))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString();

        assertThat(response).contains("\"amount\":30.00");
    }

    @Test
    void recordExpense_shouldWarnButStillRecord_whenGroupBudgetExceeded() throws Exception {
        record(aliceSession, body("200.00", "Hotel", "Accommodation", alice.getId(),
                "[" + alice.getId() + "," + bob.getId() + "]", null))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.budgetExceeded").value(true));

        assertThat(expenseRepository.count()).isEqualTo(1);
    }

    @Test
    void recordExpense_shouldReturn400_whenAmountIsNotANumber() throws Exception {
        record(aliceSession, body("\"abc\"", "Dinner", "Food & Dining", alice.getId(),
                "[" + alice.getId() + "]", null))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false));

        assertThat(expenseRepository.count()).isZero();
    }

    @Test
    void recordExpense_shouldReturn400_whenAmountMissing() throws Exception {
        record(aliceSession, body("null", "Dinner", "Food & Dining", alice.getId(),
                "[" + alice.getId() + "]", null))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("amount")));

        assertThat(expenseRepository.count()).isZero();
    }

    @Test
    void recordExpense_shouldReturn400_whenCategoryOutsideFixedSet() throws Exception {
        record(aliceSession, body("10.00", "Snacks", "Food", alice.getId(),
                "[" + alice.getId() + "]", null))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("category")));

        assertThat(expenseRepository.count()).isZero();
    }

    @Test
    void recordExpense_shouldReturn400_whenNoParticipants() throws Exception {
        record(aliceSession, body("10.00", "Snacks", "Shopping", alice.getId(), "[]", null))
                .andExpect(status().isBadRequest());

        assertThat(expenseRepository.count()).isZero();
        assertThat(expenseSplitRepository.count()).isZero();
    }

    @Test
    void recordExpense_shouldReturn400_whenParticipantIsNotAMember() throws Exception {
        record(aliceSession, body("10.00", "Taxi", "Transport", alice.getId(),
                "[" + alice.getId() + "," + outsider.getId() + "]", null))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("participantIds")));
    }

    @Test
    void recordExpense_shouldReturn400_whenPayerIsNotAMember() throws Exception {
        record(aliceSession, body("10.00", "Taxi", "Transport", outsider.getId(),
                "[" + alice.getId() + "]", null))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("payerId")));
    }

    @Test
    void recordExpense_shouldReturn403_whenCallerIsNotAMember() throws Exception {
        record(sessionFor(outsider), body("10.00", "Taxi", "Transport", alice.getId(),
                "[" + alice.getId() + "]", null))
                .andExpect(status().isForbidden());
    }

    @Test
    void recordExpense_shouldReturn404_whenTripDoesNotExist() throws Exception {
        mockMvc.perform(post("/api/trips/{tripId}/expenses", 999999L).with(csrf())
                        .session(aliceSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body("10.00", "Taxi", "Transport", alice.getId(),
                                "[" + alice.getId() + "]", null)))
                .andExpect(status().isNotFound());
    }

    @Test
    void recordExpense_shouldReturn401_whenNotAuthenticated() throws Exception {
        mockMvc.perform(post("/api/trips/{tripId}/expenses", trip.getId()).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body("10.00", "Taxi", "Transport", alice.getId(),
                                "[" + alice.getId() + "]", null)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void getExpensesAndBalances_shouldReflectRecordedExpenses() throws Exception {
        record(aliceSession, body("90.00", "Dinner", "Food & Dining", alice.getId(),
                "[" + alice.getId() + "," + bob.getId() + "," + carol.getId() + "]", null))
                .andExpect(status().isCreated());

        mockMvc.perform(get("/api/trips/{tripId}/expenses", trip.getId()).session(sessionFor(bob)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].budgetExceeded").doesNotExist());

        mockMvc.perform(get("/api/trips/{tripId}/balances", trip.getId()).session(sessionFor(bob)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(3))
                .andExpect(jsonPath("$.data[?(@.userId == " + alice.getId() + ")].netBalance").value(60.00))
                .andExpect(jsonPath("$.data[?(@.userId == " + bob.getId() + ")].netBalance").value(-30.00))
                .andExpect(jsonPath("$.data[?(@.userId == " + carol.getId() + ")].netBalance").value(-30.00));
    }

    private ResultActions record(MockHttpSession session, String json) throws Exception {
        return mockMvc.perform(post("/api/trips/{tripId}/expenses", trip.getId()).with(csrf())
                .session(session)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json));
    }

    private String body(String amount, String description, String category,
                        Long payerId, String participantIds, Long activityId) {
        return """
                {"amount": %s, "description": "%s", "category": "%s",
                 "payerId": %d, "participantIds": %s, "activityId": %s}
                """.formatted(amount, description, category, payerId, participantIds, activityId);
    }

    private MockHttpSession sessionFor(User user) {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute("authenticatedUserId", user.getId());
        return session;
    }

    private Trip createTrip(BigDecimal groupBudget) {
        Trip newTrip = new Trip();
        newTrip.setCreatedBy(alice.getId());
        newTrip.setName("Sydney weekend");
        newTrip.setDestination("Sydney");
        newTrip.setStartDate(LocalDate.of(2026, 10, 1));
        newTrip.setEndDate(LocalDate.of(2026, 10, 3));
        newTrip.setGroupSize(3);
        newTrip.setGroupBudget(groupBudget);
        newTrip.setCreatedAt(LocalDateTime.now());
        newTrip.setUpdatedAt(LocalDateTime.now());
        return tripRepository.save(newTrip);
    }

    private void addMember(User user) {
        TripMember member = new TripMember();
        member.setTripId(trip.getId());
        member.setUserId(user.getId());
        member.setPersonalBudget(new BigDecimal("500.00"));
        member.setJoinedAt(LocalDateTime.now());
        tripMemberRepository.save(member);
    }

    private Activity createActivity() {
        Activity activity = new Activity();
        activity.setTripId(trip.getId());
        activity.setCreatedBy(alice.getId());
        activity.setName("Opera House tour");
        activity.setActivityType("Sightseeing");
        activity.setActivityDate(LocalDate.of(2026, 10, 2));
        activity.setLocationName("Sydney Opera House");
        return activityRepository.save(activity);
    }
}

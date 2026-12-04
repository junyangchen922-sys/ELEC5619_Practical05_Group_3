package com.elec5619.tripplanner;

import com.elec5619.tripplanner.model.BudgetAllocation;
import com.elec5619.tripplanner.model.Expense;
import com.elec5619.tripplanner.model.ExpenseCategory;
import com.elec5619.tripplanner.model.ExpenseSplit;
import com.elec5619.tripplanner.model.Trip;
import com.elec5619.tripplanner.model.TripMember;
import com.elec5619.tripplanner.model.User;
import com.elec5619.tripplanner.repository.BudgetAllocationRepository;
import com.elec5619.tripplanner.repository.ExpenseRepository;
import com.elec5619.tripplanner.repository.ExpenseSplitRepository;
import com.elec5619.tripplanner.repository.TripMemberRepository;
import com.elec5619.tripplanner.repository.TripRepository;
import com.elec5619.tripplanner.repository.UserRepository;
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
import org.springframework.test.web.servlet.ResultActions;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class BudgetControllerIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private UserRepository userRepository;
    @Autowired private TripRepository tripRepository;
    @Autowired private TripMemberRepository tripMemberRepository;
    @Autowired private ExpenseRepository expenseRepository;
    @Autowired private ExpenseSplitRepository expenseSplitRepository;
    @Autowired private BudgetAllocationRepository budgetAllocationRepository;

    private User alice;
    private User bob;
    private User carol;
    private User outsider;
    private Trip trip;

    @BeforeEach
    void setUp() {
        budgetAllocationRepository.deleteAll();
        expenseSplitRepository.deleteAll();
        expenseRepository.deleteAll();
        tripMemberRepository.deleteAll();
        tripRepository.deleteAll();
        userRepository.deleteAll();

        alice = userRepository.save(new User("alice@example.com", "hash", "Alice"));
        bob = userRepository.save(new User("bob@example.com", "hash", "Bob"));
        carol = userRepository.save(new User("carol@example.com", "hash", "Carol"));
        outsider = userRepository.save(new User("outsider@example.com", "hash", "Outsider"));

        trip = createTrip(new BigDecimal("150.00"));
        addMember(alice, new BigDecimal("100.00"));
        addMember(bob, new BigDecimal("50.00"));
        addMember(carol, new BigDecimal("300.00"));
    }

    @Test
    @DisplayName("AC-B1, AC-B4, AC-B5, AC-B6: group, category and member figures")
    void getBudget_shouldSummariseGroupCategoriesAndMembers() throws Exception {
        budgetAllocationRepository.save(new BudgetAllocation(
                trip.getId(), ExpenseCategory.FOOD_AND_DINING.getLabel(), new BigDecimal("50.00")));
        budgetAllocationRepository.save(new BudgetAllocation(
                trip.getId(), ExpenseCategory.TRANSPORT.getLabel(), new BigDecimal("80.00")));

        // Alice pays 90 for dinner, split three ways (30 each).
        recordExpense("Dinner", new BigDecimal("90.00"), ExpenseCategory.FOOD_AND_DINING,
                alice, List.of(alice, bob, carol), new BigDecimal("30.00"));
        // Bob pays 70 for a taxi, split between Alice and Bob (35 each).
        recordExpense("Taxi", new BigDecimal("70.00"), ExpenseCategory.TRANSPORT,
                bob, List.of(alice, bob), new BigDecimal("35.00"));

        getBudget(alice)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.groupBudget").value(150.00))
                .andExpect(jsonPath("$.data.totalSpent").value(160.00))
                // AC-B3: the overrun is shown as a negative figure, not as zero.
                .andExpect(jsonPath("$.data.remainingBudget").value(-10.00))

                // Every fixed category is present, in FR-E16 order.
                .andExpect(jsonPath("$.data.categories.length()").value(5))
                .andExpect(jsonPath("$.data.categories[0].category").value("Transport"))
                .andExpect(jsonPath("$.data.categories[0].allocatedAmount").value(80.00))
                .andExpect(jsonPath("$.data.categories[0].spent").value(70.00))
                .andExpect(jsonPath("$.data.categories[0].remaining").value(10.00))
                .andExpect(jsonPath("$.data.categories[0].overAllocation").value(false))
                .andExpect(jsonPath("$.data.categories[2].category").value("Food & Dining"))
                .andExpect(jsonPath("$.data.categories[2].spent").value(90.00))
                // AC-B4: over its allocation even though it is inside the group budget.
                .andExpect(jsonPath("$.data.categories[2].overAllocation").value(true))
                .andExpect(jsonPath("$.data.categories[2].remaining").value(-40.00))
                // A5: a category with no allocation carries nulls, not zeroes.
                .andExpect(jsonPath("$.data.categories[1].category").value("Accommodation"))
                .andExpect(jsonPath("$.data.categories[1].allocatedAmount").doesNotExist())
                .andExpect(jsonPath("$.data.categories[1].remaining").doesNotExist())
                .andExpect(jsonPath("$.data.categories[1].spent").value(0.00))

                // Owner first, then join order.
                .andExpect(jsonPath("$.data.members.length()").value(3))
                .andExpect(jsonPath("$.data.members[0].userId").value(alice.getId()))
                .andExpect(jsonPath("$.data.members[0].displayName").value("Alice"))
                .andExpect(jsonPath("$.data.members[0].personalBudget").value(100.00))
                .andExpect(jsonPath("$.data.members[0].share").value(65.00))
                .andExpect(jsonPath("$.data.members[0].remaining").value(35.00))
                .andExpect(jsonPath("$.data.members[0].exceeded").value(false))
                // AC-B6: what each member fronted, alongside their own share.
                .andExpect(jsonPath("$.data.members[0].totalPaid").value(90.00))
                // AC-B5: Bob's share is past his personal budget.
                .andExpect(jsonPath("$.data.members[1].userId").value(bob.getId()))
                .andExpect(jsonPath("$.data.members[1].share").value(65.00))
                .andExpect(jsonPath("$.data.members[1].remaining").value(-15.00))
                .andExpect(jsonPath("$.data.members[1].exceeded").value(true))
                .andExpect(jsonPath("$.data.members[1].totalPaid").value(70.00))
                .andExpect(jsonPath("$.data.members[2].userId").value(carol.getId()))
                .andExpect(jsonPath("$.data.members[2].share").value(30.00))
                .andExpect(jsonPath("$.data.members[2].totalPaid").value(0.00));
    }

    @Test
    @DisplayName("AC-B2: an empty ledger shows the full budget and zero spending")
    void getBudget_shouldShowFullBudget_whenNoExpensesRecorded() throws Exception {
        getBudget(alice)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.groupBudget").value(150.00))
                .andExpect(jsonPath("$.data.totalSpent").value(0.00))
                .andExpect(jsonPath("$.data.remainingBudget").value(150.00))
                .andExpect(jsonPath("$.data.categories[0].spent").value(0.00))
                .andExpect(jsonPath("$.data.members[0].share").value(0.00))
                .andExpect(jsonPath("$.data.members[0].remaining").value(100.00))
                .andExpect(jsonPath("$.data.members[0].exceeded").value(false));
    }

    @Test
    @DisplayName("UC-B1 E1: personal budgets are still presented when no group budget is set")
    void getBudget_shouldReportNoGroupBudget_whenTripHasNone() throws Exception {
        trip.setGroupBudget(null);
        tripRepository.save(trip);

        recordExpense("Snacks", new BigDecimal("20.00"), ExpenseCategory.SHOPPING,
                alice, List.of(alice), new BigDecimal("20.00"));

        getBudget(bob)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.groupBudget").doesNotExist())
                .andExpect(jsonPath("$.data.remainingBudget").doesNotExist())
                .andExpect(jsonPath("$.data.totalSpent").value(20.00))
                .andExpect(jsonPath("$.data.members.length()").value(3))
                .andExpect(jsonPath("$.data.members[0].personalBudget").value(100.00));
    }

    @Test
    @DisplayName("AC-B7: presenting the summary modifies nothing")
    void getBudget_shouldNotModifyAnything() throws Exception {
        recordExpense("Dinner", new BigDecimal("90.00"), ExpenseCategory.FOOD_AND_DINING,
                alice, List.of(alice, bob, carol), new BigDecimal("30.00"));

        long expensesBefore = expenseRepository.count();
        long splitsBefore = expenseSplitRepository.count();
        long membersBefore = tripMemberRepository.count();
        BigDecimal budgetBefore = tripRepository.findById(trip.getId()).orElseThrow().getGroupBudget();

        getBudget(alice).andExpect(status().isOk());
        getBudget(bob).andExpect(status().isOk());

        assertThat(expenseRepository.count()).isEqualTo(expensesBefore);
        assertThat(expenseSplitRepository.count()).isEqualTo(splitsBefore);
        assertThat(tripMemberRepository.count()).isEqualTo(membersBefore);
        assertThat(tripRepository.findById(trip.getId()).orElseThrow().getGroupBudget())
                .isEqualByComparingTo(budgetBefore);
    }

    @Test
    void getBudget_shouldReturn403_whenCallerIsNotAMember() throws Exception {
        getBudget(outsider).andExpect(status().isForbidden());
    }

    @Test
    void getBudget_shouldReturn404_whenTripDoesNotExist() throws Exception {
        mockMvc.perform(get("/api/trips/{tripId}/budget", 999999L).session(sessionFor(alice)))
                .andExpect(status().isNotFound());
    }

    @Test
    void getBudget_shouldReturn401_whenNotAuthenticated() throws Exception {
        mockMvc.perform(get("/api/trips/{tripId}/budget", trip.getId()))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("FR-B12, FR-B13: a member revises their own budget, and nothing about the money moves")
    void updatePersonalBudget_shouldChangeOnlyTheRemainingFigure() throws Exception {
        // Bob's share is 65 against a personal budget of 50, so he is over.
        recordExpense("Dinner", new BigDecimal("90.00"), ExpenseCategory.FOOD_AND_DINING,
                alice, List.of(alice, bob, carol), new BigDecimal("30.00"));
        recordExpense("Taxi", new BigDecimal("70.00"), ExpenseCategory.TRANSPORT,
                bob, List.of(alice, bob), new BigDecimal("35.00"));

        getBudget(bob)
                .andExpect(jsonPath("$.data.members[1].remaining").value(-15.00))
                .andExpect(jsonPath("$.data.members[1].exceeded").value(true));

        putPersonalBudget(bob, "80.00")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.members[1].personalBudget").value(80.00))
                .andExpect(jsonPath("$.data.members[1].remaining").value(15.00))
                .andExpect(jsonPath("$.data.members[1].exceeded").value(false))
                // What he owes and what he fronted are untouched: a budget is
                // an intention, not a debt.
                .andExpect(jsonPath("$.data.members[1].share").value(65.00))
                .andExpect(jsonPath("$.data.members[1].totalPaid").value(70.00))
                // Nor does it touch the group's figures or anyone else's.
                .andExpect(jsonPath("$.data.groupBudget").value(150.00))
                .andExpect(jsonPath("$.data.totalSpent").value(160.00))
                .andExpect(jsonPath("$.data.members[0].personalBudget").value(100.00))
                .andExpect(jsonPath("$.data.members[2].personalBudget").value(300.00));

        assertThat(tripMemberRepository.findByTripIdAndUserId(trip.getId(), bob.getId())
                .orElseThrow().getPersonalBudget()).isEqualByComparingTo("80.00");
        assertThat(expenseSplitRepository.count()).isEqualTo(5);
    }

    @Test
    @DisplayName("FR-B12: a member can set only their own budget, and only a valid one")
    void updatePersonalBudget_shouldRejectOutsidersAndInvalidAmounts() throws Exception {
        mockMvc.perform(put("/api/trips/{tripId}/budget/personal", trip.getId()).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"personalBudget\":10}"))
                .andExpect(status().isUnauthorized());

        // A non-member has no personal budget on this trip to set.
        putPersonalBudget(outsider, "10.00").andExpect(status().isForbidden());

        for (String invalid : new String[]{"-0.01", "0.001", "10000000000", "null"}) {
            putPersonalBudget(bob, invalid).andExpect(status().isBadRequest());
        }
        // The boundary itself is accepted, matching creating and joining.
        putPersonalBudget(bob, "9999999999.99").andExpect(status().isOk());

        assertThat(tripMemberRepository.findByTripIdAndUserId(trip.getId(), bob.getId())
                .orElseThrow().getPersonalBudget()).isEqualByComparingTo("9999999999.99");
    }

    private ResultActions getBudget(User user) throws Exception {
        return mockMvc.perform(
                get("/api/trips/{tripId}/budget", trip.getId()).session(sessionFor(user)));
    }

    private ResultActions putPersonalBudget(User user, String amount) throws Exception {
        return mockMvc.perform(put("/api/trips/{tripId}/budget/personal", trip.getId())
                .with(csrf()).session(sessionFor(user))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"personalBudget\":" + amount + "}"));
    }

    private void recordExpense(
            String description,
            BigDecimal amount,
            ExpenseCategory category,
            User payer,
            List<User> participants,
            BigDecimal shareEach
    ) {
        Expense expense = new Expense();
        expense.setTripId(trip.getId());
        expense.setPaidBy(payer.getId());
        expense.setDescription(description);
        expense.setAmount(amount);
        expense.setCategory(category);
        Expense saved = expenseRepository.save(expense);

        expenseSplitRepository.saveAll(participants.stream()
                .map(participant -> new ExpenseSplit(saved.getId(), participant.getId(), shareEach))
                .toList());
    }

    private Trip createTrip(BigDecimal groupBudget) {
        Trip newTrip = new Trip();
        newTrip.setCreatedBy(alice.getId());
        newTrip.setName("Budget trip");
        newTrip.setDestination("Sydney");
        newTrip.setStartDate(LocalDate.of(2026, 10, 1));
        newTrip.setEndDate(LocalDate.of(2026, 10, 3));
        newTrip.setGroupSize(3);
        newTrip.setGroupBudget(groupBudget);
        newTrip.setCreatedAt(LocalDateTime.now());
        newTrip.setUpdatedAt(LocalDateTime.now());
        return tripRepository.save(newTrip);
    }

    private void addMember(User user, BigDecimal personalBudget) {
        TripMember member = new TripMember();
        member.setTripId(trip.getId());
        member.setUserId(user.getId());
        member.setPersonalBudget(personalBudget);
        member.setJoinedAt(LocalDateTime.now());
        tripMemberRepository.save(member);
    }

    private MockHttpSession sessionFor(User user) {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute("authenticatedUserId", user.getId());
        return session;
    }
}

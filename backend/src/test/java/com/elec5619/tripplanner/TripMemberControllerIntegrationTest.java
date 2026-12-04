package com.elec5619.tripplanner;

import com.elec5619.tripplanner.model.Trip;
import com.elec5619.tripplanner.model.TripMember;
import com.elec5619.tripplanner.model.User;
import com.elec5619.tripplanner.repository.TripMemberRepository;
import com.elec5619.tripplanner.repository.TripRepository;
import com.elec5619.tripplanner.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import org.springframework.transaction.annotation.Transactional;
import com.elec5619.tripplanner.model.Expense;
import com.elec5619.tripplanner.model.ExpenseSplit;
import com.elec5619.tripplanner.model.ExpenseCategory;
import com.elec5619.tripplanner.repository.ExpenseRepository;
import com.elec5619.tripplanner.repository.ExpenseSplitRepository;
import com.elec5619.tripplanner.service.ExpenseService;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.junit.jupiter.api.Assertions.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class TripMemberControllerIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private UserRepository userRepository;
    @Autowired private TripRepository tripRepository;
    @Autowired private TripMemberRepository tripMemberRepository;

    @Autowired private ExpenseRepository expenseRepository;
    @Autowired private ExpenseSplitRepository expenseSplitRepository;
    @Autowired private ExpenseService expenseService;

    private User owner;
    private User member;
    private User outsider;
    private Trip trip;

    @BeforeEach
    void setUp() {
        tripMemberRepository.deleteAll();
        tripMemberRepository.flush();

        tripRepository.deleteAll();
        tripRepository.flush();

        userRepository.deleteAll();
        userRepository.flush();
        member = userRepository.save(new User("member@example.com", "hash", null));
        owner = userRepository.save(new User("owner@example.com", "hash", "Owner"));
        outsider = userRepository.save(new User("outsider@example.com", "hash", "Outsider"));

        Trip newTrip = new Trip();
        newTrip.setCreatedBy(owner.getId());
        newTrip.setName("Members trip");
        newTrip.setDestination("Sydney");
        newTrip.setStartDate(LocalDate.of(2026, 10, 1));
        newTrip.setEndDate(LocalDate.of(2026, 10, 3));
        newTrip.setGroupSize(2);
        newTrip.setCreatedAt(LocalDateTime.now());
        newTrip.setUpdatedAt(LocalDateTime.now());
        trip = tripRepository.save(newTrip);

        // The non-owner joins first, so the owner-first ordering is actually exercised.
        addMember(member, LocalDateTime.now().minusDays(1));
        addMember(owner, LocalDateTime.now());
    }

    @Test
    void getMembers_shouldReturnOwnerFirst_withDisplayNameAndOwnerFlag() throws Exception {
        mockMvc.perform(get("/api/trips/{tripId}/members", trip.getId()).session(sessionFor(member)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.length()").value(2))
                .andExpect(jsonPath("$.data[0].userId").value(owner.getId()))
                .andExpect(jsonPath("$.data[0].displayName").value("Owner"))
                .andExpect(jsonPath("$.data[0].isOwner").value(true))
                .andExpect(jsonPath("$.data[1].userId").value(member.getId()))
                .andExpect(jsonPath("$.data[1].displayName").doesNotExist())
                .andExpect(jsonPath("$.data[1].isOwner").value(false))
                .andExpect(jsonPath("$.data[0].owner").doesNotExist());
    }

    @Test
    void getMembers_shouldReturn403_whenCallerIsNotAMember() throws Exception {
        mockMvc.perform(get("/api/trips/{tripId}/members", trip.getId()).session(sessionFor(outsider)))
                .andExpect(status().isForbidden());
    }

    @Test
    void getMembers_shouldReturn404_whenTripDoesNotExist() throws Exception {
        mockMvc.perform(get("/api/trips/{tripId}/members", 999999L).session(sessionFor(owner)))
                .andExpect(status().isNotFound());
    }

    @Test
    void getMembers_shouldReturn401_whenNotAuthenticated() throws Exception {
        mockMvc.perform(get("/api/trips/{tripId}/members", trip.getId()))
                .andExpect(status().isUnauthorized());
    }


    @Test
    @Transactional
    void ownerCanRemoveMember_andMemberLosesAccess() throws Exception {
        mockMvc.perform(delete("/api/trips/{tripId}/members/{memberId}", trip.getId(), member.getId())
                .with(csrf())
                .session(sessionFor(owner)))
                .andExpect(status().isNoContent());
        assertFalse(tripMemberRepository.existsByTripIdAndUserId(trip.getId(), member.getId()));
        mockMvc.perform(get("/api/trips/{tripId}", trip.getId()).session(sessionFor(member)))
                .andExpect(status().isForbidden());
    }

    @Test
    @Transactional
    void nonOwnerAndOwnerSelfRemovalAreRejected() throws Exception {
        for (User caller : new User[]{member, outsider}) {
            mockMvc.perform(delete("/api/trips/{tripId}/members/{memberId}", trip.getId(), member.getId())
                    .with(csrf())
                    .session(sessionFor(caller)))
                    .andExpect(status().isForbidden());
        }
        mockMvc.perform(delete("/api/trips/{tripId}/members/{memberId}", trip.getId(), owner.getId())
                .with(csrf())
                .session(sessionFor(owner)))
                .andExpect(status().isForbidden());
        assertEquals(2, tripMemberRepository.findByTripId(trip.getId()).size());
    }

    @Test
    @Transactional
    void previewDoesNotRemove_andMissingMemberReturns404() throws Exception {
        mockMvc.perform(get("/api/trips/{tripId}/members/{memberId}/removal-preview",
                trip.getId(), member.getId()).session(sessionFor(owner)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.netBalance").value(0));
        assertTrue(tripMemberRepository.existsByTripIdAndUserId(trip.getId(), member.getId()));
        mockMvc.perform(delete("/api/trips/{tripId}/members/{memberId}", trip.getId(), outsider.getId())
                .with(csrf())
                .session(sessionFor(owner)))
                .andExpect(status().isNotFound());
    }

    @Test
    @Transactional
    void removalRequiresAuthentication() throws Exception {
        mockMvc.perform(delete("/api/trips/{tripId}/members/{memberId}", trip.getId(), member.getId())
                .with(csrf()))
                .andExpect(status().isUnauthorized());
        assertTrue(tripMemberRepository.existsByTripIdAndUserId(trip.getId(), member.getId()));
    }

    /**
     * Clears the trip's one outstanding transfer the way its two parties
     * would. Removal now depends on settlement, so the test has to go
     * through it rather than write the balance away.
     */
    private void settleUp(User payer, User recipient) throws Exception {
        String settlement = mockMvc.perform(get("/api/trips/{tripId}/settlement", trip.getId())
                        .session(sessionFor(owner)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        long transferId = com.jayway.jsonpath.JsonPath.parse(settlement)
                .read("$.data.transfers[0].id", Number.class).longValue();
        String transfer = "/api/trips/" + trip.getId() + "/settlement/transfers/" + transferId;
        mockMvc.perform(post(transfer + "/sent").with(csrf()).session(sessionFor(payer)))
                .andExpect(status().isOk());
        mockMvc.perform(post(transfer + "/confirm").with(csrf()).session(sessionFor(recipient)))
                .andExpect(status().isOk());
    }

    @Test
    @Transactional
    void aTransferAwaitingConfirmationBlocksRemovalEvenAtAZeroBalance() throws Exception {
        recordSplit(owner, member, new BigDecimal("100.00"));
        String settlement = mockMvc.perform(get("/api/trips/{tripId}/settlement", trip.getId())
                        .session(sessionFor(owner)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        long transferId = com.jayway.jsonpath.JsonPath.parse(settlement)
                .read("$.data.transfers[0].id", Number.class).longValue();
        mockMvc.perform(post("/api/trips/{tripId}/settlement/transfers/{id}/sent", trip.getId(), transferId)
                .with(csrf()).session(sessionFor(member))).andExpect(status().isOk());

        // A later expense in the other direction nets the member out to zero
        // while their claimed payment is still waiting on the owner.
        recordSplit(member, owner, new BigDecimal("100.00"));
        mockMvc.perform(get("/api/trips/{tripId}/members/{memberId}/removal-preview",
                trip.getId(), member.getId()).session(sessionFor(owner)))
                .andExpect(jsonPath("$.data.outstandingBalance").value(0));

        mockMvc.perform(delete("/api/trips/{tripId}/members/{memberId}", trip.getId(), member.getId())
                .with(csrf()).session(sessionFor(owner)))
                .andExpect(status().isConflict());
        assertTrue(tripMemberRepository.existsByTripIdAndUserId(trip.getId(), member.getId()));
    }

    /** One expense paid by {@code payer}, shared wholly by {@code debtor}. */
    private void recordSplit(User payer, User debtor, BigDecimal amount) {
        Expense expense = new Expense();
        expense.setTripId(trip.getId());
        expense.setPaidBy(payer.getId());
        expense.setDescription("Shared cost");
        expense.setAmount(amount);
        expense.setCategory(ExpenseCategory.values()[0]);
        expense = expenseRepository.saveAndFlush(expense);
        ExpenseSplit split = new ExpenseSplit();
        split.setExpenseId(expense.getId());
        split.setUserId(debtor.getId());
        split.setShareAmount(amount);
        expenseSplitRepository.saveAndFlush(split);
    }

    @Test
    @Transactional
    void outstandingBalanceBlocksRemoval_andLedgerSurvivesIt() throws Exception {
        Expense expense = new Expense();
        expense.setTripId(trip.getId());
        expense.setPaidBy(owner.getId());
        expense.setDescription("Shared food");
        expense.setAmount(new BigDecimal("100.00"));
        expense.setCategory(ExpenseCategory.values()[0]);
        expense = expenseRepository.saveAndFlush(expense);
        ExpenseSplit split = new ExpenseSplit();
        split.setExpenseId(expense.getId());
        split.setUserId(member.getId());
        split.setShareAmount(new BigDecimal("100.00"));
        expenseSplitRepository.saveAndFlush(split);

        mockMvc.perform(get("/api/trips/{tripId}/members/{memberId}/removal-preview",
                trip.getId(), member.getId()).session(sessionFor(owner)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.netBalance").value(-100));

        // No acknowledgement gets past this: the balance itself is the gate.
        mockMvc.perform(delete("/api/trips/{tripId}/members/{memberId}", trip.getId(), member.getId())
                .with(csrf())
                .session(sessionFor(owner)))
                .andExpect(status().isConflict());
        assertTrue(tripMemberRepository.existsByTripIdAndUserId(trip.getId(), member.getId()));

        settleUp(member, owner);

        mockMvc.perform(delete("/api/trips/{tripId}/members/{memberId}", trip.getId(), member.getId())
                .with(csrf())
                .session(sessionFor(owner)))
                .andExpect(status().isNoContent());
        assertTrue(expenseRepository.existsById(expense.getId()));
        assertTrue(expenseSplitRepository.existsById(split.getId()));
        assertEquals(0, expenseService.getBalances(trip.getId(), owner.getId()).stream()
                .filter(balance -> balance.userId().equals(member.getId())).findFirst().orElseThrow()
                .netBalance().compareTo(new BigDecimal("-100.00")));
    }

    private void addMember(User user, LocalDateTime joinedAt) {
        TripMember tripMember = new TripMember();
        tripMember.setTripId(trip.getId());
        tripMember.setUserId(user.getId());
        tripMember.setPersonalBudget(new BigDecimal("300.00"));
        tripMember.setJoinedAt(joinedAt);
        tripMemberRepository.save(tripMember);
    }

    private MockHttpSession sessionFor(User user) {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute("authenticatedUserId", user.getId());
        return session;
    }
}

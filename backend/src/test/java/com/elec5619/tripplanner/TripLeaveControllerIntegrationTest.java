package com.elec5619.tripplanner;

import com.elec5619.tripplanner.model.*;
import com.elec5619.tripplanner.repository.*;
import com.elec5619.tripplanner.service.ExpenseService;
import com.elec5619.tripplanner.service.InvitationRedeemService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class TripLeaveControllerIntegrationTest {
    @Autowired private MockMvc mvc;
    @Autowired private UserRepository users;
    @Autowired private TripRepository trips;
    @Autowired private TripMemberRepository members;
    @Autowired private ExpenseRepository expenses;
    @Autowired private ExpenseSplitRepository splits;
    @Autowired private ActivityRepository activities;
    @Autowired private TripInvitationRepository invitations;
    @Autowired private ExpenseService expenseService;
    @Autowired private InvitationRedeemService redeemService;
    private User owner;
    private User member;
    private User outsider;
    private Trip trip;

    @BeforeEach
    void setUp() {
        // Unique fixtures and rollback avoid deleting data from other test classes.
        String suffix = UUID.randomUUID().toString();
        owner = users.save(new User("owner-" + suffix + "@example.com", "hash", "Owner"));
        member = users.save(new User("member-" + suffix + "@example.com", "hash", "Member"));
        outsider = users.save(new User("outsider-" + suffix + "@example.com", "hash", "Outsider"));
        Trip draft = new Trip();
        draft.setCreatedBy(owner.getId());
        draft.setName("Leave trip test");
        draft.setDestination("Sydney");
        // Leaving is allowed even after the trip has started.
        draft.setStartDate(LocalDate.now().minusDays(2));
        draft.setEndDate(LocalDate.now().plusDays(2));
        draft.setGroupSize(2);
        draft.setCreatedAt(LocalDateTime.now());
        draft.setUpdatedAt(LocalDateTime.now());
        trip = trips.save(draft);
        addMember(owner);
        addMember(member);
    }

    private void addMember(User user) {
        TripMember membership = new TripMember();
        membership.setTripId(trip.getId());
        membership.setUserId(user.getId());
        membership.setPersonalBudget(new BigDecimal("300.00"));
        membership.setJoinedAt(LocalDateTime.now());
        members.saveAndFlush(membership);
    }

    private MockHttpSession session(User user) {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute("authenticatedUserId", user.getId());
        return session;
    }

    private String endpoint() { return "/api/trips/" + trip.getId() + "/membership"; }

    /**
     * Clears the trip's one outstanding transfer the way its two parties
     * would, so that a test can reach the state where leaving is allowed.
     * Leaving now depends on settlement, so the tests have to go through it.
     */
    private void settleUp(User payer, User recipient) throws Exception {
        String settlement = mvc.perform(get("/api/trips/" + trip.getId() + "/settlement")
                        .session(session(owner)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        long transferId = com.jayway.jsonpath.JsonPath.parse(settlement)
                .read("$.data.transfers[0].id", Number.class).longValue();
        String transfer = "/api/trips/" + trip.getId() + "/settlement/transfers/" + transferId;
        mvc.perform(post(transfer + "/sent").with(csrf()).session(session(payer)))
                .andExpect(status().isOk());
        mvc.perform(post(transfer + "/confirm").with(csrf()).session(session(recipient)))
                .andExpect(status().isOk());
    }

    @Test
    void previewDoesNotChangeMembership() throws Exception {
        mvc.perform(get(endpoint() + "/leave-preview").session(session(member)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.userId").value(member.getId()))
                .andExpect(jsonPath("$.data.netBalance").value(0));
        assertTrue(members.existsByTripIdAndUserId(trip.getId(), member.getId()));
    }

    @Test
    void leavingRemovesOnlyCallerAndRevokesAccessAndListEntry() throws Exception {
        mvc.perform(delete(endpoint()).with(csrf()).session(session(member))).andExpect(status().isNoContent());
        assertFalse(members.existsByTripIdAndUserId(trip.getId(), member.getId()));
        assertTrue(members.existsByTripIdAndUserId(trip.getId(), owner.getId()));
        mvc.perform(get("/api/trips/" + trip.getId()).session(session(member)))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/trips").session(session(member)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.length()").value(0));
    }

    @Test
    void ownerCannotPreviewOrLeave() throws Exception {
        mvc.perform(get(endpoint() + "/leave-preview").session(session(owner)))
                .andExpect(status().isForbidden());
        mvc.perform(delete(endpoint()).with(csrf()).session(session(owner))).andExpect(status().isForbidden());
        assertTrue(members.existsByTripIdAndUserId(trip.getId(), owner.getId()));
    }

    @Test
    void nonMemberAndAlreadyDepartedMemberGet404() throws Exception {
        mvc.perform(get(endpoint() + "/leave-preview").session(session(outsider)))
                .andExpect(status().isNotFound());
        mvc.perform(delete(endpoint()).with(csrf()).session(session(outsider))).andExpect(status().isNotFound());
        mvc.perform(delete(endpoint()).with(csrf()).session(session(member))).andExpect(status().isNoContent());
        mvc.perform(delete(endpoint()).with(csrf()).session(session(member))).andExpect(status().isNotFound());
    }

    @Test
    void unauthenticatedRequestsAreRejected() throws Exception {
        mvc.perform(get(endpoint() + "/leave-preview")).andExpect(status().isUnauthorized());
        mvc.perform(delete(endpoint()).with(csrf()))
                .andExpect(status().isUnauthorized());
        assertTrue(members.existsByTripIdAndUserId(trip.getId(), member.getId()));
    }

    private Expense recordDebt(boolean memberPaid) {
        Expense expense = new Expense();
        expense.setTripId(trip.getId());
        expense.setPaidBy(memberPaid ? member.getId() : owner.getId());
        expense.setDescription("Historical expense");
        expense.setAmount(new BigDecimal("100.00"));
        expense.setCategory(ExpenseCategory.values()[0]);
        expense = expenses.saveAndFlush(expense);
        splits.saveAndFlush(new ExpenseSplit(expense.getId(),
                memberPaid ? owner.getId() : member.getId(), new BigDecimal("100.00")));
        return expense;
    }

    @Test
    void aDebtBlocksLeavingUntilItIsSettled() throws Exception {
        recordDebt(false);
        mvc.perform(get(endpoint() + "/leave-preview").session(session(member)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.netBalance").value(-100));

        mvc.perform(delete(endpoint()).with(csrf()).session(session(member)))
                .andExpect(status().isConflict());
        assertTrue(members.existsByTripIdAndUserId(trip.getId(), member.getId()));

        settleUp(member, owner);

        mvc.perform(delete(endpoint()).with(csrf()).session(session(member)))
                .andExpect(status().isNoContent());
        // Settling does not rewrite the ledger: what was spent stays spent,
        // and only the outstanding balance is cleared.
        assertEquals(0, expenseService.getBalances(trip.getId(), owner.getId()).stream()
                .filter(b -> b.userId().equals(member.getId())).findFirst().orElseThrow()
                .netBalance().compareTo(new BigDecimal("-100.00")));
    }

    /** The trip's only transfer, as the settlement currently proposes it. */
    private long onlyTransfer() throws Exception {
        String settlement = mvc.perform(get("/api/trips/" + trip.getId() + "/settlement")
                        .session(session(owner)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return com.jayway.jsonpath.JsonPath.parse(settlement)
                .read("$.data.transfers[0].id", Number.class).longValue();
    }

    @Test
    void aTransferAwaitingConfirmationBlocksLeavingEvenAtAZeroBalance() throws Exception {
        recordDebt(false);
        long transferId = onlyTransfer();
        String transfer = "/api/trips/" + trip.getId() + "/settlement/transfers/" + transferId;
        mvc.perform(post(transfer + "/sent").with(csrf()).session(session(member)))
                .andExpect(status().isOk());

        // A later expense swings the ledger back the other way, so the member
        // owes nothing on balance — but the payment they claimed to have made
        // is still waiting on the other side to confirm it.
        recordDebt(true);
        mvc.perform(get(endpoint() + "/leave-preview").session(session(member)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.outstandingBalance").value(0));

        // Letting them go here would strand that transfer: confirming it moves
        // the balances again, and they would no longer be able to act on it.
        mvc.perform(delete(endpoint()).with(csrf()).session(session(member)))
                .andExpect(status().isConflict());
        assertTrue(members.existsByTripIdAndUserId(trip.getId(), member.getId()));
    }

    @Test
    void aDisputedTransferBlocksLeavingEvenAtAZeroBalance() throws Exception {
        recordDebt(false);
        long transferId = onlyTransfer();
        String transfer = "/api/trips/" + trip.getId() + "/settlement/transfers/" + transferId;
        mvc.perform(post(transfer + "/sent").with(csrf()).session(session(member)))
                .andExpect(status().isOk());
        // Back to proposed, but the payer's claim stays on the record: this is
        // a disagreement in progress, not a clean slate.
        mvc.perform(post(transfer + "/dispute").with(csrf()).session(session(owner)))
                .andExpect(status().isOk());

        recordDebt(true);
        mvc.perform(get(endpoint() + "/leave-preview").session(session(member)))
                .andExpect(jsonPath("$.data.outstandingBalance").value(0));

        mvc.perform(delete(endpoint()).with(csrf()).session(session(member)))
                .andExpect(status().isConflict());
        assertTrue(members.existsByTripIdAndUserId(trip.getId(), member.getId()));
    }

    @Test
    void creditAndContributionsSurviveAndMemberCanRejoin() throws Exception {
        Expense expense = recordDebt(true);
        Activity activity = new Activity();
        activity.setTripId(trip.getId());
        activity.setCreatedBy(member.getId());
        activity.setName("Historical activity");
        activity.setActivityDate(trip.getStartDate());
        activity = activities.saveAndFlush(activity);
        // Being owed money blocks leaving just as owing it does: the rule is
        // about an unsettled balance, not about which way it points.
        mvc.perform(delete(endpoint()).with(csrf()).session(session(member))).andExpect(status().isConflict());
        settleUp(owner, member);
        mvc.perform(delete(endpoint()).with(csrf()).session(session(member))).andExpect(status().isNoContent());
        assertTrue(activities.existsById(activity.getId()));
        assertTrue(expenses.existsById(expense.getId()));
        assertEquals(1, splits.findByExpenseIdIn(java.util.List.of(expense.getId())).size());
        assertEquals(0, expenseService.getBalances(trip.getId(), owner.getId()).stream()
                .filter(b -> b.userId().equals(member.getId())).findFirst().orElseThrow()
                .netBalance().compareTo(new BigDecimal("100.00")));

        TripInvitation invitation = new TripInvitation();
        invitation.setTripId(trip.getId());
        invitation.setToken(UUID.randomUUID().toString());
        invitation.setCreatedBy(owner.getId());
        invitation.setCreatedAt(LocalDateTime.now());
        invitation.setExpiresAt(LocalDateTime.now().plusDays(1));
        invitations.saveAndFlush(invitation);
        redeemService.redeemInvitation(invitation.getToken(), member.getId(), new BigDecimal("250.00"));
        assertTrue(members.existsByTripIdAndUserId(trip.getId(), member.getId()));
        assertEquals(0, expenseService.getBalances(trip.getId(), member.getId()).stream()
                .filter(b -> b.userId().equals(member.getId())).findFirst().orElseThrow()
                .netBalance().compareTo(new BigDecimal("100.00")));
    }
}

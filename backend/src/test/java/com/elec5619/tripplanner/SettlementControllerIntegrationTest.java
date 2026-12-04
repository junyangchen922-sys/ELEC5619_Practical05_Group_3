package com.elec5619.tripplanner;

import com.elec5619.tripplanner.exception.InvalidSettlementActionException;
import com.elec5619.tripplanner.exception.SettlementTransferNotFoundException;
import com.elec5619.tripplanner.model.Expense;
import com.elec5619.tripplanner.model.ExpenseCategory;
import com.elec5619.tripplanner.model.ExpenseSplit;
import com.elec5619.tripplanner.model.SettlementTransfer;
import com.elec5619.tripplanner.model.SettlementTransferStatus;
import com.elec5619.tripplanner.model.Trip;
import com.elec5619.tripplanner.model.TripMember;
import com.elec5619.tripplanner.model.User;
import com.elec5619.tripplanner.repository.ExpenseRepository;
import com.elec5619.tripplanner.repository.ExpenseSplitRepository;
import com.elec5619.tripplanner.repository.SettlementTransferRepository;
import com.elec5619.tripplanner.repository.TripMemberRepository;
import com.elec5619.tripplanner.repository.TripRepository;
import com.elec5619.tripplanner.repository.UserRepository;
import com.elec5619.tripplanner.service.SettlementService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SettlementControllerIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private UserRepository userRepository;
    @Autowired private TripRepository tripRepository;
    @Autowired private TripMemberRepository tripMemberRepository;
    @Autowired private ExpenseRepository expenseRepository;
    @Autowired private ExpenseSplitRepository expenseSplitRepository;
    @Autowired private SettlementTransferRepository settlementTransferRepository;
    // Called directly where two requests have to be in flight at once.
    @Autowired private SettlementService settlementService;

    private User alice;
    private User bob;
    private User carol;
    private User outsider;
    private Trip trip;

    @BeforeEach
    void setUp() {
        settlementTransferRepository.deleteAll();
        expenseSplitRepository.deleteAll();
        expenseRepository.deleteAll();
        tripMemberRepository.deleteAll();
        tripRepository.deleteAll();
        userRepository.deleteAll();

        alice = userRepository.save(new User("alice@example.com", "hash", "Alice"));
        bob = userRepository.save(new User("bob@example.com", "hash", "Bob"));
        carol = userRepository.save(new User("carol@example.com", "hash", "Carol"));
        outsider = userRepository.save(new User("outsider@example.com", "hash", "Outsider"));

        trip = createTrip();
        addMember(alice);
        addMember(bob);
        addMember(carol);
    }

    @Test
    @DisplayName("AC-E7: balances reduce to a minimal set of transfers")
    void getSettlement_shouldProposeMinimalTransfers() throws Exception {
        // Alice pays 90, split three ways (30 each): Bob and Carol each owe Alice 30.
        recordExpense("Dinner", new BigDecimal("90.00"), alice, List.of(alice, bob, carol));

        getSettlement(alice)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.nothingToSettle").value(false))
                .andExpect(jsonPath("$.data.members[?(@.userId == " + alice.getId() + ")].outstandingBalance")
                        .value(60.00))
                .andExpect(jsonPath("$.data.members[?(@.userId == " + bob.getId() + ")].outstandingBalance")
                        .value(-30.00))
                .andExpect(jsonPath("$.data.transfers.length()").value(2))
                .andExpect(jsonPath("$.data.transfers[0].payerId").value(bob.getId()))
                .andExpect(jsonPath("$.data.transfers[0].recipientId").value(alice.getId()))
                .andExpect(jsonPath("$.data.transfers[0].amount").value(30.00))
                .andExpect(jsonPath("$.data.transfers[0].status").value("PROPOSED"));
    }

    @Test
    @DisplayName("AC-E9: nothing to settle when there are no expenses")
    void getSettlement_shouldReportNothingToSettle_whenNoExpenses() throws Exception {
        getSettlement(alice)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.nothingToSettle").value(true))
                .andExpect(jsonPath("$.data.transfers.length()").value(0));
    }

    @Test
    @DisplayName("AC-E8: the payer marks a transfer as sent")
    void markSent_shouldMoveTransferToPending() throws Exception {
        recordExpense("Dinner", new BigDecimal("60.00"), alice, List.of(alice, bob));
        Long transferId = singleProposedTransferId(alice);

        markSent(bob, transferId)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PENDING"))
                .andExpect(jsonPath("$.data.sentAt").exists());

        // Still counted in the outstanding balance until settled.
        getSettlement(alice)
                .andExpect(jsonPath("$.data.members[?(@.userId == " + bob.getId() + ")].outstandingBalance")
                        .value(-30.00));
    }

    @Test
    @DisplayName("AC-E12: only the payer can mark a transfer as sent")
    void markSent_shouldReturn403_whenCallerIsNotThePayer() throws Exception {
        recordExpense("Dinner", new BigDecimal("60.00"), alice, List.of(alice, bob));
        Long transferId = singleProposedTransferId(alice);

        markSent(carol, transferId).andExpect(status().isForbidden());

        assertThat(settlementTransferRepository.findById(transferId).orElseThrow().getStatus())
                .isEqualTo(SettlementTransferStatus.PROPOSED);
    }

    @Test
    @DisplayName("AC-E11: the recipient confirms receipt and the balance clears")
    void confirmReceived_shouldSettleTransfer_andClearBalance() throws Exception {
        recordExpense("Dinner", new BigDecimal("60.00"), alice, List.of(alice, bob));
        Long transferId = singleProposedTransferId(alice);

        markSent(bob, transferId).andExpect(status().isOk());
        confirmReceived(alice, transferId)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("SETTLED"))
                .andExpect(jsonPath("$.data.receivedAt").exists());

        getSettlement(alice)
                .andExpect(jsonPath("$.data.nothingToSettle").value(true))
                .andExpect(jsonPath("$.data.members[?(@.userId == " + bob.getId() + ")].outstandingBalance")
                        .value(0.00));
    }

    @Test
    @DisplayName("AC-E12: only the recipient can confirm receipt")
    void confirmReceived_shouldReturn403_whenCallerIsNotTheRecipient() throws Exception {
        recordExpense("Dinner", new BigDecimal("60.00"), alice, List.of(alice, bob));
        Long transferId = singleProposedTransferId(alice);

        markSent(bob, transferId).andExpect(status().isOk());
        confirmReceived(carol, transferId).andExpect(status().isForbidden());

        assertThat(settlementTransferRepository.findById(transferId).orElseThrow().getStatus())
                .isEqualTo(SettlementTransferStatus.PENDING);
    }

    @Test
    @DisplayName("AC-E13: a disputed transfer returns to proposed and the amount stays outstanding")
    void disputeTransfer_shouldReturnToProposed_andKeepSentRecord() throws Exception {
        recordExpense("Dinner", new BigDecimal("60.00"), alice, List.of(alice, bob));
        Long transferId = singleProposedTransferId(alice);

        markSent(bob, transferId).andExpect(status().isOk());

        disputeTransfer(alice, transferId)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PROPOSED"))
                // The payer's record of having marked it sent is retained.
                .andExpect(jsonPath("$.data.sentAt").exists());

        getSettlement(alice)
                .andExpect(jsonPath("$.data.nothingToSettle").value(false))
                .andExpect(jsonPath("$.data.members[?(@.userId == " + bob.getId() + ")].outstandingBalance")
                        .value(-30.00))
                // Recomputing does not spawn a second transfer for the same money.
                .andExpect(jsonPath("$.data.transfers.length()").value(1))
                .andExpect(jsonPath("$.data.transfers[0].id").value(transferId))
                .andExpect(jsonPath("$.data.transfers[0].status").value("PROPOSED"));
    }

    @Test
    @DisplayName("A disputed transfer can still be confirmed once the money turns up")
    void confirmReceived_shouldSettleADisputedTransfer_withoutThePayerActingAgain()
            throws Exception {
        recordExpense("Dinner", new BigDecimal("60.00"), alice, List.of(alice, bob));
        Long transferId = singleProposedTransferId(alice);

        markSent(bob, transferId).andExpect(status().isOk());
        disputeTransfer(alice, transferId).andExpect(status().isOk());

        // Slow rather than missing: Alice can close it herself rather than
        // waiting for Bob to claim it a second time.
        confirmReceived(alice, transferId)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("SETTLED"));

        getSettlement(alice).andExpect(jsonPath("$.data.nothingToSettle").value(true));
    }

    @Test
    @DisplayName("A proposal nobody has sent still cannot be confirmed")
    void confirmReceived_shouldReturn409_whenNothingHasBeenSent() throws Exception {
        recordExpense("Dinner", new BigDecimal("60.00"), alice, List.of(alice, bob));
        Long transferId = singleProposedTransferId(alice);

        confirmReceived(alice, transferId).andExpect(status().isConflict());
    }

    @Test
    @DisplayName("The payer withdraws a claim that did not go through, ending the dispute")
    void withdrawSent_shouldReturnTheTransferToAnUntouchedProposal() throws Exception {
        recordExpense("Dinner", new BigDecimal("60.00"), alice, List.of(alice, bob));
        Long transferId = singleProposedTransferId(alice);

        markSent(bob, transferId).andExpect(status().isOk());
        disputeTransfer(alice, transferId).andExpect(status().isOk());

        withdrawSent(bob, transferId)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PROPOSED"))
                // The claim is gone, so the row is an ordinary proposal again.
                .andExpect(jsonPath("$.data.sentAt").doesNotExist());

        // Still owed: withdrawing says the money never moved, not that the
        // debt is forgiven.
        getSettlement(alice)
                .andExpect(jsonPath("$.data.nothingToSettle").value(false))
                .andExpect(jsonPath("$.data.members[?(@.userId == " + bob.getId() + ")].outstandingBalance")
                        .value(-30.00));
    }

    @Test
    @DisplayName("The payer takes back a claim made by mistake, before any dispute")
    void withdrawSent_shouldTakeBackAClaimTheRecipientHasNotAnsweredYet() throws Exception {
        recordExpense("Dinner", new BigDecimal("60.00"), alice, List.of(alice, bob));
        Long transferId = singleProposedTransferId(alice);

        markSent(bob, transferId).andExpect(status().isOk());

        // Bob marked it sent in error and says so himself. The alternative
        // would be waiting for Alice to deny receiving money that never left,
        // which asks her to assert something she cannot know and leaves a
        // disagreement on the record where there was none.
        withdrawSent(bob, transferId)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PROPOSED"))
                .andExpect(jsonPath("$.data.sentAt").doesNotExist());

        getSettlement(alice)
                .andExpect(jsonPath("$.data.transfers.length()").value(1))
                .andExpect(jsonPath("$.data.transfers[0].status").value("PROPOSED"))
                .andExpect(jsonPath("$.data.members[?(@.userId == " + bob.getId() + ")].outstandingBalance")
                        .value(-30.00));
    }

    @Test
    @DisplayName("A withdrawn proposal is free to be recomputed again (A2)")
    void withdrawSent_shouldReleaseTheAmountBackToTheProposedSet() throws Exception {
        recordExpense("Dinner", new BigDecimal("60.00"), alice, List.of(alice, bob));
        Long transferId = singleProposedTransferId(alice);

        markSent(bob, transferId).andExpect(status().isOk());
        disputeTransfer(alice, transferId).andExpect(status().isOk());
        withdrawSent(bob, transferId).andExpect(status().isOk());

        // Bob now owes 50 rather than 30, which a transfer still carrying his
        // claim could not have been replaced by.
        recordExpense("Taxi", new BigDecimal("40.00"), alice, List.of(alice, bob));

        getSettlement(alice)
                .andExpect(jsonPath("$.data.transfers.length()").value(1))
                .andExpect(jsonPath("$.data.transfers[0].amount").value(50.00))
                .andExpect(jsonPath("$.data.transfers[0].sentAt").doesNotExist());
    }

    @Test
    @DisplayName("AC-E12: only the payer may withdraw their own claim")
    void withdrawSent_shouldReturn403_whenTheRecipientTries() throws Exception {
        recordExpense("Dinner", new BigDecimal("60.00"), alice, List.of(alice, bob));
        Long transferId = singleProposedTransferId(alice);

        markSent(bob, transferId).andExpect(status().isOk());

        // The recipient disputing keeps the payer's claim on the record
        // (AC-E13); they must not be able to erase it instead.
        withdrawSent(alice, transferId).andExpect(status().isForbidden());
        withdrawSent(carol, transferId).andExpect(status().isForbidden());

        assertThat(settlementTransferRepository.findById(transferId).orElseThrow().getSentAt())
                .isNotNull();
    }

    @Test
    @DisplayName("There is nothing to withdraw from a settled or untouched transfer")
    void withdrawSent_shouldReturn409_whenThereIsNoClaimToTakeBack() throws Exception {
        recordExpense("Dinner", new BigDecimal("60.00"), alice, List.of(alice, bob));
        Long transferId = singleProposedTransferId(alice);

        withdrawSent(bob, transferId).andExpect(status().isConflict());

        markSent(bob, transferId).andExpect(status().isOk());
        confirmReceived(alice, transferId).andExpect(status().isOk());

        withdrawSent(bob, transferId).andExpect(status().isConflict());
    }

    @Test
    @DisplayName("Confirming and withdrawing at once cannot both take effect")
    void confirmAndWithdraw_shouldNotOverwriteOneAnother() throws Exception {
        recordExpense("Dinner", new BigDecimal("60.00"), alice, List.of(alice, bob));
        Long transferId = singleProposedTransferId(alice);

        markSent(bob, transferId).andExpect(status().isOk());
        disputeTransfer(alice, transferId).andExpect(status().isOk());

        // Both are valid moves on a disputed transfer, and they disagree about
        // where it ends up. Run against state read before the other committed,
        // the slower write would replace the faster one: withdrawing after a
        // confirmation reopens a debt the recipient has already settled.
        List<String> outcomes = runAtOnce(
                InvalidSettlementActionException.class,
                () -> {
                    settlementService.confirmReceived(trip.getId(), transferId, alice.getId());
                    return "confirmed";
                },
                () -> {
                    settlementService.withdrawSent(trip.getId(), transferId, bob.getId());
                    return "withdrawn";
                });

        assertThat(outcomes).containsOnlyOnce(REFUSED);

        SettlementTransfer stored =
                settlementTransferRepository.findById(transferId).orElseThrow();

        if (outcomes.contains("confirmed")) {
            assertThat(stored.getStatus()).isEqualTo(SettlementTransferStatus.SETTLED);
            // The claim that was confirmed is still the one on the record.
            assertThat(stored.getSentAt()).isNotNull();
        } else {
            assertThat(stored.getStatus()).isEqualTo(SettlementTransferStatus.PROPOSED);
            assertThat(stored.getSentAt()).isNull();
        }
    }

    @Test
    @DisplayName("Recomputing proposals cannot half-delete a transfer being acted on")
    void reconcileAndMarkSent_shouldLeaveEitherOrderingCoherent() throws Exception {
        recordExpense("Dinner", new BigDecimal("60.00"), alice, List.of(alice, bob));
        Long transferId = singleProposedTransferId(alice);

        // The balances have to move, or the recomputation matches the existing
        // proposal and keeps it: nothing is deleted and the race has nothing
        // to lose. Bob now owes 50 rather than 30, so the untouched proposal
        // for 30 is one the recomputation must replace.
        recordExpense("Taxi", new BigDecimal("40.00"), alice, List.of(alice, bob));

        List<String> outcomes = runAtOnce(
                SettlementTransferNotFoundException.class,
                () -> {
                    settlementService.getSettlement(trip.getId(), carol.getId());
                    return "viewed";
                },
                () -> {
                    settlementService.markSent(trip.getId(), transferId, bob.getId());
                    return "sent";
                });

        assertThat(outcomes).contains("viewed");

        List<SettlementTransfer> transfers =
                settlementTransferRepository.findByTripId(trip.getId());

        if (outcomes.contains("sent")) {
            // Bob claimed the 30 first, so the recomputation left it alone and
            // proposed the remaining 20 beside it.
            SettlementTransfer claimed = settlementTransferRepository
                    .findById(transferId).orElseThrow();
            assertThat(claimed.getStatus()).isEqualTo(SettlementTransferStatus.PENDING);
            assertThat(transfers).hasSize(2);
            assertThat(transfers.stream().map(SettlementTransfer::getAmount))
                    .anySatisfy(amount -> assertThat(amount).isEqualByComparingTo("20.00"));
        } else {
            // The recomputation replaced it first, so Bob was told the transfer
            // he was looking at no longer exists — rather than his claim
            // landing on a row that had already been deleted.
            assertThat(settlementTransferRepository.findById(transferId)).isEmpty();
            assertThat(transfers).hasSize(1);
            assertThat(transfers.get(0).getAmount()).isEqualByComparingTo("50.00");
            assertThat(transfers.get(0).getSentAt()).isNull();
        }
    }

    private static final String REFUSED = "refused";

    /**
     * Runs both against the service from separate threads, released together,
     * and reports what each one did.
     *
     * Only the refusal the caller is expecting is reported as one. Anything
     * else — a lock timeout, a database error — propagates and fails the
     * test, so that a race these are meant to prove is impossible cannot be
     * mistaken for one that merely failed for some other reason.
     */
    private List<String> runAtOnce(
            Class<? extends RuntimeException> expectedRefusal,
            Callable<String> first,
            Callable<String> second
    ) throws Exception {
        CountDownLatch release = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);

        try {
            List<Future<String>> running = Stream.of(first, second)
                    .map(action -> pool.submit(() -> {
                        release.await();
                        try {
                            return action.call();
                        } catch (RuntimeException thrown) {
                            if (!expectedRefusal.isInstance(thrown)) {
                                throw thrown;
                            }
                            return REFUSED;
                        }
                    }))
                    .toList();

            release.countDown();

            List<String> outcomes = new ArrayList<>();
            for (Future<String> result : running) {
                outcomes.add(result.get(20, TimeUnit.SECONDS));
            }
            return outcomes;
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    @DisplayName("E2: marking an already-settled transfer as sent is declined")
    void markSent_shouldReturn409_whenTransferAlreadySettled() throws Exception {
        recordExpense("Dinner", new BigDecimal("60.00"), alice, List.of(alice, bob));
        Long transferId = singleProposedTransferId(alice);

        markSent(bob, transferId).andExpect(status().isOk());
        confirmReceived(alice, transferId).andExpect(status().isOk());

        markSent(bob, transferId).andExpect(status().isConflict());
    }

    @Test
    @DisplayName("AC-E12: who is asking is settled before what state the transfer is in")
    void markSent_shouldReturn403RatherThan409_whenANonPartyActsOnASettledTransfer()
            throws Exception {
        recordExpense("Dinner", new BigDecimal("60.00"), alice, List.of(alice, bob));
        Long transferId = singleProposedTransferId(alice);

        markSent(bob, transferId).andExpect(status().isOk());
        confirmReceived(alice, transferId).andExpect(status().isOk());

        // Carol is party to neither side, so she is refused before being told
        // anything about the transfer's state.
        markSent(carol, transferId).andExpect(status().isForbidden());
        confirmReceived(carol, transferId).andExpect(status().isForbidden());
        disputeTransfer(carol, transferId).andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("A proposal keeps its id while the balances behind it are unchanged")
    void getSettlement_shouldKeepProposalIds_whenRecomputedSetIsUnchanged() throws Exception {
        recordExpense("Dinner", new BigDecimal("60.00"), alice, List.of(alice, bob));
        Long transferId = singleProposedTransferId(alice);

        // A second member opening the same view must not invalidate the
        // transfer the first one is looking at.
        getSettlement(bob)
                .andExpect(jsonPath("$.data.transfers.length()").value(1))
                .andExpect(jsonPath("$.data.transfers[0].id").value(transferId));

        markSent(bob, transferId).andExpect(status().isOk());
    }

    @Test
    @DisplayName("A2: a proposal is replaced once the balances behind it change")
    void getSettlement_shouldReplaceProposal_whenBalancesChange() throws Exception {
        recordExpense("Dinner", new BigDecimal("60.00"), alice, List.of(alice, bob));
        Long transferId = singleProposedTransferId(alice);

        recordExpense("Taxi", new BigDecimal("20.00"), alice, List.of(alice, bob));

        getSettlement(alice)
                .andExpect(jsonPath("$.data.transfers.length()").value(1))
                .andExpect(jsonPath("$.data.transfers[0].id").value(not(transferId.intValue())))
                .andExpect(jsonPath("$.data.transfers[0].amount").value(40.00));
    }

    @Test
    @DisplayName("AC-E10: a settled transfer is not proposed again after new expenses")
    void getSettlement_shouldNotReproposeASettledTransfer_afterFurtherExpenses() throws Exception {
        recordExpense("Dinner", new BigDecimal("60.00"), alice, List.of(alice, bob));
        Long firstTransferId = singleProposedTransferId(alice);
        markSent(bob, firstTransferId).andExpect(status().isOk());
        confirmReceived(alice, firstTransferId).andExpect(status().isOk());

        // A new, unrelated debt from Bob to Carol.
        recordExpense("Taxi", new BigDecimal("20.00"), carol, List.of(bob, carol));

        getSettlement(alice)
                .andExpect(jsonPath("$.data.transfers.length()").value(2))
                .andExpect(jsonPath("$.data.transfers[0].id").value(firstTransferId))
                .andExpect(jsonPath("$.data.transfers[0].status").value("SETTLED"))
                .andExpect(jsonPath("$.data.transfers[1].status").value("PROPOSED"))
                .andExpect(jsonPath("$.data.transfers[1].payerId").value(bob.getId()))
                .andExpect(jsonPath("$.data.transfers[1].recipientId").value(carol.getId()))
                .andExpect(jsonPath("$.data.transfers[1].amount").value(10.00));
    }

    @Test
    @DisplayName("A settled transfer clears the expense ledger's balance too")
    void balances_shouldDropSettledAmounts_soBothScreensAgree() throws Exception {
        recordExpense("Dinner", new BigDecimal("60.00"), alice, List.of(alice, bob));
        Long transferId = singleProposedTransferId(alice);

        mockMvc.perform(get("/api/trips/{tripId}/balances", trip.getId())
                        .session(sessionFor(alice)))
                .andExpect(jsonPath("$.data[?(@.userId == " + bob.getId() + ")].netBalance")
                        .value(-30.00))
                // Equal until something is settled.
                .andExpect(jsonPath("$.data[?(@.userId == " + bob.getId() + ")].outstandingBalance")
                        .value(-30.00));

        markSent(bob, transferId).andExpect(status().isOk());
        confirmReceived(alice, transferId).andExpect(status().isOk());

        mockMvc.perform(get("/api/trips/{tripId}/balances", trip.getId())
                        .session(sessionFor(alice)))
                // The ledger still records what was spent and shared...
                .andExpect(jsonPath("$.data[?(@.userId == " + bob.getId() + ")].totalShare")
                        .value(30.00))
                .andExpect(jsonPath("$.data[?(@.userId == " + bob.getId() + ")].netBalance")
                        .value(-30.00))
                // ...and nobody is owed anything any more.
                .andExpect(jsonPath("$.data[?(@.userId == " + bob.getId() + ")].outstandingBalance")
                        .value(0.00))
                .andExpect(jsonPath("$.data[?(@.userId == " + alice.getId() + ")].outstandingBalance")
                        .value(0.00));
    }

    @Test
    void getSettlement_shouldReturn403_whenCallerIsNotAMember() throws Exception {
        getSettlement(outsider).andExpect(status().isForbidden());
    }

    @Test
    void getSettlement_shouldReturn404_whenTripDoesNotExist() throws Exception {
        mockMvc.perform(get("/api/trips/{tripId}/settlement", 999999L).session(sessionFor(alice)))
                .andExpect(status().isNotFound());
    }

    @Test
    void getSettlement_shouldReturn401_whenNotAuthenticated() throws Exception {
        mockMvc.perform(get("/api/trips/{tripId}/settlement", trip.getId()))
                .andExpect(status().isUnauthorized());
    }

    private Long singleProposedTransferId(User caller) throws Exception {
        List<SettlementTransfer> transfers = settlementTransferRepository.findByTripId(trip.getId());
        getSettlement(caller).andExpect(status().isOk());
        transfers = settlementTransferRepository.findByTripId(trip.getId());
        assertThat(transfers).hasSize(1);
        return transfers.get(0).getId();
    }

    private ResultActions getSettlement(User user) throws Exception {
        return mockMvc.perform(
                get("/api/trips/{tripId}/settlement", trip.getId()).session(sessionFor(user)));
    }

    private ResultActions markSent(User user, Long transferId) throws Exception {
        return mockMvc.perform(post(
                "/api/trips/{tripId}/settlement/transfers/{transferId}/sent",
                trip.getId(), transferId).with(csrf()).session(sessionFor(user)));
    }

    private ResultActions confirmReceived(User user, Long transferId) throws Exception {
        return mockMvc.perform(post(
                "/api/trips/{tripId}/settlement/transfers/{transferId}/confirm",
                trip.getId(), transferId).with(csrf()).session(sessionFor(user)));
    }

    private ResultActions disputeTransfer(User user, Long transferId) throws Exception {
        return mockMvc.perform(post(
                "/api/trips/{tripId}/settlement/transfers/{transferId}/dispute",
                trip.getId(), transferId).with(csrf()).session(sessionFor(user)));
    }

    private ResultActions withdrawSent(User user, Long transferId) throws Exception {
        return mockMvc.perform(post(
                "/api/trips/{tripId}/settlement/transfers/{transferId}/withdraw",
                trip.getId(), transferId).with(csrf()).session(sessionFor(user)));
    }

    private void recordExpense(
            String description,
            BigDecimal amount,
            User payer,
            List<User> participants
    ) {
        Expense expense = new Expense();
        expense.setTripId(trip.getId());
        expense.setPaidBy(payer.getId());
        expense.setDescription(description);
        expense.setAmount(amount);
        expense.setCategory(ExpenseCategory.FOOD_AND_DINING);
        Expense saved = expenseRepository.save(expense);

        BigDecimal shareEach = amount.divide(BigDecimal.valueOf(participants.size()));
        expenseSplitRepository.saveAll(participants.stream()
                .map(participant -> new ExpenseSplit(saved.getId(), participant.getId(), shareEach))
                .toList());
    }

    private Trip createTrip() {
        Trip newTrip = new Trip();
        newTrip.setCreatedBy(alice.getId());
        newTrip.setName("Settlement trip");
        newTrip.setDestination("Sydney");
        newTrip.setStartDate(LocalDate.of(2026, 10, 1));
        newTrip.setEndDate(LocalDate.of(2026, 10, 3));
        newTrip.setGroupSize(3);
        newTrip.setCreatedAt(LocalDateTime.now());
        newTrip.setUpdatedAt(LocalDateTime.now());
        return tripRepository.save(newTrip);
    }

    private void addMember(User user) {
        TripMember member = new TripMember();
        member.setTripId(trip.getId());
        member.setUserId(user.getId());
        member.setPersonalBudget(BigDecimal.ZERO);
        member.setJoinedAt(LocalDateTime.now());
        tripMemberRepository.save(member);
    }

    private MockHttpSession sessionFor(User user) {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute("authenticatedUserId", user.getId());
        return session;
    }
}

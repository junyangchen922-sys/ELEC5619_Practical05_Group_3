package com.elec5619.tripplanner.service;

import com.elec5619.tripplanner.dto.MemberSettlementResponse;
import com.elec5619.tripplanner.dto.SettlementResponse;
import com.elec5619.tripplanner.dto.SettlementTransferResponse;
import com.elec5619.tripplanner.exception.InvalidSettlementActionException;
import com.elec5619.tripplanner.exception.SettlementActionForbiddenException;
import com.elec5619.tripplanner.exception.SettlementTransferNotFoundException;
import com.elec5619.tripplanner.exception.TripAccessDeniedException;
import com.elec5619.tripplanner.exception.TripNotFoundException;
import com.elec5619.tripplanner.model.Expense;
import com.elec5619.tripplanner.model.SettlementTransfer;
import com.elec5619.tripplanner.model.SettlementTransferStatus;
import com.elec5619.tripplanner.model.User;
import com.elec5619.tripplanner.repository.ExpenseRepository;
import com.elec5619.tripplanner.repository.ExpenseSplitRepository;
import com.elec5619.tripplanner.repository.SettlementTransferRepository;
import com.elec5619.tripplanner.repository.TripMemberRepository;
import com.elec5619.tripplanner.repository.TripRepository;
import com.elec5619.tripplanner.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * UC-E3 Settle Up. A trip member's net balance is their total paid less
 * their total share (FR-E3), adjusted for settled transfers (AC-E7,
 * AC-E10). Proposed transfers nobody has acted on are recomputed on every
 * view (A2); pending and disputed-but-retained ones are left alone so a
 * party's own record of acting on them survives (AC-E8, AC-E13).
 */
@Service
public class SettlementService {

    private final TripRepository tripRepository;
    private final TripMemberRepository tripMemberRepository;
    private final UserRepository userRepository;
    private final ExpenseRepository expenseRepository;
    private final ExpenseSplitRepository expenseSplitRepository;
    private final SettlementTransferRepository settlementTransferRepository;

    public SettlementService(
            TripRepository tripRepository,
            TripMemberRepository tripMemberRepository,
            UserRepository userRepository,
            ExpenseRepository expenseRepository,
            ExpenseSplitRepository expenseSplitRepository,
            SettlementTransferRepository settlementTransferRepository
    ) {
        this.tripRepository = tripRepository;
        this.tripMemberRepository = tripMemberRepository;
        this.userRepository = userRepository;
        this.expenseRepository = expenseRepository;
        this.expenseSplitRepository = expenseSplitRepository;
        this.settlementTransferRepository = settlementTransferRepository;
    }

    @Transactional
    public SettlementResponse getSettlement(Long tripId, Long authenticatedUserId) {
        validateMembership(tripId, authenticatedUserId);

        // Viewing the settlement recomputes and rewrites the proposals, so two
        // members opening it at once would otherwise each insert a full set.
        lockTrip(tripId);

        Map<Long, BigDecimal> rawBalances = rawBalances(tripId);

        List<SettlementTransfer> existing = settlementTransferRepository.findByTripId(tripId);

        Map<Long, BigDecimal> effectiveBalances = new TreeMap<>(rawBalances);
        applyTransfers(effectiveBalances, existing, SettlementTransferStatus.SETTLED);

        boolean nothingToSettle = effectiveBalances.values().stream()
                .allMatch(balance -> balance.signum() == 0);

        if (!nothingToSettle) {
            reconcileProposedTransfers(tripId, effectiveBalances, existing);
        } else {
            // Nothing outstanding: any never-acted-on proposal from a since-reversed
            // balance change no longer applies.
            settlementTransferRepository.deleteByTripIdAndStatusAndSentAtIsNull(
                    tripId, SettlementTransferStatus.PROPOSED);
        }

        List<SettlementTransfer> transfers = settlementTransferRepository.findByTripId(tripId);

        return new SettlementResponse(
                nothingToSettle,
                memberResponses(effectiveBalances),
                transfers.stream()
                        .sorted(Comparator.comparing(SettlementTransfer::getId))
                        .map(SettlementTransferResponse::from)
                        .toList());
    }

    @Transactional
    public SettlementTransferResponse markSent(Long tripId, Long transferId, Long authenticatedUserId) {
        validateMembership(tripId, authenticatedUserId);
        SettlementTransfer transfer = lockTripAndGetTransfer(tripId, transferId);

        if (!transfer.getPayerId().equals(authenticatedUserId)) {
            throw new SettlementActionForbiddenException("Only the payer can mark a transfer as sent");
        }

        if (transfer.getStatus() == SettlementTransferStatus.SETTLED) {
            throw new InvalidSettlementActionException("This transfer has already been settled");
        }

        if (transfer.getStatus() == SettlementTransferStatus.PENDING) {
            throw new InvalidSettlementActionException("This transfer has already been marked as sent");
        }

        transfer.setStatus(SettlementTransferStatus.PENDING);
        transfer.setSentAt(LocalDateTime.now());

        return SettlementTransferResponse.from(settlementTransferRepository.save(transfer));
    }

    @Transactional
    public SettlementTransferResponse confirmReceived(Long tripId, Long transferId, Long authenticatedUserId) {
        validateMembership(tripId, authenticatedUserId);
        SettlementTransfer transfer = lockTripAndGetTransfer(tripId, transferId);

        if (!transfer.getRecipientId().equals(authenticatedUserId)) {
            throw new SettlementActionForbiddenException("Only the recipient can confirm receipt");
        }

        if (transfer.getStatus() == SettlementTransferStatus.SETTLED) {
            throw new InvalidSettlementActionException("This transfer has already been settled");
        }

        // A disputed transfer is back at proposed but has been sent once
        // already, so the recipient can still confirm it: money the recipient
        // said had not arrived may simply have been slow, and making them wait
        // for the payer to claim it a second time leaves settling in the hands
        // of the party who is not owed anything.
        if (transfer.getStatus() == SettlementTransferStatus.PROPOSED
                && transfer.getSentAt() == null) {
            throw new InvalidSettlementActionException(
                    "This transfer has not been marked as sent yet");
        }

        transfer.setStatus(SettlementTransferStatus.SETTLED);
        transfer.setReceivedAt(LocalDateTime.now());

        return SettlementTransferResponse.from(settlementTransferRepository.save(transfer));
    }

    @Transactional
    public SettlementTransferResponse disputeTransfer(Long tripId, Long transferId, Long authenticatedUserId) {
        validateMembership(tripId, authenticatedUserId);
        SettlementTransfer transfer = lockTripAndGetTransfer(tripId, transferId);

        if (!transfer.getRecipientId().equals(authenticatedUserId)) {
            throw new SettlementActionForbiddenException("Only the recipient can dispute a transfer");
        }

        if (transfer.getStatus() != SettlementTransferStatus.PENDING) {
            throw new InvalidSettlementActionException(
                    "Only a transfer awaiting confirmation can be disputed");
        }

        // sentAt is deliberately kept: the payer's claim to have sent it stays visible (AC-E13).
        transfer.setStatus(SettlementTransferStatus.PROPOSED);

        return SettlementTransferResponse.from(settlementTransferRepository.save(transfer));
    }

    /**
     * The payer takes back their own claim to have sent the money, because it
     * did not go through. The transfer returns to a proposal nobody has acted
     * on, which both ends a dispute that would otherwise have no exit and
     * frees the amount to be proposed differently as the balances move.
     *
     * Only the payer can do this. AC-E13 keeps a payer's claim on the record
     * against a recipient who disputes it; a recipient who could erase it
     * would be deleting the evidence that criterion exists to preserve.
     */
    @Transactional
    public SettlementTransferResponse withdrawSent(Long tripId, Long transferId, Long authenticatedUserId) {
        validateMembership(tripId, authenticatedUserId);
        SettlementTransfer transfer = lockTripAndGetTransfer(tripId, transferId);

        if (!transfer.getPayerId().equals(authenticatedUserId)) {
            throw new SettlementActionForbiddenException(
                    "Only the payer can withdraw a transfer they marked as sent");
        }

        if (transfer.getStatus() == SettlementTransferStatus.SETTLED) {
            throw new InvalidSettlementActionException(
                    "This transfer has already been settled");
        }

        if (transfer.getSentAt() == null) {
            throw new InvalidSettlementActionException(
                    "This transfer has not been marked as sent");
        }

        transfer.setStatus(SettlementTransferStatus.PROPOSED);
        transfer.setSentAt(null);

        return SettlementTransferResponse.from(settlementTransferRepository.save(transfer));
    }

    /**
     * Brings the untouched proposals into line with a freshly computed minimal
     * set (A2). A proposal the recomputation asks for again is left exactly as
     * it is, keeping its id: a member acting on a transfer they are looking at
     * must not be told it no longer exists because someone else has since
     * opened the same view.
     */
    private void reconcileProposedTransfers(
            Long tripId,
            Map<Long, BigDecimal> effectiveBalances,
            List<SettlementTransfer> existing
    ) {
        Map<Long, BigDecimal> remaining = new TreeMap<>(effectiveBalances);

        // Money already claimed by a pending transfer, or by a disputed one a
        // party has already acted on, is not offered up for a new proposal.
        List<SettlementTransfer> spokenFor = existing.stream()
                .filter(transfer -> transfer.getStatus() == SettlementTransferStatus.PENDING
                        || (transfer.getStatus() == SettlementTransferStatus.PROPOSED
                        && transfer.getSentAt() != null))
                .toList();
        applyTransfers(remaining, spokenFor, null);

        Map<Long, Long> remainingCents = new TreeMap<>();
        remaining.forEach((userId, balance) -> remainingCents.put(userId, toCents(balance)));

        List<MinimalTransferCalculator.Transfer> proposed =
                MinimalTransferCalculator.calculate(remainingCents);

        List<SettlementTransfer> unclaimed = existing.stream()
                .filter(transfer -> transfer.getStatus() == SettlementTransferStatus.PROPOSED
                        && transfer.getSentAt() == null)
                .collect(Collectors.toCollection(ArrayList::new));

        for (MinimalTransferCalculator.Transfer transfer : proposed) {
            SettlementTransfer unchanged = claimMatching(unclaimed, transfer);

            if (unchanged != null) {
                continue;
            }

            SettlementTransfer entity = new SettlementTransfer();
            entity.setTripId(tripId);
            entity.setPayerId(transfer.payerId());
            entity.setRecipientId(transfer.recipientId());
            entity.setAmount(transfer.amount());
            entity.setStatus(SettlementTransferStatus.PROPOSED);
            settlementTransferRepository.save(entity);
        }

        // Whatever is left over was proposed against balances that have since
        // changed, and nobody has acted on it.
        settlementTransferRepository.deleteAll(unclaimed);
    }

    /** Removes and returns an existing proposal identical to the computed one, if any. */
    private SettlementTransfer claimMatching(
            List<SettlementTransfer> unclaimed,
            MinimalTransferCalculator.Transfer transfer
    ) {
        for (SettlementTransfer candidate : unclaimed) {
            if (candidate.getPayerId().equals(transfer.payerId())
                    && candidate.getRecipientId().equals(transfer.recipientId())
                    && candidate.getAmount().compareTo(transfer.amount()) == 0) {
                unclaimed.remove(candidate);
                return candidate;
            }
        }

        return null;
    }

    /**
     * Adjusts balances by transfers of the given status: a payer's balance
     * moves towards zero, a recipient's does too. A null status matches
     * every transfer passed in (used once already filtered by caller).
     */
    private void applyTransfers(
            Map<Long, BigDecimal> balances,
            List<SettlementTransfer> transfers,
            SettlementTransferStatus onlyStatus
    ) {
        for (SettlementTransfer transfer : transfers) {
            if (onlyStatus != null && transfer.getStatus() != onlyStatus) {
                continue;
            }

            balances.merge(transfer.getPayerId(), transfer.getAmount(), BigDecimal::add);
            balances.merge(transfer.getRecipientId(), transfer.getAmount().negate(), BigDecimal::add);
        }
    }

    /**
     * Includes current members with no expenses, and anyone who paid or
     * shared an expense but is no longer a member (FR-E15, mirroring
     * ExpenseService.getBalances).
     */
    private Map<Long, BigDecimal> rawBalances(Long tripId) {
        Map<Long, BigDecimal> paid = new TreeMap<>();
        Map<Long, BigDecimal> owed = new TreeMap<>();

        tripMemberRepository.findByTripId(tripId).forEach(member -> {
            paid.put(member.getUserId(), BigDecimal.ZERO);
            owed.put(member.getUserId(), BigDecimal.ZERO);
        });

        List<Expense> expenses = expenseRepository.findByTripIdOrderByCreatedAtDescIdDesc(tripId);

        for (Expense expense : expenses) {
            paid.merge(expense.getPaidBy(), expense.getAmount(), BigDecimal::add);
            owed.putIfAbsent(expense.getPaidBy(), BigDecimal.ZERO);
        }

        expenseSplitRepository
                .findByExpenseIdIn(expenses.stream().map(Expense::getId).toList())
                .forEach(split -> {
                    owed.merge(split.getUserId(), split.getShareAmount(), BigDecimal::add);
                    paid.putIfAbsent(split.getUserId(), BigDecimal.ZERO);
                });

        Map<Long, BigDecimal> net = new TreeMap<>();
        paid.forEach((userId, totalPaid) ->
                net.put(userId, totalPaid.subtract(owed.get(userId)).setScale(2)));

        return net;
    }

    private List<MemberSettlementResponse> memberResponses(Map<Long, BigDecimal> balances) {
        Map<Long, User> usersById = userRepository.findAllById(balances.keySet()).stream()
                .collect(Collectors.toMap(User::getId, Function.identity()));

        return balances.entrySet().stream()
                .map(entry -> {
                    User user = usersById.get(entry.getKey());
                    return new MemberSettlementResponse(
                            entry.getKey(),
                            user == null ? null : user.getDisplayName(),
                            entry.getValue());
                })
                .toList();
    }

    /**
     * Takes the trip lock before reading the transfer, so that an action's
     * check-then-write runs against state nobody else is changing.
     *
     * Every write to a trip's transfers goes through here, and the proposal
     * recomputation in getSettlement takes the same lock, so all of them
     * serialise on one row. Without it two members acting on the same
     * transfer both read it, both pass their state checks against what they
     * read, and the slower write silently replaces the faster one: a payer
     * withdrawing while the recipient confirms could reopen a debt the
     * recipient had just settled, erasing the confirmation.
     *
     * The lock is taken before the read and not after it. Reading first
     * would leave the checks running against state that can still change
     * underneath them, which is the whole of the problem.
     */
    private SettlementTransfer lockTripAndGetTransfer(Long tripId, Long transferId) {
        lockTrip(tripId);

        SettlementTransfer transfer = settlementTransferRepository.findById(transferId)
                .orElseThrow(() -> new SettlementTransferNotFoundException("Transfer not found"));

        if (!transfer.getTripId().equals(tripId)) {
            throw new SettlementTransferNotFoundException("Transfer not found");
        }

        return transfer;
    }

    private void lockTrip(Long tripId) {
        tripRepository.findByIdForUpdate(tripId)
                .orElseThrow(() -> new TripNotFoundException("Trip not found"));
    }

    private void validateMembership(Long tripId, Long userId) {
        tripRepository.findById(tripId)
                .orElseThrow(() -> new TripNotFoundException("Trip not found"));

        if (!tripMemberRepository.existsByTripIdAndUserId(tripId, userId)) {
            throw new TripAccessDeniedException("You do not have access to this trip");
        }
    }

    private long toCents(BigDecimal amount) {
        return amount.setScale(2, RoundingMode.UNNECESSARY).movePointRight(2).longValueExact();
    }
}

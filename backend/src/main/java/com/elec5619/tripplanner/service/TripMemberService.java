package com.elec5619.tripplanner.service;

import com.elec5619.tripplanner.dto.TripMemberResponse;
import com.elec5619.tripplanner.exception.TripAccessDeniedException;
import com.elec5619.tripplanner.exception.TripNotFoundException;
import com.elec5619.tripplanner.model.Trip;
import com.elec5619.tripplanner.model.SettlementTransfer;
import com.elec5619.tripplanner.model.SettlementTransferStatus;
import com.elec5619.tripplanner.model.TripMember;
import com.elec5619.tripplanner.model.User;
import com.elec5619.tripplanner.repository.SettlementTransferRepository;
import com.elec5619.tripplanner.repository.TripMemberRepository;
import com.elec5619.tripplanner.repository.TripRepository;
import com.elec5619.tripplanner.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.elec5619.tripplanner.dto.BalanceResponse;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import java.math.BigDecimal;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class TripMemberService {

    private final TripRepository tripRepository;
    private final TripMemberRepository tripMemberRepository;
    private final UserRepository userRepository;
    private final ExpenseService expenseService;
    private final SettlementTransferRepository settlementTransferRepository;

    public TripMemberService(
            TripRepository tripRepository,
            TripMemberRepository tripMemberRepository,
            UserRepository userRepository,
            ExpenseService expenseService,
            SettlementTransferRepository settlementTransferRepository
    ) {
        this.tripRepository = tripRepository;
        this.tripMemberRepository = tripMemberRepository;
        this.userRepository = userRepository;
        this.expenseService = expenseService;
        this.settlementTransferRepository = settlementTransferRepository;
    }

    /**
     * Current members of a trip, owner first, then in the order they joined.
     */
    @Transactional(readOnly = true)
    public List<TripMemberResponse> getMembers(Long tripId, Long authenticatedUserId) {
        Trip trip = tripRepository.findById(tripId)
                .orElseThrow(() -> new TripNotFoundException("Trip not found"));

        if (!tripMemberRepository.existsByTripIdAndUserId(tripId, authenticatedUserId)) {
            throw new TripAccessDeniedException("You do not have access to this trip");
        }

        List<TripMember> members = tripMemberRepository.findByTripId(tripId);

        Map<Long, User> usersById = userRepository
                .findAllById(members.stream().map(TripMember::getUserId).toList())
                .stream()
                .collect(Collectors.toMap(User::getId, Function.identity()));

        return members.stream()
                .sorted(Comparator
                        .comparing((TripMember member) -> !member.getUserId().equals(trip.getCreatedBy()))
                        .thenComparing(TripMember::getJoinedAt)
                        .thenComparing(TripMember::getUserId))
                .map(member -> {
                    User user = usersById.get(member.getUserId());
                    boolean hasAvatar = user != null && user.isHasAvatar();
                    return new TripMemberResponse(member.getUserId(),
                            user == null ? null : user.getDisplayName(),
                            member.getUserId().equals(trip.getCreatedBy()), hasAvatar,
                            hasAvatar && user.getUpdatedAt() != null ? user.getUpdatedAt().toString() : null);
                })
                .toList();
    }

    private TripMember validateRemoval(Long tripId, Long memberId, Long userId) {
        Trip trip = tripRepository.findById(tripId)
                .orElseThrow(() -> new TripNotFoundException("Trip not found"));
        if (!trip.getCreatedBy().equals(userId)
                || !tripMemberRepository.existsByTripIdAndUserId(tripId, userId)) {
            throw new TripAccessDeniedException("Only the trip owner can remove members");
        }
        if (memberId.equals(trip.getCreatedBy())) {
            throw new TripAccessDeniedException("The trip owner cannot be removed");
        }
        return tripMemberRepository.findByTripIdAndUserId(tripId, memberId)
                .orElseThrow(() -> new TripNotFoundException("This person is no longer a member"));
    }

    @Transactional(readOnly = true)
    public BalanceResponse previewRemoval(Long tripId, Long memberId, Long userId) {
        validateRemoval(tripId, memberId, userId);
        return currentBalance(tripId, memberId, userId);
    }

    private BalanceResponse currentBalance(Long tripId, Long memberId, Long userId) {
        return expenseService.getBalances(tripId, userId).stream()
                .filter(balance -> balance.userId().equals(memberId))
                .findFirst()
                .orElseThrow(() -> new TripNotFoundException("Member balance not found"));
    }

    @Transactional
    public void removeMember(Long tripId, Long memberId, Long userId) {
        lockTrip(tripId);
        TripMember member = validateRemoval(tripId, memberId, userId);
        requireSettled(tripId, memberId, "This member");
        // Only membership is deleted. Activities, expenses and expense splits remain.
        tripMemberRepository.delete(member);
    }

    /**
     * Membership ends only once the member is square and has no transfer of
     * their own still in play (FR-T21, FR-T33).
     *
     * Both halves are needed, and a zero balance alone is not enough. The
     * outstanding balance nets out: a member who claimed to have sent a
     * payment, and who a later expense then left owed the same amount, reads
     * as zero while that payment is still waiting to be confirmed. Letting
     * them go there strands the transfer — confirming it moves the balances
     * again, and every action on a transfer requires current membership, so
     * neither side could finish it.
     *
     * The figures are read here rather than taken from the caller, under the
     * trip lock the caller already holds: what the owner was shown may be
     * stale, and an expense or a settlement action in between has to count.
     */
    private void requireSettled(Long tripId, Long memberId, String who) {
        BigDecimal outstanding = currentBalanceOf(tripId, memberId).outstandingBalance();

        if (outstanding.signum() != 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    outstanding.signum() < 0
                            ? who + " still owes " + outstanding.abs().toPlainString()
                                    + ". Settle up before ending their membership."
                            : who + " is still owed " + outstanding.toPlainString()
                                    + ". Settle up before ending their membership.");
        }

        settlementTransferRepository.findByTripId(tripId).stream()
                .filter(transfer -> memberId.equals(transfer.getPayerId())
                        || memberId.equals(transfer.getRecipientId()))
                .filter(TripMemberService::isOpen)
                .findFirst()
                .ifPresent(transfer -> {
                    throw new ResponseStatusException(HttpStatus.CONFLICT,
                            transfer.getStatus() == SettlementTransferStatus.PENDING
                                    ? who + " has a transfer of "
                                            + transfer.getAmount().toPlainString()
                                            + " waiting to be confirmed. It has to be confirmed"
                                            + " or withdrawn before their membership ends."
                                    : who + " has a disputed transfer of "
                                            + transfer.getAmount().toPlainString()
                                            + ". It has to be confirmed or withdrawn before"
                                            + " their membership ends.");
                });
    }

    /**
     * A transfer neither side has finished with: awaiting confirmation, or
     * disputed — which is a proposal carrying the payer's claim to have sent
     * it, rather than a status of its own (UC-E3 A4).
     */
    private static boolean isOpen(SettlementTransfer transfer) {
        return transfer.getStatus() == SettlementTransferStatus.PENDING
                || (transfer.getStatus() == SettlementTransferStatus.PROPOSED
                        && transfer.getSentAt() != null);
    }

    private BalanceResponse currentBalanceOf(Long tripId, Long memberId) {
        return expenseService.getBalances(tripId, memberId).stream()
                .filter(balance -> balance.userId().equals(memberId))
                .findFirst()
                .orElseThrow(() -> new TripNotFoundException("Member balance not found"));
    }

    private TripMember validateLeave(Long tripId, Long userId) {
        Trip trip = tripRepository.findById(tripId)
                .orElseThrow(() -> new TripNotFoundException("Trip not found"));
        if (trip.getCreatedBy().equals(userId)) {
            throw new TripAccessDeniedException("The trip owner cannot leave this trip");
        }
        return tripMemberRepository.findByTripIdAndUserId(tripId, userId)
                .orElseThrow(() -> new TripNotFoundException("You are no longer a member of this trip"));
    }

    @Transactional(readOnly = true)
    public BalanceResponse previewLeave(Long tripId, Long userId) {
        validateLeave(tripId, userId);
        return currentBalance(tripId, userId, userId);
    }

    /**
     * Leaving is held to the same rule as removal: otherwise a member who
     * owes money could simply let themselves out of the trip, and the
     * constraint on removal would stop anything at all.
     */
    @Transactional
    public void leaveTrip(Long tripId, Long userId) {
        lockTrip(tripId);
        TripMember member = validateLeave(tripId, userId);
        requireSettled(tripId, userId, "You");
        tripMemberRepository.delete(member);
    }

    private void lockTrip(Long tripId) {
        tripRepository.findByIdForUpdate(tripId)
                .orElseThrow(() -> new TripNotFoundException("Trip not found"));
    }
}

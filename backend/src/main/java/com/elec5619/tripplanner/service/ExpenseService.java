package com.elec5619.tripplanner.service;

import com.elec5619.tripplanner.dto.BalanceResponse;
import com.elec5619.tripplanner.dto.ExpenseResponse;
import com.elec5619.tripplanner.dto.RecordExpenseRequest;
import com.elec5619.tripplanner.exception.InvalidExpenseException;
import com.elec5619.tripplanner.exception.TripAccessDeniedException;
import com.elec5619.tripplanner.exception.TripNotFoundException;
import com.elec5619.tripplanner.model.Expense;
import com.elec5619.tripplanner.model.ExpenseCategory;
import com.elec5619.tripplanner.model.ExpenseSplit;
import com.elec5619.tripplanner.model.Trip;
import com.elec5619.tripplanner.model.TripMember;
import com.elec5619.tripplanner.model.SettlementTransferStatus;
import com.elec5619.tripplanner.repository.ActivityRepository;
import com.elec5619.tripplanner.repository.ExpenseRepository;
import com.elec5619.tripplanner.repository.ExpenseSplitRepository;
import com.elec5619.tripplanner.repository.SettlementTransferRepository;
import com.elec5619.tripplanner.repository.TripMemberRepository;
import com.elec5619.tripplanner.repository.TripRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;

@Service
public class ExpenseService {

    private final ExpenseRepository expenseRepository;
    private final ExpenseSplitRepository expenseSplitRepository;
    private final TripRepository tripRepository;
    private final TripMemberRepository tripMemberRepository;
    private final ActivityRepository activityRepository;
    private final SettlementTransferRepository settlementTransferRepository;

    public ExpenseService(
            ExpenseRepository expenseRepository,
            ExpenseSplitRepository expenseSplitRepository,
            TripRepository tripRepository,
            TripMemberRepository tripMemberRepository,
            ActivityRepository activityRepository,
            SettlementTransferRepository settlementTransferRepository
    ) {
        this.expenseRepository = expenseRepository;
        this.expenseSplitRepository = expenseSplitRepository;
        this.tripRepository = tripRepository;
        this.tripMemberRepository = tripMemberRepository;
        this.activityRepository = activityRepository;
        this.settlementTransferRepository = settlementTransferRepository;
    }

    @Transactional
    public ExpenseResponse recordExpense(
            Long tripId,
            Long userId,
            RecordExpenseRequest request
    ) {
        // Serialize child writes with trip deletion before reading membership or expenses.
        Trip trip = getTripAndValidateMembership(tripId, userId, true);

        ExpenseCategory category = ExpenseCategory
                .fromLabel(request.category())
                .orElseThrow(() -> new InvalidExpenseException(
                        "category: must be one of Transport, Accommodation, "
                                + "Food & Dining, Activities, Shopping"));

        Set<Long> memberIds = tripMemberRepository.findByTripId(tripId)
                .stream()
                .map(TripMember::getUserId)
                .collect(Collectors.toSet());

        if (!memberIds.contains(request.payerId())) {
            throw new InvalidExpenseException(
                    "payerId: payer must be a member of this trip");
        }

        List<Long> participantIds = request.participantIds();

        if (new HashSet<>(participantIds).size() != participantIds.size()) {
            throw new InvalidExpenseException(
                    "participantIds: must not contain duplicates");
        }

        if (!memberIds.containsAll(participantIds)) {
            throw new InvalidExpenseException(
                    "participantIds: every participant must be a member of this trip");
        }

        if (request.activityId() != null) {
            boolean activityInTrip = activityRepository
                    .findById(request.activityId())
                    .filter(activity -> activity.getTripId().equals(tripId))
                    .isPresent();

            if (!activityInTrip) {
                throw new InvalidExpenseException(
                        "activityId: activity not found in this trip");
            }
        }

        Map<Long, BigDecimal> shares =
                ExpenseShareCalculator.split(request.amount(), participantIds);

        Expense expense = new Expense();
        expense.setTripId(tripId);
        expense.setActivityId(request.activityId());
        expense.setPaidBy(request.payerId());
        expense.setDescription(request.description().trim());
        expense.setAmount(request.amount().setScale(2));
        expense.setCategory(category);

        Expense saved = expenseRepository.save(expense);

        List<ExpenseSplit> splits = expenseSplitRepository.saveAll(
                shares.entrySet().stream()
                        .map(entry -> new ExpenseSplit(
                                saved.getId(),
                                entry.getKey(),
                                entry.getValue()))
                        .toList()
        );

        return ExpenseResponse.from(saved, splits, isGroupBudgetExceeded(trip));
    }

    @Transactional(readOnly = true)
    public List<ExpenseResponse> getExpenses(Long tripId, Long userId) {
        getTripAndValidateMembership(tripId, userId);

        List<Expense> expenses =
                expenseRepository.findByTripIdOrderByCreatedAtDescIdDesc(tripId);

        Map<Long, List<ExpenseSplit>> splitsByExpense = expenseSplitRepository
                .findByExpenseIdIn(expenses.stream().map(Expense::getId).toList())
                .stream()
                .collect(Collectors.groupingBy(ExpenseSplit::getExpenseId));

        return expenses.stream()
                .map(expense -> ExpenseResponse.from(
                        expense,
                        splitsByExpense.getOrDefault(expense.getId(), List.of()),
                        null))
                .toList();
    }

    /**
     * Includes current members with no expenses, and anyone who paid or shared
     * an expense but is no longer a member (FR-E15).
     *
     * netBalance stays the ledger's own figure. Money already settled
     * through UC-E3 comes off outstandingBalance instead, so that callers
     * acting on what is still owed and callers reporting what was spent
     * each have a field that means one thing.
     */
    @Transactional(readOnly = true)
    public List<BalanceResponse> getBalances(Long tripId, Long userId) {
        getTripAndValidateMembership(tripId, userId);

        Map<Long, BigDecimal> paid = new TreeMap<>();
        Map<Long, BigDecimal> owed = new TreeMap<>();

        tripMemberRepository.findByTripId(tripId).forEach(member -> {
            paid.put(member.getUserId(), BigDecimal.ZERO);
            owed.put(member.getUserId(), BigDecimal.ZERO);
        });

        List<Expense> expenses =
                expenseRepository.findByTripIdOrderByCreatedAtDescIdDesc(tripId);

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

        Map<Long, BigDecimal> settled = new TreeMap<>();

        settlementTransferRepository
                .findByTripIdAndStatus(tripId, SettlementTransferStatus.SETTLED)
                .forEach(transfer -> {
                    settled.merge(transfer.getPayerId(), transfer.getAmount(), BigDecimal::add);
                    settled.merge(
                            transfer.getRecipientId(),
                            transfer.getAmount().negate(),
                            BigDecimal::add);
                });

        return paid.keySet().stream()
                .map(id -> {
                    BigDecimal totalPaid = paid.get(id).setScale(2);
                    BigDecimal totalShare = owed.get(id).setScale(2);
                    BigDecimal netBalance = totalPaid.subtract(totalShare);

                    return new BalanceResponse(
                            id,
                            totalPaid,
                            totalShare,
                            netBalance,
                            netBalance.add(settled.getOrDefault(id, BigDecimal.ZERO))
                                    .setScale(2));
                })
                .toList();
    }

    private boolean isGroupBudgetExceeded(Trip trip) {
        if (trip.getGroupBudget() == null) {
            return false;
        }

        return expenseRepository.sumAmountByTripId(trip.getId())
                .compareTo(trip.getGroupBudget()) > 0;
    }

    private Trip getTripAndValidateMembership(Long tripId, Long userId) {
        return getTripAndValidateMembership(tripId, userId, false);
    }

    private Trip getTripAndValidateMembership(Long tripId, Long userId, boolean forUpdate) {
        Trip trip = (forUpdate ? tripRepository.findByIdForUpdate(tripId) : tripRepository.findById(tripId))
                .orElseThrow(() -> new TripNotFoundException("Trip not found"));

        if (!tripMemberRepository.existsByTripIdAndUserId(tripId, userId)) {
            throw new TripAccessDeniedException(
                    "You do not have access to this trip");
        }

        return trip;
    }
}

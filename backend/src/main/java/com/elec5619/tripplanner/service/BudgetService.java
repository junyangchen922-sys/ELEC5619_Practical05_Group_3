package com.elec5619.tripplanner.service;

import com.elec5619.tripplanner.dto.BudgetResponse;
import com.elec5619.tripplanner.dto.CategoryBudgetResponse;
import com.elec5619.tripplanner.dto.MemberBudgetResponse;
import com.elec5619.tripplanner.exception.TripAccessDeniedException;
import com.elec5619.tripplanner.exception.TripNotFoundException;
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
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * UC-B1 View Budget Summary. Reads only: presenting a summary modifies
 * nothing (FR-B5).
 */
@Service
public class BudgetService {

    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(2);

    private final TripRepository tripRepository;
    private final TripMemberRepository tripMemberRepository;
    private final UserRepository userRepository;
    private final ExpenseRepository expenseRepository;
    private final ExpenseSplitRepository expenseSplitRepository;
    private final BudgetAllocationRepository budgetAllocationRepository;

    public BudgetService(
            TripRepository tripRepository,
            TripMemberRepository tripMemberRepository,
            UserRepository userRepository,
            ExpenseRepository expenseRepository,
            ExpenseSplitRepository expenseSplitRepository,
            BudgetAllocationRepository budgetAllocationRepository
    ) {
        this.tripRepository = tripRepository;
        this.tripMemberRepository = tripMemberRepository;
        this.userRepository = userRepository;
        this.expenseRepository = expenseRepository;
        this.expenseSplitRepository = expenseSplitRepository;
        this.budgetAllocationRepository = budgetAllocationRepository;
    }

    /**
     * UC-B1: a member revises their own personal budget (FR-B12).
     *
     * Only the caller's own figure, and only ever their own: a personal
     * budget is that member's intention for their own spending, so nobody
     * else — the trip owner included — has a reason to set it.
     *
     * Nothing about the money moves. A personal budget is read in exactly
     * one place, {@link #memberBudgets}, where it produces "remaining" and
     * "exceeded". Expense shares and the balances between members come from
     * the recorded expenses and never from this figure, so raising a budget
     * cannot write off a debt and lowering one cannot create it (FR-B13).
     */
    @Transactional
    public BudgetResponse updatePersonalBudget(
            Long tripId,
            Long authenticatedUserId,
            BigDecimal personalBudget
    ) {
        tripRepository.findById(tripId)
                .orElseThrow(() -> new TripNotFoundException("Trip not found"));

        TripMember membership = tripMemberRepository
                .findByTripIdAndUserId(tripId, authenticatedUserId)
                .orElseThrow(() -> new TripAccessDeniedException(
                        "You do not have access to this trip"));

        membership.setPersonalBudget(personalBudget.setScale(2));
        tripMemberRepository.save(membership);

        return getBudgetSummary(tripId, authenticatedUserId);
    }

    @Transactional(readOnly = true)
    public BudgetResponse getBudgetSummary(Long tripId, Long authenticatedUserId) {
        Trip trip = tripRepository.findById(tripId)
                .orElseThrow(() -> new TripNotFoundException("Trip not found"));

        if (!tripMemberRepository.existsByTripIdAndUserId(tripId, authenticatedUserId)) {
            throw new TripAccessDeniedException("You do not have access to this trip");
        }

        List<Expense> expenses =
                expenseRepository.findByTripIdOrderByCreatedAtDescIdDesc(tripId);

        List<ExpenseSplit> splits = expenseSplitRepository.findByExpenseIdIn(
                expenses.stream().map(Expense::getId).toList());

        BigDecimal totalSpent = expenses.stream()
                .map(Expense::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2);

        BigDecimal groupBudget = trip.getGroupBudget();

        return new BudgetResponse(
                groupBudget,
                totalSpent,
                groupBudget == null ? null : groupBudget.subtract(totalSpent).setScale(2),
                categoryBudgets(tripId, expenses),
                memberBudgets(tripId, trip, expenses, splits)
        );
    }

    /** One entry per fixed category, in the order the categories are defined. */
    private List<CategoryBudgetResponse> categoryBudgets(Long tripId, List<Expense> expenses) {
        Map<ExpenseCategory, BigDecimal> spentByCategory = new EnumMap<>(ExpenseCategory.class);

        for (Expense expense : expenses) {
            spentByCategory.merge(expense.getCategory(), expense.getAmount(), BigDecimal::add);
        }

        Map<ExpenseCategory, BigDecimal> allocations = budgetAllocationRepository
                .findByTripId(tripId)
                .stream()
                .collect(Collectors.toMap(
                        allocation -> ExpenseCategory.fromLabel(allocation.getCategory())
                                .orElseThrow(() -> new IllegalStateException(
                                        "Unknown budget allocation category in database: "
                                                + allocation.getCategory())),
                        BudgetAllocation::getAllocatedAmount));

        return Arrays.stream(ExpenseCategory.values())
                .map(category -> {
                    BigDecimal spent = spentByCategory.getOrDefault(category, ZERO).setScale(2);
                    BigDecimal allocated = allocations.get(category);

                    return new CategoryBudgetResponse(
                            category.getLabel(),
                            allocated,
                            spent,
                            allocated == null ? null : allocated.subtract(spent).setScale(2),
                            allocated != null && spent.compareTo(allocated) > 0);
                })
                .toList();
    }

    /**
     * Current members only: a personal budget is membership data. Spending by
     * someone who has left still counts towards the group total.
     */
    private List<MemberBudgetResponse> memberBudgets(
            Long tripId,
            Trip trip,
            List<Expense> expenses,
            List<ExpenseSplit> splits
    ) {
        Map<Long, BigDecimal> shareByUser = splits.stream()
                .collect(Collectors.groupingBy(
                        ExpenseSplit::getUserId,
                        Collectors.reducing(BigDecimal.ZERO, ExpenseSplit::getShareAmount, BigDecimal::add)));

        Map<Long, BigDecimal> paidByUser = expenses.stream()
                .collect(Collectors.groupingBy(
                        Expense::getPaidBy,
                        Collectors.reducing(BigDecimal.ZERO, Expense::getAmount, BigDecimal::add)));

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
                    BigDecimal share = shareByUser
                            .getOrDefault(member.getUserId(), ZERO).setScale(2);
                    BigDecimal personalBudget = member.getPersonalBudget().setScale(2);
                    User user = usersById.get(member.getUserId());

                    return new MemberBudgetResponse(
                            member.getUserId(),
                            user == null ? null : user.getDisplayName(),
                            personalBudget,
                            share,
                            personalBudget.subtract(share).setScale(2),
                            share.compareTo(personalBudget) > 0,
                            paidByUser.getOrDefault(member.getUserId(), ZERO).setScale(2));
                })
                .toList();
    }
}

package com.elec5619.tripplanner.dto;

import com.elec5619.tripplanner.model.Expense;
import com.elec5619.tripplanner.model.ExpenseSplit;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;

/**
 * budgetExceeded is evaluated only when an expense is recorded (FR-E7) and is
 * null when expenses are listed, where it would describe the trip rather than
 * the expense.
 */
public record ExpenseResponse(
        Long id,
        String description,
        BigDecimal amount,
        String category,
        Long payerId,
        List<Long> participantIds,
        List<ExpenseShareResponse> shares,
        Long activityId,
        LocalDateTime createdAt,
        Boolean budgetExceeded
) {

    public static ExpenseResponse from(
            Expense expense,
            List<ExpenseSplit> splits,
            Boolean budgetExceeded
    ) {
        List<ExpenseSplit> ordered = splits.stream()
                .sorted(Comparator.comparing(ExpenseSplit::getUserId))
                .toList();

        return new ExpenseResponse(
                expense.getId(),
                expense.getDescription(),
                expense.getAmount(),
                expense.getCategory().getLabel(),
                expense.getPaidBy(),
                ordered.stream().map(ExpenseSplit::getUserId).toList(),
                ordered.stream()
                        .map(split -> new ExpenseShareResponse(
                                split.getUserId(),
                                split.getShareAmount()))
                        .toList(),
                expense.getActivityId(),
                expense.getCreatedAt(),
                budgetExceeded
        );
    }
}

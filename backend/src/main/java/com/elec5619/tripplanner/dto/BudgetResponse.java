package com.elec5619.tripplanner.dto;

import java.math.BigDecimal;
import java.util.List;

/**
 * UC-B1 View Budget Summary. groupBudget and remainingBudget are null when the
 * trip has no group budget (FR-B4); remainingBudget is negative when spending
 * has overrun it (FR-B3).
 */
public record BudgetResponse(
        BigDecimal groupBudget,
        BigDecimal totalSpent,
        BigDecimal remainingBudget,
        List<CategoryBudgetResponse> categories,
        List<MemberBudgetResponse> members
) {
}

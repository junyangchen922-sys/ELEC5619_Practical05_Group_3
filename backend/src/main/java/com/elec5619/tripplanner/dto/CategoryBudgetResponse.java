package com.elec5619.tripplanner.dto;

import java.math.BigDecimal;

/**
 * One of the fixed spending categories (FR-E16) measured against its
 * allocation (FR-B6). allocatedAmount and remaining are null when the trip has
 * no allocation for the category (UC-B1 A5).
 */
public record CategoryBudgetResponse(
        String category,
        BigDecimal allocatedAmount,
        BigDecimal spent,
        BigDecimal remaining,
        boolean overAllocation
) {
}

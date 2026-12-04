package com.elec5619.tripplanner.dto;

import java.math.BigDecimal;

/**
 * A member's personal budget against their own share of the spending
 * (FR-B8, FR-B9), alongside what they have paid on the group's behalf
 * (FR-B11). remaining may be negative; exceeded blocks nothing.
 */
public record MemberBudgetResponse(
        Long userId,
        String displayName,
        BigDecimal personalBudget,
        BigDecimal share,
        BigDecimal remaining,
        boolean exceeded,
        BigDecimal totalPaid
) {
}

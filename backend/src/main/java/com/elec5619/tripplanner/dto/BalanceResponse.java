package com.elec5619.tripplanner.dto;

import java.math.BigDecimal;

/**
 * A member's running position across all recorded expenses (FR-E3).
 * Positive means the member is owed money, negative means they owe the
 * group.
 *
 * The two figures answer different questions and a trip can have both at
 * once. netBalance is the expense ledger alone and always equals
 * totalPaid - totalShare. outstandingBalance is what is still owed after
 * the transfers settled through UC-E3, and is the figure to act on: what
 * to ask someone for, and what to warn about before removing them.
 *
 * They are equal until something is settled.
 */
public record BalanceResponse(
        Long userId,
        BigDecimal totalPaid,
        BigDecimal totalShare,
        BigDecimal netBalance,
        BigDecimal outstandingBalance
) {
}

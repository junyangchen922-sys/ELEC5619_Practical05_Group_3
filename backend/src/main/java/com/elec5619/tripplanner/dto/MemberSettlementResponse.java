package com.elec5619.tripplanner.dto;

import java.math.BigDecimal;

/**
 * A member's current position once settled transfers have been applied
 * (AC-E7). Positive means the member is owed money, negative means they owe
 * the group. A pending transfer does not change this figure — a transfer
 * counts against the balances until the recipient confirms it (AC-E8).
 *
 * Named to match BalanceResponse.outstandingBalance, which is the same
 * measure: the expense ledger less whatever UC-E3 has settled. This record
 * carries no second figure because the settlement view has no use for the
 * ledger one; the two names agreeing is what stops a client reading the
 * figure here as BalanceResponse.netBalance, which it is not.
 */
public record MemberSettlementResponse(
        Long userId,
        String displayName,
        BigDecimal outstandingBalance
) {
}

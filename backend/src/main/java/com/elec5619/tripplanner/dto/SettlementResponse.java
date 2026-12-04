package com.elec5619.tripplanner.dto;

import java.util.List;

/**
 * UC-E3 View settlement. nothingToSettle is true when every member's balance
 * is already zero (AC-E9) — the UI shows that message instead of a transfer
 * list.
 */
public record SettlementResponse(
        boolean nothingToSettle,
        List<MemberSettlementResponse> members,
        List<SettlementTransferResponse> transfers
) {
}

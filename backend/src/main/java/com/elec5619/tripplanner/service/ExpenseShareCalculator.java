package com.elec5619.tripplanner.service;

import com.elec5619.tripplanner.exception.InvalidExpenseException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * UC-E2 Calculate Share: divides an amount evenly among participants (FR-E2).
 *
 * The amount is split in cents. Any cents left over are given one each to the
 * participants with the lowest user IDs, so the shares always add up to the
 * full amount and the result does not depend on the order participants were
 * submitted in.
 */
public final class ExpenseShareCalculator {

    private ExpenseShareCalculator() {
    }

    public static Map<Long, BigDecimal> split(
            BigDecimal amount,
            List<Long> participantIds
    ) {
        if (participantIds == null || participantIds.isEmpty()) {
            throw new InvalidExpenseException(
                    "At least one participant is required");
        }

        if (amount == null || amount.signum() <= 0) {
            throw new InvalidExpenseException(
                    "Amount must be greater than zero");
        }

        long totalCents = amount
                .setScale(2, RoundingMode.UNNECESSARY)
                .movePointRight(2)
                .longValueExact();

        List<Long> ordered = participantIds.stream().sorted().toList();
        int count = ordered.size();
        long baseCents = totalCents / count;
        long remainderCents = totalCents % count;

        Map<Long, BigDecimal> shares = new LinkedHashMap<>();

        for (int i = 0; i < count; i++) {
            long cents = baseCents + (i < remainderCents ? 1 : 0);
            shares.put(ordered.get(i), BigDecimal.valueOf(cents, 2));
        }

        return shares;
    }
}

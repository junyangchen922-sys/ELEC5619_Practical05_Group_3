package com.elec5619.tripplanner.dto;

import java.math.BigDecimal;

public record ExpenseShareResponse(
        Long userId,
        BigDecimal shareAmount
) {
}

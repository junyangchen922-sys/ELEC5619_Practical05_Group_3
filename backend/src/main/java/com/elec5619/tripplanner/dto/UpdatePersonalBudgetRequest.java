package com.elec5619.tripplanner.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

/**
 * UC-B1: a member revising their own personal budget (FR-B12).
 *
 * The same bounds as setting one on creating or joining a trip
 * ({@code CreateTripRequest}, {@code RedeemInvitationRequest}): a budget is
 * not a different kind of number for being changed later.
 */
public record UpdatePersonalBudgetRequest(

        @NotNull
        @DecimalMin("0.0")
        @Digits(integer = 10, fraction = 2)
        BigDecimal personalBudget
) {
}

package com.elec5619.tripplanner.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

public class RedeemInvitationRequest {

    @NotNull(message = "Personal budget is required")
    @DecimalMin(
            value = "0.0",
            message = "Personal budget must be greater than or equal to 0"
    )
    @jakarta.validation.constraints.Digits(integer = 10, fraction = 2)
    private BigDecimal personalBudget;

    public BigDecimal getPersonalBudget() {
        return personalBudget;
    }

    public void setPersonalBudget(BigDecimal personalBudget) {
        this.personalBudget = personalBudget;
    }
}
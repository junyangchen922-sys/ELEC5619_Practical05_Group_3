package com.elec5619.tripplanner.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.Min;

import java.math.BigDecimal;
import java.time.LocalDate;

public class CreateTripRequest {

    @NotBlank(message = "must not be blank")
    @Size(max = 150, message = "must not exceed 150 characters")
    private String name;

    @NotBlank(message = "must not be blank")
    @Size(max = 255, message = "must not exceed 255 characters")
    private String destination;
    @jakarta.validation.Valid
    private com.elec5619.tripplanner.destination.DestinationLocation destinationLocation;
    public com.elec5619.tripplanner.destination.DestinationLocation getDestinationLocation() { return destinationLocation; }
    public void setDestinationLocation(com.elec5619.tripplanner.destination.DestinationLocation value) { destinationLocation=value; }


    @NotNull(message = "must not be null")
    private LocalDate startDate;

    @NotNull(message = "must not be null")
    private LocalDate endDate;

    @NotNull
    @Min(1)
    private Integer groupSize;

    @DecimalMin(value = "0.0", inclusive = true, message = "must be greater than or equal to 0")
    @jakarta.validation.constraints.Digits(integer = 10, fraction = 2)
    private BigDecimal groupBudget;

    @Size(max = 5, message = "must contain no more than 5 categories")
    private java.util.Map<String, BigDecimal> budgetAllocations;

    public java.util.Map<String, BigDecimal> getBudgetAllocations() { return budgetAllocations; }
    public void setBudgetAllocations(java.util.Map<String, BigDecimal> value) { budgetAllocations = value; }


    @NotNull
    @DecimalMin("0.0")
    @jakarta.validation.constraints.Digits(integer = 10, fraction = 2)
    private BigDecimal personalBudget;

    private String interests;

    public CreateTripRequest() {
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getDestination() {
        return destination;
    }

    public void setDestination(String destination) {
        this.destination = destination;
    }

    public LocalDate getStartDate() {
        return startDate;
    }

    public void setStartDate(LocalDate startDate) {
        this.startDate = startDate;
    }

    public LocalDate getEndDate() {
        return endDate;
    }

    public void setEndDate(LocalDate endDate) {
        this.endDate = endDate;
    }

    public Integer getGroupSize() {
        return groupSize;
    }

    public void setGroupSize(Integer groupSize) {
        this.groupSize = groupSize;
    }

    public BigDecimal getGroupBudget() {
        return groupBudget;
    }

    public void setGroupBudget(BigDecimal groupBudget) {
        this.groupBudget = groupBudget;
    }

    public BigDecimal getPersonalBudget() {
        return personalBudget;
    }

    public void setPersonalBudget(BigDecimal personalBudget) {
        this.personalBudget = personalBudget;
    }

    public String getInterests() {
        return interests;
    }

    public void setInterests(String interests) {
        this.interests = interests;
    }
}

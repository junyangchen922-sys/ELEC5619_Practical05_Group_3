package com.elec5619.tripplanner.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

/** The original editable values prevent a stale form overwriting another edit. */
public record UpdateTripRequest(
        @NotBlank @Size(max = 150) String name,
        @NotNull LocalDate startDate,
        @NotNull LocalDate endDate,
        @NotNull String expectedName,
        @NotNull LocalDate expectedStartDate,
        @NotNull LocalDate expectedEndDate) {}

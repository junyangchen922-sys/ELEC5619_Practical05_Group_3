package com.elec5619.tripplanner.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;

/**
 * One activity in a proposal (FR-D3).
 *
 * The same record carries the proposal out to the member and the accepted
 * subset back in, so that what is accepted is demonstrably what was previewed.
 *
 * Coordinates are filled in from the retrieved place data rather than from the
 * model's answer. A model can produce a plausible latitude for a place that is
 * not there; FR-D2 grounds the draft in real locations, and taking the
 * coordinates from that same data is what makes the grounding hold all the way
 * to the map.
 *
 * The constraints below mirror CreateActivityRequest, because accepting a
 * draft must not be a way in for data the manual form would have refused.
 * Building a CreateActivityRequest in code does not run its annotations, so
 * these have to be declared here and cascaded from AcceptDraftRequest.
 */
public record ProposedActivity(

        @NotNull(message = "Activity date is required")
        LocalDate activityDate,

        LocalTime startTime,

        @NotBlank(message = "Activity name is required")
        String name,

        @NotBlank(message = "Activity type is required")
        String activityType,

        @NotBlank(message = "Location name is required")
        String locationName,

        BigDecimal latitude,

        BigDecimal longitude,

        String notes
) {}

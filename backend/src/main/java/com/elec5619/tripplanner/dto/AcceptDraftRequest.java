package com.elec5619.tripplanner.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.util.List;

/**
 * UC-D1 step 8. The member returns the activities they accepted, which may be
 * a subset of what was proposed (FR-D5), together with the version marker the
 * proposal was issued with (FR-D10).
 *
 * The list is cascaded with @Valid so that each element is checked rather than
 * only the list itself. Without it a blank name or a missing date reaches the
 * service, which builds a CreateActivityRequest in code — and constructing a
 * record does not run its Bean Validation annotations, so an accepted draft
 * would be a way past the checks the manual form applies.
 */
public record AcceptDraftRequest(

        @NotBlank(message = "Itinerary version is required")
        String itineraryVersion,

        @NotEmpty(message = "At least one activity must be accepted")
        List<@NotNull(message = "An accepted activity must not be null") @Valid ProposedActivity> activities
) {}

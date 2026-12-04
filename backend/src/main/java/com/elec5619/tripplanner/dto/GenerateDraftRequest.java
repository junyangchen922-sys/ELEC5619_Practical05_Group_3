package com.elec5619.tripplanner.dto;

import jakarta.validation.constraints.Size;

/**
 * UC-D1 step 2: the brief is optional, and A1 covers its absence.
 */
public record GenerateDraftRequest(

        @Size(max = 1000, message = "Brief must be 1000 characters or fewer")
        String brief,
        @Size(max = 6000, message = "Recommendation context must be 6000 characters or fewer")
        String recommendationContext
) {
    public GenerateDraftRequest(String brief) { this(brief, null); }
}

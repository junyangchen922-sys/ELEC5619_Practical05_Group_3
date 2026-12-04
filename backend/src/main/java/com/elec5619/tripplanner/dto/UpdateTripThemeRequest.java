package com.elec5619.tripplanner.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record UpdateTripThemeRequest(
        @NotBlank @Pattern(regexp = "manual|automatic", message = "Choose manual or automatic colours") String mode,
        @Pattern(regexp = "#[0-9a-fA-F]{6}", message = "Use #RRGGBB format") String background,
        @Size(max = 36) String expectedCoverRevision) {}

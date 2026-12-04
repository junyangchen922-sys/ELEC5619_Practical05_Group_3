package com.elec5619.tripplanner.account;

import jakarta.validation.constraints.*;
import java.util.List;

public record UpdateAccountRequest(
        @NotBlank @Size(max = 100) String displayName,
        @Size(max = 255) String departureCity,
        @NotNull @Size(max = 3) List<@NotNull @Pattern(regexp = "Food|Nature|Culture") String> interests) {
    public UpdateAccountRequest {
        displayName = displayName == null ? null : displayName.trim();
        departureCity = departureCity == null ? null : departureCity.trim();
    }
}

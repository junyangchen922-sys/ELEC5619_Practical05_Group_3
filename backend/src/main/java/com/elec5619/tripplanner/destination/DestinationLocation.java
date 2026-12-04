package com.elec5619.tripplanner.destination;

import com.elec5619.tripplanner.dto.PlaceCandidate;
import jakarta.validation.constraints.*;
import java.util.Locale;

/** Coordinates and identity returned by Open-Meteo / GeoNames, never by the LLM. */
public record DestinationLocation(
        @NotBlank @Size(max=100) String name,
        @Size(max=120) String region,
        @NotBlank @Pattern(regexp="[A-Z]{2}") String countryCode,
        @NotNull @DecimalMin("-90") @DecimalMax("90") Double latitude,
        @NotNull @DecimalMin("-180") @DecimalMax("180") Double longitude,
        @NotNull @Positive Long providerId) {
    public String label() {
        return name + (region == null || region.isBlank() ? "" : ", " + region)
                + ", " + new Locale("", countryCode).getDisplayCountry(Locale.ENGLISH);
    }
    public String description() { return label().substring(name.length() + 2); }
    public PlaceCandidate candidate() { return new PlaceCandidate(name, countryCode, latitude, longitude); }
}

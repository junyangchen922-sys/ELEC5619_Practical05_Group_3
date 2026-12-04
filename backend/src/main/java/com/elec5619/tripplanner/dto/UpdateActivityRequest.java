package com.elec5619.tripplanner.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;

public record UpdateActivityRequest(

        @NotBlank
        String name,

        @NotBlank
        String activityType,

        @NotNull
        LocalDate activityDate,

        LocalTime startTime,

        @NotBlank
        String locationName,

        BigDecimal latitude,

        BigDecimal longitude,

        String notes,

        @NotNull
        Long version,

        @jakarta.validation.constraints.Size(max = 2796204)
        String photoBase64

) {

    public UpdateActivityRequest(String name, String activityType, LocalDate activityDate, LocalTime startTime,
            String locationName, BigDecimal latitude, BigDecimal longitude, String notes, Long version) {
        this(name, activityType, activityDate, startTime, locationName, latitude, longitude, notes, version, null);
    }
}

package com.elec5619.tripplanner.dto;

import com.elec5619.tripplanner.model.Activity;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;

public record ActivityResponse(

        Long id,
        String name,
        String activityType,
        LocalDate activityDate,
        LocalTime startTime,
        String locationName,
        BigDecimal latitude,
        BigDecimal longitude,
        String notes,
        Integer sortOrder,
        Long version,
        boolean hasPhoto,
        String photoSource
) {

    public static ActivityResponse from(Activity activity) {
        return new ActivityResponse(
                activity.getId(),
                activity.getName(),
                activity.getActivityType(),
                activity.getActivityDate(),
                activity.getStartTime(),
                activity.getLocationName(),
                activity.getLatitude(),
                activity.getLongitude(),
                activity.getNotes(),
                activity.getSortOrder(),
                activity.getVersion(),
                activity.getPhotoImage() != null,
                activity.getPhotoImage() == null ? null : "UPLOAD"
        );
    }
}

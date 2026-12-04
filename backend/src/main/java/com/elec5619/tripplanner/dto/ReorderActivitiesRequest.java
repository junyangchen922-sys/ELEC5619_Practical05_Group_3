package com.elec5619.tripplanner.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.util.List;
import java.util.Map;

public record ReorderActivitiesRequest(

        @NotEmpty
        List<Long> orderedActivityIds,

        @NotNull
        Map<Long, Long> versions

) {
}

package com.elec5619.tripplanner.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

public record TripMemberResponse(
        Long userId,
        String displayName,
        @JsonProperty("isOwner")
        boolean isOwner,
        boolean hasAvatar,
        String avatarRevision
) {
    public TripMemberResponse(Long userId, String displayName, boolean isOwner) {
        this(userId, displayName, isOwner, false, null);
    }
}

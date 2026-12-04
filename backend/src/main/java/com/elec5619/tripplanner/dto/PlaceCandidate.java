package com.elec5619.tripplanner.dto;

public record PlaceCandidate(
        String name,
        String description,
        Double latitude,
        Double longitude
) {}

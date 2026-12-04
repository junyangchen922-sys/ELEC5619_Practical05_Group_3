package com.elec5619.tripplanner.dto;

import java.time.LocalDate;

public class InvitationPreviewResponse {

    private final Long tripId;
    private final String name;
    private final String destination;
    private final LocalDate startDate;
    private final LocalDate endDate;
    private final boolean alreadyMember;

    public InvitationPreviewResponse(
            Long tripId,
            String name,
            String destination,
            LocalDate startDate,
            LocalDate endDate,
            boolean alreadyMember) {

        this.tripId = tripId;
        this.name = name;
        this.destination = destination;
        this.startDate = startDate;
        this.endDate = endDate;
        this.alreadyMember = alreadyMember;
    }

    public Long getTripId() {
        return tripId;
    }

    public String getName() {
        return name;
    }

    public String getDestination() {
        return destination;
    }

    public LocalDate getStartDate() {
        return startDate;
    }

    public LocalDate getEndDate() {
        return endDate;
    }

    public boolean isAlreadyMember() {
        return alreadyMember;
    }
}
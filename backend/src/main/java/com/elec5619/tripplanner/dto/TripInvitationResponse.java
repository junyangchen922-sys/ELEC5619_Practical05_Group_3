package com.elec5619.tripplanner.dto;

import com.elec5619.tripplanner.model.TripInvitation;

import java.time.LocalDateTime;

public class TripInvitationResponse {

    private Long id;
    private Long tripId;
    private String token;
    private boolean revoked;
    private LocalDateTime expiresAt;
    private LocalDateTime createdAt;

    public TripInvitationResponse(
            Long id,
            Long tripId,
            String token,
            boolean revoked,
            LocalDateTime expiresAt,
            LocalDateTime createdAt) {

        this.id = id;
        this.tripId = tripId;
        this.token = token;
        this.revoked = revoked;
        this.expiresAt = expiresAt;
        this.createdAt = createdAt;
    }

    public static TripInvitationResponse from(
            TripInvitation invitation) {

        return new TripInvitationResponse(
                invitation.getId(),
                invitation.getTripId(),
                invitation.getToken(),
                invitation.isRevoked(),
                invitation.getExpiresAt(),
                invitation.getCreatedAt()
        );
    }

    public Long getId() {
        return id;
    }

    public Long getTripId() {
        return tripId;
    }

    public String getToken() {
        return token;
    }

    public boolean isRevoked() {
        return revoked;
    }

    public LocalDateTime getExpiresAt() {
        return expiresAt;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }
}
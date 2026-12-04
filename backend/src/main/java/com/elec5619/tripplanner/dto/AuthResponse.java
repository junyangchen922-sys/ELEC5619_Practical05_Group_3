package com.elec5619.tripplanner.dto;

import com.elec5619.tripplanner.model.User;

public class AuthResponse {

    private Long id;
    private String email;
    private String displayName;

    private boolean hasAvatar;
    @com.fasterxml.jackson.annotation.JsonIgnore
    private long authVersion;
    public boolean isHasAvatar() { return hasAvatar; }
    @com.fasterxml.jackson.annotation.JsonIgnore
    public long getAuthVersion() { return authVersion; }

    public AuthResponse() {
    }

    public AuthResponse(Long id, String email, String displayName) {
        this.id = id;
        this.email = email;
        this.displayName = displayName;
    }

    public static AuthResponse from(User user) {
        AuthResponse response = new AuthResponse(
                user.getId(),
                user.getEmail(),
                user.getDisplayName()
        );
        response.hasAvatar = user.isHasAvatar();
        response.authVersion = user.getAuthVersion();
        return response;
    }

    public Long getId() {
        return id;
    }

    public String getEmail() {
        return email;
    }

    public String getDisplayName() {
        return displayName;
    }
}
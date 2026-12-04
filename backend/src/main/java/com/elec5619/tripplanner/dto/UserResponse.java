package com.elec5619.tripplanner.dto;

import com.elec5619.tripplanner.model.User;

public class UserResponse {

    private Long id;
    private String email;
    private String displayName;

    public UserResponse() {
    }

    public UserResponse(Long id, String email, String displayName) {
        this.id = id;
        this.email = email;
        this.displayName = displayName;
    }

    public static UserResponse from(User user) {
        return new UserResponse(
                user.getId(),
                user.getEmail(),
                user.getDisplayName()
        );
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
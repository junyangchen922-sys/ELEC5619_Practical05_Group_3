package com.elec5619.tripplanner.controller;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.server.ResponseStatusException;

public final class AuthenticationUtils {

    private AuthenticationUtils() {
    }

    public static Long getAuthenticatedUserId(Authentication authentication) {
        if (authentication == null
                || !(authentication.getPrincipal() instanceof Number userId)) {
            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "Authentication required"
            );
        }

        return userId.longValue();
    }
}
package com.elec5619.tripplanner.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Collections;

@Component
public class SessionAuthenticationFilter extends OncePerRequestFilter {

    private final com.elec5619.tripplanner.repository.UserRepository users;

    public SessionAuthenticationFilter(com.elec5619.tripplanner.repository.UserRepository users) {
        this.users = users;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain)
            throws ServletException, IOException {

        HttpSession session = request.getSession(false);
        if (session != null && session.getAttribute("authenticatedUserId") instanceof Long id) {
            long recordedVersion = session.getAttribute("authVersion") instanceof Number version
                    ? version.longValue() : 0L;
            long currentVersion = users.findAuthVersion(id).orElse(0L);
            if (recordedVersion != currentVersion) {
                session.invalidate();
                SecurityContextHolder.clearContext();
            } else if (SecurityContextHolder.getContext().getAuthentication() == null) {
                SecurityContextHolder.getContext().setAuthentication(
                        new UsernamePasswordAuthenticationToken(id, null, Collections.emptyList()));
            }
        }
        filterChain.doFilter(request, response);
    }
}

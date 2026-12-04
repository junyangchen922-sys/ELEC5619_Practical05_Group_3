package com.elec5619.tripplanner.model;

import jakarta.persistence.*;

import java.time.LocalDateTime;

@Entity
@Table(name = "users")
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 255)
    private String email;

    @Column(name = "password_hash", nullable = false, length = 255)
    private String passwordHash;

    @Column(name = "display_name", length = 100)
    private String displayName;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @Column(name = "departure_city", length = 255)
    private String departureCity;

    @Column(name = "travel_interests", length = 100)
    private String travelInterests;

    @Column(name = "has_avatar", nullable = false)
    private boolean hasAvatar;

    @Column(name = "auth_version", nullable = false)
    private long authVersion;

    public String getDepartureCity() { return departureCity; }
    public void setDepartureCity(String value) { departureCity = value; }
    public String getTravelInterests() { return travelInterests; }
    public void setTravelInterests(String value) { travelInterests = value; }
    public boolean isHasAvatar() { return hasAvatar; }
    public void setHasAvatar(boolean value) { hasAvatar = value; }
    /** Avatar bytes live in a separate table; dirty the profile even on replacement. */
    public void touchProfile() { updatedAt = LocalDateTime.now(); }
    public long getAuthVersion() { return authVersion; }
    public void incrementAuthVersion() { authVersion++; }

    protected User() {
    }

    public User(String email, String passwordHash, String displayName) {
        this.email = email;
        this.passwordHash = passwordHash;
        this.displayName = displayName;
    }

    @PrePersist
    protected void onCreate() {
        LocalDateTime now = LocalDateTime.now();
        createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = LocalDateTime.now();
    }

    public Long getId() {
        return id;
    }

    public String getEmail() {
        return email;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public String getDisplayName() {
        return displayName;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public void setPasswordHash(String passwordHash) {
        this.passwordHash = passwordHash;
    }

    public void setDisplayName(String displayName) {
        this.displayName = displayName;
    }
}

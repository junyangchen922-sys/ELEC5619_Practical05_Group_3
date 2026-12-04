package com.elec5619.tripplanner.dto;

import com.elec5619.tripplanner.model.Trip;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

public class TripResponse {

    private java.util.Map<String, BigDecimal> budgetAllocations = java.util.Map.of();
    public java.util.Map<String, BigDecimal> getBudgetAllocations() { return budgetAllocations; }
    public void setBudgetAllocations(java.util.Map<String, BigDecimal> value) { budgetAllocations = value; }

    private java.util.Map<String,String> coverTheme = java.util.Map.of();
    private String coverRevision, coverCreditUrl, coverCredit;
    public java.util.Map<String,String> getCoverTheme() { return coverTheme; }
    public String getCoverRevision() { return coverRevision; }
    public int getCoverThemeVersion() {
        return coverRevision == null ? 0
                : coverRevision.startsWith("v2-") || coverRevision.startsWith("m2-") ? 2 : 1;
    }
    public String getCoverThemeMode() {
        return coverRevision != null && coverRevision.startsWith("m2-") ? "manual" : "automatic";
    }
    public String getCoverCreditUrl() { return coverCreditUrl; }
    public String getCoverCredit() { return coverCredit; }
    private boolean hasCoverImage;

    public boolean getHasCoverImage() { return hasCoverImage; }
    public void setHasCoverImage(boolean value) { hasCoverImage = value; }

    private boolean owner;

    public boolean isOwner() { return owner; }

    public static TripResponse from(Trip trip, Long authenticatedUserId) {
        TripResponse response = from(trip);
        response.owner = trip.getCreatedBy().equals(authenticatedUserId);
        return response;
    }

    private Long id;
    private Long createdBy;
    private String name;
    private String destination;
    @jakarta.validation.Valid
    private com.elec5619.tripplanner.destination.DestinationLocation destinationLocation;
    public com.elec5619.tripplanner.destination.DestinationLocation getDestinationLocation() { return destinationLocation; }
    public void setDestinationLocation(com.elec5619.tripplanner.destination.DestinationLocation value) { destinationLocation=value; }

    private LocalDate startDate;
    private LocalDate endDate;
    private Integer groupSize;
    private long memberCount;

    /** Current joined members, including the owner; groupSize stays a planning input. */
    public long getMemberCount() { return memberCount; }
    public void setMemberCount(long value) { memberCount = value; }
    private BigDecimal groupBudget;
    private String interests;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public TripResponse() {
    }

    public static TripResponse from(Trip trip) {
        TripResponse response = new TripResponse();
        response.setId(trip.getId());
        response.coverRevision=trip.getCoverRevision();
        response.coverCreditUrl=trip.getCoverCreditUrl();
        response.coverCredit=trip.getCoverCredit();
        if (trip.getCoverBackground()!=null && trip.getCoverDeep()!=null && trip.getCoverSoft()!=null && trip.getCoverAccent()!=null && trip.getCoverDominant()!=null) response.coverTheme=java.util.Map.of(
            "bg",trip.getCoverBackground(),"deep",trip.getCoverDeep(),"soft",trip.getCoverSoft(),
            "accent",trip.getCoverAccent(),"dominant",trip.getCoverDominant());
        response.setCreatedBy(trip.getCreatedBy());
        response.setName(trip.getName());
        response.setDestination(trip.getDestination());
        response.setDestinationLocation(trip.getDestinationLocation());
        response.setStartDate(trip.getStartDate());
        response.setEndDate(trip.getEndDate());
        response.setGroupSize(trip.getGroupSize());
        response.setGroupBudget(trip.getGroupBudget());
        response.setInterests(trip.getInterests());
        response.setCreatedAt(trip.getCreatedAt());
        response.setUpdatedAt(trip.getUpdatedAt());
        return response;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getCreatedBy() {
        return createdBy;
    }

    public void setCreatedBy(Long createdBy) {
        this.createdBy = createdBy;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getDestination() {
        return destination;
    }

    public void setDestination(String destination) {
        this.destination = destination;
    }

    public LocalDate getStartDate() {
        return startDate;
    }

    public void setStartDate(LocalDate startDate) {
        this.startDate = startDate;
    }

    public LocalDate getEndDate() {
        return endDate;
    }

    public void setEndDate(LocalDate endDate) {
        this.endDate = endDate;
    }

    public Integer getGroupSize() {
        return groupSize;
    }

    public void setGroupSize(Integer groupSize) {
        this.groupSize = groupSize;
    }

    public BigDecimal getGroupBudget() {
        return groupBudget;
    }

    public void setGroupBudget(BigDecimal groupBudget) {
        this.groupBudget = groupBudget;
    }

    public String getInterests() {
        return interests;
    }

    public void setInterests(String interests) {
        this.interests = interests;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(LocalDateTime updatedAt) {
        this.updatedAt = updatedAt;
    }
}

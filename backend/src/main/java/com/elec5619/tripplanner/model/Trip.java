package com.elec5619.tripplanner.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
@Table(name = "trips")
@Getter
@Setter
@NoArgsConstructor
public class Trip {

    @Column(length=7) private String coverDominant;
    @Column(length=7) private String coverBackground;
    @Column(length=7) private String coverDeep;
    @Column(length=7) private String coverSoft;
    @Column(length=7) private String coverAccent;
    @Column(length=36) private String coverRevision;
    @Column(length=2000) private String coverCreditUrl;
    @Column(length=2000) private String coverCredit;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "created_by", nullable = false)
    private Long createdBy;

    @Column(nullable = false, length = 150)
    private String name;

    @Column(nullable = false)
    private String destination;

    @Column(name="destination_city", length=100)
    private String destinationCity;

    @Column(name="destination_region", length=120)
    private String destinationRegion;

    @Column(name="destination_country_code", length=2)
    private String destinationCountryCode;

    @Column(name="destination_latitude")
    private Double destinationLatitude;

    @Column(name="destination_longitude")
    private Double destinationLongitude;

    @Column(name="destination_provider_id")
    private Long destinationProviderId;

    @Transient
    public com.elec5619.tripplanner.destination.DestinationLocation getDestinationLocation() {
        if(destinationLatitude==null || destinationLongitude==null || destinationProviderId==null) return null;
        return new com.elec5619.tripplanner.destination.DestinationLocation(destinationCity,destinationRegion,
                destinationCountryCode,destinationLatitude,destinationLongitude,destinationProviderId);
    }
    public void setDestinationLocation(com.elec5619.tripplanner.destination.DestinationLocation value) {
        destinationCity=value==null?null:value.name();
        destinationRegion=value==null?null:value.region();
        destinationCountryCode=value==null?null:value.countryCode();
        destinationLatitude=value==null?null:value.latitude();
        destinationLongitude=value==null?null:value.longitude();
        destinationProviderId=value==null?null:value.providerId();
    }

    @Column(name = "start_date", nullable = false)
    private LocalDate startDate;

    @Column(name = "end_date", nullable = false)
    private LocalDate endDate;

    @Column(name = "group_size", nullable = false)
    private Integer groupSize;

    @Column(name = "group_budget", precision = 12, scale = 2)
    private BigDecimal groupBudget;

    @Column(columnDefinition = "TEXT")
    private String interests;


    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;
}

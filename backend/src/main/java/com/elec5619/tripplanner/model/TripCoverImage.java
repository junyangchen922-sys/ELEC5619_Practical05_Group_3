package com.elec5619.tripplanner.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "trip_cover_images")
@Getter
@Setter
@NoArgsConstructor
public class TripCoverImage {
    @Id
    @Column(name = "trip_id")
    private Long tripId;

    @Column(name = "image_data", nullable = false, columnDefinition = "bytea")
    private byte[] imageData;

    @Column(name = "content_type", nullable = false, length = 30)
    private String contentType;
}

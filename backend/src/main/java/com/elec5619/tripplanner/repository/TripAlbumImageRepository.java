package com.elec5619.tripplanner.repository;

import com.elec5619.tripplanner.model.TripAlbumImage;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.time.LocalDateTime;
import java.util.List;

public interface TripAlbumImageRepository extends JpaRepository<TripAlbumImage, Long> {
    interface AlbumImageSummary {
        String getCaption();
        java.time.LocalDate getPhotoDate();
        Long getId();
        Long getUploadedBy();
        LocalDateTime getCreatedAt();
    }

    // Interface projection deliberately excludes image_data from the SELECT.
    @Query("select a.id as id, a.uploadedBy as uploadedBy, a.createdAt as createdAt, a.caption as caption, a.photoDate as photoDate " +
           "from TripAlbumImage a where a.tripId = :tripId order by a.createdAt desc, a.id desc")
    List<AlbumImageSummary> findSummariesByTripId(@Param("tripId") Long tripId);
}

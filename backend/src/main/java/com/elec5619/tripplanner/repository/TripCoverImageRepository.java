package com.elec5619.tripplanner.repository;

import com.elec5619.tripplanner.model.TripCoverImage;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.Collection;
import java.util.List;

public interface TripCoverImageRepository extends JpaRepository<TripCoverImage, Long> {
    @Query("select c.tripId from TripCoverImage c where c.tripId in :tripIds")
    List<Long> findExistingTripIds(@Param("tripIds") Collection<Long> tripIds);
}

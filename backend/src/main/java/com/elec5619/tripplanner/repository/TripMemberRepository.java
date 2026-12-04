package com.elec5619.tripplanner.repository;

import com.elec5619.tripplanner.model.TripMember;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface TripMemberRepository
        extends JpaRepository<TripMember, Long> {

    boolean existsByTripIdAndUserId(Long tripId, Long userId);

    List<TripMember> findByUserId(Long userId);

    List<TripMember> findByTripId(Long tripId);

    long countByTripId(Long tripId);

    interface TripMemberCount {
        Long getTripId();
        long getMemberCount();
    }

    @Query("select membership.tripId as tripId, count(membership) as memberCount "
            + "from TripMember membership where membership.tripId in :tripIds group by membership.tripId")
    List<TripMemberCount> countMembersByTripIds(@Param("tripIds") Collection<Long> tripIds);

    Optional<TripMember> findByTripIdAndUserId(Long tripId, Long userId);
}

package com.elec5619.tripplanner.repository;

import com.elec5619.tripplanner.model.Activity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;

public interface ActivityRepository extends JpaRepository<Activity, Long> {

    List<Activity> findByTripIdOrderByActivityDateAscSortOrderAsc(Long tripId);

    List<Activity> findByTripIdAndActivityDateOrderBySortOrderAsc(
            Long tripId,
            LocalDate activityDate
    );
}

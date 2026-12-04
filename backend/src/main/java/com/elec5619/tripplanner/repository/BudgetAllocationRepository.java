package com.elec5619.tripplanner.repository;

import com.elec5619.tripplanner.model.BudgetAllocation;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface BudgetAllocationRepository extends JpaRepository<BudgetAllocation, Long> {
    List<BudgetAllocation> findByTripId(Long tripId);
    List<BudgetAllocation> findByTripIdIn(List<Long> tripIds);
}

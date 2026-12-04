package com.elec5619.tripplanner.repository;

import com.elec5619.tripplanner.model.Expense;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.List;

public interface ExpenseRepository extends JpaRepository<Expense, Long> {

    List<Expense> findByTripIdOrderByCreatedAtDescIdDesc(Long tripId);

    @Query("select coalesce(sum(e.amount), 0) from Expense e where e.tripId = :tripId")
    BigDecimal sumAmountByTripId(@Param("tripId") Long tripId);
}

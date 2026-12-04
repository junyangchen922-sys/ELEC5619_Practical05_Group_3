package com.elec5619.tripplanner.model;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "budget_allocations", uniqueConstraints = @UniqueConstraint(columnNames = {"trip_id", "category"}))
public class BudgetAllocation {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "trip_id", nullable = false)
    private Long tripId;
    @Column(nullable = false, length = 50)
    private String category;
    @Column(name = "allocated_amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal allocatedAmount;
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;
    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    protected BudgetAllocation() {}
    public BudgetAllocation(Long tripId, String category, BigDecimal allocatedAmount) {
        this.tripId = tripId;
        this.category = category;
        this.allocatedAmount = allocatedAmount;
    }
    @PrePersist void created() { createdAt = LocalDateTime.now(); updatedAt = createdAt; }
    @PreUpdate void updated() { updatedAt = LocalDateTime.now(); }
    public Long getId() { return id; }
    public Long getTripId() { return tripId; }
    public String getCategory() { return category; }
    public BigDecimal getAllocatedAmount() { return allocatedAmount; }
}

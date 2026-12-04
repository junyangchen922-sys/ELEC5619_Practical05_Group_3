package com.elec5619.tripplanner.repository;

import com.elec5619.tripplanner.model.SettlementTransfer;
import com.elec5619.tripplanner.model.SettlementTransferStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface SettlementTransferRepository
        extends JpaRepository<SettlementTransfer, Long> {

    List<SettlementTransfer> findByTripId(Long tripId);

    List<SettlementTransfer> findByTripIdAndStatus(
            Long tripId,
            SettlementTransferStatus status
    );

    /** Proposals nobody has acted on yet — safe to discard and recompute (A2). */
    void deleteByTripIdAndStatusAndSentAtIsNull(
            Long tripId,
            SettlementTransferStatus status
    );
}

package com.elec5619.tripplanner.service;

import com.elec5619.tripplanner.dto.DeleteTripRequest;
import com.elec5619.tripplanner.exception.TripAccessDeniedException;
import com.elec5619.tripplanner.exception.TripNotFoundException;
import com.elec5619.tripplanner.model.Trip;
import com.elec5619.tripplanner.repository.TripRepository;
import jakarta.persistence.EntityManager;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/** Permanently removes a trip and its group data in one transaction. */
@Service
public class TripDeletionService {
    private final TripRepository trips;
    private final EntityManager entityManager;
    private final ApplicationEventPublisher eventPublisher;

    public TripDeletionService(TripRepository trips, EntityManager entityManager,
            ApplicationEventPublisher eventPublisher) {
        this.trips = trips;
        this.entityManager = entityManager;
        this.eventPublisher = eventPublisher;
    }

    @Transactional
    public void deleteTrip(Long tripId, Long userId, DeleteTripRequest request) {
        // Trip writes take this same lock before reading or changing children.
        // A second deletion or a waiting write sees 404 after this commits.
        Trip trip = trips.findByIdForUpdate(tripId)
                .orElseThrow(() -> new TripNotFoundException("Trip not found"));
        if (!trip.getCreatedBy().equals(userId)) {
            throw new TripAccessDeniedException("Only the trip owner can delete this trip");
        }

        String confirmation = request == null ? null : request.confirmationName();
        if (confirmation == null || confirmation.isBlank() || confirmation.length() > 150) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Enter the full trip name to confirm deletion");
        }
        if (!trip.getName().equals(confirmation)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "The trip name does not match. Reload the trip and enter its current name exactly.");
        }

        // Flat-ID entities have no ORM cascades. Delete explicitly, including in
        // H2 auto-DDL tests, and in FK dependency order for the PostgreSQL schema.
        // Never delete shared user rows, even when they belong to this trip.
        entityManager.flush();
        delete("DELETE FROM expense_splits WHERE expense_id IN "
                + "(SELECT id FROM expenses WHERE trip_id = :tripId)", tripId);
        delete("DELETE FROM settlement_transfers WHERE trip_id = :tripId", tripId);
        delete("DELETE FROM expenses WHERE trip_id = :tripId", tripId);
        delete("DELETE FROM activities WHERE trip_id = :tripId", tripId);
        delete("DELETE FROM trip_cover_images WHERE trip_id = :tripId", tripId);
        delete("DELETE FROM trip_album_images WHERE trip_id = :tripId", tripId);
        delete("DELETE FROM budget_allocations WHERE trip_id = :tripId", tripId);
        delete("DELETE FROM trip_invitations WHERE trip_id = :tripId", tripId);
        delete("DELETE FROM trip_members WHERE trip_id = :tripId", tripId);
        delete("DELETE FROM trips WHERE id = :tripId", tripId);
        // Native bulk deletes bypass the persistence context; discard any stale
        // managed rows before returning to another service in this transaction.
        entityManager.clear();
        eventPublisher.publishEvent(new TripDeleted(tripId));
    }

    private void delete(String sql, Long tripId) {
        entityManager.createNativeQuery(sql).setParameter("tripId", tripId).executeUpdate();
    }
}

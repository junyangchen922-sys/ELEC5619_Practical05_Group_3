package com.elec5619.tripplanner.repository;

import com.elec5619.tripplanner.model.TripInvitation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface TripInvitationRepository
        extends JpaRepository<TripInvitation, Long> {

    @Query("""
            SELECT invitation
            FROM TripInvitation invitation
            WHERE invitation.tripId = :tripId
              AND invitation.revoked = false
              AND (
                    invitation.expiresAt IS NULL
                    OR invitation.expiresAt > :now
                  )
            ORDER BY invitation.createdAt DESC
            """)
    List<TripInvitation> findValidInvitationsByTripId(
            @Param("tripId") Long tripId,
            @Param("now") LocalDateTime now
    );

    Optional<TripInvitation> findByIdAndTripId(
            Long invitationId,
            Long tripId
    );

    Optional<TripInvitation> findByToken(String token);

    // Resolve the trip without caching a potentially stale invitation entity.
    @Query("select invitation.tripId from TripInvitation invitation where invitation.token = :token")
    Optional<Long> findTripIdByToken(@Param("token") String token);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT invitation
            FROM TripInvitation invitation
            WHERE invitation.token = :token
            """)
    Optional<TripInvitation> findByTokenForUpdate(
            @Param("token") String token
    );
}

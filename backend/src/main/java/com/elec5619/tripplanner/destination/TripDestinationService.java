package com.elec5619.tripplanner.destination;

import com.elec5619.tripplanner.repository.TripRepository;
import com.elec5619.tripplanner.repository.TripCoverImageRepository;
import com.elec5619.tripplanner.model.Trip;
import com.elec5619.tripplanner.service.CoverPalette;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import java.time.LocalDateTime;
import java.util.Objects;
import java.util.UUID;

@Service
public class TripDestinationService {
    private final TripRepository trips;
    private final DestinationIdentityService cities;
    private final TripCoverImageRepository covers;
    public TripDestinationService(TripRepository trips,DestinationIdentityService cities,TripCoverImageRepository covers) {
        this.trips=trips; this.cities=cities; this.covers=covers;
    }
    @Transactional
    public DestinationLocation update(Long tripId,Long userId,DestinationLocation selected) {
        var trip=trips.findByIdForUpdate(tripId).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,"Trip not found"));
        if(!trip.getCreatedBy().equals(userId)) throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Only the trip owner can change its destination");
        var verified=cities.verify(selected);
        if (!Objects.equals(trip.getDestinationLocation(), verified)
                || !Objects.equals(trip.getDestination(), verified.label())) {
            invalidateAutomaticCover(trip);
        }
        trip.setDestinationLocation(verified);
        trip.setDestination(verified.label());
        trip.setUpdatedAt(LocalDateTime.now());
        trips.save(trip);
        return verified;
    }

    private void invalidateAutomaticCover(Trip trip) {
        // Generated covers always carry source attribution; uploads clear it.
        // Unknown legacy covers are retained rather than treated as generated.
        boolean generated = trip.getCoverCreditUrl() != null && !trip.getCoverCreditUrl().isBlank();
        boolean hasCover = covers.existsById(trip.getId());
        if (hasCover && !generated) return;
        if (hasCover) covers.deleteById(trip.getId());
        trip.setCoverCreditUrl(null);
        trip.setCoverCredit(null);
        boolean manual = trip.getCoverRevision() != null && trip.getCoverRevision().startsWith("m2-");
        if (!manual) {
            trip.setCoverDominant(null);
            trip.setCoverBackground(null);
            trip.setCoverDeep(null);
            trip.setCoverSoft(null);
            trip.setCoverAccent(null);
        }
        // Also rotate when no photo exists: a previous city's download may still be in flight.
        String prefix = manual ? "m2-" : "v" + CoverPalette.VERSION + "-";
        trip.setCoverRevision(prefix + UUID.randomUUID().toString().replace("-", ""));
    }
}

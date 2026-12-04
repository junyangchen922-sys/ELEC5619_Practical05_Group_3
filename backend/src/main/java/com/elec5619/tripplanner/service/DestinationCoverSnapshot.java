package com.elec5619.tripplanner.service;

import com.elec5619.tripplanner.destination.DestinationLocation;
import com.elec5619.tripplanner.dto.TripResponse;
import com.elec5619.tripplanner.model.Trip;
import java.util.Objects;

/** Identity captured before a remote photo lookup, checked again under the trip lock. */
public record DestinationCoverSnapshot(String destination, DestinationLocation location, String coverRevision) {
    public static DestinationCoverSnapshot from(TripResponse trip) {
        return new DestinationCoverSnapshot(trip.getDestination(), trip.getDestinationLocation(), trip.getCoverRevision());
    }

    public boolean matches(Trip trip) {
        return Objects.equals(destination, trip.getDestination())
                && Objects.equals(location, trip.getDestinationLocation())
                && Objects.equals(coverRevision, trip.getCoverRevision());
    }
}

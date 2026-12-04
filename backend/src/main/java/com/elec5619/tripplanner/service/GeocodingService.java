package com.elec5619.tripplanner.service;

import com.elec5619.tripplanner.model.Coordinates;

import java.util.Optional;

/**
 * Resolves a free-text destination to coordinates.
 *
 * Weather depends on this abstraction rather than on any particular provider.
 * Sprint 1 is served by an OpenWeatherMap-backed implementation; if UC-M3
 * delivers POI-based geocoding in Sprint 2, it can supply an alternative
 * implementation without Weather changing.
 *
 * An unresolvable destination is an ordinary outcome and returns an empty
 * Optional (AC-W6). A failure of the underlying service is not, and raises
 * ExternalServiceException.
 */
public interface GeocodingService {

    Optional<Coordinates> resolve(String destination);
}

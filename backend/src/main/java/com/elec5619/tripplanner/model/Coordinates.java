package com.elec5619.tripplanner.model;

/**
 * A resolved geographic position.
 *
 * Not a JPA entity — coordinates are derived from an external service rather
 * than stored, so this is a plain value type shared between Weather and, later,
 * the Map module.
 */
public record Coordinates(double latitude, double longitude) {
}

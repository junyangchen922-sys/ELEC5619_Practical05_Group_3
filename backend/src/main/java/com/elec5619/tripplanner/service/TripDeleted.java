package com.elec5619.tripplanner.service;

/** Published within the deletion transaction; cleanup runs only after commit. */
public record TripDeleted(Long tripId) {}

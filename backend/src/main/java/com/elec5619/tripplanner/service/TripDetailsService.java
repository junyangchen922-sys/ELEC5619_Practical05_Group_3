package com.elec5619.tripplanner.service;

import com.elec5619.tripplanner.dto.TripResponse;
import com.elec5619.tripplanner.dto.UpdateTripRequest;
import com.elec5619.tripplanner.exception.InvalidTripException;
import com.elec5619.tripplanner.exception.TripAccessDeniedException;
import com.elec5619.tripplanner.exception.TripNotFoundException;
import com.elec5619.tripplanner.model.Activity;
import com.elec5619.tripplanner.model.Trip;
import com.elec5619.tripplanner.repository.ActivityRepository;
import com.elec5619.tripplanner.repository.TripAlbumImageRepository;
import com.elec5619.tripplanner.repository.TripRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

@Service
public class TripDetailsService {
    private final TripRepository trips;
    private final ActivityRepository activities;
    private final TripAlbumImageRepository albumImages;
    private final TripService tripService;
    private final ApplicationEventPublisher events;

    public TripDetailsService(TripRepository trips, ActivityRepository activities,
                              TripAlbumImageRepository albumImages, TripService tripService,
                              ApplicationEventPublisher events) {
        this.trips = trips;
        this.activities = activities;
        this.albumImages = albumImages;
        this.tripService = tripService;
        this.events = events;
    }

    @Transactional
    public TripResponse update(Long tripId, Long userId, UpdateTripRequest request) {
        // Activity writes, draft acceptance and album uploads acquire this same
        // lock before reading dates, so concurrent writes use a consistent range.
        Trip trip = trips.findByIdForUpdate(tripId)
                .orElseThrow(() -> new TripNotFoundException("Trip not found"));
        if (!Objects.equals(trip.getCreatedBy(), userId)) {
            throw new TripAccessDeniedException("Only the trip owner can edit trip details");
        }
        validate(request);
        if (!Objects.equals(trip.getName(), request.expectedName())
                || !Objects.equals(trip.getStartDate(), request.expectedStartDate())
                || !Objects.equals(trip.getEndDate(), request.expectedEndDate())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Trip details changed while you were editing. Reload the trip and try again.");
        }

        String name = request.name().trim();
        boolean datesChanged = !trip.getStartDate().equals(request.startDate())
                || !trip.getEndDate().equals(request.endDate());
        if (datesChanged) {
            validateAlbumDates(tripId, request.startDate(), request.endDate());
            long shift = ChronoUnit.DAYS.between(trip.getStartDate(), request.startDate());
            List<Activity> stops = activities.findByTripIdOrderByActivityDateAscSortOrderAsc(tripId);
            Map<Activity, LocalDate> shifted = new LinkedHashMap<>();
            for (Activity stop : stops) {
                try {
                    shifted.put(stop, stop.getActivityDate().plusDays(shift));
                } catch (DateTimeException ex) {
                    throw new InvalidTripException("The new dates are outside the supported date range");
                }
            }
            long outside = shifted.values().stream()
                    .filter(date -> date.isBefore(request.startDate()) || date.isAfter(request.endDate()))
                    .count();
            if (outside > 0) {
                LocalDate last = shifted.values().stream().max(LocalDate::compareTo).orElseThrow();
                boolean beforeStart = shifted.values().stream().anyMatch(date -> date.isBefore(request.startDate()));
                String remedy = beforeStart
                        ? "Move those activities into the current trip period first. "
                        : "Move those activities first or extend the end date to " + last + ". ";
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "The new trip dates would leave " + outside + " existing activities outside its dates. "
                        + remedy + "Nothing was changed.");
            }
            if (shift != 0) {
                shifted.forEach(Activity::setActivityDate);
                // Normal entity updates preserve every other field and advance
                // @Version, rejecting activity forms opened before the shift.
                activities.saveAllAndFlush(stops);
            }
        }
        if (datesChanged || !name.equals(trip.getName())) {
            trip.setName(name);
            trip.setStartDate(request.startDate());
            trip.setEndDate(request.endDate());
            trip.setUpdatedAt(LocalDateTime.now());
            trips.saveAndFlush(trip);
            events.publishEvent(new TripItineraryChanged(tripId, userId));
        }
        return tripService.getTripForUser(tripId, userId);
    }

    private void validateAlbumDates(Long tripId, LocalDate startDate, LocalDate endDate) {
        // Read metadata only, not image bytes. Undated photos remain in the
        // album's All view and do not constrain rescheduling.
        List<LocalDate> outside = albumImages.findSummariesByTripId(tripId).stream()
                .map(TripAlbumImageRepository.AlbumImageSummary::getPhotoDate)
                .filter(Objects::nonNull)
                .filter(date -> date.isBefore(startDate) || date.isAfter(endDate))
                .distinct().sorted().toList();
        if (!outside.isEmpty()) {
            String dates = outside.get(0).toString();
            if (outside.size() > 1) {
                dates += " through " + outside.get(outside.size() - 1);
            }
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Album photos dated " + dates + " fall outside the new trip dates. "
                    + "Keep these photo dates within the trip range. Nothing was changed.");
        }
    }

    private void validate(UpdateTripRequest request) {
        if (request == null || request.name() == null || request.name().isBlank()
                || request.name().length() > 150) {
            throw new InvalidTripException("Trip name must contain 1 to 150 characters");
        }
        if (request.startDate() == null || request.endDate() == null
                || request.expectedName() == null || request.expectedStartDate() == null
                || request.expectedEndDate() == null) {
            throw new InvalidTripException("Trip dates and original trip details are required");
        }
        if (request.endDate().isBefore(request.startDate())) {
            throw new InvalidTripException("End date must not be before start date");
        }
    }
}

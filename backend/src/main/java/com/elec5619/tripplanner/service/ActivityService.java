package com.elec5619.tripplanner.service;

import com.elec5619.tripplanner.dto.CreateActivityRequest;
import com.elec5619.tripplanner.dto.UpdateActivityRequest;
import com.elec5619.tripplanner.exception.ActivityDuplicateException;
import com.elec5619.tripplanner.model.Activity;
import com.elec5619.tripplanner.model.Trip;
import com.elec5619.tripplanner.repository.ActivityRepository;
import com.elec5619.tripplanner.repository.TripMemberRepository;
import com.elec5619.tripplanner.repository.TripRepository;
import org.springframework.http.HttpStatus;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

@Service
public class ActivityService {

    private final ActivityRepository activityRepository;
    private final TripRepository tripRepository;
    private final TripMemberRepository tripMemberRepository;
    private final ApplicationEventPublisher eventPublisher;

    public ActivityService(
            ActivityRepository activityRepository,
            TripRepository tripRepository,
            TripMemberRepository tripMemberRepository,
            ApplicationEventPublisher eventPublisher
    ) {
        this.activityRepository = activityRepository;
        this.tripRepository = tripRepository;
        this.tripMemberRepository = tripMemberRepository;
        this.eventPublisher = eventPublisher;
    }

    @Transactional(readOnly = true)
    public byte[] getPhoto(Long tripId, Long activityId, Long userId) {
        getTripAndValidateMembership(tripId, userId);
        Activity activity = activityRepository.findById(activityId)
                .filter(item -> item.getTripId().equals(tripId))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Activity not found"));
        if (activity.getPhotoImage() == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Activity photo not found");
        }
        return activity.getPhotoImage();
    }

    @Transactional
    public Activity createActivity(
            Long tripId,
            Long userId,
            CreateActivityRequest request
    ) {
        Trip trip = getTripAndValidateMembership(tripId, userId, true);

        validateActivityDate(
                request.activityDate(),
                trip
        );

        validateNoDuplicateActivity(
                tripId,
                request.activityDate(),
                request.name(),
                request.startTime(),
                null
        );

        Activity activity = new Activity();

        activity.setTripId(tripId);
        activity.setCreatedBy(userId);
        activity.setName(request.name());
        activity.setActivityType(request.activityType());
        activity.setActivityDate(request.activityDate());
        activity.setStartTime(request.startTime());
        activity.setLocationName(request.locationName());
        activity.setLatitude(request.latitude());
        activity.setLongitude(request.longitude());
        activity.setNotes(request.notes());
        if (request.photoBase64() != null) {
            activity.setPhotoImage(request.photoBase64().isEmpty() ? null : ActivityPhotoCodec.decode(request.photoBase64()));
        }

        List<Activity> dayActivities =
                new ArrayList<>(
                        activityRepository
                                .findByTripIdAndActivityDateOrderBySortOrderAsc(
                                        tripId,
                                        request.activityDate()
                                )
                );

        dayActivities.add(activity);

        reorderDayByStartTime(dayActivities);

        activityRepository.saveAll(dayActivities);

        eventPublisher.publishEvent(new TripItineraryChanged(tripId, userId));

        return activity;
    }

    @Transactional
    public Activity updateActivity(
            Long tripId,
            Long activityId,
            Long userId,
            UpdateActivityRequest request
    ) {
        Trip trip = getTripAndValidateMembership(tripId, userId, true);

        Activity activity = activityRepository
                .findById(activityId)
                .orElseThrow(() ->
                        new ResponseStatusException(
                                HttpStatus.NOT_FOUND,
                                "Activity not found"
                        )
                );

        if (!activity.getTripId().equals(tripId)) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Activity not found in this trip"
            );
        }

        if (request.version() == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Activity version is required"
            );
        }

        if (!Objects.equals(activity.getVersion(), request.version())) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Activity has been updated by another user"
            );
        }

        validateActivityDate(
                request.activityDate(),
                trip
        );

        validateNoDuplicateActivity(
                tripId,
                request.activityDate(),
                request.name(),
                request.startTime(),
                activityId
        );

        LocalDate oldDate = activity.getActivityDate();
        LocalTime oldStartTime = activity.getStartTime();

        LocalDate newDate = request.activityDate();
        LocalTime newStartTime = request.startTime();

        boolean dateChanged =
                !Objects.equals(oldDate, newDate);

        boolean startTimeChanged =
                !Objects.equals(oldStartTime, newStartTime);

        activity.setName(request.name());
        activity.setActivityType(request.activityType());
        activity.setActivityDate(newDate);
        activity.setStartTime(newStartTime);
        activity.setLocationName(request.locationName());
        activity.setLatitude(request.latitude());
        activity.setLongitude(request.longitude());
        activity.setNotes(request.notes());
        if (request.photoBase64() != null) {
            activity.setPhotoImage(request.photoBase64().isEmpty() ? null : ActivityPhotoCodec.decode(request.photoBase64()));
        }

        if (dateChanged) {
            List<Activity> oldDayActivities =
                    new ArrayList<>(
                            activityRepository
                                    .findByTripIdAndActivityDateOrderBySortOrderAsc(
                                            tripId,
                                            oldDate
                                    )
                    );

            oldDayActivities.removeIf(
                    item -> item.getId().equals(activityId)
            );

            reassignSortOrder(oldDayActivities);
            activityRepository.saveAll(oldDayActivities);

            List<Activity> newDayActivities =
                    new ArrayList<>(
                            activityRepository
                                    .findByTripIdAndActivityDateOrderBySortOrderAsc(
                                            tripId,
                                            newDate
                                    )
                    );

            newDayActivities.removeIf(
                    item -> item.getId().equals(activityId)
            );

            newDayActivities.add(activity);

            reorderDayByStartTime(newDayActivities);
            activityRepository.saveAll(newDayActivities);

        } else if (startTimeChanged) {
            List<Activity> dayActivities =
                    new ArrayList<>(
                            activityRepository
                                    .findByTripIdAndActivityDateOrderBySortOrderAsc(
                                            tripId,
                                            newDate
                                    )
                    );

            dayActivities.removeIf(
                    item -> item.getId().equals(activityId)
            );

            dayActivities.add(activity);

            reorderDayByStartTime(dayActivities);
            activityRepository.saveAll(dayActivities);
        }

        eventPublisher.publishEvent(new TripItineraryChanged(tripId, userId));
        return activity;
    }

    @Transactional
    public List<Activity> reorderActivities(
            Long tripId,
            Long userId,
            List<Long> orderedActivityIds,
            Map<Long, Long> versions
    ) {
        getTripAndValidateMembership(tripId, userId, true);

        if (orderedActivityIds.size() < 2) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "At least two activities are required for reordering"
            );
        }

        Set<Long> uniqueIds =
                new HashSet<>(orderedActivityIds);

        if (uniqueIds.size() != orderedActivityIds.size()) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Activity IDs must not contain duplicates"
            );
        }

        if (versions == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Activity versions are required for reordering"
            );
        }

        if (!versions.keySet().equals(uniqueIds)
                || versions.values().stream().anyMatch(Objects::isNull)) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Activity versions are required for reordering"
            );
        }

        List<Activity> activities =
                activityRepository.findAllById(
                        orderedActivityIds
                );

        if (activities.size() != orderedActivityIds.size()) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "One or more activities were not found"
            );
        }

        for (Activity activity : activities) {
            if (!activity.getTripId().equals(tripId)) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "All activities must belong to this trip"
                );
            }
            if (!Objects.equals(activity.getVersion(), versions.get(activity.getId()))) {
                throw new ResponseStatusException(
                        HttpStatus.CONFLICT,
                        "Activity has been updated by another user"
                );
            }
        }

        LocalDate activityDate =
                activities.get(0).getActivityDate();

        boolean sameDay =
                activities.stream()
                        .allMatch(activity ->
                                activity.getActivityDate()
                                        .equals(activityDate)
                        );

        if (!sameDay) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Activities can only be reordered within the same day"
            );
        }

        List<Activity> savedDayActivities =
                activityRepository
                        .findByTripIdAndActivityDateOrderBySortOrderAsc(
                                tripId,
                                activityDate
                        );

        Set<Long> savedDayIds =
                new HashSet<>(
                        savedDayActivities
                                .stream()
                                .map(Activity::getId)
                                .toList()
                );

        if (!savedDayIds.equals(uniqueIds)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "The confirmed order must include every activity for the day"
            );
        }

        for (int i = 0; i < orderedActivityIds.size(); i++) {
            Long activityId = orderedActivityIds.get(i);

            Activity activity =
                    activities.stream()
                            .filter(item ->
                                    item.getId().equals(activityId)
                            )
                            .findFirst()
                            .orElseThrow();

            activity.setSortOrder(i);
        }

        activityRepository.saveAllAndFlush(activities);

        eventPublisher.publishEvent(new TripItineraryChanged(tripId, userId));

        return activityRepository
                .findByTripIdAndActivityDateOrderBySortOrderAsc(
                        tripId,
                        activityDate
                );
    }

    @Transactional
    public void deleteActivity(
            Long tripId,
            Long activityId,
            Long userId,
            Long version
    ) {
        getTripAndValidateMembership(tripId, userId, true);

        Activity activity = activityRepository
                .findById(activityId)
                .orElseThrow(() ->
                        new ResponseStatusException(
                                HttpStatus.NOT_FOUND,
                                "Activity not found"
                        )
                );

        if (!activity.getTripId().equals(tripId)) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Activity not found in this trip"
            );
        }

        if (version == null || !Objects.equals(activity.getVersion(), version)) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Activity has been updated by another user"
            );
        }

        LocalDate activityDate =
                activity.getActivityDate();

        List<Activity> remainingActivities =
                new ArrayList<>(
                        activityRepository
                                .findByTripIdAndActivityDateOrderBySortOrderAsc(
                                        tripId,
                                        activityDate
                                )
                );

        remainingActivities.removeIf(
                item -> item.getId().equals(activityId)
        );

        activityRepository.delete(activity);

        reassignSortOrder(remainingActivities);

        activityRepository.saveAll(
                remainingActivities
        );
        eventPublisher.publishEvent(new TripItineraryChanged(tripId, userId));
    }

    public List<Activity> getActivitiesForTrip(
            Long tripId,
            Long userId
    ) {
        getTripAndValidateMembership(tripId, userId);

        return activityRepository
                .findByTripIdOrderByActivityDateAscSortOrderAsc(
                        tripId
                );
    }

    private void reorderDayByStartTime(
            List<Activity> activities
    ) {
        activities.sort((first, second) -> {
            LocalTime firstTime =
                    first.getStartTime();

            LocalTime secondTime =
                    second.getStartTime();

            if (firstTime == null && secondTime == null) {
                return 0;
            }

            if (firstTime == null) {
                return 1;
            }

            if (secondTime == null) {
                return -1;
            }

            return firstTime.compareTo(secondTime);
        });

        reassignSortOrder(activities);
    }

    private void reassignSortOrder(
            List<Activity> activities
    ) {
        for (int i = 0; i < activities.size(); i++) {
            activities.get(i).setSortOrder(i);
        }
    }

    private void validateNoDuplicateActivity(
            Long tripId,
            LocalDate activityDate,
            String activityName,
            LocalTime startTime,
            Long excludedActivityId
    ) {
        List<Activity> existingActivities =
                activityRepository
                        .findByTripIdAndActivityDateOrderBySortOrderAsc(
                                tripId,
                                activityDate
                        );

        List<Activity> candidates = existingActivities.stream()
                .filter(item -> excludedActivityId == null
                        || !Objects.equals(item.getId(), excludedActivityId))
                .toList();

        Activity nameConflict = candidates.stream()
                .filter(item -> item.getName() != null
                        && activityName != null
                        && item.getName().trim().equalsIgnoreCase(activityName.trim()))
                .findFirst().orElse(null);

        if (nameConflict != null) {
            throw new ActivityDuplicateException(
                    "An activity with the same name already exists on this date",
                    nameConflict, "NAME");
        }

        if (startTime == null) {
            return;
        }

        Activity timeConflict = candidates.stream()
                .filter(item -> startTime.equals(item.getStartTime()))
                .findFirst().orElse(null);

        if (timeConflict != null) {
            throw new ActivityDuplicateException(
                    "Another activity already uses this start time on this date",
                    timeConflict, "START_TIME");
        }
    }

    private void validateActivityDate(
            LocalDate activityDate,
            Trip trip
    ) {
        if (activityDate.isBefore(trip.getStartDate())
                || activityDate.isAfter(trip.getEndDate())) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Activity date must be within the trip period"
            );
        }
    }

    private Trip getTripAndValidateMembership(Long tripId, Long userId) {
        return getTripAndValidateMembership(tripId, userId, false);
    }

    private Trip getTripAndValidateMembership(Long tripId, Long userId, boolean forUpdate) {
        Trip trip = (forUpdate ? tripRepository.findByIdForUpdate(tripId) : tripRepository.findById(tripId))
                .orElseThrow(() ->
                        new ResponseStatusException(
                                HttpStatus.NOT_FOUND,
                                "Trip not found"
                        )
                );

        boolean isMember =
                tripMemberRepository
                        .existsByTripIdAndUserId(
                                tripId,
                                userId
                        );

        if (!isMember) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "User is not a member of this trip"
            );
        }

        return trip;
    }
}

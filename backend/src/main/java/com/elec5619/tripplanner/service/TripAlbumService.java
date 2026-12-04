package com.elec5619.tripplanner.service;

import com.elec5619.tripplanner.dto.AlbumImageResponse;
import com.elec5619.tripplanner.exception.TripAccessDeniedException;
import com.elec5619.tripplanner.exception.TripNotFoundException;
import com.elec5619.tripplanner.model.TripAlbumImage;
import com.elec5619.tripplanner.repository.TripAlbumImageRepository;
import com.elec5619.tripplanner.repository.TripMemberRepository;
import com.elec5619.tripplanner.repository.TripRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import java.util.List;

@Service
public class TripAlbumService {
    private final TripAlbumImageRepository images;
    private final TripMemberRepository memberships;
    private final TripRepository trips;
    private final TripService tripService;

    public TripAlbumService(TripAlbumImageRepository images, TripMemberRepository memberships,
                            TripRepository trips, TripService tripService) {
        this.images = images;
        this.memberships = memberships;
        this.trips = trips;
        this.tripService = tripService;
    }

    private void requireMembership(Long tripId, Long userId) {
        if (!trips.existsById(tripId)) throw new TripNotFoundException("Trip not found");
        if (!memberships.existsByTripIdAndUserId(tripId, userId))
            throw new TripAccessDeniedException("You do not have access to this trip");
    }

    @Transactional(readOnly = true)
    public List<AlbumImageResponse> list(Long tripId, Long userId) {
        requireMembership(tripId, userId);
        return images.findSummariesByTripId(tripId).stream()
                .map(a -> new AlbumImageResponse(a.getId(), a.getUploadedBy(), a.getCreatedAt(),
                        a.getUploadedBy().equals(userId), a.getCaption(), a.getPhotoDate()))
                .toList();
    }

    @Transactional
    public AlbumImageResponse upload(Long tripId, Long userId, MultipartFile file) {
        return upload(tripId, userId, file, null, null);
    }

    @Transactional
    public AlbumImageResponse upload(Long tripId, Long userId, MultipartFile file,
                                      String caption, java.time.LocalDate photoDate) {
        // Hold the same trip lock as deletion until the new image is committed.
        var trip = trips.findByIdForUpdate(tripId)
                .orElseThrow(() -> new TripNotFoundException("Trip not found"));
        requireMembership(tripId, userId);
        String title = caption == null ? null : caption.strip();
        if (title != null && title.length() > 150)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Photo title must not exceed 150 characters");
        if (photoDate != null) {
            if (photoDate.isBefore(trip.getStartDate()) || photoDate.isAfter(trip.getEndDate()))
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Photo date must be within the trip dates");
        }
        byte[] processed = tripService.processAlbumImage(file);
        TripAlbumImage image = new TripAlbumImage();
        image.setCaption(title == null || title.isBlank() ? null : title);
        image.setPhotoDate(photoDate);
        image.setTripId(tripId);
        image.setUploadedBy(userId);
        image.setImageData(processed);
        image.setContentType("image/jpeg");
        TripAlbumImage saved = images.save(image);
        return new AlbumImageResponse(saved.getId(), userId, saved.getCreatedAt(), true, saved.getCaption(), saved.getPhotoDate());
    }

    @Transactional(readOnly = true)
    public TripService.CoverData getImage(Long tripId, Long imageId, Long userId) {
        requireMembership(tripId, userId);
        TripAlbumImage image = findForTrip(tripId, imageId);
        return new TripService.CoverData(image.getImageData(), image.getContentType());
    }

    @Transactional
    public void delete(Long tripId, Long imageId, Long userId) {
        trips.findByIdForUpdate(tripId)
                .orElseThrow(() -> new TripNotFoundException("Trip not found"));
        requireMembership(tripId, userId);
        TripAlbumImage image = findForTrip(tripId, imageId);
        if (!image.getUploadedBy().equals(userId))
            throw new TripAccessDeniedException("Only the photo contributor can delete it");
        images.delete(image);
    }

    private TripAlbumImage findForTrip(Long tripId, Long imageId) {
        TripAlbumImage image = images.findById(imageId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Photo not found"));
        if (!image.getTripId().equals(tripId))
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Photo not found");
        return image;
    }
}

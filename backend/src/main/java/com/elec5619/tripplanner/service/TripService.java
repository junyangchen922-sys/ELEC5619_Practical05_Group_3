package com.elec5619.tripplanner.service;

import com.elec5619.tripplanner.destination.DestinationIdentityService;
import com.elec5619.tripplanner.dto.CreateTripRequest;
import com.elec5619.tripplanner.dto.TripResponse;
import com.elec5619.tripplanner.dto.UpdateTripThemeRequest;
import com.elec5619.tripplanner.exception.InvalidTripException;
import com.elec5619.tripplanner.exception.TripAccessDeniedException;
import com.elec5619.tripplanner.exception.TripNotFoundException;
import com.elec5619.tripplanner.model.Trip;
import com.elec5619.tripplanner.model.TripCoverImage;
import com.elec5619.tripplanner.repository.TripCoverImageRepository;
import com.elec5619.tripplanner.model.TripMember;
import com.elec5619.tripplanner.repository.TripMemberRepository;
import com.elec5619.tripplanner.repository.TripRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.math.BigDecimal;
import java.util.Map;
import java.util.LinkedHashMap;
import com.elec5619.tripplanner.model.BudgetAllocation;
import com.elec5619.tripplanner.model.ExpenseCategory;
import com.elec5619.tripplanner.repository.BudgetAllocationRepository;
import java.util.Comparator;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.multipart.MultipartFile;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Iterator;

@Service
public class TripService {

    private final DestinationIdentityService destinationIdentities;

    private final BudgetAllocationRepository budgetAllocationRepository;
    private final TripRepository tripRepository;
    private final TripMemberRepository tripMemberRepository;
    private final TripCoverImageRepository tripCoverImageRepository;

    public TripService(
            TripRepository tripRepository,
            TripMemberRepository tripMemberRepository,
            BudgetAllocationRepository budgetAllocationRepository,
            TripCoverImageRepository tripCoverImageRepository,
            DestinationIdentityService destinationIdentities) {
        this.destinationIdentities = destinationIdentities;
        this.tripCoverImageRepository = tripCoverImageRepository;
        this.budgetAllocationRepository = budgetAllocationRepository;

        this.tripRepository = tripRepository;
        this.tripMemberRepository = tripMemberRepository;
    }

    @Transactional
    public TripResponse createTrip(
            CreateTripRequest request,
            Long authenticatedUserId) {

        if (request.getEndDate().isBefore(request.getStartDate())) {
            throw new InvalidTripException(
                    "End date must not be before start date");
        }

        Map<String, BigDecimal> allocations = validateAllocations(request);

        LocalDateTime now = LocalDateTime.now();

        Trip trip = new Trip();
        trip.setCreatedBy(authenticatedUserId);
        trip.setName(request.getName().trim());
        trip.setDestination(request.getDestination().trim());
        if(request.getDestinationLocation()!=null) {
            var location=destinationIdentities.verify(request.getDestinationLocation());
            trip.setDestinationLocation(location);
            trip.setDestination(location.label());
        }
        trip.setStartDate(request.getStartDate());
        trip.setEndDate(request.getEndDate());
        trip.setGroupSize(request.getGroupSize());
        trip.setGroupBudget(request.getGroupBudget());
        trip.setInterests(request.getInterests());
        trip.setCreatedAt(now);
        trip.setUpdatedAt(now);

        Trip savedTrip = tripRepository.save(trip);

        TripMember ownerMembership = new TripMember();
        ownerMembership.setTripId(savedTrip.getId());
        ownerMembership.setUserId(authenticatedUserId);
        ownerMembership.setPersonalBudget(request.getPersonalBudget());
        ownerMembership.setJoinedAt(now);

        tripMemberRepository.save(ownerMembership);

        budgetAllocationRepository.saveAll(allocations.entrySet().stream()
                .map(entry -> new BudgetAllocation(savedTrip.getId(), entry.getKey(), entry.getValue()))
                .toList());
        TripResponse response = TripResponse.from(savedTrip, authenticatedUserId);
        response.setMemberCount(1);
        response.setBudgetAllocations(allocations);
        return response;
    }

    @Transactional(readOnly = true)
    public List<TripResponse> getTripsForUser(Long authenticatedUserId) {

        List<Long> tripIds = tripMemberRepository
                .findByUserId(authenticatedUserId)
                .stream()
                .map(TripMember::getTripId)
                .toList();

        Map<Long, Map<String, BigDecimal>> allocationsByTrip = new java.util.HashMap<>();
        Map<Long, Long> memberCounts = new java.util.HashMap<>();
        if (!tripIds.isEmpty()) {
            for (var count : tripMemberRepository.countMembersByTripIds(tripIds)) {
                memberCounts.put(count.getTripId(), count.getMemberCount());
            }
            for (BudgetAllocation allocation : budgetAllocationRepository.findByTripIdIn(tripIds)) {
                allocationsByTrip.computeIfAbsent(allocation.getTripId(), id -> new LinkedHashMap<>())
                        .put(allocation.getCategory(), allocation.getAllocatedAmount());
            }
        }
        java.util.Set<Long> idsWithCovers = tripCoverImageRepository.findExistingTripIds(tripIds).stream().collect(java.util.stream.Collectors.toSet());
        return tripRepository
                .findAllById(tripIds)
                .stream()
                .sorted(
                        Comparator
                                .comparing(Trip::getStartDate)
                                .thenComparing(Trip::getId)
                )
                .map(trip -> {
                    TripResponse response = TripResponse.from(trip, authenticatedUserId);
                    response.setMemberCount(memberCounts.getOrDefault(trip.getId(), 0L));
                    response.setHasCoverImage(idsWithCovers.contains(trip.getId()));
                    response.setBudgetAllocations(allocationsByTrip.getOrDefault(trip.getId(), Map.of()));
                    return response;
                })
                .toList();
    }

    @Transactional(readOnly = true)
    public TripResponse getTripForUser(
            Long tripId,
            Long authenticatedUserId) {

        Trip trip = tripRepository.findById(tripId)
                .orElseThrow(() ->
                        new TripNotFoundException("Trip not found"));

        boolean isMember =
                tripMemberRepository.existsByTripIdAndUserId(
                        tripId,
                        authenticatedUserId
                );

        if (!isMember) {
            throw new TripAccessDeniedException(
                    "You do not have access to this trip");
        }

        TripResponse response = TripResponse.from(trip, authenticatedUserId);
        response.setMemberCount(tripMemberRepository.countByTripId(tripId));
        response.setHasCoverImage(tripCoverImageRepository.existsById(tripId));
        Map<String, BigDecimal> allocations = new LinkedHashMap<>();
        for (BudgetAllocation allocation : budgetAllocationRepository.findByTripId(tripId)) {
            allocations.put(allocation.getCategory(), allocation.getAllocatedAmount());
        }
        response.setBudgetAllocations(allocations);
        return response;
    }
    private static final int MAX_COVER_BYTES = 2 * 1024 * 1024;
    private static final int MAX_COVER_SIDE = 1200;
    private static final long MAX_SOURCE_PIXELS = 25_000_000L;

    public record CoverData(byte[] bytes, String contentType) {}

    @Transactional
    public TripResponse updateCover(Long tripId, Long userId, MultipartFile file) {
        Trip trip = tripRepository.findByIdForUpdate(tripId)
                .orElseThrow(() -> new TripNotFoundException("Trip not found"));
        if (!trip.getCreatedBy().equals(userId)) {
            throw new TripAccessDeniedException("Only the trip owner can change its cover image");
        }
        if (file == null || file.isEmpty() || file.getSize() > MAX_COVER_BYTES) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Cover image must be nonempty and no larger than 2 MB");
        }
        byte[] processed = processCover(file);
        TripCoverImage cover = tripCoverImageRepository.findById(tripId).orElseGet(TripCoverImage::new);
        cover.setTripId(tripId);
        cover.setImageData(processed);
        cover.setContentType("image/jpeg");
        tripCoverImageRepository.save(cover);
        applyCoverTheme(trip, processed, null, null);
        return getTripForUser(tripId, userId);
    }

    @Transactional(readOnly = true)
    public CoverData getCover(Long tripId, Long userId) {
        if (!tripRepository.existsById(tripId)) {
            throw new TripNotFoundException("Trip not found");
        }
        if (!tripMemberRepository.existsByTripIdAndUserId(tripId, userId)) {
            throw new TripAccessDeniedException("You do not have access to this trip");
        }
        TripCoverImage cover = tripCoverImageRepository.findById(tripId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Trip cover not set"));
        return new CoverData(cover.getImageData(), cover.getContentType());
    }

    @Transactional
    public TripResponse updateTheme(Long tripId, Long userId, UpdateTripThemeRequest request) {
        Trip trip = tripRepository.findByIdForUpdate(tripId)
                .orElseThrow(() -> new TripNotFoundException("Trip not found"));
        if (!trip.getCreatedBy().equals(userId)) {
            throw new TripAccessDeniedException("Only the trip owner can change its colours");
        }
        if (!java.util.Objects.equals(request.expectedCoverRevision(), trip.getCoverRevision())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "The cover or colours changed while you were editing. Reload the trip and try again.");
        }
        if ("manual".equals(request.mode())) {
            CoverPalette palette;
            try {
                palette = CoverPalette.fromBackground(request.background());
            } catch (IllegalArgumentException ex) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage());
            }
            setPalette(trip, palette);
            saveThemeRevision(trip, true);
        } else if ("automatic".equals(request.mode())) {
            TripCoverImage cover = tripCoverImageRepository.findById(tripId)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT,
                            "Add a cover photo before using automatic colours."));
            setPalette(trip, CoverPalette.from(cover.getImageData()));
            saveThemeRevision(trip, false);
        } else {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose manual or automatic colours");
        }
        return getTripForUser(tripId, userId);
    }

    @Transactional
    public TripResponse ensureCoverTheme(Long tripId,Long userId) {
        Trip trip=tripRepository.findByIdForUpdate(tripId).orElseThrow(() -> new TripNotFoundException("Trip not found"));
        if(!tripMemberRepository.existsByTripIdAndUserId(tripId,userId)) throw new TripAccessDeniedException("You do not have access to this trip");
        var cover=tripCoverImageRepository.findById(tripId).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,"Cover not found"));
        if (!hasCompletePalette(trip) || (!hasManualTheme(trip)
                && (trip.getCoverRevision() == null || !trip.getCoverRevision().startsWith("v" + CoverPalette.VERSION + "-")))) {
            // A saved manual choice survives repair and palette-algorithm upgrades.
            // Automatic colours are upgraded from the existing photograph once.
            applyCoverTheme(trip, cover.getImageData(), trip.getCoverCreditUrl(), trip.getCoverCredit());
        }
        return getTripForUser(tripId,userId);
    }

    @Transactional
    public TripResponse saveGeneratedCover(Long tripId, Long userId, DestinationCoverSnapshot expected,
            byte[] bytes, String creditUrl, String credit) {
        Trip trip=tripRepository.findByIdForUpdate(tripId)
            .orElseThrow(() -> new TripNotFoundException("Trip not found"));
        if (!tripMemberRepository.existsByTripIdAndUserId(tripId,userId)) throw new TripAccessDeniedException("You do not have access to this trip");
        // A concurrent upload or retry always wins over an in-flight download.
        if (tripCoverImageRepository.existsById(tripId)) return ensureCoverTheme(tripId,userId);
        if (!expected.matches(trip)) throw new ResponseStatusException(HttpStatus.CONFLICT,
            "The destination or cover settings changed while preparing the cover. Please retry.");
        byte[] processed=processCoverBytes(bytes);
        TripCoverImage cover=new TripCoverImage();
        cover.setTripId(tripId); cover.setImageData(processed); cover.setContentType("image/jpeg");
        tripCoverImageRepository.save(cover);
        applyCoverTheme(trip,processed,creditUrl,credit);
        return getTripForUser(tripId,userId);
    }

    private void applyCoverTheme(Trip trip, byte[] image, String url, String credit) {
        boolean manual = hasManualTheme(trip);
        if (!manual) {
            setPalette(trip, CoverPalette.from(image));
        } else if (!hasCompletePalette(trip)) {
            setPalette(trip, CoverPalette.fromBackground(trip.getCoverBackground()));
        }
        trip.setCoverCreditUrl(url);
        trip.setCoverCredit(credit);
        saveThemeRevision(trip, manual);
    }

    private boolean hasManualTheme(Trip trip) {
        return trip.getCoverRevision() != null && trip.getCoverRevision().startsWith("m2-");
    }

    private boolean hasCompletePalette(Trip trip) {
        return trip.getCoverBackground() != null && trip.getCoverDeep() != null
                && trip.getCoverSoft() != null && trip.getCoverAccent() != null && trip.getCoverDominant() != null;
    }

    private void setPalette(Trip trip, CoverPalette palette) {
        trip.setCoverDominant(palette.dominant());
        trip.setCoverBackground(palette.bg());
        trip.setCoverDeep(palette.deep());
        trip.setCoverSoft(palette.soft());
        trip.setCoverAccent(palette.accent());
    }

    private void saveThemeRevision(Trip trip, boolean manual) {
        // Both m2-/v2- revisions fit the existing varchar(36) column.
        String prefix = manual ? "m2-" : "v" + CoverPalette.VERSION + "-";
        trip.setCoverRevision(prefix + java.util.UUID.randomUUID().toString().replace("-", ""));
        trip.setUpdatedAt(LocalDateTime.now());
        tripRepository.save(trip);
    }

    public byte[] processAlbumImage(MultipartFile file) {
        if (file == null || file.isEmpty() || file.getSize() > MAX_COVER_BYTES) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Album image must be nonempty and no larger than 2 MB");
        }
        return processCover(file);
    }

    private byte[] processCover(MultipartFile file) {
        try { return processCoverBytes(file.getBytes()); }
        catch (IOException ex) { throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid image file", ex); }
    }

    private byte[] processCoverBytes(byte[] original) {
        try {
            if (original.length > MAX_COVER_BYTES) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Cover image must be no larger than 2 MB");
            }
            try (ImageInputStream input = ImageIO.createImageInputStream(new ByteArrayInputStream(original))) {
                Iterator<ImageReader> readers = ImageIO.getImageReaders(input);
                if (!readers.hasNext()) {
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Upload a JPEG or PNG image");
                }
                ImageReader reader = readers.next();
                try {
                    String format = reader.getFormatName();
                    if (!format.equalsIgnoreCase("jpeg") && !format.equalsIgnoreCase("jpg")
                            && !format.equalsIgnoreCase("png")) {
                        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Upload a JPEG or PNG image");
                    }
                    reader.setInput(input);
                    int width = reader.getWidth(0);
                    int height = reader.getHeight(0);
                    if (width <= 0 || height <= 0 || (long) width * height > MAX_SOURCE_PIXELS) {
                        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Image dimensions are too large");
                    }
                    BufferedImage source = reader.read(0);
                    double scale = Math.min(1.0, (double) MAX_COVER_SIDE / Math.max(width, height));
                    int targetW = Math.max(1, (int) Math.round(width * scale));
                    int targetH = Math.max(1, (int) Math.round(height * scale));
                    BufferedImage resized = new BufferedImage(targetW, targetH, BufferedImage.TYPE_INT_RGB);
                    Graphics2D graphics = resized.createGraphics();
                    try {
                        graphics.setColor(java.awt.Color.WHITE);
                        graphics.fillRect(0, 0, targetW, targetH);
                        graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                                RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                        graphics.drawImage(source, 0, 0, targetW, targetH, null);
                    } finally {
                        graphics.dispose();
                    }
                    ByteArrayOutputStream output = new ByteArrayOutputStream();
                    if (!ImageIO.write(resized, "jpeg", output) || output.size() > MAX_COVER_BYTES) {
                        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Processed image exceeds the 2 MB limit");
                    }
                    return output.toByteArray();
                } finally {
                    reader.dispose();
                }
            }
        } catch (IOException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid image file", exception);
        }
    }

    private Map<String, BigDecimal> validateAllocations(CreateTripRequest request) {
        Map<String, BigDecimal> values = request.getBudgetAllocations();
        if (values == null || values.isEmpty()) return Map.of();
        if (request.getGroupBudget() == null) {
            throw new InvalidTripException("Set a group budget before allocating categories");
        }
        BigDecimal total = BigDecimal.ZERO;
        for (var entry : values.entrySet()) {
            if (ExpenseCategory.fromLabel(entry.getKey()).isEmpty()) {
                throw new InvalidTripException("Unknown budget category: " + entry.getKey());
            }
            BigDecimal amount = entry.getValue();
            if (amount == null || amount.signum() < 0 || amount.stripTrailingZeros().scale() > 2
                    || amount.compareTo(new BigDecimal("9999999999.99")) > 0) {
                throw new InvalidTripException("Category amounts must be non-negative, at most 9999999999.99, and use at most 2 decimal places");
            }
            total = total.add(amount);
        }
        if (total.compareTo(request.getGroupBudget()) > 0) {
            throw new InvalidTripException("Category allocations must not exceed the group budget");
        }
        return new LinkedHashMap<>(values);
    }
}

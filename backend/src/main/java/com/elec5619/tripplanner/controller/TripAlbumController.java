package com.elec5619.tripplanner.controller;

import com.elec5619.tripplanner.dto.AlbumImageResponse;
import com.elec5619.tripplanner.dto.ApiResponse;
import com.elec5619.tripplanner.service.TripAlbumService;
import com.elec5619.tripplanner.service.TripService;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import java.util.List;

import static com.elec5619.tripplanner.controller.AuthenticationUtils.getAuthenticatedUserId;

@RestController
@RequestMapping("/api/trips/{tripId}/album")
public class TripAlbumController {
    private final TripAlbumService album;

    public TripAlbumController(TripAlbumService album) { this.album = album; }

    @GetMapping
    public ApiResponse<List<AlbumImageResponse>> list(@PathVariable Long tripId,
                                                       Authentication auth) {
        return ApiResponse.success("Album retrieved", album.list(tripId, getAuthenticatedUserId(auth)));
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ApiResponse<AlbumImageResponse>> upload(
            @PathVariable Long tripId, @RequestParam("file") MultipartFile file,
            @RequestParam(required = false) String caption,
            @RequestParam(required = false)
            @org.springframework.format.annotation.DateTimeFormat(iso = org.springframework.format.annotation.DateTimeFormat.ISO.DATE)
            java.time.LocalDate photoDate,
            Authentication auth) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success("Photo added",
                album.upload(tripId, getAuthenticatedUserId(auth), file, caption, photoDate)));
    }

    @GetMapping("/{imageId}")
    public ResponseEntity<byte[]> image(@PathVariable Long tripId, @PathVariable Long imageId,
                                         Authentication auth) {
        TripService.CoverData data = album.getImage(tripId, imageId, getAuthenticatedUserId(auth));
        return ResponseEntity.ok().contentType(MediaType.parseMediaType(data.contentType()))
                .header(HttpHeaders.CACHE_CONTROL, "private, no-store")
                .body(data.bytes());
    }

    @DeleteMapping("/{imageId}")
    public ResponseEntity<Void> delete(@PathVariable Long tripId, @PathVariable Long imageId,
                                       Authentication auth) {
        album.delete(tripId, imageId, getAuthenticatedUserId(auth));
        return ResponseEntity.noContent().build();
    }
}

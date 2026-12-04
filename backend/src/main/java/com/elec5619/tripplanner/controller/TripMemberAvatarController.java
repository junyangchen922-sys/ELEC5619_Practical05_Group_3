package com.elec5619.tripplanner.controller;

import com.elec5619.tripplanner.service.TripMemberAvatarService;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import static com.elec5619.tripplanner.controller.AuthenticationUtils.getAuthenticatedUserId;

@RestController
@RequestMapping("/api/trips/{tripId}/members")
public class TripMemberAvatarController {
    private final TripMemberAvatarService service;

    public TripMemberAvatarController(TripMemberAvatarService service) {
        this.service = service;
    }

    @GetMapping("/{memberId}/avatar")
    public ResponseEntity<byte[]> avatar(@PathVariable Long tripId, @PathVariable Long memberId,
            Authentication authentication) {
        byte[] image = service.avatar(tripId, memberId, getAuthenticatedUserId(authentication));
        return ResponseEntity.ok().contentType(MediaType.IMAGE_JPEG).cacheControl(CacheControl.noStore())
                .header("X-Content-Type-Options", "nosniff").body(image);
    }
}

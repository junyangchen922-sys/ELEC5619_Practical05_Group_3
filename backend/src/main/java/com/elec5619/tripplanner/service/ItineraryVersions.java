package com.elec5619.tripplanner.service;

import com.elec5619.tripplanner.model.Activity;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;

/**
 * A short marker for the state of a trip's itinerary.
 *
 * Extracted from DraftItineraryService when UC-R1 needed the same marker to
 * tell a member that the itinerary has moved on since a review was produced.
 * Kept in one place deliberately: two implementations that drifted would let a
 * stale draft pass the conflict check FR-D10 exists to fail.
 *
 * Note that an itinerary with nothing in it produces the same marker in every
 * trip — the digest of an empty set — so the marker identifies a state, not a
 * trip, and callers that need to know which trip something belongs to must
 * carry the trip id as well.
 *
 * "One place" means one place on this side. The review panel computes a marker
 * of its own from the activities it already holds and never compares it to
 * this one, which is not the duplication this warns about: the two are not
 * meant to agree, and a value that only ever compares against itself does not
 * need a second implementation to be correct. The rule here is that nothing
 * may produce a <em>second</em> value claiming to be this one — which is why
 * {@code review/reviewReport.js} says, where it computes its marker, that it
 * is deliberately not this.
 */
public final class ItineraryVersions {

    private ItineraryVersions() {
    }

    public static String of(List<Activity> activities) {
        String state = activities.stream()
                .map(activity -> activity.getId() + ":" + activity.getVersion())
                .sorted()
                .reduce("", (left, right) -> left + right + ",");
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(state.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest, 0, 12);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is required but unavailable", ex);
        }
    }
}

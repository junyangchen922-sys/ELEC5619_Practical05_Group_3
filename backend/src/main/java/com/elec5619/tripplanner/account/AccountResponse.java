package com.elec5619.tripplanner.account;

import com.elec5619.tripplanner.model.User;
import java.util.List;

/**
 * Account profile. currency is always AUD: the application currency, not a
 * stored or editable per-account preference. Kept for response compatibility.
 */
public record AccountResponse(Long id, String email, String displayName, String departureCity,
                              List<String> interests, String currency, boolean hasAvatar) {
    public static AccountResponse from(User user) {
        return new AccountResponse(user.getId(), user.getEmail(), user.getDisplayName(),
                user.getDepartureCity(), user.getTravelInterests() == null || user.getTravelInterests().isBlank()
                ? List.of() : List.of(user.getTravelInterests().split(",")), "AUD", user.isHasAvatar());
    }
}

package com.elec5619.tripplanner.account;

import com.elec5619.tripplanner.model.User;
import com.elec5619.tripplanner.repository.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class AccountService {
    private final UserRepository users;
    private final UserAvatarRepository avatars;
    private final PasswordEncoder passwords;
    public AccountService(UserRepository users, UserAvatarRepository avatars, PasswordEncoder passwords) {
        this.users = users; this.avatars = avatars; this.passwords = passwords;
    }
    private User lock(Long id) {
        return users.findByIdForUpdate(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required"));
    }
    @Transactional(readOnly = true)
    public AccountResponse get(Long id) {
        return AccountResponse.from(users.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required")));
    }
    @Transactional
    public AccountResponse update(Long id, UpdateAccountRequest request) {
        User user = lock(id);
        user.setDisplayName(request.displayName());
        user.setDepartureCity(request.departureCity());
        user.setTravelInterests(String.join(",", request.interests().stream().distinct().toList()));
        return AccountResponse.from(user);
    }
    @Transactional
    public void changePassword(Long id, ChangePasswordRequest request) {
        User user = lock(id);
        if (!passwords.matches(request.currentPassword(), user.getPasswordHash())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Current password is incorrect.");
        }
        if (!request.newPassword().equals(request.confirmPassword())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "New passwords do not match.");
        }
        if (passwords.matches(request.newPassword(), user.getPasswordHash())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose a password different from your current password.");
        }
        user.setPasswordHash(passwords.encode(request.newPassword()));
        user.incrementAuthVersion();
    }
    @Transactional
    public void saveAvatar(Long id, byte[] image) {
        if (image == null || image.length == 0 || image.length > 2 * 1024 * 1024) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose a JPEG or PNG up to 2 MB.");
        }
        byte[] cleaned = AvatarCodec.decodeBytes(image);
        User user = lock(id);
        avatars.save(new UserAvatar(id, cleaned));
        user.setHasAvatar(true);
        user.touchProfile();
    }
    @Transactional(readOnly = true)
    public byte[] avatar(Long id) {
        return avatars.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "No profile photo set.")).getImageData();
    }
    @Transactional
    public void removeAvatar(Long id) {
        User user = lock(id);
        avatars.deleteById(id);
        user.setHasAvatar(false);
        user.touchProfile();
    }
}

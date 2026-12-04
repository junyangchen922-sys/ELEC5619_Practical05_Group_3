package com.elec5619.tripplanner.service;

import com.elec5619.tripplanner.dto.RegisterRequest;
import com.elec5619.tripplanner.dto.UserResponse;
import com.elec5619.tripplanner.model.User;
import com.elec5619.tripplanner.repository.UserRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import com.elec5619.tripplanner.exception.DuplicateEmailException;
import com.elec5619.tripplanner.dto.AuthResponse;
import com.elec5619.tripplanner.dto.LoginRequest;
import com.elec5619.tripplanner.exception.InvalidCredentialsException;

@Service
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    public AuthService(UserRepository userRepository,
                       PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
    }

    public UserResponse register(RegisterRequest request) {

        if (!userRepository.findByCanonicalEmail(request.getEmail()).isEmpty()) {
            throw new DuplicateEmailException("email: already registered");
        }

        String passwordHash = passwordEncoder.encode(request.getPassword());

        User user = new User(
                request.getEmail(),
                passwordHash,
                request.getDisplayName()
        );

        User savedUser;
        try {
            savedUser = userRepository.saveAndFlush(user);
        } catch (org.springframework.dao.DataIntegrityViolationException ex) {
            // Do not query again after a failed flush: its transaction may be rollback-only.
            throw new DuplicateEmailException("email: already registered");
        }

        return UserResponse.from(savedUser);
    }
    public AuthResponse login(LoginRequest request) {

        java.util.List<User> matches = userRepository.findByCanonicalEmail(request.getEmail());
        // Legacy case variants must not silently choose one of several accounts.
        if (matches.size() != 1) {
            throw new InvalidCredentialsException("Invalid email or password");
        }
        User user = matches.get(0);

        if (!passwordEncoder.matches(
                request.getPassword(),
                user.getPasswordHash())) {

            throw new InvalidCredentialsException(
                    "Invalid email or password");
        }

        return AuthResponse.from(user);
    }

    public AuthResponse currentUser(Long userId) {
        return userRepository.findById(userId).map(AuthResponse::from)
                .orElseThrow(() -> new org.springframework.web.server.ResponseStatusException(
                        org.springframework.http.HttpStatus.UNAUTHORIZED, "Authentication required"));
    }
}

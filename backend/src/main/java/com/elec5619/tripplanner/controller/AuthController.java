package com.elec5619.tripplanner.controller;

import com.elec5619.tripplanner.dto.ApiResponse;
import com.elec5619.tripplanner.dto.RegisterRequest;
import com.elec5619.tripplanner.dto.UserResponse;
import com.elec5619.tripplanner.service.AuthService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import com.elec5619.tripplanner.dto.AuthResponse;
import com.elec5619.tripplanner.dto.LoginRequest;
import jakarta.servlet.http.HttpSession;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import static com.elec5619.tripplanner.controller.AuthenticationUtils.getAuthenticatedUserId;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;

    private final CsrfTokenRepository csrfTokenRepository;

    public AuthController(AuthService authService,
            CsrfTokenRepository csrfTokenRepository) {
        this.csrfTokenRepository = csrfTokenRepository;
        this.authService = authService;
    }

    @PostMapping("/register")
    public ResponseEntity<ApiResponse<UserResponse>> register(
            @Valid @RequestBody RegisterRequest request) {

        UserResponse user = authService.register(request);

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(ApiResponse.success(
                        "User registered successfully",
                        user
                ));
    }

    @PostMapping("/login")
    public ResponseEntity<ApiResponse<AuthResponse>> login(
            @Valid @RequestBody LoginRequest request,
            HttpServletRequest servletRequest,
            HttpServletResponse servletResponse) {

        AuthResponse user = authService.login(request);

        HttpSession session = servletRequest.getSession();
        servletRequest.changeSessionId();
        session.setAttribute("authenticatedUserId", user.getId());
        session.setAttribute("authVersion", user.getAuthVersion());
        csrfTokenRepository.saveToken(null, servletRequest, servletResponse);

        return ResponseEntity.ok(
                ApiResponse.success(
                        "Login successful",
                        user
                )
        );
    }

    @GetMapping("/me")
    public ResponseEntity<ApiResponse<AuthResponse>> currentUser(Authentication authentication) {
        return ResponseEntity.ok().header("Cache-Control", "no-store")
                .body(ApiResponse.success("Current user",
                        authService.currentUser(getAuthenticatedUserId(authentication))));
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session != null) session.invalidate();
        SecurityContextHolder.clearContext();
        return ResponseEntity.noContent().header("Cache-Control", "no-store").build();
    }
}

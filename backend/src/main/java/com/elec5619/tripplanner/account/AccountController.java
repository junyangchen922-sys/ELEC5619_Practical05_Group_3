package com.elec5619.tripplanner.account;

import com.elec5619.tripplanner.dto.ApiResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.*;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import static com.elec5619.tripplanner.controller.AuthenticationUtils.getAuthenticatedUserId;

@RestController
@RequestMapping("/api/account")
public class AccountController {
    private final AccountService service;
    public AccountController(AccountService service) { this.service = service; }
    @GetMapping
    public ResponseEntity<ApiResponse<AccountResponse>> get(Authentication auth) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ApiResponse.success("Account", service.get(getAuthenticatedUserId(auth))));
    }
    @PutMapping
    public ResponseEntity<ApiResponse<AccountResponse>> update(Authentication auth, @Valid @RequestBody UpdateAccountRequest request) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ApiResponse.success("Account updated", service.update(getAuthenticatedUserId(auth), request)));
    }
    @PostMapping("/password")
    public ResponseEntity<Void> password(Authentication auth, @Valid @RequestBody ChangePasswordRequest body, HttpServletRequest request) {
        service.changePassword(getAuthenticatedUserId(auth), body);
        var session = request.getSession(false);
        if (session != null) session.invalidate();
        SecurityContextHolder.clearContext();
        return ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build();
    }
    @PostMapping(value = "/avatar", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<Void> upload(Authentication auth, @RequestParam("file") MultipartFile file) throws java.io.IOException {
        service.saveAvatar(getAuthenticatedUserId(auth), file.getBytes());
        return ResponseEntity.noContent().build();
    }
    @GetMapping("/avatar")
    public ResponseEntity<byte[]> avatar(Authentication auth) {
        return ResponseEntity.ok().contentType(MediaType.IMAGE_JPEG).cacheControl(CacheControl.noStore())
                .header("X-Content-Type-Options", "nosniff").body(service.avatar(getAuthenticatedUserId(auth)));
    }
    @DeleteMapping("/avatar")
    public ResponseEntity<Void> remove(Authentication auth) {
        service.removeAvatar(getAuthenticatedUserId(auth));
        return ResponseEntity.noContent().build();
    }
}

package com.elec5619.tripplanner.account;

import com.elec5619.tripplanner.model.User;
import com.elec5619.tripplanner.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class AccountControllerIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired UserRepository users;
    @Autowired PasswordEncoder passwords;
    User user;
    @BeforeEach void setUp() {
        user = users.saveAndFlush(new User(UUID.randomUUID() + "@example.com", passwords.encode("Password123"), "Original"));
    }
    MockHttpSession session(User owner) {
        MockHttpSession result = new MockHttpSession();
        result.setAttribute("authenticatedUserId", owner.getId());
        result.setAttribute("authVersion", owner.getAuthVersion());
        return result;
    }
    @Test void authenticationAndCsrfAreRequired() throws Exception {
        mvc.perform(get("/api/account")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/account/avatar")).andExpect(status().isUnauthorized());
        mvc.perform(put("/api/account").session(session(user)).contentType(MediaType.APPLICATION_JSON)
            .content("{\"displayName\":\"New\",\"interests\":[]}"))
            .andExpect(status().isForbidden());
        mvc.perform(post("/api/account/password").session(session(user)).contentType(MediaType.APPLICATION_JSON)
            .content("{}" )).andExpect(status().isForbidden());
    }
    @Test void profileIsPrivateAndEmailCannotBeChangedThroughThePayload() throws Exception {
        String email = user.getEmail();
        User other = users.saveAndFlush(new User(UUID.randomUUID() + "@example.com", "unused", "Other"));
        mvc.perform(put("/api/account").with(csrf()).session(session(user)).contentType(MediaType.APPLICATION_JSON)
            .content("{\"displayName\":\"  Jialin  \",\"departureCity\":\"Sydney, Australia\",\"interests\":[\"Food\",\"Nature\"],\"email\":\"changed@example.com\",\"id\":" + other.getId() + "}"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.displayName").value("Jialin"))
            .andExpect(jsonPath("$.data.email").value(email)).andExpect(jsonPath("$.data.currency").value("AUD"));
        mvc.perform(get("/api/account").session(session(user)))
            .andExpect(header().string("Cache-Control", "no-store"))
            .andExpect(jsonPath("$.data.departureCity").value("Sydney, Australia"))
            .andExpect(jsonPath("$.data.interests[0]").value("Food"))
            .andExpect(jsonPath("$.data.passwordHash").doesNotExist())
            .andExpect(jsonPath("$.data.authVersion").doesNotExist());
        assertEquals("Other", users.findById(other.getId()).orElseThrow().getDisplayName());
    }
    @Test void invalidProfileDoesNotOverwriteSavedData() throws Exception {
        mvc.perform(put("/api/account").with(csrf()).session(session(user)).contentType(MediaType.APPLICATION_JSON)
            .content("{\"displayName\":\"  \",\"interests\":[\"Invalid\"]}"))
            .andExpect(status().isBadRequest());
        assertEquals("Original", users.findById(user.getId()).orElseThrow().getDisplayName());
    }
    @Test void passwordChangeRevokesOtherSessionsAndOnlyNewPasswordAuthenticates() throws Exception {
        MockHttpSession first = session(user), other = session(user);
        mvc.perform(post("/api/account/password").with(csrf()).session(first).contentType(MediaType.APPLICATION_JSON)
            .content("{\"currentPassword\":\"Password123\",\"newPassword\":\"NewPassword456\",\"confirmPassword\":\"NewPassword456\"}"))
            .andExpect(status().isNoContent());
        assertTrue(first.isInvalid());
        mvc.perform(get("/api/auth/me").session(other)).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/auth/login").with(csrf()).contentType(MediaType.APPLICATION_JSON)
            .content("{\"email\":\"" + user.getEmail() + "\",\"password\":\"Password123\"}"))
            .andExpect(status().isUnauthorized());
        MockHttpSession fresh = new MockHttpSession();
        mvc.perform(post("/api/auth/login").with(csrf()).session(fresh).contentType(MediaType.APPLICATION_JSON)
            .content("{\"email\":\"" + user.getEmail() + "\",\"password\":\"NewPassword456\"}"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.authVersion").doesNotExist());
        mvc.perform(get("/api/auth/me").session(fresh)).andExpect(status().isOk());
    }
    @Test void incorrectCurrentPasswordAndMismatchedConfirmationLeavePasswordUnchanged() throws Exception {
        for (String body : new String[] {
            "{\"currentPassword\":\"Wrong123\",\"newPassword\":\"NewPassword456\",\"confirmPassword\":\"NewPassword456\"}",
            "{\"currentPassword\":\"Password123\",\"newPassword\":\"NewPassword456\",\"confirmPassword\":\"Different456\"}",
            "{\"currentPassword\":\"Password123\",\"newPassword\":\"abc\",\"confirmPassword\":\"abc\"}"
        }) mvc.perform(post("/api/account/password").with(csrf()).session(session(user)).contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isBadRequest());
        assertTrue(passwords.matches("Password123", users.findById(user.getId()).orElseThrow().getPasswordHash()));
    }
    private byte[] png() throws Exception {
        var image = new java.awt.image.BufferedImage(8, 8, java.awt.image.BufferedImage.TYPE_INT_ARGB);
        var bytes = new java.io.ByteArrayOutputStream();
        javax.imageio.ImageIO.write(image, "png", bytes);
        return bytes.toByteArray();
    }
    @Test void avatarIsReencodedPrivateAndRemovable() throws Exception {
        mvc.perform(multipart("/api/account/avatar").file(new MockMultipartFile("file", "photo.png", "image/png", png())).with(csrf()).session(session(user)))
            .andExpect(status().isNoContent());
        mvc.perform(get("/api/account/avatar").session(session(user))).andExpect(status().isOk())
            .andExpect(content().contentType(MediaType.IMAGE_JPEG)).andExpect(header().string("Cache-Control", "no-store"));
        User other = users.saveAndFlush(new User(UUID.randomUUID() + "@example.com", "unused", "Other"));
        mvc.perform(get("/api/account/avatar").param("userId", user.getId().toString()).session(session(other))).andExpect(status().isNotFound());
        mvc.perform(delete("/api/account/avatar").with(csrf()).session(session(user))).andExpect(status().isNoContent());
        mvc.perform(get("/api/account/avatar").session(session(user))).andExpect(status().isNotFound());
        assertFalse(users.findById(user.getId()).orElseThrow().isHasAvatar());
    }
    @Test void invalidOrOversizedAvatarDoesNotReplaceExistingPhoto() throws Exception {
        mvc.perform(multipart("/api/account/avatar").file(new MockMultipartFile("file", "photo.png", "image/png", png())).with(csrf()).session(session(user))).andExpect(status().isNoContent());
        byte[] original = mvc.perform(get("/api/account/avatar").session(session(user))).andReturn().getResponse().getContentAsByteArray();
        for (byte[] bytes : new byte[][] { "not an image".getBytes(), new byte[2 * 1024 * 1024 + 1] }) {
            mvc.perform(multipart("/api/account/avatar").file(new MockMultipartFile("file", "bad.png", "image/png", bytes)).with(csrf()).session(session(user))).andExpect(status().isBadRequest());
        }
        assertArrayEquals(original, mvc.perform(get("/api/account/avatar").session(session(user))).andReturn().getResponse().getContentAsByteArray());
    }
}

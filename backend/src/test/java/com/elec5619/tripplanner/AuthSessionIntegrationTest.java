package com.elec5619.tripplanner;

import com.elec5619.tripplanner.model.User;
import com.elec5619.tripplanner.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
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
class AuthSessionIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired UserRepository users;
    @Autowired PasswordEncoder encoder;
    User user;

    @BeforeEach
    void setUp() {
        user = users.saveAndFlush(new User(UUID.randomUUID() + "@example.com",
                encoder.encode("Password123"), "Session User"));
    }

    private MockHttpSession session() {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute("authenticatedUserId", user.getId());
        return session;
    }

    @Test
    void currentUserRequiresAuthentication() throws Exception {
        mvc.perform(get("/api/auth/me")).andExpect(status().isUnauthorized());
    }

    @Test
    void currentUserReturnsOnlyPublicFieldsAndIgnoresClientIdentity() throws Exception {
        mvc.perform(get("/api/auth/me").session(session()).param("userId", "0"))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.data.id").value(user.getId()))
                .andExpect(jsonPath("$.data.displayName").value("Session User"))
                .andExpect(jsonPath("$.data.email").value(user.getEmail()))
                .andExpect(jsonPath("$.data.passwordHash").doesNotExist())
                .andExpect(jsonPath("$.data.password").doesNotExist());
    }

    @Test
    void logoutInvalidatesSessionAndProtectedAccessIsDenied() throws Exception {
        MockHttpSession session = session();
        mvc.perform(post("/api/auth/logout").with(csrf()).session(session)).andExpect(status().isNoContent());
        assertTrue(session.isInvalid());
        mvc.perform(get("/api/auth/me")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/trips")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/auth/logout").with(csrf())).andExpect(status().isUnauthorized());
    }

    @Test
    void loginRotatesSessionIdAndEnablesCurrentUserLookup() throws Exception {
        MockHttpSession session = new MockHttpSession();
        String oldId = session.getId();
        mvc.perform(post("/api/auth/login").with(csrf()).session(session).contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + user.getEmail() + "\",\"password\":\"Password123\"}"))
                .andExpect(status().isOk());
        assertNotEquals(oldId, session.getId());
        assertEquals(user.getId(), session.getAttribute("authenticatedUserId"));
        mvc.perform(get("/api/auth/me").session(session)).andExpect(status().isOk());
    }

    @Test
    void invalidLoginDoesNotAuthenticate() throws Exception {
        MockHttpSession session = new MockHttpSession();
        mvc.perform(post("/api/auth/login").with(csrf()).session(session).contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + user.getEmail() + "\",\"password\":\"wrong\"}"))
                .andExpect(status().isUnauthorized());
        assertNull(session.getAttribute("authenticatedUserId"));
    }

    @Test
    void deletedUserCannotRestoreIdentity() throws Exception {
        MockHttpSession session = session();
        users.delete(user);
        users.flush();
        mvc.perform(get("/api/auth/me").session(session)).andExpect(status().isUnauthorized());
    }
}

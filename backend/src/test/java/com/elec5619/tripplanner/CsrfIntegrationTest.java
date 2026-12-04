package com.elec5619.tripplanner;

import com.elec5619.tripplanner.model.User;
import com.elec5619.tripplanner.repository.UserRepository;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class CsrfIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired UserRepository users;
    @Autowired PasswordEncoder encoder;

    private CsrfToken token(MockHttpSession session) throws Exception {
        var result = mvc.perform(get("/api/auth/csrf").session(session))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.data.headerName").value("X-CSRF-TOKEN"))
                .andExpect(jsonPath("$.data.token").isNotEmpty()).andReturn();
        return (CsrfToken) result.getRequest().getAttribute(CsrfToken.class.getName());
    }
    private String registration() {
        return "{\"email\":\"" + UUID.randomUUID() + "@example.com\",\"password\":\"abc123\"}";
    }
    @Test void anonymousClientCanFetchTokenWithoutAuthenticating() throws Exception {
        MockHttpSession session = new MockHttpSession();
        token(session);
        mvc.perform(get("/api/trips").session(session)).andExpect(status().isUnauthorized());
    }
    @Test void missingTokenRejectsAllMutationMethods() throws Exception {
        for (var method : new org.springframework.http.HttpMethod[]{
                org.springframework.http.HttpMethod.POST, org.springframework.http.HttpMethod.PUT,
                org.springframework.http.HttpMethod.PATCH, org.springframework.http.HttpMethod.DELETE}) {
            mvc.perform(request(method, "/api/trips/1")).andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.data.code").value("CSRF_INVALID"));
        }
    }
    @Test void loginAndRegistrationAreAlsoProtected() throws Exception {
        for (String path : new String[]{"/api/auth/login", "/api/auth/register"}) {
            mvc.perform(post(path).contentType(MediaType.APPLICATION_JSON).content(registration()))
                    .andExpect(status().isForbidden()).andExpect(jsonPath("$.data.code").value("CSRF_INVALID"));
        }
    }
    @Test void wrongAndCrossSessionTokensCannotRegister() throws Exception {
        MockHttpSession session = new MockHttpSession();
        CsrfToken own = token(session);
        CsrfToken foreign = token(new MockHttpSession());
        long count = users.count();
        for (String value : new String[]{"invalid", foreign.getToken()}) {
            mvc.perform(post("/api/auth/register").session(session).header(own.getHeaderName(), value)
                    .contentType(MediaType.APPLICATION_JSON).content(registration()))
                    .andExpect(status().isForbidden());
        }
        assertThat(users.count()).isEqualTo(count);
    }
    @Test void tokenFromEndpointAllowsRegistration() throws Exception {
        MockHttpSession session = new MockHttpSession();
        CsrfToken token = token(session);
        mvc.perform(post("/api/auth/register").session(session).header(token.getHeaderName(), token.getToken())
                .contentType(MediaType.APPLICATION_JSON).content(registration())).andExpect(status().isCreated());
    }
    @Test void loginRotatesSessionAndRejectsOldToken() throws Exception {
        String email = UUID.randomUUID() + "@example.com";
        User user = users.saveAndFlush(new User(email, encoder.encode("abc123"), "CSRF test"));
        MockHttpSession session = new MockHttpSession();
        String previousId = session.getId();
        CsrfToken old = token(session);
        mvc.perform(post("/api/auth/login").session(session).header(old.getHeaderName(), old.getToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\",\"password\":\"abc123\"}"))
                .andExpect(status().isOk());
        assertThat(session.getId()).isNotEqualTo(previousId);
        assertThat(session.getAttribute("authenticatedUserId")).isEqualTo(user.getId());
        mvc.perform(post("/api/auth/register").session(session).header(old.getHeaderName(), old.getToken())
                .contentType(MediaType.APPLICATION_JSON).content(registration()))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.data.code").value("CSRF_INVALID"));
        mvc.perform(get("/api/trips").session(session)).andExpect(status().isOk());
        CsrfToken fresh = token(session);
        mvc.perform(post("/api/auth/register").session(session).header(fresh.getHeaderName(), fresh.getToken())
                .contentType(MediaType.APPLICATION_JSON).content(registration()))
                .andExpect(status().isCreated());
    }
    @Test void csrfTokenDoesNotReplaceAuthentication() throws Exception {
        MockHttpSession session = new MockHttpSession();
        CsrfToken token = token(session);
        mvc.perform(post("/api/trips").session(session).header(token.getHeaderName(), token.getToken())
                .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized());
    }
}

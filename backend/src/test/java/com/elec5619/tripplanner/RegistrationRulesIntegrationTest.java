package com.elec5619.tripplanner;

import com.elec5619.tripplanner.model.User;
import com.elec5619.tripplanner.repository.UserRepository;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@org.springframework.transaction.annotation.Transactional
class RegistrationRulesIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired UserRepository users;
    @Autowired PasswordEncoder encoder;

    private String email() { return UUID.randomUUID() + "@example.com"; }
    private String quote(String value) {
        return value == null ? "null" : "\"" + value.replace("\\", "\\\\")
                .replace("\"", "\\\"").replace("\n", "\\n").replace("\t", "\\t") + "\"";
    }
    private ResultActions request(String action, String email, String password, String name) throws Exception {
        return mvc.perform(post("/api/auth/" + action).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":" + quote(email) + ",\"password\":" + quote(password)
                        + ",\"displayName\":" + quote(name) + "}"));
    }
    @Test void normalizesRegistrationAndLogin() throws Exception {
        String email = email();
        request("register", " " + email.toUpperCase() + " ", "  abc123  ", " Alex ")
                .andExpect(status().isCreated()).andExpect(jsonPath("$.data.email").value(email));
        assertThat(encoder.matches("abc123", users.findByEmail(email).orElseThrow().getPasswordHash())).isTrue();
        request("login", " " + email.toUpperCase() + " ", "\t abc123 \t", null).andExpect(status().isOk());
        request("register", email.toUpperCase(), "abc123", null).andExpect(status().isConflict());
    }
    @Test void rejectsShortBlankAndInternalWhitespace() throws Exception {
        for (String password : new String[]{"abc12", " abc12 ", "   ", "abc 123", "abc\t123", "abc\n123", "abc\u00a0123", "abc\u0085123", "abc\u3000123"}) {
            request("register", email(), password, null).andExpect(status().isBadRequest());
        }
        for (String password : new String[]{"abc 123", "abc\t123", "abc\u00a0123"}) {
            request("login", email(), password, null).andExpect(status().isBadRequest());
        }
    }
    @Test void acceptsUnicodeEdgeWhitespace() throws Exception {
        request("register", email(), "\u00a0\ufeffabc123\u3000\u0085", null).andExpect(status().isCreated());
    }
    @Test void enforcesPasswordByteAndCharacterBoundaries() throws Exception {
        request("register", email(), "a".repeat(72), null).andExpect(status().isCreated());
        request("register", email(), "a".repeat(73), null).andExpect(status().isBadRequest());
        request("register", email(), "😀".repeat(5), null).andExpect(status().isBadRequest());
        request("register", email(), "😀".repeat(18), null).andExpect(status().isCreated());
        request("register", email(), "😀".repeat(19), null).andExpect(status().isBadRequest());
    }
    @Test void displayNamesAreOptionalNonUniqueAndLengthLimited() throws Exception {
        request("register", email(), "abc123", null).andExpect(status().isCreated());
        request("register", email(), "abc123", "   ").andExpect(status().isCreated());
        for (int i = 0; i < 2; i++) request("register", email(), "abc123", "Same name").andExpect(status().isCreated());
        request("register", email(), "abc123", "a".repeat(100)).andExpect(status().isCreated());
        request("register", email(), "abc123", "a".repeat(101)).andExpect(status().isBadRequest());
    }
    @Test void legacyMixedCaseEmailAndShortPasswordRemainUsable() throws Exception {
        String email = email();
        users.saveAndFlush(new User(" " + email.toUpperCase() + " ", encoder.encode("abc"), "Legacy"));
        request("login", email, "abc", null).andExpect(status().isOk());
        request("register", email, "abc123", null).andExpect(status().isConflict());
    }
    @Test void ambiguousLegacyEmailsNeverChooseAnAccount() throws Exception {
        String email = email();
        users.saveAndFlush(new User(email, encoder.encode("abc123"), "One"));
        users.saveAndFlush(new User(email.toUpperCase(), encoder.encode("abc123"), "Two"));
        request("login", email, "abc123", null).andExpect(status().isUnauthorized());
    }
}

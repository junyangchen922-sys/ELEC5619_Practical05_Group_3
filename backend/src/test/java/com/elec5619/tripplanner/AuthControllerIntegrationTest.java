package com.elec5619.tripplanner;

import com.elec5619.tripplanner.model.User;
import com.elec5619.tripplanner.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AuthControllerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @BeforeEach
    void setUp() {
        userRepository.deleteAll();
    }

    @Test
    void register_shouldCreateUser_whenRequestIsValid() throws Exception {

        String requestBody = """
                {
                  "email": "test@example.com",
                  "password": "Password123",
                  "displayName": "Test User"
                }
                """;

        mockMvc.perform(post("/api/auth/register").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.message")
                        .value("User registered successfully"))
                .andExpect(jsonPath("$.data.email")
                        .value("test@example.com"))
                .andExpect(jsonPath("$.data.displayName")
                        .value("Test User"))
                .andExpect(jsonPath("$.data.password").doesNotExist())
                .andExpect(jsonPath("$.data.passwordHash").doesNotExist());

        User savedUser = userRepository
                .findByEmail("test@example.com")
                .orElseThrow();

        assertThat(savedUser.getPasswordHash())
                .isNotEqualTo("Password123");

        assertThat(passwordEncoder.matches(
                "Password123",
                savedUser.getPasswordHash()
        )).isTrue();
    }

    @Test
    void register_shouldReturnBadRequest_whenEmailIsInvalid() throws Exception {

        String requestBody = """
                {
                  "email": "invalid-email",
                  "password": "Password123",
                  "displayName": "Test User"
                }
                """;

        mockMvc.perform(post("/api/auth/register").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message")
                        .value("email: must be valid"))
                .andExpect(jsonPath("$.data").doesNotExist());
    }

    @Test
    void register_shouldReturnConflict_whenEmailAlreadyExists()
            throws Exception {

        String requestBody = """
                {
                  "email": "duplicate@example.com",
                  "password": "Password123",
                  "displayName": "First User"
                }
                """;

        mockMvc.perform(post("/api/auth/register").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/auth/register").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message")
                        .value("email: already registered"));
    }
    @Test
    void login_shouldReturnOk_whenCredentialsAreValid() throws Exception {

        User user = userRepository.save(
                new User(
                        "login@example.com",
                        passwordEncoder.encode("Password123"),
                        "Login User"
                )
        );

        String requestBody = """
                {
                "email": "login@example.com",
                "password": "Password123"
                }
                """;

        mockMvc.perform(post("/api/auth/login").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.message").value("Login successful"))
                .andExpect(jsonPath("$.data.id").value(user.getId()))
                .andExpect(jsonPath("$.data.email")
                        .value("login@example.com"))
                .andExpect(jsonPath("$.data.displayName")
                        .value("Login User"))
                .andExpect(jsonPath("$.data.password").doesNotExist())
                .andExpect(jsonPath("$.data.passwordHash").doesNotExist())
                .andExpect(request().sessionAttribute(
                        "authenticatedUserId",
                        user.getId()
                ));
    }

    @Test
    void login_shouldReturnUnauthorized_whenPasswordIsWrong()
            throws Exception {

        userRepository.save(
                new User(
                        "login@example.com",
                        passwordEncoder.encode("Password123"),
                        "Login User"
                )
        );

        String requestBody = """
                {
                "email": "login@example.com",
                "password": "WrongPassword"
                }
                """;

        mockMvc.perform(post("/api/auth/login").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message")
                        .value("Invalid email or password"));
    }

    @Test
    void login_shouldReturnUnauthorized_whenEmailDoesNotExist()
            throws Exception {

        String requestBody = """
                {
                "email": "unknown@example.com",
                "password": "Password123"
                }
                """;

        mockMvc.perform(post("/api/auth/login").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message")
                        .value("Invalid email or password"));
    }

    @Test
    void login_shouldReturnBadRequest_whenRequestIsInvalid()
            throws Exception {

        String requestBody = """
                {
                "email": "invalid-email",
                "password": ""
                }
                """;

        mockMvc.perform(post("/api/auth/login").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false));
    }
}

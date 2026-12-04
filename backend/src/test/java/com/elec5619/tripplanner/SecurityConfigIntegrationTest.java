package com.elec5619.tripplanner;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.core.Authentication;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import com.elec5619.tripplanner.dto.ApiResponse;

import com.elec5619.tripplanner.model.User;
import com.elec5619.tripplanner.repository.UserRepository;

import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MvcResult;


@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(SecurityConfigIntegrationTest.TestController.class)
class SecurityConfigIntegrationTest {

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private MockMvc mockMvc;

    @RestController
    static class TestController {

        @GetMapping("/api/security-test")
        public ApiResponse<Long> protectedEndpoint(
                Authentication authentication) {

            Long userId = (Long) authentication.getPrincipal();

            return ApiResponse.success(
                    "Authenticated",
                    userId
            );
        }
    }

    @Test
    void protectedApi_shouldReturn401_whenUserIsNotAuthenticated()
            throws Exception {

        mockMvc.perform(get("/api/security-test"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message")
                        .value("Authentication required"))
                .andExpect(jsonPath("$.data").doesNotExist());
    }

    @Test
    void protectedApi_shouldAllowRequest_whenSessionIsAuthenticated()
            throws Exception {

        MockHttpSession session = new MockHttpSession();

        session.setAttribute(
                "authenticatedUserId",
                123L
        );

        mockMvc.perform(get("/api/security-test")
                        .session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.message")
                        .value("Authenticated"))
                .andExpect(jsonPath("$.data").value(123));
    }
    @Test
    void protectedApi_shouldAllowAccess_afterSuccessfulLogin()
            throws Exception {

        String email = "security@example.com";
        String password = "Password123";

        User user = userRepository.save(
                new User(
                        email,
                        passwordEncoder.encode(password),
                        "Security User"
                )
        );

        String loginRequest = """
                {
                "email": "security@example.com",
                "password": "Password123"
                }
                """;

        MvcResult loginResult = mockMvc.perform(
                        post("/api/auth/login").with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(loginRequest)
                )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andReturn();

        MockHttpSession session =
                (MockHttpSession) loginResult
                        .getRequest()
                        .getSession(false);

        mockMvc.perform(
                        get("/api/security-test")
                                .session(session)
                )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.message").value("Authenticated"))
                .andExpect(jsonPath("$.data").value(user.getId()));
        }
    @BeforeEach
    void cleanDatabase() {
        userRepository.deleteAll();
    }
}

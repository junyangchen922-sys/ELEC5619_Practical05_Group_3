package com.elec5619.tripplanner;

import com.elec5619.tripplanner.model.Trip;
import com.elec5619.tripplanner.model.TripCoverImage;
import com.elec5619.tripplanner.model.TripMember;
import com.elec5619.tripplanner.model.User;
import com.elec5619.tripplanner.repository.TripCoverImageRepository;
import com.elec5619.tripplanner.repository.TripMemberRepository;
import com.elec5619.tripplanner.repository.TripRepository;
import com.elec5619.tripplanner.repository.UserRepository;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class TripThemeControllerIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired UserRepository users;
    @Autowired TripRepository trips;
    @Autowired TripMemberRepository members;
    @Autowired TripCoverImageRepository covers;
    private final JsonMapper json = JsonMapper.builder().build();
    private Trip trip;
    private User owner;
    private User member;

    @BeforeEach
    void setUp() {
        owner = user("Owner"); member = user("Member");
        trip = new Trip();
        trip.setCreatedBy(owner.getId()); trip.setName("Our trip"); trip.setDestination("Melbourne");
        trip.setStartDate(LocalDate.of(2026, 11, 1)); trip.setEndDate(LocalDate.of(2026, 11, 6));
        trip.setGroupSize(2); trip.setCreatedAt(LocalDateTime.now()); trip.setUpdatedAt(LocalDateTime.now());
        trip = trips.saveAndFlush(trip);
        join(owner); join(member);
    }

    @Test
    void ownerChoiceIsPersistedAndVisibleToOtherMembers() throws Exception {
        mvc.perform(put(path()).with(csrf()).session(session(owner)).contentType(MediaType.APPLICATION_JSON)
                        .content(body("manual", "#51443C", null)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.coverTheme.bg").value("#51443c"))
                .andExpect(jsonPath("$.data.coverThemeMode").value("manual"))
                .andExpect(jsonPath("$.data.coverThemeVersion").value(2))
                .andExpect(jsonPath("$.data.memberCount").value(2));
        assertThat(trip.getCoverRevision()).startsWith("m2-").hasSize(35);
        mvc.perform(get("/api/trips/" + trip.getId()).session(session(member)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.coverTheme.bg").value("#51443c"))
                .andExpect(jsonPath("$.data.coverThemeMode").value("manual"));
    }

    @Test
    void membersOutsidersAnonymousAndMissingCsrfCannotChangeTheme() throws Exception {
        String body = body("manual", "#51443c", null);
        for (User user : new User[] { member, user("Outsider") }) {
            mvc.perform(put(path()).with(csrf()).session(session(user)).contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isForbidden());
        }
        mvc.perform(put(path()).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isUnauthorized());
        mvc.perform(put(path()).session(session(owner)).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isForbidden());
        assertThat(trip.getCoverRevision()).isNull();
    }

    @Test
    void validatesModeColourAndReadabilityBeforeSaving() throws Exception {
        for (String payload : new String[] { "{}", body("manual", null, null), body("manual", "#abc", null),
                body("manual", "#ffffff", null), body("invalid", "#51443c", null) }) {
            mvc.perform(put(path()).with(csrf()).session(session(owner)).contentType(MediaType.APPLICATION_JSON).content(payload))
                    .andExpect(status().isBadRequest());
        }
        assertThat(trip.getCoverRevision()).isNull();
    }

    @Test
    void staleExpectedRevisionGetsConflictInsteadOfOverwritingSavedColours() throws Exception {
        mvc.perform(put(path()).with(csrf()).session(session(owner)).contentType(MediaType.APPLICATION_JSON)
                        .content(body("manual", "#51443c", null)))
                .andExpect(status().isOk());
        String savedRevision = trip.getCoverRevision();
        mvc.perform(put(path()).with(csrf()).session(session(owner)).contentType(MediaType.APPLICATION_JSON)
                        .content(body("manual", "#263746", null)))
                .andExpect(status().isConflict());
        assertThat(trip.getCoverRevision()).isEqualTo(savedRevision);
        assertThat(trip.getCoverBackground()).isEqualTo("#51443c");
    }

    @Test
    void canRestoreAutomaticModeFromStoredCoverWithoutReplacingIt() throws Exception {
        var image = new BufferedImage(8, 8, BufferedImage.TYPE_INT_RGB);
        var graphics = image.createGraphics(); graphics.setColor(Color.GREEN); graphics.fillRect(0, 0, 8, 8); graphics.dispose();
        var bytes = new ByteArrayOutputStream(); ImageIO.write(image, "png", bytes);
        TripCoverImage cover = new TripCoverImage(); cover.setTripId(trip.getId());
        cover.setImageData(bytes.toByteArray()); cover.setContentType("image/png"); covers.saveAndFlush(cover);
        mvc.perform(put(path()).with(csrf()).session(session(owner)).contentType(MediaType.APPLICATION_JSON)
                        .content(body("manual", "#51443c", null))).andExpect(status().isOk());
        mvc.perform(put(path()).with(csrf()).session(session(owner)).contentType(MediaType.APPLICATION_JSON)
                        .content(body("automatic", null, trip.getCoverRevision())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.coverThemeMode").value("automatic"))
                .andExpect(jsonPath("$.data.coverThemeVersion").value(2));
        assertThat(trip.getCoverRevision()).startsWith("v2-");
        assertThat(covers.findById(trip.getId()).orElseThrow().getImageData()).containsExactly(bytes.toByteArray());
    }

    private String path() { return "/api/trips/" + trip.getId() + "/theme"; }
    private User user(String name) { return users.saveAndFlush(new User(UUID.randomUUID() + "@theme.test", "encoded-password", name)); }
    private MockHttpSession session(User user) {
        MockHttpSession session = new MockHttpSession(); session.setAttribute("authenticatedUserId", user.getId()); return session;
    }
    private void join(User user) {
        TripMember membership = new TripMember(); membership.setTripId(trip.getId()); membership.setUserId(user.getId());
        membership.setJoinedAt(LocalDateTime.now()); membership.setPersonalBudget(BigDecimal.ZERO); members.saveAndFlush(membership);
    }
    private String body(String mode, String color, String revision) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("mode", mode); body.put("background", color); body.put("expectedCoverRevision", revision);
        return json.writeValueAsString(body);
    }
}

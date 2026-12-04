package com.elec5619.tripplanner;

import com.elec5619.tripplanner.account.AccountService;
import com.elec5619.tripplanner.model.Trip;
import com.elec5619.tripplanner.model.TripMember;
import com.elec5619.tripplanner.model.User;
import com.elec5619.tripplanner.repository.TripMemberRepository;
import com.elec5619.tripplanner.repository.TripRepository;
import com.elec5619.tripplanner.repository.UserRepository;
import com.elec5619.tripplanner.service.TripMemberService;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.time.LocalDate;
import java.time.LocalDateTime;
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
import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class TripMemberAvatarIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired UserRepository users;
    @Autowired TripRepository trips;
    @Autowired TripMemberRepository members;
    @Autowired AccountService accounts;
    @Autowired TripMemberService memberService;
    User owner;
    User member;
    User outsider;
    Trip trip;

    @BeforeEach
    void setup() {
        owner = user("Owner"); member = user("Member"); outsider = user("Outsider");
        trip = new Trip(); trip.setCreatedBy(owner.getId()); trip.setName("Avatar trip");
        trip.setDestination("Sydney"); trip.setGroupSize(2);
        trip.setStartDate(LocalDate.of(2026, 12, 1)); trip.setEndDate(LocalDate.of(2026, 12, 3));
        trip.setCreatedAt(LocalDateTime.now()); trip.setUpdatedAt(LocalDateTime.now());
        trip = trips.saveAndFlush(trip);
        addMember(owner); addMember(member);
    }

    @Test
    void currentMembersCanViewPhotosAndMetadataWithoutPrivateAccountFields() throws Exception {
        accounts.saveAvatar(member.getId(), png(Color.BLUE));
        users.flush();
        mvc.perform(get(avatarUrl(member)).session(session(owner)))
                .andExpect(status().isOk()).andExpect(content().contentType(MediaType.IMAGE_JPEG))
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"));
        mvc.perform(get("/api/trips/{id}/members", trip.getId()).session(session(owner)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].hasAvatar").value(false))
                .andExpect(jsonPath("$.data[0].avatarRevision").isEmpty())
                .andExpect(jsonPath("$.data[1].hasAvatar").value(true))
                .andExpect(jsonPath("$.data[1].avatarRevision").isNotEmpty())
                .andExpect(jsonPath("$.data[1].email").doesNotExist())
                .andExpect(jsonPath("$.data[1].passwordHash").doesNotExist());
    }

    @Test
    void anonymousAndOutsiderRequestsCannotReadGroupPhotos() throws Exception {
        accounts.saveAvatar(member.getId(), png(Color.BLUE));
        mvc.perform(get(avatarUrl(member))).andExpect(status().isUnauthorized());
        mvc.perform(get(avatarUrl(member)).session(session(outsider))).andExpect(status().isForbidden());
        accounts.saveAvatar(outsider.getId(), png(Color.RED));
        mvc.perform(get(avatarUrl(outsider)).session(session(owner))).andExpect(status().isNotFound());
        mvc.perform(get(avatarUrl(owner)).session(session(member))).andExpect(status().isNotFound());
    }

    @Test
    void existingAvatarUrlsStopWorkingWhenViewerOrTargetLeaves() throws Exception {
        accounts.saveAvatar(owner.getId(), png(Color.RED));
        accounts.saveAvatar(member.getId(), png(Color.BLUE));
        mvc.perform(get(avatarUrl(member)).session(session(owner))).andExpect(status().isOk());
        members.delete(members.findByTripIdAndUserId(trip.getId(), member.getId()).orElseThrow());
        members.flush();
        mvc.perform(get(avatarUrl(member)).session(session(owner))).andExpect(status().isNotFound());
        mvc.perform(get(avatarUrl(owner)).session(session(member))).andExpect(status().isForbidden());
    }

    @Test
    void replacingAnExistingPhotoChangesRevisionAndRemovalRestoresInitialsMetadata() throws Exception {
        accounts.saveAvatar(member.getId(), png(Color.BLUE));
        users.flush();
        String firstRevision = memberService.getMembers(trip.getId(), owner.getId()).get(1).avatarRevision();
        byte[] firstImage = mvc.perform(get(avatarUrl(member)).session(session(owner)))
                .andReturn().getResponse().getContentAsByteArray();
        accounts.saveAvatar(member.getId(), png(Color.RED));
        users.flush();
        String nextRevision = memberService.getMembers(trip.getId(), owner.getId()).get(1).avatarRevision();
        assertThat(nextRevision).isNotEqualTo(firstRevision);
        assertThat(mvc.perform(get(avatarUrl(member)).param("v", firstRevision).session(session(owner)))
                .andReturn().getResponse().getContentAsByteArray()).isNotEqualTo(firstImage);
        accounts.removeAvatar(member.getId());
        users.flush();
        var metadata = memberService.getMembers(trip.getId(), owner.getId()).get(1);
        assertThat(metadata.hasAvatar()).isFalse();
        assertThat(metadata.avatarRevision()).isNull();
        mvc.perform(get(avatarUrl(member)).session(session(owner))).andExpect(status().isNotFound());
    }

    private User user(String name) {
        return users.saveAndFlush(new User(UUID.randomUUID() + "@example.com", "unused", name));
    }

    private void addMember(User user) {
        var membership = new TripMember(); membership.setTripId(trip.getId());
        membership.setUserId(user.getId()); membership.setJoinedAt(LocalDateTime.now());
        membership.setPersonalBudget(java.math.BigDecimal.ZERO);
        members.saveAndFlush(membership);
    }

    private String avatarUrl(User user) {
        return "/api/trips/" + trip.getId() + "/members/" + user.getId() + "/avatar";
    }

    private MockHttpSession session(User user) {
        var session = new MockHttpSession(); session.setAttribute("authenticatedUserId", user.getId());
        session.setAttribute("authVersion", user.getAuthVersion()); return session;
    }

    private byte[] png(Color color) throws Exception {
        var image = new BufferedImage(20, 20, BufferedImage.TYPE_INT_RGB);
        var graphics = image.createGraphics(); graphics.setColor(color); graphics.fillRect(0, 0, 20, 20); graphics.dispose();
        var out = new ByteArrayOutputStream(); ImageIO.write(image, "png", out); return out.toByteArray();
    }
}

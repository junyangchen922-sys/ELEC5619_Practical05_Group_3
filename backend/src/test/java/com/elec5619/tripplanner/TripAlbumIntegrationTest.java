package com.elec5619.tripplanner;

import com.elec5619.tripplanner.model.*;
import com.elec5619.tripplanner.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.time.*;
import java.util.UUID;
import javax.imageio.ImageIO;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class TripAlbumIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired UserRepository users;
    @Autowired TripRepository trips;
    @Autowired TripMemberRepository members;
    @Autowired TripAlbumImageRepository images;
    Long tripId, otherTripId, ownerId;
    MockHttpSession owner, member, stranger;

    @BeforeEach void setup() {
        User a = users.save(new User(UUID.randomUUID()+"@example.com", "encoded", "Album owner"));
        User b = users.save(new User(UUID.randomUUID()+"@example.com", "encoded", "Member"));
        User c = users.save(new User(UUID.randomUUID()+"@example.com", "encoded", "Stranger"));
        ownerId = a.getId(); owner = session(a); member = session(b); stranger = session(c);
        tripId = trip(a).getId(); otherTripId = trip(a).getId();
        membership(tripId, a); membership(tripId, b); membership(otherTripId, a);
    }
    MockHttpSession session(User user) { var s = new MockHttpSession(); s.setAttribute("authenticatedUserId", user.getId()); return s; }
    Trip trip(User user) {
        var t = new Trip(); t.setCreatedBy(user.getId()); t.setName("Album trip"); t.setDestination("Kyoto");
        t.setStartDate(LocalDate.of(2026,10,26)); t.setEndDate(LocalDate.of(2026,10,29));
        t.setGroupSize(2); t.setGroupBudget(new BigDecimal("3000"));
        t.setCreatedAt(LocalDateTime.now()); t.setUpdatedAt(LocalDateTime.now()); return trips.save(t);
    }
    void membership(Long id, User user) {
        var m = new TripMember(); m.setTripId(id); m.setUserId(user.getId());
        m.setPersonalBudget(BigDecimal.ZERO); m.setJoinedAt(LocalDateTime.now()); members.save(m);
    }
    MockMultipartFile png() throws Exception {
        var bytes = new ByteArrayOutputStream(); ImageIO.write(new BufferedImage(20, 10, BufferedImage.TYPE_INT_RGB), "png", bytes);
        return new MockMultipartFile("file", "moment.png", "image/png", bytes.toByteArray());
    }
    Long upload() throws Exception {
        mvc.perform(multipart("/api/trips/{id}/album",tripId).file(png()).param("caption"," First light ").param("photoDate","2026-10-27").session(owner).with(csrf()))
            .andExpect(status().isCreated()).andExpect(jsonPath("$.data.caption").value("First light"))
            .andExpect(jsonPath("$.data.photoDate").value("2026-10-27")).andExpect(jsonPath("$.data.canDelete").value(true));
        return images.findSummariesByTripId(tripId).get(0).getId();
    }
    @Test void memberCanViewButOnlyContributorCanDelete() throws Exception {
        Long id = upload();
        mvc.perform(get("/api/trips/{id}/album",tripId).session(member)).andExpect(status().isOk())
            .andExpect(jsonPath("$.data[0].caption").value("First light")).andExpect(jsonPath("$.data[0].canDelete").value(false));
        mvc.perform(get("/api/trips/{trip}/album/{image}",tripId,id).session(member)).andExpect(status().isOk())
            .andExpect(content().contentType("image/jpeg")).andExpect(header().string("Cache-Control","private, no-store"));
        mvc.perform(delete("/api/trips/{trip}/album/{image}",tripId,id).session(member).with(csrf())).andExpect(status().isForbidden());
        mvc.perform(delete("/api/trips/{trip}/album/{image}",tripId,id).session(owner).with(csrf())).andExpect(status().isNoContent());
        assertThat(images.existsById(id)).isFalse();
    }
    @Test void emptyAlbumAndLegacyUploadRemainCompatible() throws Exception {
        mvc.perform(get("/api/trips/{id}/album",tripId).session(member)).andExpect(status().isOk()).andExpect(jsonPath("$.data").isEmpty());
        mvc.perform(multipart("/api/trips/{id}/album",tripId).file(png()).session(member).with(csrf())).andExpect(status().isCreated());
        assertThat(images.findSummariesByTripId(tripId).get(0).getPhotoDate()).isNull();
    }
    @Test void nonMemberCannotListUploadReadOrDeleteAndCrossTripIdsAreRejected() throws Exception {
        Long id = upload();
        mvc.perform(get("/api/trips/{id}/album",tripId).session(stranger)).andExpect(status().isForbidden());
        mvc.perform(multipart("/api/trips/{id}/album",tripId).file(png()).session(stranger).with(csrf())).andExpect(status().isForbidden());
        mvc.perform(get("/api/trips/{trip}/album/{image}",tripId,id).session(stranger)).andExpect(status().isForbidden());
        mvc.perform(delete("/api/trips/{trip}/album/{image}",tripId,id).session(stranger).with(csrf())).andExpect(status().isForbidden());
        mvc.perform(get("/api/trips/{trip}/album/{image}",otherTripId,id).session(owner)).andExpect(status().isNotFound());
        mvc.perform(delete("/api/trips/{trip}/album/{image}",otherTripId,id).session(owner).with(csrf())).andExpect(status().isNotFound());
    }
    @Test void invalidDayCaptionAndDisguisedImageDoNotPersist() throws Exception {
        mvc.perform(multipart("/api/trips/{id}/album",tripId).file(png()).param("photoDate","2026-10-30").session(owner).with(csrf())).andExpect(status().isBadRequest());
        mvc.perform(multipart("/api/trips/{id}/album",tripId).file(png()).param("caption","x".repeat(151)).session(owner).with(csrf())).andExpect(status().isBadRequest());
        mvc.perform(multipart("/api/trips/{id}/album",tripId).file(new MockMultipartFile("file","fake.png","image/png","not an image".getBytes())).session(owner).with(csrf())).andExpect(status().isBadRequest());
        mvc.perform(multipart("/api/trips/{id}/album",tripId).file(new MockMultipartFile("file","big.png","image/png",new byte[2097153])).session(owner).with(csrf())).andExpect(status().isBadRequest());
        assertThat(images.findSummariesByTripId(tripId)).isEmpty();
    }
}

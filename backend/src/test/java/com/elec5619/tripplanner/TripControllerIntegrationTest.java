package com.elec5619.tripplanner;

import com.elec5619.tripplanner.model.Trip;
import com.elec5619.tripplanner.model.TripMember;
import com.elec5619.tripplanner.model.User;
import com.elec5619.tripplanner.repository.TripMemberRepository;
import com.elec5619.tripplanner.repository.TripCoverImageRepository;
import com.elec5619.tripplanner.repository.TripAlbumImageRepository;
import com.elec5619.tripplanner.repository.TripRepository;
import com.elec5619.tripplanner.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class TripControllerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private TripRepository tripRepository;

    @Autowired
    private TripMemberRepository tripMemberRepository;

    @Autowired
    private TripCoverImageRepository tripCoverImageRepository;

    @Autowired
    private TripAlbumImageRepository tripAlbumImageRepository;

    private User user;
    private MockHttpSession authenticatedSession;

    @BeforeEach
    void setUp() {
        tripAlbumImageRepository.deleteAll();
        tripCoverImageRepository.deleteAll();
        tripMemberRepository.deleteAll();
        tripRepository.deleteAll();
        userRepository.deleteAll();

        user = userRepository.save(
                new User(
                        "tripowner@example.com",
                        "encoded-password",
                        "Trip Owner"
                )
        );

        authenticatedSession = new MockHttpSession();
        authenticatedSession.setAttribute(
                "authenticatedUserId",
                user.getId()
        );
    }

    @Test
    void createTrip_shouldReturn201_andCreateOwnerMembership()
            throws Exception {

        String requestBody = """
                {
                  "name": "Japan Trip",
                  "destination": "Tokyo",
                  "startDate": "2026-09-10",
                  "endDate": "2026-09-15",
                  "groupBudget": 3000.00,
                  "interests": "food, culture",
                  "groupSize": 4,
                  "personalBudget": 1200
                }
                """;

        mockMvc.perform(
                        post("/api/trips").with(csrf())
                                .session(authenticatedSession)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(requestBody)
                )
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.message")
                        .value("Trip created successfully"))
                .andExpect(jsonPath("$.data.name")
                        .value("Japan Trip"))
                .andExpect(jsonPath("$.data.destination")
                        .value("Tokyo"))
                .andExpect(jsonPath("$.data.groupSize")
                        .value(4))
                .andExpect(jsonPath("$.data.memberCount").value(1))
                .andExpect(jsonPath("$.data.createdBy")
                        .value(user.getId()));

        assertThat(tripRepository.count()).isEqualTo(1);
        assertThat(tripMemberRepository.count()).isEqualTo(1);

        Long tripId = tripRepository.findAll().get(0).getId();

        assertThat(
                tripMemberRepository.existsByTripIdAndUserId(
                        tripId,
                        user.getId()
                )
        ).isTrue();

        TripMember membership = tripMemberRepository
                .findByTripIdAndUserId(tripId, user.getId())
                .orElseThrow();

        assertThat(membership.getPersonalBudget())
                .isEqualByComparingTo("1200");
    }

    @Test
    void createTrip_shouldReturn400_whenEndDateIsBeforeStartDate()
            throws Exception {

        String requestBody = """
                {
                  "name": "Invalid Trip",
                  "destination": "Sydney",
                  "startDate": "2026-09-20",
                  "endDate": "2026-09-10",
                  "groupSize": 4,
                  "personalBudget": 1200
                }
                """;

        mockMvc.perform(
                        post("/api/trips").with(csrf())
                                .session(authenticatedSession)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(requestBody)
                )
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message")
                        .value("End date must not be before start date"));

        assertThat(tripRepository.count()).isZero();
        assertThat(tripMemberRepository.count()).isZero();
    }

    @Test
    void createTrip_shouldReturn400_whenRequiredFieldsAreMissing()
            throws Exception {

        String requestBody = """
                {
                  "destination": "Melbourne"
                }
                """;

        mockMvc.perform(
                        post("/api/trips").with(csrf())
                                .session(authenticatedSession)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(requestBody)
                )
                .andExpect(status().isBadRequest());

        assertThat(tripRepository.count()).isZero();
    }

    @Test
    void createTrip_shouldReturn401_whenUserIsNotAuthenticated()
            throws Exception {

        String requestBody = """
                {
                  "name": "Japan Trip",
                  "destination": "Tokyo",
                  "startDate": "2026-09-10",
                  "endDate": "2026-09-15",
                  "groupSize": 4,
                  "personalBudget": 1200
                }
                """;

        mockMvc.perform(
                        post("/api/trips").with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(requestBody)
                )
                .andExpect(status().isUnauthorized());

        assertThat(tripRepository.count()).isZero();
        assertThat(tripMemberRepository.count()).isZero();
    }

    @Test
    void createTrip_shouldReturn400_whenGroupSizeIsMissing()
            throws Exception {

        String requestBody = """
                {
                  "name": "Japan Trip",
                  "destination": "Tokyo",
                  "startDate": "2026-09-10",
                  "endDate": "2026-09-15",
                  "personalBudget": 1200
                }
                """;

        mockMvc.perform(
                        post("/api/trips").with(csrf())
                                .session(authenticatedSession)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(requestBody)
                )
                .andExpect(status().isBadRequest());

        assertThat(tripRepository.count()).isZero();
        assertThat(tripMemberRepository.count()).isZero();
    }

    @Test
    void getTrips_shouldReturnOnlyUsersTrips_sortedByStartDate()
            throws Exception {

        Trip laterTrip = createTrip(
                "Later Trip",
                "Tokyo",
                LocalDate.of(2026, 10, 10),
                LocalDate.of(2026, 10, 15),
                user.getId()
        );

        Trip earlierTrip = createTrip(
                "Earlier Trip",
                "Melbourne",
                LocalDate.of(2026, 9, 1),
                LocalDate.of(2026, 9, 5),
                user.getId()
        );

        User anotherUser = userRepository.save(
                new User(
                        "another@example.com",
                        "encoded-password",
                        "Another User"
                )
        );

        Trip otherUsersTrip = createTrip(
                "Other User Trip",
                "Brisbane",
                LocalDate.of(2026, 8, 1),
                LocalDate.of(2026, 8, 3),
                anotherUser.getId()
        );

        addMember(laterTrip.getId(), user.getId());
        addMember(earlierTrip.getId(), user.getId());
        addMember(otherUsersTrip.getId(), anotherUser.getId());

        mockMvc.perform(
                        get("/api/trips")
                                .session(authenticatedSession)
                )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.message")
                        .value("Trips retrieved successfully"))
                .andExpect(jsonPath("$.data.length()").value(2))
                .andExpect(jsonPath("$.data[0].name")
                        .value("Earlier Trip"))
                .andExpect(jsonPath("$.data[1].name")
                        .value("Later Trip"));
    }

    @Test
    void getTrips_shouldReturnEmptyList_whenUserHasNoTrips()
            throws Exception {

        mockMvc.perform(
                        get("/api/trips")
                                .session(authenticatedSession)
                )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data").isArray())
                .andExpect(jsonPath("$.data").isEmpty());
    }

    @Test
    void getTrip_shouldReturn200_whenUserIsMember()
            throws Exception {

        Trip trip = createTrip(
                "Sydney Trip",
                "Sydney",
                LocalDate.of(2026, 9, 10),
                LocalDate.of(2026, 9, 15),
                user.getId()
        );

        addMember(trip.getId(), user.getId());

        mockMvc.perform(
                        get("/api/trips/{tripId}", trip.getId())
                                .session(authenticatedSession)
                )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.message")
                        .value("Trip retrieved successfully"))
                .andExpect(jsonPath("$.data.id")
                        .value(trip.getId()))
                .andExpect(jsonPath("$.data.name")
                        .value("Sydney Trip"))
                .andExpect(jsonPath("$.data.destination")
                        .value("Sydney"));
    }

    @Test
    void getTrip_shouldReturn403_whenUserIsNotMember()
            throws Exception {

        User anotherUser = userRepository.save(
                new User(
                        "owner@example.com",
                        "encoded-password",
                        "Other Owner"
                )
        );

        Trip trip = createTrip(
                "Private Trip",
                "Perth",
                LocalDate.of(2026, 11, 1),
                LocalDate.of(2026, 11, 5),
                anotherUser.getId()
        );

        addMember(trip.getId(), anotherUser.getId());

        mockMvc.perform(
                        get("/api/trips/{tripId}", trip.getId())
                                .session(authenticatedSession)
                )
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message")
                        .value("You do not have access to this trip"));
    }

    @Test
    void getTrip_shouldReturn404_whenTripDoesNotExist()
            throws Exception {

        mockMvc.perform(
                        get("/api/trips/{tripId}", 999999L)
                                .session(authenticatedSession)
                )
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message")
                        .value("Trip not found"));
    }

    @Test
    void getTrips_shouldReturn401_whenUserIsNotAuthenticated()
            throws Exception {

        mockMvc.perform(get("/api/trips"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void getTrip_shouldReturn401_whenUserIsNotAuthenticated()
            throws Exception {

        mockMvc.perform(get("/api/trips/{tripId}", 1L))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void nonOwnerMemberCannotUploadCover() throws Exception {
        Trip trip = createTrip("Cover test", "Sydney", LocalDate.of(2026, 10, 11),
                LocalDate.of(2026, 10, 13), user.getId());
        User member = userRepository.save(new User("cover-member@example.com", "encoded", "Member"));
        addMember(trip.getId(), member.getId());
        MockHttpSession session = new MockHttpSession();
        session.setAttribute("authenticatedUserId", member.getId());
        MockMultipartFile image = new MockMultipartFile("file", "cover.jpg", "image/jpeg", new byte[]{1, 2, 3});

        mockMvc.perform(multipart("/api/trips/{tripId}/cover", trip.getId())
                        .file(image).with(csrf()).session(session))
                .andExpect(status().isForbidden());
        assertThat(tripCoverImageRepository.existsById(trip.getId())).isFalse();
    }

    @Test
    void memberCanRepairLegacyThemeWithoutReplacingImageAndRepeatedRepairIsStable() throws Exception {
        Trip trip = createTrip("Legacy", "Melbourne", LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 6), user.getId());
        addMember(trip.getId(), user.getId());
        User member = userRepository.save(new User("repair-member@example.com", "encoded", "Member"));
        addMember(trip.getId(), member.getId());
        MockHttpSession session = new MockHttpSession();
        session.setAttribute("authenticatedUserId", member.getId());
        byte[] original = testPhoto();
        var cover = new com.elec5619.tripplanner.model.TripCoverImage();
        cover.setTripId(trip.getId()); cover.setImageData(original); cover.setContentType("image/png");
        tripCoverImageRepository.save(cover);
        mockMvc.perform(post("/api/trips/{tripId}/cover/ensure",trip.getId()).with(csrf()).session(session))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.hasCoverImage").value(true))
            .andExpect(jsonPath("$.data.coverTheme.bg").isString()).andExpect(jsonPath("$.data.coverTheme.accent").isString());
        String revision = tripRepository.findById(trip.getId()).orElseThrow().getCoverRevision();
        mockMvc.perform(post("/api/trips/{tripId}/cover/ensure",trip.getId()).with(csrf()).session(session))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.coverRevision").value(revision));
        assertThat(tripCoverImageRepository.findById(trip.getId()).orElseThrow().getImageData()).isEqualTo(original);
        mockMvc.perform(get("/api/trips/{tripId}",trip.getId()).session(session))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.coverRevision").value(revision));
    }

    @Test
    void automaticCoverRepairStillRequiresMembershipAndCsrf() throws Exception {
        Trip trip = createTrip("Private", "Sydney", LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 6), user.getId());
        User outsider = userRepository.save(new User("repair-outsider@example.com", "encoded", "Outsider"));
        MockHttpSession session = new MockHttpSession(); session.setAttribute("authenticatedUserId",outsider.getId());
        mockMvc.perform(post("/api/trips/{tripId}/cover/ensure",trip.getId()).with(csrf()).session(session))
            .andExpect(status().isForbidden());
        addMember(trip.getId(),user.getId());
        mockMvc.perform(post("/api/trips/{tripId}/cover/ensure",trip.getId()).session(authenticatedSession))
            .andExpect(status().isForbidden());
        assertThat(tripCoverImageRepository.existsById(trip.getId())).isFalse();
    }

    @Test
    void ownerUploadCanBeReadAndConditionallyCached() throws Exception {
        Trip trip = createTrip("Cover test", "Sydney", LocalDate.of(2026, 10, 11),
                LocalDate.of(2026, 10, 13), user.getId());
        addMember(trip.getId(), user.getId());
        java.awt.image.BufferedImage image = new java.awt.image.BufferedImage(2, 2,
                java.awt.image.BufferedImage.TYPE_INT_RGB);
        java.io.ByteArrayOutputStream buffer = new java.io.ByteArrayOutputStream();
        javax.imageio.ImageIO.write(image, "png", buffer);
        MockMultipartFile upload = new MockMultipartFile("file", "cover.png", "image/png", buffer.toByteArray());

        mockMvc.perform(multipart("/api/trips/{tripId}/cover", trip.getId())
                        .file(upload).with(csrf()).session(authenticatedSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.hasCoverImage").value(true))
                .andExpect(jsonPath("$.data.coverTheme.bg").isString())
                .andExpect(jsonPath("$.data.coverRevision").isString());
        assertThat(tripCoverImageRepository.existsById(trip.getId())).isTrue();
        var result = mockMvc.perform(get("/api/trips/{tripId}/cover", trip.getId())
                        .session(authenticatedSession))
                .andExpect(status().isOk())
                .andReturn();
        String etag = result.getResponse().getHeader("ETag");
        assertThat(etag).isNotBlank();
        mockMvc.perform(get("/api/trips/{tripId}/cover", trip.getId())
                        .header("If-None-Match", etag).session(authenticatedSession))
                .andExpect(status().isNotModified());
    }

    @Test
    void nonMemberCannotReadCover() throws Exception {
        Trip trip = createTrip("Cover test", "Sydney", LocalDate.of(2026, 10, 11),
                LocalDate.of(2026, 10, 13), user.getId());
        User outsider = userRepository.save(new User("cover-outsider@example.com", "encoded", "Outsider"));
        MockHttpSession session = new MockHttpSession();
        session.setAttribute("authenticatedUserId", outsider.getId());

        mockMvc.perform(get("/api/trips/{tripId}/cover", trip.getId()).session(session))
                .andExpect(status().isForbidden());
    }

    @org.junit.jupiter.api.AfterEach
    void cleanAlbum() {
        tripAlbumImageRepository.deleteAll();
    }

    private byte[] testPhoto() throws Exception {
        java.awt.image.BufferedImage image = new java.awt.image.BufferedImage(
                2, 2, java.awt.image.BufferedImage.TYPE_INT_RGB);
        java.io.ByteArrayOutputStream output = new java.io.ByteArrayOutputStream();
        javax.imageio.ImageIO.write(image, "png", output);
        return output.toByteArray();
    }

    @Test
    void albumIsEmptyForMember() throws Exception {
        Trip trip = createTrip("Album", "Sydney", LocalDate.of(2026, 10, 11),
                LocalDate.of(2026, 10, 13), user.getId());
        addMember(trip.getId(), user.getId());
        mockMvc.perform(get("/api/trips/{tripId}/album", trip.getId())
                .session(authenticatedSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").isEmpty());
    }

    @Test
    void albumUploadVisibleToMembersAndOnlyContributorCanDelete() throws Exception {
        Trip trip = createTrip("Album", "Sydney", LocalDate.of(2026, 10, 11),
                LocalDate.of(2026, 10, 13), user.getId());
        addMember(trip.getId(), user.getId());
        User member = userRepository.save(new User("album-member@example.com", "encoded", "Member"));
        addMember(trip.getId(), member.getId());
        MockHttpSession memberSession = new MockHttpSession();
        memberSession.setAttribute("authenticatedUserId", member.getId());

        mockMvc.perform(multipart("/api/trips/{tripId}/album", trip.getId())
                .file(new MockMultipartFile("file", "photo.png", "image/png", testPhoto()))
                .with(csrf()).session(authenticatedSession))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.canDelete").value(true));
        Long imageId = tripAlbumImageRepository.findAll().get(0).getId();

        mockMvc.perform(get("/api/trips/{tripId}/album", trip.getId())
                .session(memberSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].canDelete").value(false));
        mockMvc.perform(get("/api/trips/{tripId}/album/{id}", trip.getId(), imageId)
                .session(memberSession))
                .andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.content()
                        .contentType(MediaType.IMAGE_JPEG));
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                .delete("/api/trips/{tripId}/album/{id}", trip.getId(), imageId)
                .with(csrf()).session(memberSession))
                .andExpect(status().isForbidden());
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                .delete("/api/trips/{tripId}/album/{id}", trip.getId(), imageId)
                .with(csrf()).session(authenticatedSession))
                .andExpect(status().isNoContent());
        assertThat(tripAlbumImageRepository.count()).isZero();
    }

    @Test
    void albumRejectsOversizeAndNonMemberCannotRead() throws Exception {
        Trip trip = createTrip("Album", "Sydney", LocalDate.of(2026, 10, 11),
                LocalDate.of(2026, 10, 13), user.getId());
        addMember(trip.getId(), user.getId());
        mockMvc.perform(multipart("/api/trips/{tripId}/album", trip.getId())
                .file(new MockMultipartFile("file", "large.png", "image/png", new byte[2 * 1024 * 1024 + 1]))
                .with(csrf()).session(authenticatedSession))
                .andExpect(status().isBadRequest());
        assertThat(tripAlbumImageRepository.count()).isZero();

        User outsider = userRepository.save(new User("album-outsider@example.com", "encoded", "Outsider"));
        MockHttpSession outsiderSession = new MockHttpSession();
        outsiderSession.setAttribute("authenticatedUserId", outsider.getId());
        mockMvc.perform(get("/api/trips/{tripId}/album", trip.getId())
                .session(outsiderSession))
                .andExpect(status().isForbidden());
    }

    private Trip createTrip(
            String name,
            String destination,
            LocalDate startDate,
            LocalDate endDate,
            Long createdBy) {

        LocalDateTime now = LocalDateTime.now();

        Trip trip = new Trip();
        trip.setCreatedBy(createdBy);
        trip.setName(name);
        trip.setDestination(destination);
        trip.setStartDate(startDate);
        trip.setEndDate(endDate);
        trip.setGroupSize(2);
        trip.setCreatedAt(now);
        trip.setUpdatedAt(now);

        return tripRepository.save(trip);
    }

    private TripMember addMember(Long tripId, Long userId) {

        TripMember member = new TripMember();
        member.setTripId(tripId);
        member.setUserId(userId);
        member.setPersonalBudget(BigDecimal.ZERO);
        member.setJoinedAt(LocalDateTime.now());

        return tripMemberRepository.save(member);
    }

    @Test
    void getTrip_shouldReturn400_whenTripIdIsInvalid()
                throws Exception {

        mockMvc.perform(
                        get("/api/trips/abc")
                                .session(authenticatedSession)
                )
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success")
                        .value(false))
                .andExpect(jsonPath("$.message")
                        .value("Invalid request parameter"));
        }

    @Test
    void unknownApiEndpoint_shouldReturn404()
                throws Exception {

        mockMvc.perform(
                        get("/api/no-such-endpoint")
                                .session(authenticatedSession)
                )
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.success")
                        .value(false))
                .andExpect(jsonPath("$.message")
                        .value("Resource not found"));
        }
    @Test
    void tripResponses_shouldReportOwnerForAuthenticatedViewer() throws Exception {
        Trip trip = createTrip("Shared", "Sydney", LocalDate.of(2026, 10, 1),
                LocalDate.of(2026, 10, 3), user.getId());
        addMember(trip.getId(), user.getId());
        User member = userRepository.save(new User("invite-member@example.com", "encoded", "Member"));
        addMember(trip.getId(), member.getId());
        MockHttpSession memberSession = new MockHttpSession();
        memberSession.setAttribute("authenticatedUserId", member.getId());
        mockMvc.perform(get("/api/trips/{tripId}", trip.getId()).session(authenticatedSession))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.owner").value(true));
        mockMvc.perform(get("/api/trips/{tripId}", trip.getId()).session(memberSession))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.owner").value(false));
        mockMvc.perform(get("/api/trips").session(memberSession))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data[0].owner").value(false));
    }

}

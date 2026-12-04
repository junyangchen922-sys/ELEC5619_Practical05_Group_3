package com.elec5619.tripplanner;

import com.elec5619.tripplanner.model.Activity;
import com.elec5619.tripplanner.model.Trip;
import com.elec5619.tripplanner.model.TripAlbumImage;
import com.elec5619.tripplanner.model.TripInvitation;
import com.elec5619.tripplanner.model.TripMember;
import com.elec5619.tripplanner.model.User;
import com.elec5619.tripplanner.repository.ActivityRepository;
import com.elec5619.tripplanner.repository.TripAlbumImageRepository;
import com.elec5619.tripplanner.repository.TripInvitationRepository;
import com.elec5619.tripplanner.repository.TripMemberRepository;
import com.elec5619.tripplanner.repository.TripRepository;
import com.elec5619.tripplanner.repository.UserRepository;
import com.elec5619.tripplanner.service.InvitationRedeemService;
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

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Map;
import java.util.UUID;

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
class TripDetailsIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired UserRepository users;
    @Autowired TripRepository trips;
    @Autowired ActivityRepository activities;
    @Autowired TripAlbumImageRepository images;
    @Autowired TripMemberRepository members;
    @Autowired TripInvitationRepository invitations;
    @Autowired InvitationRedeemService redeem;

    private static final LocalDate START = LocalDate.of(2026, 11, 1);
    private static final LocalDate END = START.plusDays(5);
    private final JsonMapper json = JsonMapper.builder().build();
    private User owner;
    private User member;
    private Trip trip;
    private MockHttpSession session;

    @BeforeEach
    void setUp() {
        owner = user("Owner");
        member = user("Member");
        trip = new Trip();
        trip.setCreatedBy(owner.getId());
        trip.setName("Melbourne getaway");
        trip.setDestination("Melbourne, Australia");
        trip.setStartDate(START);
        trip.setEndDate(END);
        trip.setGroupSize(2);
        trip.setGroupBudget(new BigDecimal("3000.00"));
        trip.setCreatedAt(LocalDateTime.now());
        trip.setUpdatedAt(LocalDateTime.now());
        trip = trips.saveAndFlush(trip);
        join(owner);
        join(member);
        join(user("Third member"));
        session = session(owner);
    }

    @Test
    void ownerCanRenameAndShiftEveryStopWithoutLosingItsOtherFields() throws Exception {
        Activity first = stop(START, 2);
        Activity last = stop(END, 0);
        long previousVersion = first.getVersion();
        mvc.perform(put("/api/trips/" + trip.getId()).with(csrf()).session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(update("  After exams  ", START.plusDays(7), END.plusDays(7))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value("After exams"))
                .andExpect(jsonPath("$.data.startDate").value("2026-11-08"))
                .andExpect(jsonPath("$.data.endDate").value("2026-11-13"))
                .andExpect(jsonPath("$.data.memberCount").value(3))
                .andExpect(jsonPath("$.data.groupSize").value(2));

        Activity moved = activities.findById(first.getId()).orElseThrow();
        assertThat(moved.getActivityDate()).isEqualTo(START.plusDays(7));
        assertThat(activities.findById(last.getId()).orElseThrow().getActivityDate()).isEqualTo(END.plusDays(7));
        assertThat(moved.getVersion()).isGreaterThan(previousVersion);
        assertThat(moved.getName()).isEqualTo("Museum visit");
        assertThat(moved.getStartTime()).isEqualTo(LocalTime.of(10, 30));
        assertThat(moved.getSortOrder()).isEqualTo(2);
        assertThat(moved.getLocationName()).isEqualTo("Melbourne Museum");
        assertThat(moved.getLatitude()).isEqualByComparingTo("-37.803230");
        assertThat(moved.getLongitude()).isEqualByComparingTo("144.972349");
        assertThat(moved.getNotes()).isEqualTo("Keep the booking reference");
        assertThat(moved.getPhotoImage()).containsExactly((byte) 1, (byte) 2, (byte) 3);
        assertThat(moved.getCreatedBy()).isEqualTo(member.getId());
        assertThat(trip.getDestination()).isEqualTo("Melbourne, Australia");
        assertThat(trip.getGroupBudget()).isEqualByComparingTo("3000.00");
    }

    @Test
    void canShiftEarlierAndKeepActivitiesOnTheSameRelativeDay() throws Exception {
        Activity activity = stop(START.plusDays(2), 0);
        mvc.perform(put("/api/trips/" + trip.getId()).with(csrf()).session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(update(trip.getName(), START.minusDays(10), END.minusDays(10))))
                .andExpect(status().isOk());
        assertThat(activities.findById(activity.getId()).orElseThrow().getActivityDate())
                .isEqualTo(START.minusDays(8));
    }

    @Test
    void shorterTripRejectsTheEntireUpdateInsteadOfDroppingOrHidingStops() throws Exception {
        Activity first = stop(START, 0);
        Activity last = stop(END, 0);
        long version = first.getVersion();
        mvc.perform(put("/api/trips/" + trip.getId()).with(csrf()).session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(update("Must not save", START.plusDays(7), END.plusDays(6))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("Nothing was changed")));
        assertThat(trips.findById(trip.getId()).orElseThrow().getName()).isEqualTo("Melbourne getaway");
        assertThat(trip.getStartDate()).isEqualTo(START);
        assertThat(trip.getEndDate()).isEqualTo(END);
        assertThat(activities.findById(first.getId()).orElseThrow().getActivityDate()).isEqualTo(START);
        assertThat(activities.findById(last.getId()).orElseThrow().getActivityDate()).isEqualTo(END);
        assertThat(first.getVersion()).isEqualTo(version);
        assertThat(activities.findByTripIdOrderByActivityDateAscSortOrderAsc(trip.getId())).hasSize(2);
    }

    @Test
    void nameOnlyEditLeavesActivityDatesAndVersionsAlone() throws Exception {
        Activity activity = stop(START.plusDays(1), 0);
        TripAlbumImage photo = photo(trip.getId(), START);
        long version = activity.getVersion();
        mvc.perform(put("/api/trips/" + trip.getId()).with(csrf()).session(session)
                        .contentType(MediaType.APPLICATION_JSON).content(update("New name", START, END)))
                .andExpect(status().isOk());
        assertThat(activity.getActivityDate()).isEqualTo(START.plusDays(1));
        assertThat(activity.getVersion()).isEqualTo(version);
        assertThat(images.findById(photo.getId()).orElseThrow().getPhotoDate()).isEqualTo(START);
    }

    @Test
    void movingTripPastAnAlbumPhotoRejectsTheEntireEditWithoutChangingRecords() throws Exception {
        Activity activity = stop(START, 0);
        TripAlbumImage photo = photo(trip.getId(), START);
        long version = activity.getVersion();
        LocalDateTime updatedAt = trip.getUpdatedAt();
        LocalDateTime uploadedAt = photo.getCreatedAt();

        mvc.perform(put("/api/trips/" + trip.getId()).with(csrf()).session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(update("Must not save", START.plusDays(7), END.plusDays(7))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("Album photos dated 2026-11-01")))
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("Nothing was changed")));

        Trip unchanged = trips.findById(trip.getId()).orElseThrow();
        assertThat(unchanged.getName()).isEqualTo("Melbourne getaway");
        assertThat(unchanged.getStartDate()).isEqualTo(START);
        assertThat(unchanged.getEndDate()).isEqualTo(END);
        assertThat(unchanged.getUpdatedAt()).isEqualTo(updatedAt);
        assertThat(unchanged.getGroupBudget()).isEqualByComparingTo("3000.00");
        Activity unchangedActivity = activities.findById(activity.getId()).orElseThrow();
        assertThat(unchangedActivity.getActivityDate()).isEqualTo(START);
        assertThat(unchangedActivity.getVersion()).isEqualTo(version);
        TripAlbumImage unchangedPhoto = images.findById(photo.getId()).orElseThrow();
        assertThat(unchangedPhoto.getPhotoDate()).isEqualTo(START);
        assertThat(unchangedPhoto.getCreatedAt()).isEqualTo(uploadedAt);
        assertThat(unchangedPhoto.getImageData()).containsExactly((byte) 4, (byte) 5, (byte) 6);
    }

    @Test
    void shorteningTripCannotExcludeALaterAlbumPhotoEvenWhenActivitiesFit() throws Exception {
        Activity activity = stop(START, 0);
        TripAlbumImage photo = photo(trip.getId(), END);
        long version = activity.getVersion();

        mvc.perform(put("/api/trips/" + trip.getId()).with(csrf()).session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(update("Must not save", START, END.minusDays(1))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("2026-11-06")));

        assertThat(trip.getName()).isEqualTo("Melbourne getaway");
        assertThat(trip.getStartDate()).isEqualTo(START);
        assertThat(trip.getEndDate()).isEqualTo(END);
        assertThat(activity.getActivityDate()).isEqualTo(START);
        assertThat(activity.getVersion()).isEqualTo(version);
        assertThat(images.findById(photo.getId()).orElseThrow().getPhotoDate()).isEqualTo(END);
    }

    @Test
    void albumConflictIdentifiesDatesOnBothSidesOfTheProposedRange() throws Exception {
        photo(trip.getId(), START);
        photo(trip.getId(), END);

        mvc.perform(put("/api/trips/" + trip.getId()).with(csrf()).session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(update(trip.getName(), START.plusDays(1), END.minusDays(1))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("2026-11-01")))
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("2026-11-06")));
    }

    @Test
    void photoDatesOnTheNewInclusiveBoundariesRemainUnchanged() throws Exception {
        TripAlbumImage first = photo(trip.getId(), START.plusDays(1));
        TripAlbumImage last = photo(trip.getId(), END.minusDays(1));
        Activity activity = stop(START, 0);

        mvc.perform(put("/api/trips/" + trip.getId()).with(csrf()).session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(update(trip.getName(), START.plusDays(1), END.minusDays(1))))
                .andExpect(status().isOk());

        assertThat(activity.getActivityDate()).isEqualTo(START.plusDays(1));
        assertThat(images.findById(first.getId()).orElseThrow().getPhotoDate()).isEqualTo(START.plusDays(1));
        assertThat(images.findById(last.getId()).orElseThrow().getPhotoDate()).isEqualTo(END.minusDays(1));
        assertThat(trip.getGroupBudget()).isEqualByComparingTo("3000.00");
    }

    @Test
    void extendingTripPreservesAlbumMetadataAndActivityDates() throws Exception {
        TripAlbumImage first = photo(trip.getId(), START);
        TripAlbumImage last = photo(trip.getId(), END);
        Activity activity = stop(END, 0);
        long version = activity.getVersion();
        LocalDateTime uploadedAt = first.getCreatedAt();

        mvc.perform(put("/api/trips/" + trip.getId()).with(csrf()).session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(update(trip.getName(), START, END.plusDays(3))))
                .andExpect(status().isOk());

        TripAlbumImage saved = images.findById(first.getId()).orElseThrow();
        assertThat(saved.getPhotoDate()).isEqualTo(START);
        assertThat(saved.getCreatedAt()).isEqualTo(uploadedAt);
        assertThat(saved.getCaption()).isEqualTo("Trip memory");
        assertThat(saved.getUploadedBy()).isEqualTo(member.getId());
        assertThat(saved.getImageData()).containsExactly((byte) 4, (byte) 5, (byte) 6);
        assertThat(images.findById(last.getId()).orElseThrow().getPhotoDate()).isEqualTo(END);
        assertThat(activity.getActivityDate()).isEqualTo(END);
        assertThat(activity.getVersion()).isEqualTo(version);
        assertThat(trip.getEndDate()).isEqualTo(END.plusDays(3));
        assertThat(trip.getGroupBudget()).isEqualByComparingTo("3000.00");
    }

    @Test
    void undatedPhotosAndPhotosInAnotherTripDoNotBlockRescheduling() throws Exception {
        Trip other = new Trip();
        other.setCreatedBy(owner.getId());
        other.setName("Another trip");
        other.setDestination("Sydney");
        other.setStartDate(START);
        other.setEndDate(END);
        other.setGroupSize(1);
        other.setGroupBudget(BigDecimal.ZERO);
        other.setCreatedAt(LocalDateTime.now());
        other.setUpdatedAt(LocalDateTime.now());
        other = trips.saveAndFlush(other);
        TripAlbumImage unrelated = photo(other.getId(), START);
        TripAlbumImage undated = photo(trip.getId(), null);

        mvc.perform(put("/api/trips/" + trip.getId()).with(csrf()).session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(update(trip.getName(), START.plusDays(7), END.plusDays(7))))
                .andExpect(status().isOk());

        assertThat(trip.getStartDate()).isEqualTo(START.plusDays(7));
        assertThat(images.findById(undated.getId()).orElseThrow().getPhotoDate()).isNull();
        assertThat(images.findById(unrelated.getId()).orElseThrow().getPhotoDate()).isEqualTo(START);
    }

    @Test
    void aPastPlannedStartDateDoesNotPreventReschedulingAfterADelay() throws Exception {
        LocalDate originalStart = LocalDate.of(2000, 11, 1);
        LocalDate originalEnd = originalStart.plusDays(5);
        trip.setStartDate(originalStart);
        trip.setEndDate(originalEnd);
        trips.saveAndFlush(trip);
        Activity activity = stop(originalStart, 0);

        mvc.perform(put("/api/trips/" + trip.getId()).with(csrf()).session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(update(trip.getName(), originalStart.plusDays(1), originalEnd.plusDays(1),
                                originalStart, originalEnd)))
                .andExpect(status().isOk());

        assertThat(trip.getStartDate()).isEqualTo(originalStart.plusDays(1));
        assertThat(trip.getEndDate()).isEqualTo(originalEnd.plusDays(1));
        assertThat(activity.getActivityDate()).isEqualTo(originalStart.plusDays(1));
        assertThat(trip.getGroupBudget()).isEqualByComparingTo("3000.00");
    }

    @Test
    void staleDetailsCannotOverwriteASecondEdit() throws Exception {
        String stale = update("Stale browser", START.plusDays(1), END.plusDays(1));
        mvc.perform(put("/api/trips/" + trip.getId()).with(csrf()).session(session)
                        .contentType(MediaType.APPLICATION_JSON).content(update("Saved first", START, END)))
                .andExpect(status().isOk());
        mvc.perform(put("/api/trips/" + trip.getId()).with(csrf()).session(session)
                        .contentType(MediaType.APPLICATION_JSON).content(stale))
                .andExpect(status().isConflict());
        assertThat(trip.getName()).isEqualTo("Saved first");
        assertThat(trip.getStartDate()).isEqualTo(START);
    }

    @Test
    void rejectsMembersAnonymousUsersAndMissingCsrf() throws Exception {
        String body = update("Forbidden", START, END);
        mvc.perform(put("/api/trips/" + trip.getId()).with(csrf()).session(session(member))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isForbidden());
        mvc.perform(put("/api/trips/" + trip.getId()).with(csrf()).session(session(user("Outsider")))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isForbidden());
        mvc.perform(put("/api/trips/" + trip.getId()).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isUnauthorized());
        mvc.perform(put("/api/trips/" + trip.getId()).session(session)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isForbidden());
    }

    @Test
    void validatesNameDatesAndOriginalValues() throws Exception {
        for (String body : new String[] {
                update("  ", START, END), update("x".repeat(151), START, END),
                update("Bad range", END, START), "{}",
                "{\"name\":\"No original values\",\"startDate\":\"2026-11-01\",\"endDate\":\"2026-11-06\"}"
        }) {
            mvc.perform(put("/api/trips/" + trip.getId()).with(csrf()).session(session)
                            .contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isBadRequest());
        }
        assertThat(trip.getName()).isEqualTo("Melbourne getaway");
    }

    @Test
    void detailListAndInvitationUseJoinedMembersInsteadOfPlannedSize() throws Exception {
        mvc.perform(get("/api/trips/" + trip.getId()).session(session))
                .andExpect(jsonPath("$.data.memberCount").value(3))
                .andExpect(jsonPath("$.data.groupSize").value(2));
        mvc.perform(get("/api/trips").session(session))
                .andExpect(jsonPath("$.data[0].memberCount").value(3));

        TripInvitation invitation = new TripInvitation();
        invitation.setTripId(trip.getId());
        invitation.setCreatedBy(owner.getId());
        invitation.setCreatedAt(LocalDateTime.now());
        invitation.setToken(UUID.randomUUID().toString());
        invitations.saveAndFlush(invitation);
        User fourth = user("Fourth member");
        assertThat(redeem.redeemInvitation(invitation.getToken(), fourth.getId(), BigDecimal.ZERO).getMemberCount())
                .isEqualTo(4);
        // Redeeming twice is still one member.
        assertThat(redeem.redeemInvitation(invitation.getToken(), fourth.getId(), BigDecimal.ZERO).getMemberCount())
                .isEqualTo(4);
        members.delete(members.findByTripIdAndUserId(trip.getId(), fourth.getId()).orElseThrow());
        members.flush();
        mvc.perform(get("/api/trips").session(session))
                .andExpect(jsonPath("$.data[0].memberCount").value(3));
        assertThat(trip.getGroupSize()).isEqualTo(2);
    }

    private User user(String name) {
        return users.saveAndFlush(new User(UUID.randomUUID() + "@trip-edit.test", "encoded-password", name));
    }

    private void join(User user) {
        TripMember membership = new TripMember();
        membership.setTripId(trip.getId());
        membership.setUserId(user.getId());
        membership.setPersonalBudget(BigDecimal.ZERO);
        membership.setJoinedAt(LocalDateTime.now());
        members.saveAndFlush(membership);
    }

    private MockHttpSession session(User user) {
        MockHttpSession value = new MockHttpSession();
        value.setAttribute("authenticatedUserId", user.getId());
        return value;
    }

    private Activity stop(LocalDate date, int order) {
        Activity stop = new Activity();
        stop.setTripId(trip.getId());
        stop.setCreatedBy(member.getId());
        stop.setName("Museum visit");
        stop.setActivityType("ATTRACTION");
        stop.setActivityDate(date);
        stop.setStartTime(LocalTime.of(10, 30));
        stop.setSortOrder(order);
        stop.setLocationName("Melbourne Museum");
        stop.setLatitude(new BigDecimal("-37.803230"));
        stop.setLongitude(new BigDecimal("144.972349"));
        stop.setNotes("Keep the booking reference");
        stop.setPhotoImage(new byte[] {1, 2, 3});
        return activities.saveAndFlush(stop);
    }

    private String update(String name, LocalDate start, LocalDate end) {
        return update(name, start, end, START, END);
    }

    private String update(String name, LocalDate start, LocalDate end,
                          LocalDate expectedStart, LocalDate expectedEnd) {
        return json.writeValueAsString(Map.of("name", name, "startDate", start.toString(),
                "endDate", end.toString(), "expectedName", "Melbourne getaway",
                "expectedStartDate", expectedStart.toString(), "expectedEndDate", expectedEnd.toString()));
    }

    private TripAlbumImage photo(Long tripId, LocalDate date) {
        TripAlbumImage photo = new TripAlbumImage();
        photo.setTripId(tripId);
        photo.setUploadedBy(member.getId());
        photo.setPhotoDate(date);
        photo.setCaption("Trip memory");
        photo.setImageData(new byte[] {4, 5, 6});
        photo.setContentType("image/jpeg");
        return images.saveAndFlush(photo);
    }
}

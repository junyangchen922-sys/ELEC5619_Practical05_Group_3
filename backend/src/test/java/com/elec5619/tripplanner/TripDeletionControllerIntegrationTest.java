package com.elec5619.tripplanner;

import com.elec5619.tripplanner.model.*;
import com.elec5619.tripplanner.repository.*;
import com.elec5619.tripplanner.service.TripDeleted;
import com.elec5619.tripplanner.service.TripPresenceService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class TripDeletionControllerIntegrationTest {
    // Deliberately no enclosing test transaction: HTTP requests must commit or
    // roll back their own work, and concurrent requests need committed fixtures.
    private static final List<String> TRIP_TABLES = List.of(
            "settlement_transfers", "expenses", "activities", "trip_album_images",
            "trip_cover_images", "budget_allocations", "trip_invitations", "trip_members");
    private static final byte[] PHOTO = new byte[]{1, 2, 3, 4};

    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper mapper;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private PlatformTransactionManager transactionManager;
    @Autowired private UserRepository users;
    @Autowired private TripRepository trips;
    @Autowired private TripMemberRepository members;
    @Autowired private ActivityRepository activities;
    @Autowired private TripInvitationRepository invitations;
    @Autowired private TripCoverImageRepository covers;
    @Autowired private TripAlbumImageRepository album;
    @Autowired private BudgetAllocationRepository budgets;
    @Autowired private ExpenseRepository expenses;
    @Autowired private ExpenseSplitRepository splits;
    @Autowired private SettlementTransferRepository transfers;
    @Autowired private TripPresenceService presence;

    private User owner;
    private User member;
    private User outsider;
    private Graph target;
    private Graph unrelated;
    private Map<String, Long> originalCounts;
    private TransactionTemplate transaction;

    private record Graph(Trip trip, long activityId, List<Long> expenseIds, String invitationToken) {}

    @BeforeEach
    void setUp() {
        transaction = new TransactionTemplate(transactionManager);
        transaction.executeWithoutResult(status -> {
            String suffix = UUID.randomUUID().toString();
            owner = users.save(new User("delete-owner-" + suffix + "@example.com", "hash", "Owner"));
            member = users.save(new User("delete-member-" + suffix + "@example.com", "hash", "Member"));
            outsider = users.save(new User("delete-outsider-" + suffix + "@example.com", "hash", "Outsider"));
            target = createGraph();
            // Same owner, members and name: deletion must be scoped to the ID.
            unrelated = createGraph();
        });
        originalCounts = counts(target);
        assertThat(originalCounts).isEqualTo(Map.of(
                "trips", 1L, "activities", 1L, "trip_members", 2L,
                "trip_invitations", 2L, "trip_cover_images", 1L,
                "trip_album_images", 1L, "budget_allocations", 1L,
                "expenses", 2L, "expense_splits", 4L, "settlement_transfers", 3L));
    }

    @AfterEach
    void tearDown() {
        // Clean only this test's fixtures, even after a failed assertion.
        transaction.executeWithoutResult(status -> {
            for (Graph graph : List.of(target, unrelated)) {
                for (Long expenseId : graph.expenseIds()) {
                    jdbc.update("DELETE FROM expense_splits WHERE expense_id = ?", expenseId);
                }
                for (String table : TRIP_TABLES) {
                    jdbc.update("DELETE FROM " + table + " WHERE trip_id = ?", graph.trip().getId());
                }
                jdbc.update("DELETE FROM trips WHERE id = ?", graph.trip().getId());
                presence.onTripDeleted(new TripDeleted(graph.trip().getId()));
            }
            for (User user : List.of(owner, member, outsider)) {
                jdbc.update("DELETE FROM users WHERE id = ?", user.getId());
            }
        });
    }

    @Test
    void ownerDeletesEntireTripForEveryoneAndPreservesUnrelatedData() throws Exception {
        presence.heartbeat(target.trip().getId(), owner.getId(), null);
        presence.heartbeat(unrelated.trip().getId(), member.getId(), null);
        mvc.perform(deleteRequest(owner, target.trip().getName()))
                .andExpect(status().isNoContent()).andExpect(content().string(""));

        assertDeleted(target);
        assertIntact(unrelated);
        assertThat(presenceStates().containsKey(target.trip().getId())).isFalse();
        assertThat(presenceStates().containsKey(unrelated.trip().getId())).isTrue();
        assertAccountsRemain();
        for (User user : List.of(owner, member)) {
            mvc.perform(get(endpoint()).session(session(user))).andExpect(status().isNotFound());
            mvc.perform(get(endpoint() + "/activities").session(session(user)))
                    .andExpect(status().isNotFound());
            mvc.perform(get(endpoint() + "/activities/" + target.activityId() + "/photo").session(session(user)))
                    .andExpect(status().isNotFound());
            mvc.perform(get(endpoint() + "/cover").session(session(user))).andExpect(status().isNotFound());
            mvc.perform(get("/api/trips").session(session(user)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.length()").value(1))
                    .andExpect(jsonPath("$.data[0].id").value(unrelated.trip().getId()));
        }
        mvc.perform(get("/api/invitations/" + target.invitationToken()).session(session(outsider)))
                .andExpect(status().isNotFound());
        mvc.perform(post("/api/invitations/" + target.invitationToken() + "/redeem")
                        .session(session(outsider)).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"personalBudget\":100}"))
                .andExpect(status().isNotFound());
        assertDeleted(target);
    }

    @Test
    void membersAndOutsidersCannotDeleteEvenWithTheCorrectName() throws Exception {
        for (User user : List.of(member, outsider)) {
            mvc.perform(deleteRequest(user, target.trip().getName())).andExpect(status().isForbidden());
            assertIntact(target);
            assertIntact(unrelated);
        }
    }

    @Test
    void ownerIsDeterminedByCreatedByEvenWithoutAnOwnerMembershipRow() throws Exception {
        jdbc.update("DELETE FROM trip_members WHERE trip_id = ? AND user_id = ?",
                target.trip().getId(), owner.getId());
        mvc.perform(deleteRequest(owner, target.trip().getName())).andExpect(status().isNoContent());
        assertDeleted(target);
        assertIntact(unrelated);
    }

    @Test
    void deletionRequiresAuthenticationAndAValidCsrfToken() throws Exception {
        mvc.perform(delete(endpoint()).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content(body(target.trip().getName())))
                .andExpect(status().isUnauthorized());
        mvc.perform(delete(endpoint()).session(session(owner)).contentType(MediaType.APPLICATION_JSON)
                        .content(body(target.trip().getName())))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.data.code").value("CSRF_INVALID"));
        mvc.perform(deleteRequest(owner, target.trip().getName()).with(csrf().useInvalidToken()))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.data.code").value("CSRF_INVALID"));
        assertIntact(target);
        assertIntact(unrelated);
    }

    @Test
    void missingMalformedBlankAndNonStringConfirmationsAreRejected() throws Exception {
        for (String invalid : List.of("", "{", "{}", "null", "{\"confirmationName\":null}",
                "{\"confirmationName\":\"\"}", "{\"confirmationName\":\"  \\t\\n\"}",
                "{\"confirmationName\":123}", "{\"confirmationName\":true}",
                "{\"confirmationName\":[]}", "{\"confirmationName\":{}}", body("x".repeat(151)))) {
            mvc.perform(delete(endpoint()).session(session(owner)).with(csrf())
                            .contentType(MediaType.APPLICATION_JSON).content(invalid))
                    .andExpect(status().isBadRequest());
            assertIntact(target);
        }
    }

    @Test
    void confirmationMustMatchTheExactCurrentName() throws Exception {
        for (String mismatch : List.of("Another trip", target.trip().getName().toLowerCase(java.util.Locale.ROOT),
                " " + target.trip().getName(), target.trip().getName() + " ")) {
            mvc.perform(deleteRequest(owner, mismatch)).andExpect(status().isConflict());
            assertIntact(target);
        }

        String currentName = "Renamed trip — 京都";
        jdbc.update("UPDATE trips SET name = ? WHERE id = ?", currentName, target.trip().getId());
        mvc.perform(deleteRequest(owner, target.trip().getName())).andExpect(status().isConflict());
        assertIntact(target);
        mvc.perform(deleteRequest(owner, currentName)).andExpect(status().isNoContent());
        assertDeleted(target);
        assertIntact(unrelated);
    }

    @Test
    void missingTripAndRepeatedDeletionReturnNotFound() throws Exception {
        mvc.perform(delete("/api/trips/" + Long.MAX_VALUE).session(session(owner)).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(body(target.trip().getName())))
                .andExpect(status().isNotFound());
        assertIntact(target);
        mvc.perform(deleteRequest(owner, target.trip().getName())).andExpect(status().isNoContent());
        mvc.perform(deleteRequest(owner, target.trip().getName())).andExpect(status().isNotFound());
        assertDeleted(target);
        assertIntact(unrelated);
    }

    @Test
    void databaseFailureRollsBackAllDeletedChildrenAndAllowsRetry() throws Exception {
        presence.heartbeat(target.trip().getId(), owner.getId(), null);
        Object originalPresence = presenceStates().get(target.trip().getId());
        // The generated test schema has no associations/FKs. A scoped blocker
        // forces a real database error at the final trip deletion, after child
        // deletes have executed, without replacing any application component.
        String blocker = "trip_delete_blocker_" + UUID.randomUUID().toString().replace("-", "");
        jdbc.execute("CREATE TABLE " + blocker + " (trip_id BIGINT REFERENCES trips(id))");
        try {
            jdbc.update("INSERT INTO " + blocker + " (trip_id) VALUES (?)", target.trip().getId());
            mvc.perform(deleteRequest(owner, target.trip().getName()))
                    .andExpect(status().isInternalServerError());
            assertIntact(target);
            assertIntact(unrelated);
            assertAccountsRemain();
            assertThat(presenceStates().get(target.trip().getId())).isSameAs(originalPresence);
        } finally {
            jdbc.execute("DROP TABLE " + blocker);
        }
        mvc.perform(deleteRequest(owner, target.trip().getName())).andExpect(status().isNoContent());
        assertDeleted(target);
        assertIntact(unrelated);
        assertThat(presenceStates().containsKey(target.trip().getId())).isFalse();
    }

    @Test
    void concurrentOwnerDeletionsCommitOnceAndLeaveNoOrphans() throws Exception {
        var executor = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        try {
            var responses = new ArrayList<java.util.concurrent.Future<Integer>>();
            for (int i = 0; i < 2; i++) {
                responses.add(executor.submit(() -> {
                    ready.countDown();
                    if (!start.await(10, TimeUnit.SECONDS)) throw new IllegalStateException("Start timed out");
                    return mvc.perform(deleteRequest(owner, target.trip().getName()))
                            .andReturn().getResponse().getStatus();
                }));
            }
            assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            assertThat(List.of(responses.get(0).get(20, TimeUnit.SECONDS),
                    responses.get(1).get(20, TimeUnit.SECONDS))).containsExactlyInAnyOrder(204, 404);
            assertDeleted(target);
            assertIntact(unrelated);
            assertAccountsRemain();
        } finally {
            start.countDown();
            executor.shutdownNow();
            assertThat(executor.awaitTermination(10, TimeUnit.SECONDS)).isTrue();
        }
    }

    private MockHttpSession session(User user) {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute("authenticatedUserId", user.getId());
        return session;
    }

    private String endpoint() { return "/api/trips/" + target.trip().getId(); }

    private String body(String confirmationName) {
        return mapper.writeValueAsString(Map.of("confirmationName", confirmationName));
    }

    private MockHttpServletRequestBuilder deleteRequest(User user, String confirmationName) {
        return delete(endpoint()).session(session(user)).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(body(confirmationName));
    }

    private Map<String, Long> counts(Graph graph) {
        Map<String, Long> result = new LinkedHashMap<>();
        result.put("trips", jdbc.queryForObject("SELECT COUNT(*) FROM trips WHERE id = ?",
                Long.class, graph.trip().getId()));
        for (String table : TRIP_TABLES) {
            result.put(table, jdbc.queryForObject("SELECT COUNT(*) FROM " + table + " WHERE trip_id = ?",
                    Long.class, graph.trip().getId()));
        }
        // Query saved expense IDs, not a join to expenses: otherwise orphaned
        // splits would disappear from the assertion when expenses are deleted.
        long splitCount = 0;
        for (Long expenseId : graph.expenseIds()) {
            splitCount += jdbc.queryForObject("SELECT COUNT(*) FROM expense_splits WHERE expense_id = ?",
                    Long.class, expenseId);
        }
        result.put("expense_splits", splitCount);
        return result;
    }

    private void assertDeleted(Graph graph) {
        counts(graph).forEach((table, count) -> assertThat(count).as(table + " rows for deleted trip").isZero());
    }

    private void assertIntact(Graph graph) {
        assertThat(counts(graph)).isEqualTo(originalCounts);
        assertThat(jdbc.queryForObject("SELECT photo_image FROM activities WHERE id = ?",
                byte[].class, graph.activityId())).containsExactly(PHOTO);
        assertThat(jdbc.queryForObject("SELECT image_data FROM trip_cover_images WHERE trip_id = ?",
                byte[].class, graph.trip().getId())).containsExactly(PHOTO);
        assertThat(jdbc.queryForObject("SELECT image_data FROM trip_album_images WHERE trip_id = ?",
                byte[].class, graph.trip().getId())).containsExactly(PHOTO);
    }

    private void assertAccountsRemain() {
        for (User user : List.of(owner, member, outsider)) {
            assertThat(users.findById(user.getId())).isPresent()
                    .get().extracting(User::getEmail).isEqualTo(user.getEmail());
        }
    }

    private Map<?, ?> presenceStates() {
        return (Map<?, ?>) ReflectionTestUtils.getField(presence, "states");
    }

    private Graph createGraph() {
        Trip trip = new Trip();
        trip.setCreatedBy(owner.getId());
        trip.setName("Trip to delete");
        trip.setDestination("Sydney");
        // Deletion is also permitted once a trip has started.
        trip.setStartDate(LocalDate.now().minusDays(2));
        trip.setEndDate(LocalDate.now().plusDays(2));
        trip.setGroupSize(3);
        trip.setGroupBudget(new BigDecimal("500.00"));
        trip.setCreatedAt(LocalDateTime.now());
        trip.setUpdatedAt(LocalDateTime.now());
        trip = trips.saveAndFlush(trip);

        for (User user : List.of(owner, member)) {
            TripMember membership = new TripMember();
            membership.setTripId(trip.getId());
            membership.setUserId(user.getId());
            membership.setPersonalBudget(new BigDecimal("250.00"));
            membership.setJoinedAt(LocalDateTime.now());
            members.save(membership);
        }
        Activity activity = new Activity();
        activity.setTripId(trip.getId());
        activity.setCreatedBy(member.getId());
        activity.setName("Shared activity with a photo");
        activity.setActivityDate(trip.getStartDate());
        activity.setPhotoImage(PHOTO.clone());
        activity = activities.saveAndFlush(activity);

        String liveToken = null;
        for (boolean revoked : new boolean[]{false, true}) {
            TripInvitation invitation = new TripInvitation();
            invitation.setTripId(trip.getId());
            invitation.setCreatedBy(owner.getId());
            invitation.setToken(UUID.randomUUID().toString());
            invitation.setCreatedAt(LocalDateTime.now().minusDays(2));
            invitation.setExpiresAt(LocalDateTime.now().plusDays(revoked ? -1 : 1));
            invitation.setRevoked(revoked);
            invitations.save(invitation);
            if (!revoked) liveToken = invitation.getToken();
        }
        TripCoverImage cover = new TripCoverImage();
        cover.setTripId(trip.getId());
        cover.setContentType("image/jpeg");
        cover.setImageData(PHOTO.clone());
        covers.save(cover);
        TripAlbumImage image = new TripAlbumImage();
        image.setTripId(trip.getId());
        image.setUploadedBy(member.getId());
        image.setContentType("image/jpeg");
        image.setImageData(PHOTO.clone());
        album.save(image);
        budgets.save(new BudgetAllocation(trip.getId(), "Activities", new BigDecimal("100.00")));

        List<Long> expenseIds = new ArrayList<>();
        for (boolean attachedToActivity : new boolean[]{true, false}) {
            Expense expense = new Expense();
            expense.setTripId(trip.getId());
            expense.setActivityId(attachedToActivity ? activity.getId() : null);
            expense.setPaidBy(member.getId());
            expense.setDescription("Shared expense");
            expense.setAmount(new BigDecimal("100.00"));
            expense.setCategory(ExpenseCategory.values()[0]);
            expense = expenses.saveAndFlush(expense);
            expenseIds.add(expense.getId());
            for (User user : List.of(owner, member)) {
                splits.save(new ExpenseSplit(expense.getId(), user.getId(), new BigDecimal("50.00")));
            }
        }
        for (SettlementTransferStatus state : SettlementTransferStatus.values()) {
            SettlementTransfer transfer = new SettlementTransfer();
            transfer.setTripId(trip.getId());
            transfer.setPayerId(owner.getId());
            transfer.setRecipientId(member.getId());
            transfer.setAmount(new BigDecimal("10.00"));
            transfer.setStatus(state);
            if (state != SettlementTransferStatus.PROPOSED) transfer.setSentAt(LocalDateTime.now());
            if (state == SettlementTransferStatus.SETTLED) transfer.setReceivedAt(LocalDateTime.now());
            transfers.save(transfer);
        }
        return new Graph(trip, activity.getId(), List.copyOf(expenseIds), liveToken);
    }
}

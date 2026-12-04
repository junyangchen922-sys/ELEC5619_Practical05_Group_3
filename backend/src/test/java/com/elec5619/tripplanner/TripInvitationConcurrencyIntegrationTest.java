package com.elec5619.tripplanner;

import com.elec5619.tripplanner.dto.TripInvitationResponse;
import com.elec5619.tripplanner.model.Trip;
import com.elec5619.tripplanner.model.TripMember;
import com.elec5619.tripplanner.model.User;
import com.elec5619.tripplanner.repository.TripInvitationRepository;
import com.elec5619.tripplanner.repository.TripMemberRepository;
import com.elec5619.tripplanner.repository.TripRepository;
import com.elec5619.tripplanner.repository.UserRepository;
import com.elec5619.tripplanner.service.TripInvitationService;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class TripInvitationConcurrencyIntegrationTest {
    @Autowired TripRepository trips;
    @Autowired UserRepository users;
    @Autowired TripMemberRepository members;
    @Autowired TripInvitationRepository invitations;
    @Autowired TripInvitationService service;
    @Autowired PlatformTransactionManager transactionManager;

    // No enclosing test transaction: worker threads must see committed fixtures.
    @Test
    void concurrentMembersReceiveOneSharedLinkIncludingAfterRevocation() throws Exception {
        TransactionTemplate transaction = new TransactionTemplate(transactionManager);
        long[] ids = transaction.execute(status -> {
            User owner = users.saveAndFlush(new User(UUID.randomUUID() + "@example.com", "hash", "Owner"));
            User member = users.saveAndFlush(new User(UUID.randomUUID() + "@example.com", "hash", "Member"));
            Trip trip = new Trip();
            trip.setCreatedBy(owner.getId());
            trip.setName("Concurrent invitation trip");
            trip.setDestination("Sydney");
            trip.setStartDate(LocalDate.of(2026, 10, 1));
            trip.setEndDate(LocalDate.of(2026, 10, 3));
            trip.setGroupSize(2);
            trip.setCreatedAt(LocalDateTime.now());
            trip.setUpdatedAt(LocalDateTime.now());
            trip = trips.saveAndFlush(trip);
            for (User user : List.of(owner, member)) {
                TripMember membership = new TripMember();
                membership.setTripId(trip.getId());
                membership.setUserId(user.getId());
                membership.setPersonalBudget(BigDecimal.ZERO);
                membership.setJoinedAt(LocalDateTime.now());
                members.save(membership);
            }
            return new long[]{trip.getId(), owner.getId(), member.getId()};
        });
        try {
            TripInvitationResponse first = concurrentRequests(ids);
            service.revokeInvitation(ids[0], first.getId(), ids[1]);
            TripInvitationResponse replacement = concurrentRequests(ids);
            assertThat(replacement.getToken()).isNotEqualTo(first.getToken());
            assertThat(invitations.findById(first.getId()).orElseThrow().isRevoked()).isTrue();
        } finally {
            transaction.executeWithoutResult(status -> {
                invitations.deleteAll(invitations.findAll().stream()
                        .filter(invitation -> invitation.getTripId().equals(ids[0])).toList());
                invitations.flush();
                members.deleteAll(members.findByTripId(ids[0]));
                members.flush();
                trips.deleteById(ids[0]);
                trips.flush();
                users.deleteAllById(List.of(ids[1], ids[2]));
            });
        }
    }

    private TripInvitationResponse concurrentRequests(long[] ids) throws Exception {
        int callers = 8;
        var executor = Executors.newFixedThreadPool(callers);
        CountDownLatch ready = new CountDownLatch(callers);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<TripInvitationResponse>> futures = new ArrayList<>();
        try {
            for (int i = 0; i < callers; i++) {
                long userId = ids[1 + i % 2];
                futures.add(executor.submit(() -> {
                    ready.countDown();
                    if (!start.await(10, TimeUnit.SECONDS)) throw new IllegalStateException("Start timed out");
                    return service.createOrGetInvitation(ids[0], userId);
                }));
            }
            assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            TripInvitationResponse first = futures.get(0).get(20, TimeUnit.SECONDS);
            for (Future<TripInvitationResponse> future : futures) {
                TripInvitationResponse result = future.get(20, TimeUnit.SECONDS);
                assertThat(result.getId()).isEqualTo(first.getId());
                assertThat(result.getToken()).isEqualTo(first.getToken());
            }
            assertThat(invitations.findValidInvitationsByTripId(ids[0], LocalDateTime.now())).hasSize(1);
            return first;
        } finally {
            start.countDown();
            executor.shutdownNow();
            assertThat(executor.awaitTermination(10, TimeUnit.SECONDS)).isTrue();
        }
    }
}

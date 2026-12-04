package com.elec5619.tripplanner.service;

import com.elec5619.tripplanner.dto.PresenceMember;
import com.elec5619.tripplanner.dto.PresenceResponse;
import com.elec5619.tripplanner.model.User;
import com.elec5619.tripplanner.repository.TripMemberRepository;
import com.elec5619.tripplanner.repository.TripRepository;
import com.elec5619.tripplanner.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.server.ResponseStatusException;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Presence is scoped to one running server and expires when heartbeats stop. */
@Service
public class TripPresenceService {
    private static final Duration PRESENCE_TTL = Duration.ofSeconds(30);
    private static final int CHANGE_HISTORY_LIMIT = 100;

    private final TripRepository tripRepository;
    private final TripMemberRepository memberRepository;
    private final UserRepository userRepository;
    private final Clock clock;
    private final Map<Long, TripState> states = new ConcurrentHashMap<>();

    @Autowired
    public TripPresenceService(TripRepository tripRepository,
            TripMemberRepository memberRepository, UserRepository userRepository) {
        this(tripRepository, memberRepository, userRepository, Clock.systemUTC());
    }

    TripPresenceService(TripRepository tripRepository,
            TripMemberRepository memberRepository, UserRepository userRepository,
            Clock clock) {
        this.tripRepository = tripRepository;
        this.memberRepository = memberRepository;
        this.userRepository = userRepository;
        this.clock = clock;
    }

    public PresenceResponse heartbeat(Long tripId, Long userId, Long since) {
        // Serialize validation/insertion with removal for this trip: an in-flight
        // heartbeat must not recreate cached presence after deletion commits.
        TripState state = states.compute(tripId, (id, existing) -> {
            validateMembership(id, userId);
            return existing == null ? new TripState() : existing;
        });
        List<Long> others;
        long revision;
        boolean changed;
        synchronized (state) {
            Instant now = Instant.now(clock);
            state.lastSeen.entrySet().removeIf(entry ->
                    entry.getValue().plus(PRESENCE_TTL).isBefore(now));
            state.lastSeen.put(userId, now);
            others = state.lastSeen.keySet().stream()
                    .filter(id -> !id.equals(userId))
                    .sorted().toList();
            revision = state.revision;
            changed = changedSince(state, userId, since);
        }

        Map<Long, User> users = new HashMap<>();
        userRepository.findAllById(others).forEach(user -> users.put(user.getId(), user));
        List<PresenceMember> members = others.stream().map(id -> {
            User user = users.get(id);
            String name = user == null ? "Member " + id : user.getDisplayName();
            return new PresenceMember(id,
                    name == null || name.isBlank() ? "Member " + id : name);
        }).toList();
        return new PresenceResponse(revision, members, changed);
    }

    public void leave(Long tripId, Long userId) {
        validateMembership(tripId, userId);
        TripState state = states.get(tripId);
        if (state != null) {
            synchronized (state) {
                state.lastSeen.remove(userId);
            }
        }
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onItineraryChanged(TripItineraryChanged event) {
        states.compute(event.tripId(), (tripId, existing) -> {
            // An older write's after-commit callback can run after deletion.
            if (!tripRepository.existsById(tripId)) return null;
            TripState state = existing == null ? new TripState() : existing;
            synchronized (state) {
                state.revision++;
                state.changes.addLast(new Change(state.revision, event.actorId()));
                while (state.changes.size() > CHANGE_HISTORY_LIMIT) {
                    state.changes.removeFirst();
                }
            }
            return state;
        });
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onTripDeleted(TripDeleted event) {
        states.remove(event.tripId());
    }

    private boolean changedSince(TripState state, Long userId, Long since) {
        if (since == null || since >= state.revision) return false;
        if (state.changes.isEmpty()) return true;
        if (since < state.changes.peekFirst().revision() - 1) return true;
        return state.changes.stream().anyMatch(change ->
                change.revision() > since && !change.actorId().equals(userId));
    }

    private void validateMembership(Long tripId, Long userId) {
        if (!tripRepository.existsById(tripId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Trip not found");
        }
        if (!memberRepository.existsByTripIdAndUserId(tripId, userId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "User is not a member of this trip");
        }
    }

    private record Change(long revision, Long actorId) {}

    private static final class TripState {
        private final Map<Long, Instant> lastSeen = new HashMap<>();
        private final Deque<Change> changes = new ArrayDeque<>();
        private long revision;
    }
}

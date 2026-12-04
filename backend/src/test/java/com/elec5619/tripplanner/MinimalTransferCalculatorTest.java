package com.elec5619.tripplanner;

import com.elec5619.tripplanner.service.MinimalTransferCalculator;
import com.elec5619.tripplanner.service.MinimalTransferCalculator.Transfer;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class MinimalTransferCalculatorTest {

    @Test
    void calculate_shouldProposeNothing_whenAllBalancesAreZero() {
        assertThat(MinimalTransferCalculator.calculate(Map.of(1L, 0L, 2L, 0L)))
                .isEmpty();
    }

    @Test
    void calculate_shouldProposeOneTransfer_forASimpleTwoPersonDebt() {
        List<Transfer> transfers =
                MinimalTransferCalculator.calculate(Map.of(1L, -1000L, 2L, 1000L));

        assertThat(transfers).containsExactly(
                new Transfer(1L, 2L, new BigDecimal("10.00")));
    }

    @Test
    void calculate_shouldNetDownToNothing_whenBalancesFormACycle() {
        // AC-E7's own example: A owes B, B owes C, C owes A, each of the same
        // amount, so the net position of every member is already zero.
        List<Transfer> transfers = MinimalTransferCalculator.calculate(
                Map.of(1L, 0L, 2L, 0L, 3L, 0L));

        assertThat(transfers).isEmpty();
    }

    @Test
    void calculate_shouldSettleFourMembers_inAtMostThreeTransfers() {
        // Alice owes 40, Bob owes 10, Carol is owed 20, Dana is owed 30 — no
        // pair or triple here happens to net to zero on its own, so the true
        // minimum is members - 1 = 3.
        Map<Long, Long> balances = Map.of(1L, -4000L, 2L, -1000L, 3L, 2000L, 4L, 3000L);

        List<Transfer> transfers = MinimalTransferCalculator.calculate(balances);

        assertThat(transfers).hasSize(3);
        assertNetsToZero(transfers, balances);
    }

    @Test
    void calculate_shouldFindThreeTransfers_whenGreedyLargestFirstWouldNeedFour() {
        // Two balance groups that each independently net to zero: {1:-3, 2:+3}
        // needs 1 transfer, {3:-2, 4:-2, 5:+4} needs 2 (no two of those three
        // sum to zero on their own). True minimum across all five is 3.
        // Matching the largest debtor to the largest creditor regardless of
        // group (the simple greedy heuristic) pays the +4 creditor out of a
        // group-1 debtor first, leaving fragments that need a 4th transfer —
        // the search here must still find the grouped, 3-transfer minimum.
        Map<Long, Long> balances = Map.of(
                1L, -300L, 2L, 300L, 3L, -200L, 4L, -200L, 5L, 400L);

        List<Transfer> transfers = MinimalTransferCalculator.calculate(balances);

        assertThat(transfers).hasSize(3);
        assertNetsToZero(transfers, balances);
    }

    @Test
    void calculate_shouldStillClearEveryBalance_pastTheExactSearchLimit() {
        // AC-E7's minimality is bounded at EXACT_SEARCH_LIMIT outstanding
        // balances (NFR-1). Past it the result need not be the smallest set,
        // but it must still settle everyone, in at most one transfer each.
        int members = MinimalTransferCalculator.EXACT_SEARCH_LIMIT + 4;
        Map<Long, Long> balances = new java.util.TreeMap<>();
        long running = 0;

        for (long id = 1; id < members; id++) {
            long cents = id % 2 == 0 ? id * 250L : -id * 150L;
            balances.put(id, cents);
            running += cents;
        }

        balances.put((long) members, -running);

        List<Transfer> transfers = MinimalTransferCalculator.calculate(balances);

        assertThat(transfers).hasSizeLessThan(members);
        assertNetsToZero(transfers, balances);
    }

    private void assertNetsToZero(List<Transfer> transfers, Map<Long, Long> originalCents) {
        Map<Long, Long> net = new java.util.HashMap<>();
        originalCents.forEach((id, cents) -> net.put(id, 0L));

        for (Transfer transfer : transfers) {
            long cents = transfer.amount().movePointRight(2).longValueExact();
            net.merge(transfer.payerId(), cents, Long::sum);
            net.merge(transfer.recipientId(), -cents, Long::sum);
        }

        // Each person's transfers (paid out minus received) must exactly
        // cancel their original balance.
        originalCents.forEach((id, original) ->
                assertThat(net.get(id)).as("net effect for member %s", id).isEqualTo(-original));
    }
}

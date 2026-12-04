package com.elec5619.tripplanner.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * UC-E3 Settle Up: reduces a set of net balances to the smallest possible set
 * of transfers that brings every balance to zero (AC-E7).
 *
 * Matching the largest debtor to the largest creditor is not guaranteed to be
 * minimal: balances that split into independent zero-sum groups (e.g.
 * {-3, +3} and {-2, -2, +4}) settle in fewer transfers if each group is
 * resolved on its own than if the largest amounts are matched regardless of
 * group. This instead searches every way of cancelling an outstanding
 * balance against one of the opposite sign, which does guarantee a minimal
 * count up to the bound below.
 *
 * At each step the smallest remaining balance is the one resolved, and it is
 * always resolved against a partner it does not have to overpay — matching
 * it against any opposite-sign balance of equal or greater size can always
 * clear it exactly, which is what keeps every transfer amount tied to money
 * someone actually owed, rather than an arbitrary pass-through amount.
 *
 * The search costs roughly six to ten times more per added balance, which
 * puts it past NFR-1's 500 ms at around fourteen. AC-E7's minimality is
 * therefore bounded at {@link #EXACT_SEARCH_LIMIT} outstanding balances;
 * beyond that the largest debtor is matched against the largest creditor,
 * which still clears every balance in at most one transfer per person but
 * is not guaranteed to be the smallest such set.
 */
public final class MinimalTransferCalculator {

    /**
     * Outstanding balances, not trip members: a member who is square costs
     * nothing. Thirteen takes 49 ms, leaving an order of magnitude under
     * NFR-1's 500 ms; fourteen takes 310 ms, which does not.
     */
    public static final int EXACT_SEARCH_LIMIT = 13;

    private MinimalTransferCalculator() {
    }

    public record Transfer(Long payerId, Long recipientId, BigDecimal amount) {
    }

    /**
     * @param netBalanceCents positive means owed money, negative means owes
     *                        money; entries are dropped once they reach zero
     */
    public static List<Transfer> calculate(Map<Long, Long> netBalanceCents) {
        Map<Long, Long> balances = new TreeMap<>();

        netBalanceCents.forEach((userId, cents) -> {
            if (cents != 0L) {
                balances.put(userId, cents);
            }
        });

        List<Long> userIds = new ArrayList<>(balances.keySet());
        long[] amounts = new long[userIds.size()];

        for (int i = 0; i < userIds.size(); i++) {
            amounts[i] = balances.get(userIds.get(i));
        }

        if (userIds.size() > EXACT_SEARCH_LIMIT) {
            return largestAgainstLargest(amounts, userIds);
        }

        List<Transfer> current = new ArrayList<>();
        List<List<Transfer>> best = new ArrayList<>();
        best.add(null);

        search(amounts, userIds, current, best);

        return best.get(0) == null ? List.of() : best.get(0);
    }

    /**
     * Repeatedly sends as much as the larger of the two can absorb from the
     * biggest debtor to the biggest creditor. Each pass clears at least one
     * balance, so this ends in at most one transfer per person.
     */
    private static List<Transfer> largestAgainstLargest(long[] amounts, List<Long> userIds) {
        List<Transfer> transfers = new ArrayList<>();

        while (true) {
            int debtor = indexOfLowest(amounts);
            int creditor = indexOfHighest(amounts);

            if (amounts[debtor] == 0L || amounts[creditor] == 0L) {
                return transfers;
            }

            long settled = Math.min(-amounts[debtor], amounts[creditor]);
            amounts[debtor] += settled;
            amounts[creditor] -= settled;

            transfers.add(new Transfer(
                    userIds.get(debtor),
                    userIds.get(creditor),
                    BigDecimal.valueOf(settled, 2)));
        }
    }

    private static int indexOfLowest(long[] amounts) {
        int lowest = 0;

        for (int i = 1; i < amounts.length; i++) {
            if (amounts[i] < amounts[lowest]) {
                lowest = i;
            }
        }

        return lowest;
    }

    private static int indexOfHighest(long[] amounts) {
        int highest = 0;

        for (int i = 1; i < amounts.length; i++) {
            if (amounts[i] > amounts[highest]) {
                highest = i;
            }
        }

        return highest;
    }

    /**
     * Resolves the smallest remaining balance against every balance of the
     * opposite sign, keeping whichever complete settlement used the fewest
     * transfers (the standard minimal-transaction account-balancing search,
     * with smallest-first chosen as the tie-break that avoids unnecessary
     * pass-through amounts).
     */
    private static void search(
            long[] amounts,
            List<Long> userIds,
            List<Transfer> current,
            List<List<Transfer>> best
    ) {
        int i = indexOfSmallestNonZero(amounts);

        if (i == -1) {
            if (best.get(0) == null || current.size() < best.get(0).size()) {
                best.set(0, new ArrayList<>(current));
            }
            return;
        }

        for (int j = 0; j < amounts.length; j++) {
            if (j == i || amounts[j] == 0L || sameSign(amounts[i], amounts[j])) {
                continue;
            }

            long settled = -amounts[i];
            long original = amounts[i];
            amounts[j] += amounts[i];
            amounts[i] = 0L;

            current.add(transferFor(userIds.get(i), userIds.get(j), settled));
            search(amounts, userIds, current, best);
            current.remove(current.size() - 1);

            amounts[i] = original;
            amounts[j] -= original;
        }
    }

    private static int indexOfSmallestNonZero(long[] amounts) {
        int smallest = -1;

        for (int i = 0; i < amounts.length; i++) {
            if (amounts[i] == 0L) {
                continue;
            }

            if (smallest == -1 || Math.abs(amounts[i]) < Math.abs(amounts[smallest])) {
                smallest = i;
            }
        }

        return smallest;
    }

    private static boolean sameSign(long a, long b) {
        return (a < 0) == (b < 0);
    }

    private static Transfer transferFor(Long debtorId, Long otherId, long settledCents) {
        BigDecimal amount = BigDecimal.valueOf(Math.abs(settledCents), 2)
                .setScale(2, RoundingMode.UNNECESSARY);

        return settledCents > 0
                ? new Transfer(debtorId, otherId, amount)
                : new Transfer(otherId, debtorId, amount);
    }
}

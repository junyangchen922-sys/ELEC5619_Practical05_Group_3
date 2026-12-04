package com.elec5619.tripplanner;

import com.elec5619.tripplanner.exception.InvalidExpenseException;
import com.elec5619.tripplanner.service.ExpenseShareCalculator;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ExpenseShareCalculatorTest {

    @Test
    @DisplayName("AC-E4: an amount that divides evenly gives equal shares")
    void split_shouldGiveEqualShares_whenAmountDividesEvenly() {
        Map<Long, BigDecimal> shares =
                ExpenseShareCalculator.split(new BigDecimal("90.00"), List.of(1L, 2L, 3L));

        assertThat(shares.values())
                .containsExactly(new BigDecimal("30.00"), new BigDecimal("30.00"), new BigDecimal("30.00"));
    }

    @Test
    @DisplayName("AC-E4: leftover cents go to the lowest user IDs and shares sum to the full amount")
    void split_shouldAccountForFullAmount_whenAmountDoesNotDivideEvenly() {
        Map<Long, BigDecimal> shares =
                ExpenseShareCalculator.split(new BigDecimal("100.00"), List.of(7L, 3L, 5L));

        assertThat(shares).containsExactly(
                Map.entry(3L, new BigDecimal("33.34")),
                Map.entry(5L, new BigDecimal("33.33")),
                Map.entry(7L, new BigDecimal("33.33")));

        assertThat(shares.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add))
                .isEqualByComparingTo("100.00");
    }

    @Test
    void split_shouldGiveWholeAmount_whenSingleParticipant() {
        assertThat(ExpenseShareCalculator.split(new BigDecimal("12.5"), List.of(4L)))
                .containsExactly(Map.entry(4L, new BigDecimal("12.50")));
    }

    @Test
    void split_shouldNotDependOnSubmissionOrder() {
        assertThat(ExpenseShareCalculator.split(new BigDecimal("10.00"), List.of(2L, 1L, 3L)))
                .isEqualTo(ExpenseShareCalculator.split(new BigDecimal("10.00"), List.of(3L, 2L, 1L)));
    }

    @Test
    @DisplayName("AC-E5: zero participants is rejected")
    void split_shouldReject_whenNoParticipants() {
        assertThatThrownBy(() -> ExpenseShareCalculator.split(new BigDecimal("10.00"), List.of()))
                .isInstanceOf(InvalidExpenseException.class)
                .hasMessageContaining("participant");
    }
}

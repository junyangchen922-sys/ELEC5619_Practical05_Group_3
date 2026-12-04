package com.elec5619.tripplanner.destination;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;
import static org.assertj.core.api.Assertions.*;

class RecommendationRequestBindingTest {
    private final JsonMapper mapper = JsonMapper.builder().build();

    @Test void wholeNumberBindsWithoutDecimalCoercion() {
        assertThat(mapper.readValue("{\"groupSize\":2}", RecommendationRequest.class).groupSize())
                .isEqualTo(2);
    }

    @Test void fractionalStringAndOverflowCountsAreRejected() {
        for (String value : new String[]{"2.5", "2.0", "\"2\"", "2147483648"}) {
            assertThatThrownBy(() -> mapper.readValue("{\"groupSize\":" + value + "}",
                    RecommendationRequest.class)).isInstanceOf(RuntimeException.class);
        }
    }
    @Test void missingAndOutOfRangeCountsFailValidation() {
        for (Integer count : java.util.Arrays.asList(null, 0, -1, 101)) {
            var request = new RecommendationRequest("Sydney", count,
                    java.time.LocalDate.of(2026, 11, 1), java.time.LocalDate.of(2026, 11, 5),
                    new java.math.BigDecimal("3000"), null, "AUD");
            assertThatThrownBy(request::validated)
                    .isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
        }
    }
}

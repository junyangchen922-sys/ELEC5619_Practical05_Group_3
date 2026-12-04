package com.elec5619.tripplanner;

import com.elec5619.tripplanner.model.User;
import com.elec5619.tripplanner.repository.*;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class TripBudgetAllocationIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired UserRepository users;
    @Autowired TripRepository trips;
    @Autowired TripMemberRepository members;
    @Autowired BudgetAllocationRepository allocations;
    private MockHttpSession session;
    private Long userId;

    @BeforeEach void setup() {
        userId = users.saveAndFlush(new User(UUID.randomUUID() + "@example.com", "hash", "Budget owner")).getId();
        session = new MockHttpSession();
        session.setAttribute("authenticatedUserId", userId);
    }
    private String body(String groupBudget, String categories) {
        return "{\"name\":\"Budget trip\",\"destination\":\"Sydney\",\"startDate\":\"2026-10-01\","
                + "\"endDate\":\"2026-10-05\",\"groupSize\":3,\"personalBudget\":250,\"groupBudget\":"
                + groupBudget + (categories == null ? "" : ",\"budgetAllocations\":" + categories) + "}";
    }
    private ResultActions create(String budget, String categories) throws Exception {
        return mvc.perform(post("/api/trips").with(csrf()).session(session)
                .contentType(MediaType.APPLICATION_JSON).content(body(budget, categories)));
    }
    private Long createdId(String budget, String categories) throws Exception {
        String json = create(budget, categories).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        Number id = com.jayway.jsonpath.JsonPath.read(json, "$.data.id");
        return id.longValue();
    }
    @Test void savesAndReturnsAllocationsWithoutChangingPersonalBudget() throws Exception {
        Long id = createdId("1000", "{\"Transport\":100.25,\"Accommodation\":500,\"Food & Dining\":150,\"Activities\":50,\"Shopping\":0}");
        assertThat(allocations.findByTripId(id)).hasSize(5);
        assertThat(members.findByTripIdAndUserId(id, userId).orElseThrow().getPersonalBudget())
                .isEqualByComparingTo(new BigDecimal("250"));
        mvc.perform(get("/api/trips/{id}", id).session(session)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.budgetAllocations.Transport").value(100.25))
                .andExpect(jsonPath("$.data.budgetAllocations.Shopping").value(0));
        mvc.perform(get("/api/trips").session(session)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].budgetAllocations.Transport").value(100.25));
    }
    @Test void groupBudgetAndAllocationsAreOptional() throws Exception {
        for (String categories : new String[]{null, "null", "{}"}) {
            Long id = createdId("null", categories);
            assertThat(allocations.findByTripId(id)).isEmpty();
            assertThat(trips.findById(id).orElseThrow().getGroupBudget()).isNull();
        }
        assertThat(allocations.findByTripId(createdId("100", null))).isEmpty();
    }
    @Test void acceptsExactDecimalSumAndExplicitZero() throws Exception {
        Long id = createdId("0.30", "{\"Transport\":0.10,\"Shopping\":0.20}");
        assertThat(allocations.findByTripId(id)).hasSize(2);
        Long zero = createdId("0", "{\"Transport\":0}");
        assertThat(allocations.findByTripId(zero)).hasSize(1);
    }
    @Test void rejectsInvalidAllocationsBeforeWritingAnything() throws Exception {
        long tripCount = trips.count(), memberCount = members.count(), allocationCount = allocations.count();
        for (String categories : new String[]{"{\"Transport\":-1}", "{\"Transport\":0.001}",
                "{\"Transport\":null}", "{\"Other\":10}", "{\"Transport\":100.01}",
                "{\"Transport\":60,\"Shopping\":41}", "{\"Transport\":10000000000}"}) {
            create("100", categories).andExpect(status().isBadRequest());
            assertThat(trips.count()).isEqualTo(tripCount);
            assertThat(members.count()).isEqualTo(memberCount);
            assertThat(allocations.count()).isEqualTo(allocationCount);
        }
        create("null", "{\"Transport\":0}").andExpect(status().isBadRequest());
        assertThat(trips.count()).isEqualTo(tripCount);
    }
    @Test void rejectsGroupBudgetOutsideDatabasePrecision() throws Exception {
        create("0.001", "{}").andExpect(status().isBadRequest());
        create("10000000000", "{}").andExpect(status().isBadRequest());
    }
    @Test void requiresAuthentication() throws Exception {
        mvc.perform(post("/api/trips").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content(body("100", "{}"))).andExpect(status().isUnauthorized());
    }
    @Test void allocationsCannotBeReadByAnOutsider() throws Exception {
        Long id = createdId("100", "{\"Transport\":10}");
        MockHttpSession outsider = new MockHttpSession();
        Long otherId = users.saveAndFlush(new User(UUID.randomUUID() + "@example.com", "hash", "Outsider")).getId();
        outsider.setAttribute("authenticatedUserId", otherId);
        mvc.perform(get("/api/trips/{id}", id).session(outsider)).andExpect(status().isForbidden());
    }
}

package com.elec5619.tripplanner.destination;
import com.elec5619.tripplanner.model.User;
import com.elec5619.tripplanner.repository.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;
import java.util.UUID;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.any;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest @AutoConfigureMockMvc @ActiveProfiles("test") @Transactional
class TripDestinationIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired UserRepository users;
    @Autowired TripRepository trips;
    @Autowired ObjectMapper json;
    @MockitoBean DestinationIdentityService cities;
    User owner;
    DestinationLocation city=new DestinationLocation("Sydney","New South Wales","AU",-33.87,151.21,4L);
    @BeforeEach void setup() {
        owner=users.saveAndFlush(new User(UUID.randomUUID()+"@example.com","unused","Owner"));
        when(cities.verify(any())).thenReturn(city);
    }
    MockHttpSession session(User user) {
        var session=new MockHttpSession();session.setAttribute("authenticatedUserId",user.getId());
        session.setAttribute("authVersion",user.getAuthVersion());return session;
    }
    String body() {
        return """
            {"name":"Holiday","destination":"wrong label","startDate":"2026-12-01","endDate":"2026-12-05",
             "groupSize":2,"personalBudget":0,"destinationLocation":
             {"name":"Sydney","region":"wrong region","countryCode":"AU","latitude":0,"longitude":0,"providerId":4}}
            """;
    }
    long create() throws Exception {
        String response=mvc.perform(post("/api/trips").with(csrf()).session(session(owner))
                .contentType(MediaType.APPLICATION_JSON).content(body())).andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.destinationLocation.latitude").value(-33.87))
                .andExpect(jsonPath("$.data.destination").value(city.label()))
                .andReturn().getResponse().getContentAsString();
        return json.readTree(response).path("data").path("id").longValue();
    }
    @Test void createPersistsProviderIdentityAndReadReturnsIt() throws Exception {
        long id=create();
        assertThat(trips.findById(id).orElseThrow().getDestinationLocation()).isEqualTo(city);
        mvc.perform(get("/api/trips/"+id).session(session(owner))).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.destinationLocation.providerId").value(4));
    }
    @Test void nonOwnerCannotChangeLocationAndDoesNotCallProvider() throws Exception {
        long id=create();clearInvocations(cities);
        var other=users.saveAndFlush(new User(UUID.randomUUID()+"@example.com","unused","Other"));
        mvc.perform(put("/api/trips/"+id+"/destination").with(csrf()).session(session(other))
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(city)))
                .andExpect(status().isForbidden());
        verifyNoInteractions(cities);
        assertThat(trips.findById(id).orElseThrow().getDestinationLocation()).isEqualTo(city);
    }
    @Test void ownerCanConfirmLocationButCsrfAndValidationAreRequired() throws Exception {
        long id=create();
        String payload=json.writeValueAsString(city);
        mvc.perform(put("/api/trips/"+id+"/destination").session(session(owner))
                .contentType(MediaType.APPLICATION_JSON).content(payload)).andExpect(status().isForbidden());
        mvc.perform(put("/api/trips/"+id+"/destination").with(csrf()).session(session(owner))
                .contentType(MediaType.APPLICATION_JSON).content(payload)).andExpect(status().isOk());
        mvc.perform(put("/api/trips/"+id+"/destination").with(csrf()).session(session(owner))
                .contentType(MediaType.APPLICATION_JSON).content(payload.replace("-33.87","999")))
                .andExpect(status().isBadRequest());
    }
}

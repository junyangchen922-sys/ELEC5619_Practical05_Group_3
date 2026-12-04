package com.elec5619.tripplanner;

import com.elec5619.tripplanner.dto.*;
import com.elec5619.tripplanner.model.Trip;
import com.elec5619.tripplanner.service.*;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

class AdaptiveDraftPlacesTest {
    private final LlmService llm=mock(LlmService.class);
    private final DraftPlaceVerification verify=mock(DraftPlaceVerification.class);
    private final AdaptiveDraftPlaces service=new AdaptiveDraftPlaces(llm,verify,new ObjectMapper());
    private final PlaceCandidate seed=new PlaceCandidate("Incidental monument","City",31.3,120.6);
    private final PlaceCandidate first=new PlaceCandidate("Local highlight","City",31.31,120.61);
    private final PlaceCandidate second=new PlaceCandidate("Second highlight","City",31.32,120.62);
    private Trip trip() {
        Trip t=new Trip();t.setDestination("Suzhou, China");t.setStartDate(LocalDate.of(2026,12,1));
        t.setEndDate(t.getStartDate().plusDays(1)); return t;
    }
    private void suggestions(String scope) {
        when(verify.enabled()).thenReturn(true);
        when(llm.generateJson(anyString(),anyString(),anyMap())).thenReturn("""
                {"scope":"%s","places":[{"name":"Local highlight","alias":"One"},
                {"name":"Second highlight","alias":"Two"},{"name":"Unknown","alias":"Three"},
                {"name":"Unknown again","alias":"Four"}]}
                """.formatted(scope));
        when(verify.find(anyString(),anyString(),anyString(),any(),any(),anyInt())).thenReturn(Optional.empty());
        when(verify.find(eq("Local highlight"),anyString(),anyString(),eq("CN"),any(),anyInt())).thenReturn(Optional.of(first));
        when(verify.find(eq("Second highlight"),anyString(),anyString(),eq("CN"),any(),anyInt())).thenReturn(Optional.of(second));
    }
    @Test void retrievalMustSucceedBeforeAnyDiscoveryModelCall() {
        assertThatThrownBy(() -> service.select(trip(),null,null,List.of())).hasMessageContaining("No retrieved places");
        verifyNoInteractions(llm,verify);
    }
    @Test void verifiedHighlightsLeadAndUnverifiedSuggestionsNeverReachFinalPrompt() {
        suggestions("CITY");
        var result=service.select(trip(),"historic streets",null,List.of(seed));
        assertThat(result.places()).extracting(PlaceCandidate::name).containsExactly("Local highlight","Second highlight","Incidental monument");
        assertThat(result.highlightCount()).isEqualTo(2);
        verify(verify,times(4)).find(anyString(),anyString(),eq("Suzhou, China"),eq("CN"),eq(seed),eq(25));
    }
    @Test void regionalSelectionDoesNotFillGrasslandTripWithCityMonuments() {
        suggestions("REGION");
        var result=service.select(trip(),"regional nature trip",null,List.of(seed));
        assertThat(result.regional()).isTrue();assertThat(result.places()).hasSize(2).doesNotContain(seed);
        verify(verify,times(4)).find(anyString(),anyString(),anyString(),eq("CN"),eq(seed),eq(200));
    }
    @Test void tooFewVerifiedHighlightsFailsRatherThanSilentlyReturningLowQualitySeeds() {
        suggestions("CITY");
        when(verify.find(eq("Second highlight"),anyString(),anyString(),any(),any(),anyInt())).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.select(trip(),null,null,List.of(seed))).hasMessageContaining("Too few");
    }
    @Test void finalModelCannotIgnoreAllVerifiedHighlights() {
        var selection=new AdaptiveDraftPlaces.Selection(List.of(first,second,seed),false,2);
        assertThatThrownBy(() -> service.checkTravel(selection,List.of(activity(seed,9))))
                .hasMessageContaining("omitted the verified highlights");
    }
    @Test void regionalRoadTimeRejectsImpossibleGapAndAnnotatesFeasiblePlan() {
        var selection=new AdaptiveDraftPlaces.Selection(List.of(first,second),true,2);
        when(verify.drivingSeconds(anyList())).thenReturn(List.of(7200.0));
        assertThatThrownBy(() -> service.checkTravel(selection,List.of(activity(first,9),activity(second,10))))
                .hasMessageContaining("insufficient time");
        var accepted=service.checkTravel(selection,List.of(activity(first,9),activity(second,14)));
        assertThat(accepted.get(1).notes()).contains("assumes driving","120 minutes");
        assertThat(accepted.get(1).latitude()).isEqualByComparingTo(BigDecimal.valueOf(second.latitude()));
    }
    @Test void regionalRoutingFailureIsNotTreatedAsZeroTravelTime() {
        when(verify.drivingSeconds(anyList())).thenThrow(new IllegalStateException("Routing unavailable"));
        assertThatThrownBy(() -> service.checkTravel(new AdaptiveDraftPlaces.Selection(List.of(first,second),true),
                List.of(activity(first,9),activity(second,14)))).hasMessageContaining("Routing unavailable");
    }
    private ProposedActivity activity(PlaceCandidate p,int hour) {
        return new ProposedActivity(LocalDate.of(2026,12,1),LocalTime.of(hour,0),p.name(),"ATTRACTION",p.name(),
                BigDecimal.valueOf(p.latitude()),BigDecimal.valueOf(p.longitude()),"");
    }
}

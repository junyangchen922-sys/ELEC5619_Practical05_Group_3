package com.elec5619.tripplanner.destination;
import com.elec5619.tripplanner.service.*;
import com.elec5619.tripplanner.model.Trip;
import com.elec5619.tripplanner.dto.PlaceCandidate;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

class StoredCityGroundingTest {
    @Test void savedCityPointIsUsedForPoiSearchWithoutAnyNameLookup() {
        var photon=mock(PlaceSearchService.class);
        var cities=mock(CityFallbackService.class);
        var overpass=mock(OverpassPlaceService.class);
        var geo=mock(GeoapifyPlaceService.class);
        when(geo.enabled()).thenReturn(true);
        var poi=new PlaceCandidate("Suzhou Museum","CN",31.325,120.623);
        when(geo.search(eq(31.31),eq(120.62),anyList())).thenReturn(List.of(poi));
        var service=new DraftGroundingService(photon,cities,overpass,geo);
        var trip=new Trip();trip.setDestination("Suzhou, Jiangsu, China");
        trip.setDestinationLocation(new DestinationLocation("Suzhou","Jiangsu","CN",31.31,120.62,2L));
        assertThat(service.retrievePlaces(trip)).containsExactly(poi);
        verifyNoInteractions(photon,cities,overpass);
        verify(geo,atLeastOnce()).search(eq(31.31),eq(120.62),anyList());
    }
}

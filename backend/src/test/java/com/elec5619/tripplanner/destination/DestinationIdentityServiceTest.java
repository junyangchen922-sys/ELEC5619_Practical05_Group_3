package com.elec5619.tripplanner.destination;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class DestinationIdentityServiceTest {
    private final RestClient.Builder builder=RestClient.builder();
    private final MockRestServiceServer server=MockRestServiceServer.bindTo(builder).build();
    private final DestinationIdentityService service=new DestinationIdentityService(builder.build(),"https://test/cities");
    private String row(long id,String name,String country,String region,double lat,double lon) {
        return "{\"id\":"+id+",\"name\":\""+name+"\",\"country_code\":\""+country+"\",\"admin1\":\""+region
                +"\",\"feature_code\":\"PPLA\",\"latitude\":"+lat+",\"longitude\":"+lon+"}";
    }
    private void respond(String rows) { server.expect(anything()).andRespond(withSuccess("{\"results\":["+rows+"]}",MediaType.APPLICATION_JSON)); }
    @Test void chineseSameNameCitiesCannotBeResolvedByOrder() {
        respond(row(1,"Suzhou","CN","Anhui",33.63,116.98)+","+row(2,"Suzhou","CN","Jiangsu",31.31,120.62));
        assertThatThrownBy(() -> service.unique("Suzhou","CN",null)).hasMessageContaining("Choose a specific city");
        server.verify();
    }
    @Test void australianStateAndCountryArePreserved() {
        respond(row(3,"Sydney","CA","Nova Scotia",46.14,-60.19)+","+row(4,"Sydney","AU","New South Wales",-33.87,151.21));
        var found=service.unique("Sydney","AU","New South Wales");
        assertThat(found.label()).isEqualTo("Sydney, New South Wales, Australia");
        assertThat(found.latitude()).isEqualTo(-33.87);server.verify();
    }
    @Test void germanRegionIsProviderDataNotAChinaSpecificRule() {
        respond(row(5,"Frankfurt","DE","Brandenburg",52.35,14.55)+","+row(6,"Frankfurt","DE","Hesse",50.11,8.68));
        assertThat(service.unique("Frankfurt","DE","Hesse").providerId()).isEqualTo(6L);server.verify();
    }
    @Test void selectionUsesIdAndIgnoresForgedCoordinatesAndRegion() {
        respond(row(1,"Suzhou","CN","Anhui",33.63,116.98)+","+row(2,"Suzhou","CN","Jiangsu",31.31,120.62));
        var chosen=service.verify(new DestinationLocation("Suzhou","FORGED","CN",0.0,0.0,2L));
        assertThat(chosen.region()).isEqualTo("Jiangsu");assertThat(chosen.latitude()).isEqualTo(31.31);server.verify();
    }
    @Test void wrongProviderIdCannotBeSubstitutedWithFirstResult() {
        respond(row(1,"Suzhou","CN","Anhui",33.63,116.98));
        assertThatThrownBy(() -> service.verify(new DestinationLocation("Suzhou","Jiangsu","CN",31.31,120.62,2L)))
                .hasMessageContaining("Choose a specific city");server.verify();
    }
    @Test void unknownRegionCannotSelectANearbyCity() {
        respond(row(4,"Sydney","AU","New South Wales",-33.87,151.21));
        assertThatThrownBy(() -> service.unique("Sydney","AU","Wrong state")).hasMessageContaining("Choose a specific city");
        server.verify();
    }
    @Test void beijingMunicipalityMatchesTheNamedRegionWithoutSelectingOtherBeijings() {
        respond(row(1816671,"Beijing","CN","Shanxi",35.20917,110.73278)+","
                +row(1816670,"Beijing","CN","Beijing Municipality",39.9075,116.39723));
        var found=service.unique("Beijing","CN","Beijing");
        assertThat(found.providerId()).isEqualTo(1816670L);
        assertThat(found.region()).isEqualTo("Beijing Municipality");
        assertThat(found.latitude()).isEqualTo(39.9075);
        server.verify();
    }
    @Test void shanghaiMunicipalityKeepsTheProvidersCanonicalIdentity() {
        respond(row(10138757,"Shanghai","CN","Yunnan",27.0741,100.107)+","
                +row(1796236,"Shanghai","CN","Shanghai Municipality",31.22222,121.45806));
        var found=service.unique("Shanghai","CN","Municipality of Shanghai");
        assertThat(found.providerId()).isEqualTo(1796236L);
        assertThat(found.label()).isEqualTo("Shanghai, Shanghai Municipality, China");
        server.verify();
    }
    @Test void xianApostropheAndProvinceSuffixDoNotChangeTheVerifiedCoordinates() {
        respond(row(8527333,"Xi\u2019an","CN","Heilongjiang",44.57568,129.60863)+","
                +row(1790630,"Xi'an","CN","Shaanxi",34.25833,108.92861));
        var found=service.unique("Xi\u2019an","CN","Shaanxi Province");
        assertThat(found.providerId()).isEqualTo(1790630L);
        assertThat(found.name()).isEqualTo("Xi'an");
        assertThat(found.region()).isEqualTo("Shaanxi");
        assertThat(found.longitude()).isEqualTo(108.92861);
        server.verify();
    }
    @Test void regionNormalizationDoesNotConfuseShaanxiWithShanxi() {
        respond(row(1790630,"Xi'an","CN","Shaanxi",34.25833,108.92861));
        assertThatThrownBy(() -> service.unique("Xi'an","CN","Shanxi Province"))
                .hasMessageContaining("Choose a specific city");
        server.verify();
    }
    @Test void twoChengdusInSichuanStillRequireAnUnambiguousIdentity() {
        respond(row(1815286,"Chengdu","CN","Sichuan",30.66667,104.06667)+","
                +row(10198468,"Chengdu","CN","Sichuan",30.7673,102.121));
        assertThatThrownBy(() -> service.unique("Chengdu","CN","Sichuan Province"))
                .hasMessageContaining("Choose a specific city");
        server.verify();
    }
    @Test void municipalityNormalizationDoesNotResolveAnUnspecifiedRegionByOrder() {
        respond(row(1816670,"Beijing","CN","Beijing Municipality",39.9075,116.39723)+","
                +row(1816671,"Beijing","CN","Shanxi",35.20917,110.73278));
        assertThatThrownBy(() -> service.unique("Beijing","CN",null))
                .hasMessageContaining("Choose a specific city");
        server.verify();
    }
    @Test void harmlessDiacriticDifferencesMatchButPrefixesDoNot() {
        respond(row(3448439,"S\u00e3o Paulo","BR","S\u00e3o Paulo",-23.5475,-46.63611));
        var found=service.unique("Sao Paulo","BR","Sao Paulo");
        assertThat(found.providerId()).isEqualTo(3448439L);
        assertThat(found.name()).isEqualTo("S\u00e3o Paulo");
        server.verify();
    }
    @Test void similarCityPrefixCannotBeAcceptedAsTheRequestedCity() {
        respond(row(1790353,"Xianyang","CN","Shaanxi",34.33778,108.70261));
        assertThatThrownBy(() -> service.unique("Xian","CN","Shaanxi Province"))
                .hasMessageContaining("Choose a specific city");
        server.verify();
    }
    @Test void singaporeWithNoAdministrativeRegionProvidesGroundedFeedbackWithoutAcceptingTheWrongRegion() {
        respond(row(1880252,"Singapore","SG","",1.28967,103.85007));

        var failure=resolutionFailure("Singapore","SG","Central Singapore");

        assertThat(failure.reason()).isEqualTo("REGION_MISMATCH");
        assertThat(failure.candidates()).hasSize(1);
        var candidate=failure.candidates().get(0);
        assertThat(candidate.region()).isEmpty();
        assertThat(candidate.providerId()).isEqualTo(1880252L);
        assertThat(candidate.latitude()).isEqualTo(1.28967);
        server.verify(); // One response supplies both the rejection and its alternatives.
    }
    @Test void wellingtonFeedbackUsesTheProvidersRegionRatherThanInventingAnAliasRule() {
        respond(row(2179537,"Wellington","NZ","Wellington Region",-41.28664,174.77557));

        var failure=resolutionFailure("Wellington","NZ","Wellington");

        assertThat(failure.reason()).isEqualTo("REGION_MISMATCH");
        assertThat(failure.candidates()).extracting(DestinationLocation::region)
                .containsExactly("Wellington Region");
        assertThat(failure.candidates().get(0).longitude()).isEqualTo(174.77557);
        server.verify();
    }
    @Test void blankRegionCandidateIsExcludedWhenTheSameCityNameExistsInAnotherRegion() {
        respond(row(1,"Sydney","AU","",-33.86785,151.20732)+","
                +row(2,"Sydney","AU","New South Wales",-33.8,151.2));

        var failure=resolutionFailure("Sydney","AU","");

        assertThat(failure.reason()).isEqualTo("AMBIGUOUS_CITY");
        assertThat(failure.candidates()).extracting(DestinationLocation::providerId).containsExactly(2L);
        assertThat(failure.candidates().get(0).region()).isEqualTo("New South Wales");
        server.verify();
    }
    @Test void providerAliasSearchResultsAreOnlySuggestionsForANewCompleteOption() {
        respond(row(1735106,"George Town","MY","Penang",5.41123,100.33543));

        var failure=resolutionFailure("Penang","MY","Penang");

        assertThat(failure.reason()).isEqualTo("CITY_NOT_FOUND");
        assertThat(failure.candidates()).extracting(DestinationLocation::name).containsExactly("George Town");
        assertThat(failure.candidates().get(0).providerId()).isEqualTo(1735106L);
        server.verify();
    }
    @Test void ambiguousCanonicalLabelsAreExcludedEvenFromCorrectionCandidates() {
        respond(row(1581130,"Hanoi","VN","Hanoi",21.02450,105.84117)+","
                +row(8554466,"Hanoi","VN","Hanoi",20.32773,106.01208)+","
                +row(99,"Hanoi Village","VN","Hanoi",21.1,105.9));

        var failure=resolutionFailure("Hanoi","VN","Hanoi");

        assertThat(failure.reason()).isEqualTo("AMBIGUOUS_CITY");
        assertThat(failure.candidates()).extracting(DestinationLocation::providerId).containsExactly(99L);
        server.verify();
    }
    @Test void correctionCandidatesKeepTheCountryAndPopulatedPlaceSafetyChecks() {
        respond(row(1,"Penang","TH","Phuket",7.8,98.3)+","
                +row(1735107,"Penang","MY","Penang",5.39,100.24).replace("\"PPLA\"","\"ISL\"")+","
                +row(2,"Penang","MY","Penang",91,100.3)+","
                +row(1735106,"George Town","MY","Penang",5.41123,100.33543));

        var failure=resolutionFailure("Penang","MY","Penang");

        assertThat(failure.candidates()).extracting(DestinationLocation::providerId).containsExactly(1735106L);
        assertThat(failure.candidates()).allMatch(candidate -> "MY".equals(candidate.countryCode()));
        server.verify();
    }
    @Test void exactCityNamesArePreferredAndCorrectionFeedbackIsBoundedToFive() {
        var rows=new java.util.ArrayList<String>();
        for(int index=1;index<=6;index++) rows.add(row(index,"Sydney Village "+index,"AU","New South Wales",-33.8,151.2));
        rows.add(row(2147714,"Sydney","AU","New South Wales",-33.86785,151.20732));
        respond(String.join(",",rows));

        var failure=resolutionFailure("Sydney","AU","Wrong state");

        assertThat(failure.reason()).isEqualTo("REGION_MISMATCH");
        assertThat(failure.candidates()).hasSize(5);
        assertThat(failure.candidates().get(0).name()).isEqualTo("Sydney");
        assertThat(failure.candidates().get(0).providerId()).isEqualTo(2147714L);
        assertThatThrownBy(() -> failure.candidates().clear()).isInstanceOf(UnsupportedOperationException.class);
        server.verify();
    }
    private DestinationIdentityService.ResolutionException resolutionFailure(String city,String country,String region) {
        return org.junit.jupiter.api.Assertions.assertThrows(DestinationIdentityService.ResolutionException.class,
                () -> service.unique(city,country,region));
    }
}

package com.elec5619.tripplanner.dto.external;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
public record PhotonResponse(List<Feature> features) {
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Feature(Geometry geometry, Properties properties) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Geometry(List<Double> coordinates) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Properties(String name, String street, String city, String country) {}
}

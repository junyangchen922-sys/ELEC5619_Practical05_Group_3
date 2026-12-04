package com.elec5619.tripplanner.service;

import com.elec5619.tripplanner.dto.external.GeocodingResult;
import com.elec5619.tripplanner.exception.ExternalServiceException;
import com.elec5619.tripplanner.model.Coordinates;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriComponentsBuilder;

import java.util.List;
import java.util.Optional;

/**
 * Geocoding backed by the OpenWeatherMap direct geocoding API.
 *
 * INFRA-6: the API key is read from configuration and applied here, so it stays
 * server-side and never reaches the client.
 */
@Service
public class OpenWeatherGeocodingService implements GeocodingService {

    private static final Logger log = LoggerFactory.getLogger(OpenWeatherGeocodingService.class);

    private static final String SERVICE_NAME = "OpenWeatherMap Geocoding";
    private static final String BASE_URL = "https://api.openweathermap.org/geo/1.0/direct";

    private final RestClient restClient;
    private final String apiKey;

    public OpenWeatherGeocodingService(RestClient externalServiceRestClient,
                                       @Value("${weather.api.key}") String apiKey) {
        this.restClient = externalServiceRestClient;
        this.apiKey = apiKey;
    }

    @Override
    public Optional<Coordinates> resolve(String destination) {
        if (destination == null || destination.isBlank()) {
            return Optional.empty();
        }

        String uri = UriComponentsBuilder.fromUriString(BASE_URL)
                .queryParam("q", destination)
                .queryParam("limit", 1)
                .queryParam("appid", apiKey)
                .toUriString();

        try {
            List<GeocodingResult> results = restClient.get()
                    .uri(uri)
                    .retrieve()
                    .body(new ParameterizedTypeReference<List<GeocodingResult>>() {});

            if (results == null || results.isEmpty()) {
                log.info("Destination could not be resolved: {}", destination);
                return Optional.empty();
            }

            GeocodingResult first = results.get(0);
            if (first == null || first.getLat() == null || first.getLon() == null) {
                // A match without coordinates is the provider misbehaving rather than
                // the destination being unknown, so it degrades rather than resolving.
                throw new ExternalServiceException(SERVICE_NAME,
                        "Geocoding result carried no coordinates", null);
            }
            return Optional.of(new Coordinates(first.getLat(), first.getLon()));

        } catch (ExternalServiceException e) {
            throw e;
        } catch (Exception e) {
            // The cause's message carries the request URI, which contains appid, so log
            // the failure type instead. The key must never reach the logs.
            log.warn("Geocoding request failed for destination {}: {}",
                    destination, e.getClass().getSimpleName());
            throw new ExternalServiceException(SERVICE_NAME,
                    "Failed to resolve destination: " + destination, e);
        }
    }
}

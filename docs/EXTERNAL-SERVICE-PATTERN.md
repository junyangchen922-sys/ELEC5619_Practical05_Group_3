# External-Service Calling Pattern

## 1. Purpose

This document defines how the backend calls third-party services, so that Weather, Map, AI Draft and AI Review handle timeouts, retries, credentials and failure consistently.

It is the Infrastructure task referred to in Section 16 of `API-CONTRACT.md`.

Owner: Molin Li (INFRA-6)

Established during Weather (UC-W1) in Sprint 1 and intended for reuse by Map (UC-M2, UC-M3) in Sprint 2 and by AI Draft and AI Review (UC-D1, UC-R1) in Sprint 3.

---

## 2. Scope

The pattern applies to every call leaving the backend to a service the team does not control:

```text
Weather Service
Map / POI Service
LLM Service
```

The frontend never calls these directly. See `API-CONTRACT.md` Section 16.

---

## 3. HTTP Client

All outbound calls use the shared `RestClient` bean defined in:

```text
config/RestClientConfig.java
```

Bean name:

```text
externalServiceRestClient
```

Timeouts are applied on the bean rather than per call site:

| Setting | Value |
| --- | --- |
| Connect timeout | 3 seconds |
| Read timeout | 5 seconds |

Modules inject the bean by constructor rather than building their own client, so that a change to the timeout policy takes effect everywhere.

```java
public WeatherService(RestClient externalServiceRestClient, ...) {
    this.restClient = externalServiceRestClient;
}
```

---

## 4. Credentials

API keys are declared in `application.properties` with an environment-variable placeholder and no default:

```properties
weather.api.key=${WEATHER_API_KEY:}
llm.api.key=${LLM_API_KEY:}
```

Keys are read into the service that needs them:

```java
@Value("${weather.api.key}") String apiKey
```

Rules:

- A real key is never committed. Each member supplies their own through their run configuration.
- A key is never returned to the client, placed in a response body, or logged.
- A key is applied in the backend at the point of the outbound request only.

This realises `NFR-3` in `Requirements-Specification.md`.

---

## 5. Failure Type

Every provider failure is wrapped in:

```text
exception/ExternalServiceException.java
```

It carries the name of the service that failed, so a caller handling several dependencies can tell them apart.

```java
throw new ExternalServiceException(SERVICE_NAME, "Forecast request failed", e);
```

The integration layer catches the client's own exception types and rethrows this one, so that callers depend on one type rather than on the HTTP client in use.

`ExternalServiceException` is deliberately **not** handled in `GlobalExceptionHandler`. The correct response differs per module — some degrade, some fail — so the decision belongs to the calling service.

---

## 6. Empty Result Versus Failure

An empty result and a failure are distinct outcomes and must not be conflated.

| Outcome | Meaning | Representation |
| --- | --- | --- |
| Empty result | The provider answered, and the answer is that nothing matched | `Optional.empty()` or an empty collection |
| Failure | The provider could not be reached, timed out, or returned an unusable response | `ExternalServiceException` |

A search that finds nothing is a valid answer. Treating it as a failure would tell the user the service is down when it is working correctly.

This distinction is required by `AC-W6` for Weather and by `AC-M7` for Map.

---

## 7. Degradation

Each module decides how it degrades when a dependency fails. The decision is recorded in `Requirements-Specification.md` under `NFR-4` and is not made by this pattern.

| Module | On failure |
| --- | --- |
| Weather | Soft. The itinerary renders in full; the weather area reports unavailability and offers retry (`AC-W5`). |
| Map | Soft. The itinerary remains usable; the map reports unavailability. |
| Place search | Soft. Activities can still be added manually. |
| AI Draft | Hard. No proposal is produced when POI data is unavailable (`FR-D2`). |
| LLM | Soft. Manual planning remains fully functional. |

Where a module degrades softly, the failure is reported inside a successful HTTP response rather than as an error status, so that the client's error handling does not intercept it and suppress the rest of the view. Weather does this through the `status` field of `WeatherResponse`; see `API-CONTRACT.md` Section 6.1.

---

## 8. Caching

Responses that remain valid for a period are cached so that a repeat request does not reach the provider.

Caching is enabled in:

```text
config/CacheConfig.java
```

`@EnableCaching` is placed on that class rather than on the application class, because Spring Boot 4 test slices scan the application class and fail when they find it without a `CacheManager` in the slice's context.

The store is configured in `application.properties`:

```properties
spring.cache.type=caffeine
spring.cache.cache-names=weather
spring.cache.caffeine.spec=maximumSize=500,expireAfterWrite=3h
```

Modules cache at the service method, keyed by the inputs that determine the result:

```java
@Cacheable(value = "weather",
           key = "#destination + ':' + #startDate + ':' + #endDate",
           unless = "#result.status != T(com.elec5619.tripplanner.dto.WeatherStatus).OK")
```

A failed result must not be cached. Caching it would keep returning the failure after the provider recovers, which defeats the retry the user is offered.

---

## 9. Retries

No automatic retry is performed at present.

The timeouts in Section 3 are short enough that a hanging provider does not hold up the response, and every soft-degrading module offers the user an explicit retry instead. Automatic retry is deferred until a module is identified that cannot offer one — most likely AI Draft, where a failure has no fallback path.

---

## 10. Adding a New Integration

1. Inject `externalServiceRestClient`; do not build a client.
2. Read the key from configuration; do not hard-code it.
3. Declare a response DTO under `dto/external/` with `@JsonIgnoreProperties(ignoreUnknown = true)`, carrying only the fields the module uses.
4. Wrap provider failures in `ExternalServiceException`.
5. Return an empty result rather than an exception when the provider answers with nothing.
6. Decide the module's degradation behaviour and record it under `NFR-4`.
7. Cache successful results only, keyed by the request inputs.

---

## 11. Reference Implementation

Weather is the worked example of this pattern:

```text
config/RestClientConfig.java
config/CacheConfig.java
exception/ExternalServiceException.java
dto/external/GeocodingResult.java
dto/external/ForecastResponse.java
service/GeocodingService.java
service/OpenWeatherGeocodingService.java
service/WeatherService.java
```

`GeocodingService` also shows the second convention worth reusing: where a capability is expected to be delivered by another member later, the consumer depends on an interface and supplies its own implementation in the meantime. Weather resolves destinations through `OpenWeatherGeocodingService` in Sprint 1; if `UC-M3` delivers POI-based geocoding in Sprint 2, it can supply an alternative implementation without Weather changing.
package com.elec5619.tripplanner.destination;

import java.math.BigDecimal;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import static com.elec5619.tripplanner.destination.DestinationRecommendationGateway.*;

@Service
public class DestinationRecommendationService {
    private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(DestinationRecommendationService.class);
    private final List<DestinationRecommendationGateway> gateways;
    public DestinationRecommendationService(List<DestinationRecommendationGateway> gateways) {
        this.gateways = List.copyOf(gateways);
    }
    public record Status(boolean available, String message) {}
    public record Result(List<Option> options) {}

    public Status status() {
        boolean ready = gateways.size() == 1 && gateways.get(0).available();
        return new Status(ready, ready ? "Destination recommendations are available."
                : "AI destination recommendations are not configured on this server. You can still discover destinations on Home.");
    }
    public Result recommend(RecommendationRequest input) {
        if (input == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A travel brief is required.");
        RecommendationRequest request = input.validated();
        if (!status().available()) throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                "AI destination recommendations are not available yet. Browse destinations on Home.");
        try {
            return new Result(validate(request, gateways.get(0).recommend(request)));
        } catch (Failure failure) {
            throw switch (failure.kind()) {
                case TIMEOUT -> new ResponseStatusException(HttpStatus.GATEWAY_TIMEOUT,
                        "PLACE_VERIFICATION".equals(failure.diagnostic())
                                ? "City verification timed out. Retry with the same details within five minutes to reuse the generated proposal."
                                : "Recommendations took too long. Please try again later.");
                case RATE_LIMITED -> new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,
                        "The recommendation limit has been reached. Please try again later.");
                case UNAVAILABLE -> new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                        "PLACE_VERIFICATION".equals(failure.diagnostic())
                                ? "City verification is unavailable. Retry with the same details within five minutes to reuse the generated proposal."
                                : "The recommendation service is temporarily unavailable.");
                case INVALID_RESPONSE -> invalidResponse(failure.diagnostic());
                case NO_MATCHES -> new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,
                        "We could not find three suitable options. Try a larger budget, different dates or a wider country filter.");
            };
        }
    }
    private static List<Option> validate(RecommendationRequest request, List<Option> options) {
        if (options == null || options.size() != 3) throw invalidResponse("OPTION_COUNT");
        String countryFilter = DestinationCountries.countryCode(request.country());
        var names = new HashSet<String>();
        for (Option option : options) {
            validatePlan(request, option);
            if (countryFilter != null && !countryFilter.equals(option.verifiedCountryCode()))
                throw invalidResponse("COUNTRY_MISMATCH");
            if (option == null || !text(option.destination(), 255) || !text(option.reason(), 1500)
                    || !amount(option.budgetMin()) || !amount(option.budgetMax())
                    || option.budgetMax().compareTo(option.budgetMin()) < 0
                    || option.verifiedCountryCode() == null
                    || !java.util.Arrays.asList(Locale.getISOCountries()).contains(option.verifiedCountryCode())
                    || (countryFilter != null && !countryFilter.equals(option.verifiedCountryCode()))
                    || !"AUD".equals(option.currency())
                    || !names.add(option.destination().strip().toLowerCase(Locale.ROOT))
                    || option.route() == null || option.route().isEmpty() || option.route().size() > 30
                    || option.route().stream().anyMatch(stop -> !text(stop, 300))) throw invalidResponse("OPTION_FIELDS");
        }
        // Return only the defined display fields; never accept trip dates or budgets from a model.
        return options.stream()
                .sorted(java.util.Comparator.comparing((Option option) ->
                        option.budgetMax().subtract(request.budget()).max(BigDecimal.ZERO)))
                .map(option -> new Option(option.destination().strip(), option.reason().strip(),
                option.budgetMin(), option.budgetMax(), "AUD", option.route().stream().map(String::strip).toList(),
                option.verifiedCountryCode(), List.copyOf(option.days()), List.copyOf(option.costs()), option.destinationLocation())).toList();
    }
    static final List<String> COST_CATEGORIES = List.of("RETURN_TRANSPORT", "ACCOMMODATION", "MEALS", "LOCAL_TRANSPORT", "ACTIVITIES");
    private static void validatePlan(RecommendationRequest request, Option option) {
        int count = (int) java.time.temporal.ChronoUnit.DAYS.between(request.startDate(), request.endDate()) + 1;
        if (option == null || option.days() == null || option.days().size() != count
                || option.costs() == null || option.costs().size() != COST_CATEGORIES.size()) throw invalidResponse("DAY_OR_COST_COUNT");
        for (int i = 0; i < count; i++) {
            DayPlan day = option.days().get(i);
            if (day == null || day.day() != i + 1 || !text(day.summary(), 200)) throw invalidResponse("DAY_NUMBERING");
        }
        var categories = new HashSet<String>();
        BigDecimal low = BigDecimal.ZERO, high = BigDecimal.ZERO;
        for (CostEstimate cost : option.costs()) {
            if (cost == null || !COST_CATEGORIES.contains(cost.category()) || !categories.add(cost.category())
                    || !amount(cost.min()) || !amount(cost.max()) || cost.min().compareTo(cost.max()) > 0
                    || !text(cost.basis(), 200)) throw invalidResponse("COST_CATEGORY_OR_RANGE");
            low = low.add(cost.min()); high = high.add(cost.max());
        }
        if (option.budgetMin() == null || option.budgetMax() == null
                || low.compareTo(option.budgetMin()) != 0 || high.compareTo(option.budgetMax()) != 0) throw invalidResponse("COST_TOTAL_MISMATCH");
    }
    private static boolean text(String value, int limit) { return value != null && !value.isBlank() && value.length() <= limit; }
    private static boolean amount(BigDecimal value) {
        return value != null && value.signum() >= 0 && value.scale() <= 2
                && value.compareTo(new BigDecimal("9999999999.99")) <= 0;
    }
    private static ResponseStatusException invalidResponse(String check) {
        log.warn("Recommendation validation failed: check={}", check);
        String message = switch (check) {
            case "COUNTRY_MISMATCH" -> "The generated destinations did not match your country filter. Please try again.";
            case "DAY_OR_COST_COUNT", "DAY_NUMBERING" -> "The generated options did not include a complete daily plan and cost breakdown. Please try again.";
            case "CITY_NOT_VERIFIED" -> "A suggested city could not be verified by the place search service. Please try again.";
            case "DUPLICATE_DESTINATION" -> "The service returned repeated destinations instead of three different options. Please try again.";
            case "COST_CATEGORY_OR_RANGE", "COST_TOTAL_MISMATCH", "AMOUNT_TYPE", "AMOUNT_RANGE" -> "The generated cost breakdown was inconsistent. Please try again.";
            default -> "The recommendation service returned incomplete options. Please try again later.";
        };
        return new ResponseStatusException(HttpStatus.BAD_GATEWAY, message);
    }
}

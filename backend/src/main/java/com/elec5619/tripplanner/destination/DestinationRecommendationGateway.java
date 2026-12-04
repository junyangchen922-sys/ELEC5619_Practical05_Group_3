package com.elec5619.tripplanner.destination;

import java.math.BigDecimal;
import com.fasterxml.jackson.annotation.JsonIgnore;
import java.util.List;

/** Integration seam for the shared LlmService from PR #45.
 * Implementations must enforce HTTP timeouts, provider quotas, destination/country
 * grounding, and budget assumptions. Do not register a sample-data implementation.
 * This interface deliberately contains no vendor-specific request or model names.
 */
public interface DestinationRecommendationGateway {
    boolean available();
    List<Option> recommend(RecommendationRequest request) throws Failure;

    /** Country code is adapter-verified metadata, excluded from public JSON. */
    record Option(String destination, String reason, BigDecimal budgetMin,
                  BigDecimal budgetMax, String currency, List<String> route,
                  @JsonIgnore String verifiedCountryCode, List<DayPlan> days,
                  List<CostEstimate> costs, DestinationLocation destinationLocation) {
        public Option(String destination,String reason,BigDecimal budgetMin,BigDecimal budgetMax,String currency,
                      List<String> route,String verifiedCountryCode,List<DayPlan> days,List<CostEstimate> costs) {
            this(destination,reason,budgetMin,budgetMax,currency,route,verifiedCountryCode,days,costs,null);
        }
    }
    record DayPlan(int day, String summary) {}
    record CostEstimate(String category, BigDecimal min, BigDecimal max, String basis) {}
    enum FailureKind { TIMEOUT, RATE_LIMITED, UNAVAILABLE, INVALID_RESPONSE, NO_MATCHES }
    final class Failure extends Exception {
        private final FailureKind kind;
        private final String diagnostic;
        public Failure(FailureKind kind) { this(kind, "UNSPECIFIED"); }
        public Failure(FailureKind kind, String diagnostic) {
            super("Destination provider failed"); this.kind = kind; this.diagnostic = diagnostic;
        }
        public String diagnostic() { return diagnostic; }
        public FailureKind kind() { return kind; }
    }
}

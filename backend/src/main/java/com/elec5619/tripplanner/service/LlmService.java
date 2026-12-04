package com.elec5619.tripplanner.service;

import com.elec5619.tripplanner.exception.ExternalServiceException;

import java.util.Map;

/**
 * The LLM Service that UC-D1 and UC-R1 name as an external actor.
 *
 * Drafting depends on this abstraction rather than on a particular provider,
 * the same shape GeocodingService takes for Weather. FailoverLlmService is
 * the one bean: Claude when a Claude key is configured, with Gemini behind it,
 * and Gemini alone otherwise.
 *
 * The contract is deliberately narrow. Callers ask for JSON conforming to a
 * schema and get the model's answer as text; interpreting that answer is the
 * caller's job, because whether a syntactically valid response is a usable
 * itinerary is a domain question (UC-D1 E2), not a transport one.
 */
public interface LlmService {

    /**
     * Sends one request and returns the model's response.
     *
     * @param systemInstruction how the model should behave, kept separate from
     *        the trip data so the two are never confused for each other
     * @param prompt the assembled trip context and the member's brief
     * @param responseSchema the JSON Schema the response must conform to,
     *        which the provider enforces during generation
     * @return the response text, which is JSON matching responseSchema
     * @throws ExternalServiceException when the provider is unreachable, times
     *         out, refuses the request or returns nothing usable. UC-D1 E1
     *         turns this into "drafting is temporarily unavailable"; nothing is
     *         written and manual editing stays available.
     */
    default String generateJson(String systemInstruction, String prompt,
                                Map<String, Object> responseSchema) {
        return generateJson(systemInstruction, prompt, responseSchema, null);
    }

    /**
     * The same request with a ceiling on how long the model may reason before
     * answering.
     *
     * Added for UC-R1, where it is the difference between a usable feature and
     * one that times out. Reviewing a six-day itinerary left uncapped took 25
     * to 42 seconds across four measured runs, with outliers at 59 and 71
     * seconds -- past the read timeout this client is built with -- because the
     * model spent up to 11,000 tokens thinking about a 290-token answer.
     * Capped at 2048 the same prompt answered in 14 to 18 seconds and returned
     * the same findings.
     *
     * @param thinkingBudget maximum reasoning tokens, or null for the
     *        provider's own default. Claude takes an effort level rather than
     *        a token count, so there any budget means low effort. Drafting passes null: its prompt is
     *        answered quickly and the reasoning is worth paying for, since an
     *        itinerary that reads badly is worse than one that arrives slowly.
     */
    String generateJson(String systemInstruction, String prompt,
                        Map<String, Object> responseSchema, Integer thinkingBudget);
}

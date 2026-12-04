package com.elec5619.tripplanner.dto.external;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.List;

/**
 * One response from the Gemini generateContent endpoint.
 *
 * The upstream payload also carries safety ratings, token accounting and
 * grounding metadata that drafting does not read; ignoreUnknown keeps this
 * limited to the parts UC-D1 needs.
 *
 * finishReason and promptFeedback are kept because they are the difference
 * between a usable answer and one that only looks like a success: a response
 * cut off at the token limit arrives as HTTP 200 with truncated JSON, and a
 * blocked prompt arrives as HTTP 200 with no candidates at all.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record GeminiResponse(
        List<Candidate> candidates,
        PromptFeedback promptFeedback
) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Candidate(Content content, String finishReason) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Content(List<Part> parts) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Part(String text) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record PromptFeedback(String blockReason) {}
}

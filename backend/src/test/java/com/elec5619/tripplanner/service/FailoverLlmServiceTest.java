package com.elec5619.tripplanner.service;

import com.elec5619.tripplanner.exception.ExternalServiceException;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Which provider answers, and when Gemini takes over from Claude. */
class FailoverLlmServiceTest {

    private static final Map<String, Object> SCHEMA = Map.of("type", "object");

    /** Answers with its own name, or throws what it was given. */
    private static final class Stub implements LlmService {
        private final String name;
        private final RuntimeException failure;
        final List<Integer> budgets = new ArrayList<>();

        Stub(String name, RuntimeException failure) {
            this.name = name;
            this.failure = failure;
        }

        @Override
        public String generateJson(String system, String prompt, Map<String, Object> schema, Integer budget) {
            budgets.add(budget);
            if (failure != null) throw failure;
            return name;
        }
    }

    @Test
    void claudeAnswersWhenItIsConfigured() {
        Stub gemini = new Stub("gemini", null);

        String answer = new FailoverLlmService(new Stub("claude", null), gemini, true)
                .generateJson("s", "p", SCHEMA);

        assertThat(answer).isEqualTo("claude");
        assertThat(gemini.budgets).isEmpty();
    }

    @Test
    void geminiAnswersAloneWithoutAClaudeKey() {
        assertThat(new FailoverLlmService(null, new Stub("gemini", null), true)
                .generateJson("s", "p", SCHEMA)).isEqualTo("gemini");
    }

    @Test
    void geminiTakesTheSameRequestWhenClaudeIsUnavailable() {
        Stub gemini = new Stub("gemini", null);
        Stub claude = new Stub("claude", new ClaudeLlmService.Unavailable("down", null));

        String answer = new FailoverLlmService(claude, gemini, true).generateJson("s", "p", SCHEMA, 2048);

        assertThat(answer).isEqualTo("gemini");
        assertThat(gemini.budgets).containsExactly(2048);
    }

    @Test
    void claudesFailureStandsWhenThereIsNoGeminiKey() {
        Stub gemini = new Stub("gemini", null);
        Stub claude = new Stub("claude", new ClaudeLlmService.Unavailable("down", null));

        assertThatThrownBy(() -> new FailoverLlmService(claude, gemini, false).generateJson("s", "p", SCHEMA))
                .isInstanceOf(ClaudeLlmService.Unavailable.class);
        assertThat(gemini.budgets).isEmpty();
    }

    @Test
    void aFailureThatIsNotAnOutageIsNotHandedToGemini() {
        Stub gemini = new Stub("gemini", null);
        Stub claude = new Stub("claude", new ExternalServiceException("Claude LLM", "rate limited", null));

        assertThatThrownBy(() -> new FailoverLlmService(claude, gemini, true).generateJson("s", "p", SCHEMA))
                .hasMessage("rate limited");
        assertThat(gemini.budgets).isEmpty();
    }
}

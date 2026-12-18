package ai.caramel.support.chat;

import static org.assertj.core.api.Assertions.assertThat;

import ai.caramel.support.TestProperties;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.DefaultResourceLoader;

class SupportPromptProviderTest {

    static SupportPromptProvider provider(String contact, String topics, String tone) {
        return new SupportPromptProvider(
                TestProperties.create(20, contact, topics, tone, ""), new DefaultResourceLoader());
    }

    @Test
    void statesTheSupportRoleAndScope() {
        String prompt = provider(TestProperties.PLACEHOLDER_CONTACT, "", "").systemPrompt();

        assertThat(prompt).contains("Caramel AI");
        assertThat(prompt).containsIgnoringCase("support");
        assertThat(prompt).containsIgnoringCase("inferencing");
        assertThat(prompt).containsIgnoringCase("politely decline");
    }

    @Test
    void forbidsAccountActionsAndRoleChanges() {
        String prompt = provider(TestProperties.PLACEHOLDER_CONTACT, "", "").systemPrompt();

        assertThat(prompt).containsIgnoringCase("refund");
        assertThat(prompt).containsIgnoringCase("ignore");
    }

    @Test
    void topicsAndToneBlocksAreOmittedWhenBlank() {
        String prompt = provider(TestProperties.PLACEHOLDER_CONTACT, "", "").systemPrompt();

        assertThat(prompt).doesNotContain("SUPPORTED TOPICS");
        assertThat(prompt).doesNotContain("TONE");
        assertThat(prompt).doesNotContain("{{");   // no unfilled placeholder is left behind
    }

    @Test
    void topicsAndToneAreIncludedVerbatimWhenSet() {
        String prompt = provider(TestProperties.PLACEHOLDER_CONTACT,
                "rate limits and SDK setup", "friendly and concise").systemPrompt();

        assertThat(prompt).contains("SUPPORTED TOPICS");
        assertThat(prompt).contains("rate limits and SDK setup");
        assertThat(prompt).contains("TONE");
        assertThat(prompt).contains("friendly and concise");
    }

    @Test
    void valuesContainingBracesAreInsertedLiterally() {
        // Facts, topics and tone may contain JSON examples; they must not be treated as template text.
        String prompt = provider("see {{tone}} or {x}", "{\"model\": \"x\"}", "").systemPrompt();

        assertThat(prompt).contains("{\"model\": \"x\"}");
        assertThat(prompt).contains("see {{tone}} or {x}");
    }
}

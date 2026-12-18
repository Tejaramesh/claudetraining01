package ai.caramel.support.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ai.caramel.support.TestProperties;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.core.io.DefaultResourceLoader;

class FactsFileTest {

    static SupportPromptProvider provider(String factsFile) {
        return new SupportPromptProvider(
                TestProperties.create(20, TestProperties.PLACEHOLDER_CONTACT, "", "", factsFile),
                new DefaultResourceLoader());
    }

    @Test
    void noFactsBlockWhenNoFileIsConfigured() {
        assertThat(provider("").systemPrompt()).doesNotContain("VERIFIED CARAMEL AI FACTS");
    }

    @Test
    void aReadableFileIsIncludedOnce(@TempDir Path dir) throws IOException {
        Path facts = dir.resolve("facts.md");
        Files.writeString(facts, "Example config: {\"timeout\": 30}\nFact marker 7Q.");

        String prompt = provider(facts.toString()).systemPrompt();

        assertThat(prompt).contains("VERIFIED CARAMEL AI FACTS");
        assertThat(prompt).contains("Fact marker 7Q.");
        assertThat(prompt).contains("{\"timeout\": 30}");          // braces are inserted literally
        assertThat(prompt.split("Fact marker 7Q.", -1)).hasSize(2);   // exactly one occurrence
    }

    @Test
    void aMissingFileFailsStartupWithAClearMessage(@TempDir Path dir) {
        String missing = dir.resolve("nope.md").toString();

        assertThatThrownBy(() -> provider(missing))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("caramel.assistant.facts-file")
                .hasMessageContaining(missing);
    }
}

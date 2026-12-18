package ai.caramel.support.chat;

import static org.assertj.core.api.Assertions.assertThat;

import ai.caramel.support.TestProperties;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.DefaultResourceLoader;

/** Constitution III: the only contact text allowed is the configurable placeholder. */
class HandOffPromptTest {

    static String prompt(String contact) {
        return new SupportPromptProvider(
                TestProperties.create(20, contact, "", "", ""), new DefaultResourceLoader()).systemPrompt();
    }

    @Test
    void theDefaultPromptQuotesThePlaceholderExactly() {
        String prompt = prompt(TestProperties.PLACEHOLDER_CONTACT);

        assertThat(prompt).contains("[SUPPORT CONTACT NOT YET CONFIGURED]");
    }

    @Test
    void aConfiguredContactIsSubstitutedVerbatim() {
        String prompt = prompt("the Test Support Desk (configured value)");

        assertThat(prompt).contains("the Test Support Desk (configured value)");
        assertThat(prompt).doesNotContain("[SUPPORT CONTACT NOT YET CONFIGURED]");
    }

    @Test
    void thePromptTellsTheAssistantToHandOffQuotingTheContactAndNeverToInventOne() {
        String prompt = prompt(TestProperties.PLACEHOLDER_CONTACT);

        assertThat(prompt).containsIgnoringCase("exactly as written");
        assertThat(prompt).containsIgnoringCase("never invent");
        assertThat(prompt).containsIgnoringCase("not sure");
    }

    private static final Pattern EMAIL = Pattern.compile("[A-Za-z0-9._%+-]+@[A-Za-z0-9-]+\\.[A-Za-z]{2,}");
    private static final Pattern URL = Pattern.compile("https?://", Pattern.CASE_INSENSITIVE);
    private static final Pattern PHONE = Pattern.compile("(?<![\\w.])\\+?\\d[\\d\\s().-]{8,}\\d(?![\\w])");

    @Test
    void noEmailUrlOrPhoneNumberAppearsInBackendOrFrontendSources() throws IOException {
        List<String> offenders = new ArrayList<>();
        for (Path root : List.of(Path.of("src/main"), Path.of("../frontend/src"))) {
            try (Stream<Path> files = Files.walk(root)) {
                for (Path file : files.filter(Files::isRegularFile).toList()) {
                    String text = Files.readString(file);
                    if (EMAIL.matcher(text).find() || URL.matcher(text).find() || PHONE.matcher(text).find()) {
                        offenders.add(file.toString());
                    }
                }
            }
        }
        assertThat(offenders).as("files containing a contact detail").isEmpty();
    }
}

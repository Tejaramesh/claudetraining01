package ai.caramel.support.chat;

import ai.caramel.support.config.ChatProperties;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.core.io.Resource;
import org.springframework.core.io.ResourceLoader;
import org.springframework.stereotype.Component;

/**
 * Builds the server-side system prompt (Constitution II: scope lives on the server, not the client).
 *
 * <p>The template is {@code prompts/support-system.st}. Placeholders are {@code {{name}}} and are
 * filled in a single pass with plain string replacement, so values that contain braces (JSON
 * examples in a facts file, for instance) are inserted literally and never re-interpreted.
 *
 * <p>The support contact, topics, tone and facts come from configuration only; the undecided
 * product questions are never hard-coded here (Constitution III and Governance).
 */
@Component
public class SupportPromptProvider {

    private static final String TEMPLATE_LOCATION = "classpath:prompts/support-system.st";
    private static final Pattern PLACEHOLDER = Pattern.compile("\\{\\{(\\w+)}}");

    private final String systemPrompt;

    public SupportPromptProvider(ChatProperties properties, ResourceLoader resourceLoader) {
        String template = readTemplate(resourceLoader.getResource(TEMPLATE_LOCATION));
        ChatProperties.Assistant assistant = properties.assistant();

        String topics = assistant.topics().isEmpty() ? ""
                : "\nSUPPORTED TOPICS\nThe supported topics are: " + assistant.topics() + "\n";
        String tone = assistant.tone().isEmpty() ? ""
                : "\nTONE\n" + assistant.tone() + "\n";
        String facts = readFacts(assistant.factsFile());

        this.systemPrompt = render(template, Map.of(
                "supportContact", properties.support().contact(),
                "topics", topics,
                "facts", facts,
                "tone", tone)).strip();
    }

    /** The full system prompt sent on every model call. */
    public String systemPrompt() {
        return systemPrompt;
    }

    private static String render(String template, Map<String, String> values) {
        Matcher matcher = PLACEHOLDER.matcher(template);
        StringBuilder out = new StringBuilder();
        while (matcher.find()) {
            String value = values.get(matcher.group(1));
            if (value == null) {
                throw new IllegalStateException("Unknown placeholder in system prompt: " + matcher.group(1));
            }
            matcher.appendReplacement(out, Matcher.quoteReplacement(value));
        }
        matcher.appendTail(out);
        return out.toString();
    }

    private static String readTemplate(Resource resource) {
        try {
            return resource.getContentAsString(StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read the system prompt template " + TEMPLATE_LOCATION, e);
        }
    }

    /** Optional file of verified Caramel facts. Fails startup, clearly, when a configured file is unreadable. */
    private static String readFacts(String factsFile) {
        if (factsFile.isEmpty()) {
            return "";
        }
        try {
            String facts = Files.readString(Path.of(factsFile), StandardCharsets.UTF_8).strip();
            return facts.isEmpty() ? "" : "\nVERIFIED CARAMEL AI FACTS\n" + facts + "\n";
        } catch (IOException | RuntimeException e) {
            // Name the setting and the path only; never include file contents or the cause's message.
            throw new IllegalStateException(
                    "caramel.assistant.facts-file is set but cannot be read: " + factsFile);
        }
    }
}

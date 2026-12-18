package ai.caramel.support;

import ai.caramel.support.config.ChatProperties;
import java.time.Duration;

/** Builds {@link ChatProperties} for tests without Spring, with the same defaults as application.yml. */
public final class TestProperties {

    public static final String PLACEHOLDER_CONTACT = "[SUPPORT CONTACT NOT YET CONFIGURED]";

    private TestProperties() {
    }

    public static ChatProperties defaults() {
        return withMaxMessages(20);
    }

    public static ChatProperties withMaxMessages(int maxMessages) {
        return create(maxMessages, PLACEHOLDER_CONTACT, "", "", "");
    }

    public static ChatProperties create(
            int maxMessages, String contact, String topics, String tone, String factsFile) {
        return new ChatProperties(
                new ChatProperties.Chat(4000, Duration.ofSeconds(30),
                        new ChatProperties.Memory(maxMessages, Duration.ofMinutes(30), 1000)),
                new ChatProperties.Support(contact),
                new ChatProperties.Assistant(topics, tone, factsFile));
    }
}

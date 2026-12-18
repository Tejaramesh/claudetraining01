package ai.caramel.support.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/**
 * Application settings under the {@code caramel.*} prefix. Defaults live in application.yml.
 * The support contact, topics, tone and facts file carry the product questions that are still
 * undecided (PRD section 12), so they are configuration only and never hard-coded.
 */
@Validated
@ConfigurationProperties("caramel")
public record ChatProperties(
        @Valid @NotNull Chat chat,
        @Valid @NotNull Support support,
        @DefaultValue @Valid @NotNull Assistant assistant) {

    public record Chat(
            /** Maximum customer message length in characters. */
            @Min(1) int maxMessageLength,
            /** Longest we wait for the model before telling the customer it took too long. */
            @DefaultValue("30s") @NotNull Duration requestTimeout,
            @Valid @NotNull Memory memory) {
    }

    public record Memory(
            /** Message window per session. Holds at most this many messages; must be at least 2. */
            @Min(2) int maxMessages,
            /** Idle time after which a conversation is dropped. */
            @NotNull Duration sessionTtl,
            /** Maximum number of live conversations; the least recently used are dropped first. */
            @Min(1) int maxSessions) {
    }

    public record Support(
            /** Text quoted verbatim in every hand-off. Placeholder until the route is chosen. */
            @NotNull String contact) {
    }

    public record Assistant(
            /** Optional supported topics. Blank means unspecified. */
            String topics,
            /** Optional tone and brand voice. Blank means unspecified. */
            String tone,
            /** Optional path to a file of verified Caramel facts. Blank means none. */
            String factsFile) {

        public Assistant {
            topics = topics == null ? "" : topics.strip();
            tone = tone == null ? "" : tone.strip();
            factsFile = factsFile == null ? "" : factsFile.strip();
        }
    }
}

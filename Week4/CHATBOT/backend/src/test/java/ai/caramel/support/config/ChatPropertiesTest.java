package ai.caramel.support.config;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.validation.autoconfigure.ValidationAutoConfiguration;
import org.springframework.context.annotation.Configuration;

class ChatPropertiesTest {

    @Configuration
    @EnableConfigurationProperties(ChatProperties.class)
    static class Config {
    }

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(ValidationAutoConfiguration.class))
            .withUserConfiguration(Config.class)
            .withPropertyValues(
                    "caramel.chat.max-message-length=4000",
                    "caramel.chat.memory.session-ttl=30m",
                    "caramel.chat.memory.max-sessions=1000",
                    "caramel.support.contact=[SUPPORT CONTACT NOT YET CONFIGURED]");

    @Test
    void windowOfOneIsRejectedAtStartup() {
        runner.withPropertyValues("caramel.chat.memory.max-messages=1")
                .run(context -> assertThat(context).hasFailed().getFailure()
                        .hasStackTraceContaining("maxMessages"));
    }

    @Test
    void windowOfTwoIsAccepted() {
        runner.withPropertyValues("caramel.chat.memory.max-messages=2")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context.getBean(ChatProperties.class).chat().memory().maxMessages()).isEqualTo(2);
                });
    }

    @Test
    void theDefaultWindowOfTwentyIsAccepted() {
        runner.withPropertyValues("caramel.chat.memory.max-messages=20")
                .run(context -> assertThat(context).hasNotFailed());
    }

    @Test
    void aMessageLimitBelowOneIsRejected() {
        runner.withPropertyValues("caramel.chat.memory.max-messages=20", "caramel.chat.max-message-length=0")
                .run(context -> assertThat(context).hasFailed().getFailure()
                        .hasStackTraceContaining("maxMessageLength"));
    }

    @Test
    void blankAssistantSettingsAreTreatedAsUnspecified() {
        runner.withPropertyValues(
                        "caramel.chat.memory.max-messages=20",
                        "caramel.assistant.topics=",
                        "caramel.assistant.tone=",
                        "caramel.assistant.facts-file=")
                .run(context -> {
                    ChatProperties.Assistant assistant = context.getBean(ChatProperties.class).assistant();
                    assertThat(assistant.topics()).isEmpty();
                    assertThat(assistant.tone()).isEmpty();
                    assertThat(assistant.factsFile()).isEmpty();
                });
    }
}

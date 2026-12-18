package ai.caramel.support;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

/**
 * Keeps the shared project .env (which also holds an unrelated GitHub token) out of any
 * management endpoint: there must be no actuator on the classpath and no management settings.
 * See plan research R10.
 */
class SecurityConstraintsTest {

    @Test
    void actuatorIsNotOnTheClasspath() {
        assertThatThrownBy(() -> Class.forName(
                "org.springframework.boot.actuate.autoconfigure.endpoint.EndpointAutoConfiguration"))
                .isInstanceOf(ClassNotFoundException.class);
    }

    @Test
    void applicationYamlHasNoManagementSettings() throws IOException {
        String yaml = new ClassPathResource("application.yml")
                .getContentAsString(StandardCharsets.UTF_8);
        assertThat(yaml).doesNotContainPattern("(?m)^management:");
        assertThat(yaml).doesNotContain("management.endpoints");
    }
}

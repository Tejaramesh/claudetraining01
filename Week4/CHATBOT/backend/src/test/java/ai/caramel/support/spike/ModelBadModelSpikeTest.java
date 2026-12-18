package ai.caramel.support.spike;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ai.caramel.support.error.ChatFailure;
import ai.caramel.support.error.ChatFailureClassifier;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * Spike S2b: what does the REAL provider call throw for an unknown model id? Uses the real key with
 * an invalid model and no thinking option. Run: mvn test -Plive-eval -Dtest=ModelBadModelSpikeTest.
 */
@Tag("live")
@SpringBootTest(properties = {
    "spring.ai.google.genai.chat.model=no-such-model-xyz",
    "spring.ai.google.genai.chat.thinking-level="
})
class ModelBadModelSpikeTest {

    @Autowired
    ChatClient.Builder builder;

    @Test
    void anUnknownModelIsClassifiedAsUnavailable() {
        ChatClient client = builder.build();

        assertThatThrownBy(() -> client.prompt().user("hello").call().chatResponse())
                .satisfies(thrown -> {
                    int status = ChatFailureClassifier.providerStatus(thrown);
                    System.out.println("SPIKE S2b providerStatus=" + status);
                    assertThat(status).isIn(400, 404);
                    assertThat(ChatFailureClassifier.classify(thrown)).isEqualTo(ChatFailure.UNAVAILABLE);
                });
    }
}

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
 * Spike S2a: what does the REAL provider call throw for a rejected key? (Run with a deliberately
 * invalid key; never edits .env.) Confirms the classifier handles the real exception chain.
 * Run: mvn test -Plive-eval -Dtest=ModelBadKeySpikeTest.
 */
@Tag("live")
@SpringBootTest(properties = "spring.ai.google.genai.api-key=INVALID-SPIKE-KEY")
class ModelBadKeySpikeTest {

    @Autowired
    ChatClient.Builder builder;

    @Test
    void aRejectedKeyIsClassifiedAsUnavailable() {
        ChatClient client = builder.build();

        assertThatThrownBy(() -> client.prompt().user("hello").call().chatResponse())
                .satisfies(thrown -> {
                    StringBuilder chain = new StringBuilder();
                    for (Throwable t = thrown; t != null; t = t.getCause()) {
                        chain.append(t.getClass().getName()).append(" > ");
                    }
                    System.out.println("SPIKE S2a chain: " + chain);
                    System.out.println("SPIKE S2a providerStatus=" + ChatFailureClassifier.providerStatus(thrown));
                    assertThat(ChatFailureClassifier.providerStatus(thrown)).isEqualTo(400);
                    assertThat(ChatFailureClassifier.classify(thrown)).isEqualTo(ChatFailure.UNAVAILABLE);
                });
    }
}

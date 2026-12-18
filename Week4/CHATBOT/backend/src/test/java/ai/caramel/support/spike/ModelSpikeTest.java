package ai.caramel.support.spike;

import static org.assertj.core.api.Assertions.assertThat;

import ai.caramel.support.chat.ModelThoughts;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * Spike S1 (tasks T015), kept as a provider-behaviour check. Calls the REAL model, so it is tagged
 * "live" and excluded from the default build. Run: mvn test -Plive-eval -Dtest=ModelSpikeTest.
 * Needs a valid GOOGLE_AI_API_KEY in the project .env. The key is never printed.
 */
@Tag("live")
@SpringBootTest
class ModelSpikeTest {

    @Autowired
    ChatClient.Builder builder;

    @Test
    void modelAcceptsSystemPromptAndReturnsOnlyTheAnswer() {
        ChatClient client = builder.build();

        ChatResponse response = client.prompt()
                .system("You are a terse support assistant. End every answer with the single word PINEAPPLE.")
                .user("In one or two sentences, what does an HTTP 429 mean when calling an LLM API?")
                .call()
                .chatResponse();
        String reply = ModelThoughts.answerText(response);

        System.out.println("SPIKE S1 reply (" + reply.length() + " chars): " + reply.replace('\n', ' '));

        // (1) the model id was accepted, and (2) the system prompt was accepted and obeyed
        assertThat(reply).isNotBlank();
        assertThat(reply).contains("PINEAPPLE");
        // (3) none of the response parts handed to the customer is flagged as reasoning
        assertThat(reply.toLowerCase()).doesNotContain("user asks").doesNotContain("constraint:");
    }
}

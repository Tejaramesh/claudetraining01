package ai.caramel.support.chat;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;

/**
 * Gemma 4 on the Gemini API returns its reasoning as a separate response part flagged
 * {@code isThought} (found with a live spike, research R4). It must never reach a customer.
 */
class ModelThoughtsTest {

    static AssistantMessage message(String text, Object isThought) {
        AssistantMessage.Builder<?> builder = AssistantMessage.builder().content(text);
        if (isThought != null) {
            builder.properties(Map.of("isThought", isThought));
        }
        return builder.build();
    }

    @Test
    void recognisesAThoughtByItsMetadata() {
        assertThat(ModelThoughts.isThought(message("x", true))).isTrue();
        assertThat(ModelThoughts.isThought(message("x", "true"))).isTrue();
        assertThat(ModelThoughts.isThought(message("x", false))).isFalse();
        assertThat(ModelThoughts.isThought(message("x", null))).isFalse();
        assertThat(ModelThoughts.isThought(new UserMessage("x"))).isFalse();
    }

    @Test
    void theAnswerIsTheNonThoughtText() {
        ChatResponse response = new ChatResponse(List.of(
                new Generation(message("scratchpad: analyse the request", true)),
                new Generation(message("The real answer.", false))));

        assertThat(ModelThoughts.answerText(response)).isEqualTo("The real answer.");
    }

    @Test
    void severalAnswerPartsAreJoinedInOrder() {
        ChatResponse response = new ChatResponse(List.of(
                new Generation(message("hidden", true)),
                new Generation(message("Part one. ", null)),
                new Generation(message("Part two.", null))));

        assertThat(ModelThoughts.answerText(response)).isEqualTo("Part one. Part two.");
    }

    @Test
    void aResponseWithOnlyThoughtsHasNoAnswer() {
        ChatResponse response = new ChatResponse(List.of(new Generation(message("only thinking", true))));

        assertThat(ModelThoughts.answerText(response)).isEmpty();
    }

    @Test
    void aNullResponseHasNoAnswer() {
        assertThat(ModelThoughts.answerText(null)).isEmpty();
    }
}

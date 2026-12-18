package ai.caramel.support.chat;

import java.util.stream.Collectors;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;

/**
 * Keeps the model's reasoning away from customers.
 *
 * <p>Found with a live spike (research R4): Gemma 4 on the Gemini API returns its reasoning as a
 * separate response part, which Spring AI exposes as its own {@link Generation} whose assistant
 * message carries the metadata {@code isThought=true}. The first generation is that reasoning, so
 * {@code ChatClient...content()} (which reads the first generation) returns the scratchpad, and the
 * memory advisor stores it too. The reply must be built from the non-thought parts only, and
 * thought messages must never be stored or replayed.
 */
public final class ModelThoughts {

    /** Metadata key set by the Google GenAI integration on reasoning parts. */
    static final String IS_THOUGHT = "isThought";

    private ModelThoughts() {
    }

    public static boolean isThought(Message message) {
        Object flag = message.getMetadata().get(IS_THOUGHT);
        return Boolean.TRUE.equals(flag) || (flag instanceof String text && Boolean.parseBoolean(text));
    }

    public static boolean isThought(Generation generation) {
        return isThought(generation.getOutput());
    }

    /** The reply text: all non-reasoning parts joined in order. Empty when there is none. */
    public static String answerText(ChatResponse response) {
        if (response == null || response.getResults() == null) {
            return "";
        }
        return response.getResults().stream()
                .filter(generation -> !isThought(generation))
                .map(generation -> generation.getOutput().getText())
                .filter(text -> text != null && !text.isEmpty())
                .collect(Collectors.joining());
    }
}

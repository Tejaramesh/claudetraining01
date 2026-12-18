package ai.caramel.support.chat;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;

/** Test helpers: a mocked {@link ChatModel} that never calls the real provider. */
public final class MockChatModels {

    private MockChatModels() {
    }

    public static ChatResponse replyOf(String text) {
        return new ChatResponse(List.of(new Generation(new AssistantMessage(text))));
    }

    /** A model whose streaming call emits the given chunks, each as its own response. */
    public static ChatModel streaming(String... chunks) {
        ChatModel model = mock(ChatModel.class);
        when(model.getOptions()).thenReturn(ChatOptions.builder().build());
        when(model.stream(any(Prompt.class))).thenAnswer(invocation ->
                reactor.core.publisher.Flux.fromArray(chunks).map(MockChatModels::replyOf));
        return model;
    }

    /** A model whose streaming call emits the chunks and then fails. */
    public static ChatModel streamingThenFailing(Throwable failure, String... chunks) {
        ChatModel model = mock(ChatModel.class);
        when(model.getOptions()).thenReturn(ChatOptions.builder().build());
        when(model.stream(any(Prompt.class))).thenAnswer(invocation ->
                reactor.core.publisher.Flux.fromArray(chunks).map(MockChatModels::replyOf)
                        .concatWith(reactor.core.publisher.Flux.error(failure)));
        return model;
    }

    /** What the real model returns: a reasoning part flagged isThought, then the actual answer. */
    public static ChatResponse thoughtThenAnswer(String thought, String answer) {
        return new ChatResponse(List.of(
                new Generation(AssistantMessage.builder().content(thought)
                        .properties(java.util.Map.of("isThought", true)).build()),
                new Generation(AssistantMessage.builder().content(answer)
                        .properties(java.util.Map.of("isThought", false)).build())));
    }

    /** A model that answers every call with the given thought and answer, as the real one does. */
    public static ChatModel answeringWithThoughts(String thought, String answer) {
        ChatModel model = mock(ChatModel.class);
        when(model.getOptions()).thenReturn(ChatOptions.builder().build());
        when(model.call(any(Prompt.class))).thenAnswer(invocation -> thoughtThenAnswer(thought, answer));
        return model;
    }

    /** A model that answers every call with the given texts in order (the last one repeats). */
    public static ChatModel answering(String... texts) {
        ChatModel model = mock(ChatModel.class);
        // ChatClient reads the model's default options when building each request.
        when(model.getOptions()).thenReturn(ChatOptions.builder().build());
        List<ChatResponse> responses = new ArrayList<>();
        for (String text : texts) {
            responses.add(replyOf(text));
        }
        ChatResponse first = responses.get(0);
        ChatResponse[] rest = responses.subList(1, responses.size()).toArray(new ChatResponse[0]);
        when(model.call(any(Prompt.class))).thenReturn(first, rest);
        return model;
    }
}

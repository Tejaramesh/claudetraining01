package ai.caramel.support.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ai.caramel.support.TestProperties;
import ai.caramel.support.error.ChatTimeoutException;
import ai.caramel.support.error.EmptyReplyException;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.MessageType;
import org.springframework.ai.chat.model.ChatModel;
import reactor.core.publisher.Flux;
import reactor.test.StepVerifier;

/** Plan research R12: a streamed turn is stored once, after it completes, and never half-finished. */
class StreamMemoryTest {

    static final String SESSION = "3f2b8c1e-5d4a-4e9b-9a7c-1c2d3e4f5a6b";

    static java.util.List<String> assistantTexts(ChatServices.Assembly assembly) {
        return assembly.memory().get(SESSION).stream()
                .filter(m -> m.getMessageType() == MessageType.ASSISTANT)
                .map(Message::getText)
                .toList();
    }

    @Test
    void aCompletedStreamStoresTheUserMessageAndOneFullAssistantMessage() {
        ChatModel model = MockChatModels.streaming("An HTTP ", "429 means ", "slow down.");
        ChatServices.Assembly assembly = ChatServices.assemble(model, TestProperties.defaults());

        StepVerifier.create(assembly.service().stream(SESSION, "What is a 429?"))
                .expectNext("An HTTP ", "429 means ", "slow down.")
                .verifyComplete();

        assertThat(assistantTexts(assembly)).containsExactly("An HTTP 429 means slow down.");
        assertThat(assembly.memory().get(SESSION)).extracting(Message::getMessageType)
                .containsExactly(MessageType.USER, MessageType.ASSISTANT);
    }

    @Test
    void aStreamThatFailsMidwayStoresNoPartialAssistantMessage() {
        ChatModel model = MockChatModels.streamingThenFailing(new IllegalStateException("boom"), "half an ans");
        ChatServices.Assembly assembly = ChatServices.assemble(model, TestProperties.defaults());

        StepVerifier.create(assembly.service().stream(SESSION, "What is a 429?"))
                .expectNext("half an ans")
                .verifyError(IllegalStateException.class);

        assertThat(assistantTexts(assembly)).isEmpty();
    }

    @Test
    void aFollowUpAfterAStreamedTurnSeesTheCompleteEarlierAnswer() {
        ChatModel model = MockChatModels.streaming("Answer ", "text.");
        ChatServices.Assembly assembly = ChatServices.assemble(model, TestProperties.defaults());

        Flux.from(assembly.service().stream(SESSION, "first")).blockLast();
        Flux.from(assembly.service().stream(SESSION, "second")).blockLast();

        assertThat(assistantTexts(assembly)).containsExactly("Answer text.", "Answer text.");
    }

    @Test
    void aStreamWithNoAnswerTextIsAnEmptyReplyFailure() {
        ChatModel model = MockChatModels.streaming("", "");
        ChatServices.Assembly assembly = ChatServices.assemble(model, TestProperties.defaults());

        StepVerifier.create(assembly.service().stream(SESSION, "hello"))
                .verifyError(EmptyReplyException.class);
    }

    @Test
    void aStreamThatStallsPastTheTimeLimitFailsWithATimeout() {
        ChatModel model = org.mockito.Mockito.mock(ChatModel.class);
        org.mockito.Mockito.when(model.getOptions())
                .thenReturn(org.springframework.ai.chat.prompt.ChatOptions.builder().build());
        org.mockito.Mockito.when(model.stream(org.mockito.ArgumentMatchers.any(org.springframework.ai.chat.prompt.Prompt.class)))
                .thenReturn(Flux.never());
        ChatService service = new ChatService(
                ChatServices.assemble(model, TestProperties.defaults()).client(), Duration.ofMillis(150));

        assertThatThrownBy(() -> service.stream(SESSION, "hello").blockLast())
                .satisfies(thrown -> assertThat(
                        ai.caramel.support.error.ChatFailureClassifier.classify(thrown))
                        .isEqualTo(ai.caramel.support.error.ChatFailure.TIMEOUT))
                .isNotInstanceOf(ChatTimeoutException.class);
    }
}

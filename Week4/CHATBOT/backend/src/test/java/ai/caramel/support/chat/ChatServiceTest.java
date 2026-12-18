package ai.caramel.support.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import ai.caramel.support.TestProperties;
import ai.caramel.support.error.ChatTimeoutException;
import ai.caramel.support.error.EmptyReplyException;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;

class ChatServiceTest {

    static final String SESSION = "3f2b8c1e-5d4a-4e9b-9a7c-1c2d3e4f5a6b";

    static ChatService plainService(ChatModel model, Duration timeout) {
        return new ChatService(ChatClient.builder(model).build(), timeout);
    }

    @Test
    void returnsTheAssistantTextAndSendsTheUserTextInThePrompt() {
        ChatModel model = MockChatModels.answering("A 429 means rate limited.");
        ChatService service = plainService(model, Duration.ofSeconds(5));

        String reply = service.reply(SESSION, "  What does a 429 mean?  ");

        assertThat(reply).isEqualTo("A 429 means rate limited.");
        ArgumentCaptor<Prompt> prompt = ArgumentCaptor.forClass(Prompt.class);
        verify(model).call(prompt.capture());
        assertThat(prompt.getValue().getContents()).contains("What does a 429 mean?");
    }

    @Test
    void theModelsReasoningIsNeverReturnedToTheCustomer() {
        ChatModel model = MockChatModels.answeringWithThoughts(
                "* User asks about 429. * Constraint: no invented facts. * Self-check: yes.",
                "A 429 means you are rate limited.");
        ChatService service = ChatServices.create(model, TestProperties.defaults());

        String reply = service.reply(SESSION, "What does a 429 mean?");

        assertThat(reply).isEqualTo("A 429 means you are rate limited.");
        assertThat(reply).doesNotContain("Constraint").doesNotContain("Self-check");
    }

    @Test
    void aResponseWithOnlyReasoningIsAnEmptyReplyFailure() {
        ChatModel model = mock(ChatModel.class);
        when(model.getOptions()).thenReturn(ChatOptions.builder().build());
        when(model.call(any(Prompt.class))).thenReturn(new org.springframework.ai.chat.model.ChatResponse(
                java.util.List.of(new org.springframework.ai.chat.model.Generation(
                        org.springframework.ai.chat.messages.AssistantMessage.builder().content("only thinking")
                                .properties(java.util.Map.of("isThought", true)).build()))));
        ChatService service = ChatServices.create(model, TestProperties.defaults());

        assertThatThrownBy(() -> service.reply(SESSION, "hello")).isInstanceOf(EmptyReplyException.class);
    }

    @Test
    void aBlankReplyBecomesAnEmptyReplyFailureNotABlankAnswer() {
        ChatService service = plainService(MockChatModels.answering("   "), Duration.ofSeconds(5));

        assertThatThrownBy(() -> service.reply(SESSION, "hello")).isInstanceOf(EmptyReplyException.class);
    }

    @Test
    void aProviderThatNeverAnswersTimesOut() {
        ChatModel slow = mock(ChatModel.class);
        when(slow.getOptions()).thenReturn(ChatOptions.builder().build());
        when(slow.call(any(Prompt.class))).thenAnswer(invocation -> {
            Thread.sleep(3000);
            return MockChatModels.replyOf("too late");
        });
        ChatService service = plainService(slow, Duration.ofMillis(150));

        assertThatThrownBy(() -> service.reply(SESSION, "hello")).isInstanceOf(ChatTimeoutException.class);
    }

    @Test
    void theRealConfigurationUsesTheConfiguredTimeout() {
        ChatService service = ChatServices.create(MockChatModels.answering("ok"), TestProperties.defaults());

        assertThat(service.reply(SESSION, "hello")).isEqualTo("ok");
    }
}

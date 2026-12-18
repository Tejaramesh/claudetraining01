package ai.caramel.support.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;

import ai.caramel.support.TestProperties;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.prompt.Prompt;

class ChatMemoryTest {

    static final String SESSION_A = "3f2b8c1e-5d4a-4e9b-9a7c-1c2d3e4f5a6b";
    static final String SESSION_B = "9a1c7d20-1111-4222-8333-444455556666";

    static List<String> texts(Prompt prompt) {
        return prompt.getInstructions().stream().map(Message::getText).toList();
    }

    static Prompt lastPrompt(ChatModel model) {
        ArgumentCaptor<Prompt> captor = ArgumentCaptor.forClass(Prompt.class);
        verify(model, atLeastOnce()).call(captor.capture());
        List<Prompt> all = captor.getAllValues();
        return all.get(all.size() - 1);
    }

    @Test
    void aFollowUpIncludesTheEarlierExchange() {
        ChatModel model = MockChatModels.answering("Answer one.", "Answer two.");
        ChatService service = ChatServices.create(model, TestProperties.defaults());

        service.reply(SESSION_A, "First question");
        service.reply(SESSION_A, "And the follow-up?");

        assertThat(texts(lastPrompt(model))).contains("First question", "Answer one.", "And the follow-up?");
    }

    @Test
    void theModelsReasoningIsNeitherStoredNorReplayedOnTheNextTurn() {
        ChatModel model = MockChatModels.answeringWithThoughts("SCRATCHPAD-REASONING-TEXT", "Final answer.");
        ChatService service = ChatServices.create(model, TestProperties.defaults());

        service.reply(SESSION_A, "First question");
        service.reply(SESSION_A, "Second question");

        List<String> secondCall = texts(lastPrompt(model));
        assertThat(secondCall).contains("First question", "Final answer.", "Second question");
        assertThat(secondCall).noneMatch(text -> text.contains("SCRATCHPAD-REASONING-TEXT"));
    }

    @Test
    void onlyTheMostRecentMessagesWithinTheWindowAreUsed() {
        ChatModel model = MockChatModels.answering("a1", "a2", "a3", "a4");
        ChatService service = ChatServices.create(model, TestProperties.withMaxMessages(4));

        service.reply(SESSION_A, "q1");
        service.reply(SESSION_A, "q2");
        service.reply(SESSION_A, "q3");
        service.reply(SESSION_A, "q4");

        List<String> fourthCall = texts(lastPrompt(model));
        assertThat(fourthCall).doesNotContain("q1", "a1");       // first exchange fell out of the window
        assertThat(fourthCall).contains("q3", "a3", "q4");       // recent context is kept
    }

    @Test
    void twoSessionsNeverSeeEachOthersMessages() {
        ChatModel model = MockChatModels.answering("reply");
        ChatService service = ChatServices.create(model, TestProperties.defaults());

        service.reply(SESSION_A, "secret question from A");
        service.reply(SESSION_B, "question from B");

        List<String> secondCall = texts(lastPrompt(model));
        assertThat(secondCall).contains("question from B");
        assertThat(secondCall).doesNotContain("secret question from A");
        verify(model, atLeastOnce()).call(any(Prompt.class));
    }
}

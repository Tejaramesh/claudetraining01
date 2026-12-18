package ai.caramel.support.memory;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.UserMessage;

class BoundedChatMemoryRepositoryTest {

    /** A clock the test can move forward, so expiry is tested without sleeping. */
    static class MutableClock extends Clock {
        private Instant now = Instant.parse("2026-11-14T00:00:00Z");

        void advance(Duration duration) {
            now = now.plus(duration);
        }

        @Override
        public ZoneOffset getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(java.time.ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }

    static List<Message> messages(String user, String assistant) {
        return List.of(new UserMessage(user), new AssistantMessage(assistant));
    }

    @Test
    void savesFindsListsAndDeletes() {
        BoundedChatMemoryRepository repo =
                new BoundedChatMemoryRepository(Duration.ofMinutes(30), 10, new MutableClock());

        repo.saveAll("a", messages("q1", "a1"));
        repo.saveAll("b", messages("q2", "a2"));

        assertThat(repo.findByConversationId("a")).extracting(Message::getText).containsExactly("q1", "a1");
        assertThat(repo.findConversationIds()).containsExactlyInAnyOrder("a", "b");
        assertThat(repo.findByConversationId("missing")).isEmpty();

        repo.deleteByConversationId("a");
        assertThat(repo.findByConversationId("a")).isEmpty();
        assertThat(repo.findConversationIds()).containsExactly("b");
    }

    @Test
    void reasoningMessagesAreNeverStored() {
        BoundedChatMemoryRepository repo =
                new BoundedChatMemoryRepository(Duration.ofMinutes(30), 10, new MutableClock());
        Message thought = AssistantMessage.builder().content("scratchpad")
                .properties(java.util.Map.of("isThought", true)).build();
        Message answer = AssistantMessage.builder().content("real answer")
                .properties(java.util.Map.of("isThought", false)).build();

        repo.saveAll("a", List.of(new UserMessage("q"), thought, answer));

        assertThat(repo.findByConversationId("a")).extracting(Message::getText).containsExactly("q", "real answer");
    }

    @Test
    void saveAllReplacesTheStoredMessages() {
        BoundedChatMemoryRepository repo =
                new BoundedChatMemoryRepository(Duration.ofMinutes(30), 10, new MutableClock());

        repo.saveAll("a", messages("q1", "a1"));
        repo.saveAll("a", messages("q2", "a2"));

        assertThat(repo.findByConversationId("a")).extracting(Message::getText).containsExactly("q2", "a2");
    }

    @Test
    void aConversationExpiresAfterTheIdleTimeout() {
        MutableClock clock = new MutableClock();
        BoundedChatMemoryRepository repo = new BoundedChatMemoryRepository(Duration.ofMinutes(30), 10, clock);
        repo.saveAll("a", messages("q", "a"));

        clock.advance(Duration.ofMinutes(29));
        assertThat(repo.findByConversationId("a")).hasSize(2);   // still alive, and this read refreshes it

        clock.advance(Duration.ofMinutes(29));
        assertThat(repo.findByConversationId("a")).hasSize(2);   // idle time restarted by the read

        clock.advance(Duration.ofMinutes(31));
        assertThat(repo.findByConversationId("a")).isEmpty();
        assertThat(repo.findConversationIds()).isEmpty();
    }

    @Test
    void whenFullTheLeastRecentlyUsedConversationIsDroppedFirst() {
        BoundedChatMemoryRepository repo =
                new BoundedChatMemoryRepository(Duration.ofMinutes(30), 2, new MutableClock());
        repo.saveAll("a", messages("qa", "aa"));
        repo.saveAll("b", messages("qb", "ab"));

        repo.findByConversationId("a");                          // a is now more recent than b
        repo.saveAll("c", messages("qc", "ac"));                 // store is full: b must go

        assertThat(repo.findConversationIds()).containsExactlyInAnyOrder("a", "c");
        assertThat(repo.findByConversationId("b")).isEmpty();
    }

    @Test
    void aBrandNewConversationIsNeverRejectedBecauseTheStoreIsFull() {
        BoundedChatMemoryRepository repo =
                new BoundedChatMemoryRepository(Duration.ofMinutes(30), 1, new MutableClock());
        repo.saveAll("old", messages("q", "a"));

        repo.saveAll("new", messages("q2", "a2"));

        assertThat(repo.findByConversationId("new")).hasSize(2);
    }
}

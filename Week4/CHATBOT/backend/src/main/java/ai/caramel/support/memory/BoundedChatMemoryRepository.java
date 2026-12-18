package ai.caramel.support.memory;

import ai.caramel.support.chat.ModelThoughts;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.ai.chat.memory.ChatMemoryRepository;
import org.springframework.ai.chat.messages.Message;

/**
 * In-memory conversation store with two bounds, so abandoned sessions cannot grow memory without
 * limit (plan: Complexity Tracking, Principle V).
 *
 * <ul>
 *   <li>A conversation expires after {@code sessionTtl} of inactivity.
 *   <li>At most {@code maxSessions} conversations exist at once; when full, the least recently used
 *       one is dropped first, and a brand-new conversation is never the one rejected.
 * </ul>
 *
 * Nothing is written to disk. The per-conversation message window is applied separately by
 * {@code MessageWindowChatMemory}.
 */
public class BoundedChatMemoryRepository implements ChatMemoryRepository {

    private static final class Entry {
        private List<Message> messages;
        private Instant lastAccess;

        Entry(List<Message> messages, Instant lastAccess) {
            this.messages = messages;
            this.lastAccess = lastAccess;
        }
    }

    private final Duration sessionTtl;
    private final int maxSessions;
    private final Clock clock;
    // accessOrder = true: iteration order is least recently used first.
    private final LinkedHashMap<String, Entry> conversations = new LinkedHashMap<>(16, 0.75f, true);

    public BoundedChatMemoryRepository(Duration sessionTtl, int maxSessions, Clock clock) {
        if (sessionTtl.isZero() || sessionTtl.isNegative()) {
            throw new IllegalArgumentException("sessionTtl must be positive");
        }
        if (maxSessions < 1) {
            throw new IllegalArgumentException("maxSessions must be at least 1");
        }
        this.sessionTtl = sessionTtl;
        this.maxSessions = maxSessions;
        this.clock = clock;
    }

    @Override
    public synchronized List<String> findConversationIds() {
        purgeExpired();
        return new ArrayList<>(conversations.keySet());
    }

    @Override
    public synchronized List<Message> findByConversationId(String conversationId) {
        purgeExpired();
        Entry entry = conversations.get(conversationId);   // access-ordered: this marks it recently used
        if (entry == null) {
            return List.of();
        }
        entry.lastAccess = clock.instant();
        return new ArrayList<>(entry.messages);
    }

    @Override
    public synchronized void saveAll(String conversationId, List<Message> messages) {
        purgeExpired();
        // The model's reasoning parts are never kept: they would be replayed to the model on every
        // later turn, cost tokens, use up the message window and could resurface in an answer.
        List<Message> kept = messages.stream().filter(message -> !ModelThoughts.isThought(message)).toList();
        conversations.put(conversationId, new Entry(new ArrayList<>(kept), clock.instant()));
        while (conversations.size() > maxSessions) {
            Iterator<Map.Entry<String, Entry>> eldest = conversations.entrySet().iterator();
            eldest.next();
            eldest.remove();
        }
    }

    @Override
    public synchronized void deleteByConversationId(String conversationId) {
        conversations.remove(conversationId);
    }

    /** Entries are ordered least recently used first, so the first live one ends the scan. */
    private void purgeExpired() {
        Instant cutoff = clock.instant().minus(sessionTtl);
        Iterator<Map.Entry<String, Entry>> iterator = conversations.entrySet().iterator();
        while (iterator.hasNext()) {
            if (iterator.next().getValue().lastAccess.isAfter(cutoff)) {
                break;
            }
            iterator.remove();
        }
    }
}

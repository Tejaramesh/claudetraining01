package ai.caramel.support.chat;

/** {@code POST /api/chat} response. {@code reply} is never blank. */
public record ChatReply(String reply) {
}

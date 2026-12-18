/**
 * Mirrors the backend default for caramel.chat.max-message-length. It is only a convenience for
 * the customer (counter and early message); the backend remains the authority and rejects
 * oversized messages with its own friendly error.
 */
export const MAX_MESSAGE_LENGTH = 4000

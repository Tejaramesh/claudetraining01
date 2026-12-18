package ai.caramel.support.chat;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/**
 * {@code POST /api/chat} body.
 *
 * <ul>
 *   <li>{@code sessionId}: must be a well-formed UUID.
 *   <li>{@code message}: not blank after trimming; at most {@code caramel.chat.max-message-length}
 *       characters (default 4,000).
 * </ul>
 */
public record ChatRequest(
        @NotBlank
        @Pattern(regexp = "^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$")
        String sessionId,
        @NotBlank @MessageLength String message) {
}

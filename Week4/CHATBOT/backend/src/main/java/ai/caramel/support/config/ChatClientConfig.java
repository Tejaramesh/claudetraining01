package ai.caramel.support.config;

import ai.caramel.support.chat.SupportPromptProvider;
import ai.caramel.support.memory.BoundedChatMemoryRepository;
import java.time.Clock;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.MessageChatMemoryAdvisor;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.memory.ChatMemoryRepository;
import org.springframework.ai.chat.memory.MessageWindowChatMemory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class ChatClientConfig {

    /** Bounded, expiring conversation store (replaces Spring AI's unbounded default). */
    @Bean
    public ChatMemoryRepository chatMemoryRepository(ChatProperties properties) {
        ChatProperties.Memory memory = properties.chat().memory();
        return new BoundedChatMemoryRepository(memory.sessionTtl(), memory.maxSessions(), Clock.systemUTC());
    }

    /** Message window: holds at most {@code caramel.chat.memory.max-messages} messages per session. */
    @Bean
    public ChatMemory chatMemory(ChatMemoryRepository repository, ChatProperties properties) {
        return MessageWindowChatMemory.builder()
                .chatMemoryRepository(repository)
                .maxMessages(properties.chat().memory().maxMessages())
                .build();
    }

    /**
     * The single {@link ChatClient} used by the chat endpoints. The server-side system prompt is sent
     * on every call. It is passed as a template parameter, not as the template text itself, so a
     * configured topic, tone or facts value containing braces is never re-interpreted.
     */
    @Bean
    public ChatClient chatClient(
            ChatClient.Builder builder, ChatMemory chatMemory, SupportPromptProvider prompts) {
        return builder
                .defaultSystem(system -> system.text("{systemPrompt}").param("systemPrompt", prompts.systemPrompt()))
                .defaultAdvisors(MessageChatMemoryAdvisor.builder(chatMemory).build())
                .build();
    }
}

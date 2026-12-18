package ai.caramel.support.chat;

import ai.caramel.support.config.ChatClientConfig;
import ai.caramel.support.config.ChatProperties;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.memory.ChatMemoryRepository;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.core.io.DefaultResourceLoader;

/** Assembles a {@link ChatService} through the real configuration methods, around a mocked model. */
public final class ChatServices {

    /** The service plus the memory behind it, so tests can look at what was stored. */
    public record Assembly(ChatService service, ChatMemory memory, ChatClient client) {
    }

    private ChatServices() {
    }

    public static ChatService create(ChatModel model, ChatProperties properties) {
        return assemble(model, properties).service();
    }

    public static Assembly assemble(ChatModel model, ChatProperties properties) {
        ChatClientConfig config = new ChatClientConfig();
        ChatMemoryRepository repository = config.chatMemoryRepository(properties);
        ChatMemory memory = config.chatMemory(repository, properties);
        SupportPromptProvider prompts = new SupportPromptProvider(properties, new DefaultResourceLoader());
        ChatClient client = config.chatClient(ChatClient.builder(model), memory, prompts);
        return new Assembly(new ChatService(client, properties), memory, client);
    }
}

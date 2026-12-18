package ai.caramel.support.error;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import ai.caramel.support.chat.ChatController;
import ai.caramel.support.chat.ChatService;
import ai.caramel.support.config.ChatProperties;
import com.google.genai.errors.ClientException;
import com.google.genai.errors.ServerException;
import java.util.stream.Stream;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

/**
 * One test per failure code (Constitution IV, spec FR-011). Every failure is thrown with sentinel
 * text in its message; none of it, no stack frame, no class name and no key may reach the response
 * body or the logs.
 */
@WebMvcTest(ChatController.class)
@EnableConfigurationProperties(ChatProperties.class)
@Import(ChatExceptionHandler.class)
@ActiveProfiles("test")
@TestPropertySource(properties = "spring.ai.google.genai.api-key=SENTINEL-KEY-VALUE")
@ExtendWith(OutputCaptureExtension.class)
class ChatErrorMappingTest {

    static final String SESSION = "3f2b8c1e-5d4a-4e9b-9a7c-1c2d3e4f5a6b";
    static final String PROVIDER_TEXT = "SENTINEL-PROVIDER-TEXT";

    @Autowired
    MockMvc mvc;

    @MockitoBean
    ChatService chatService;

    static Stream<Arguments> failures() {
        return Stream.of(
                Arguments.of(ChatFailure.RATE_LIMITED, new RuntimeException(PROVIDER_TEXT,
                        new ClientException(429, "RESOURCE_EXHAUSTED", PROVIDER_TEXT))),
                Arguments.of(ChatFailure.UNAVAILABLE, new RuntimeException(PROVIDER_TEXT,
                        new ServerException(503, "UNAVAILABLE", PROVIDER_TEXT))),
                Arguments.of(ChatFailure.TIMEOUT, new ChatTimeoutException()),
                Arguments.of(ChatFailure.EMPTY_REPLY, new EmptyReplyException()),
                Arguments.of(ChatFailure.INTERNAL, new IllegalStateException(PROVIDER_TEXT)));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("failures")
    void eachFailureGivesAFriendlyProblemResponseAndLeaksNothing(
            ChatFailure expected, RuntimeException thrown, CapturedOutput output) throws Exception {
        when(chatService.reply(anyString(), anyString())).thenThrow(thrown);

        MvcResult result = mvc.perform(post("/api/chat").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sessionId\":\"" + SESSION + "\",\"message\":\"hello\"}"))
                .andReturn();

        String body = result.getResponse().getContentAsString();
        assertThat(result.getResponse().getStatus()).isEqualTo(expected.status().value());
        assertThat(result.getResponse().getContentType()).startsWith("application/problem+json");
        assertThat(body).contains("\"code\":\"" + expected.code() + "\"");
        assertThat(body).contains(expected.detail());

        for (String forbidden : new String[] {
            PROVIDER_TEXT, "SENTINEL-KEY-VALUE", "at ai.caramel", "Exception", "com.google", "RESOURCE_EXHAUSTED"
        }) {
            assertThat(body).as("response body").doesNotContain(forbidden);
        }
        assertThat(output.getAll()).as("logs").doesNotContain(PROVIDER_TEXT).doesNotContain("SENTINEL-KEY-VALUE");
    }
}

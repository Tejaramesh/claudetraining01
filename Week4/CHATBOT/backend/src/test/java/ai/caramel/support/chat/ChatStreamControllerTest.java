package ai.caramel.support.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import ai.caramel.support.config.ChatProperties;
import ai.caramel.support.error.ChatExceptionHandler;
import com.google.genai.errors.ClientException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import reactor.core.publisher.Flux;

/** Contract: contracts/chat-stream.md. Exactly one terminal event ends every stream. */
@WebMvcTest(ChatStreamController.class)
@EnableConfigurationProperties(ChatProperties.class)
@Import(ChatExceptionHandler.class)
@ActiveProfiles("test")
class ChatStreamControllerTest {

    static final String SESSION = "3f2b8c1e-5d4a-4e9b-9a7c-1c2d3e4f5a6b";
    static final String BODY = "{\"sessionId\":\"" + SESSION + "\",\"message\":\"hello\"}";

    @Autowired
    MockMvc mvc;

    @MockitoBean
    ChatService chatService;

    /** Performs the request and, if the response is asynchronous, completes it. Returns the body. */
    String streamBody(String body) throws Exception {
        MvcResult result = mvc.perform(post("/api/chat/stream")
                        .contentType(MediaType.APPLICATION_JSON)
                        .accept(MediaType.TEXT_EVENT_STREAM, MediaType.APPLICATION_PROBLEM_JSON)
                        .content(body))
                .andReturn();
        if (result.getRequest().isAsyncStarted()) {
            mvc.perform(asyncDispatch(result));
        }
        return result.getResponse().getContentAsString();
    }

    static int count(String text, String event) {
        Matcher matcher = Pattern.compile("(?m)^event:\\s*" + event + "\\s*$").matcher(text);
        int n = 0;
        while (matcher.find()) {
            n++;
        }
        return n;
    }

    @Test
    void aCompletedStreamHasTokenEventsThenExactlyOneDone() throws Exception {
        when(chatService.stream(anyString(), anyString())).thenReturn(Flux.just("An HTTP ", "429 means ", "slow down."));

        String out = streamBody(BODY);

        assertThat(count(out, "token")).isEqualTo(3);
        assertThat(count(out, "done")).isEqualTo(1);
        assertThat(count(out, "error")).isEqualTo(0);
        assertThat(out).contains("An HTTP ").contains("429 means ").contains("slow down.");
        assertThat(out.lastIndexOf("event:done")).isGreaterThan(out.lastIndexOf("event:token"));
    }

    @Test
    void aStreamThatFailsMidwayEndsWithExactlyOneFriendlyErrorAndNoDone() throws Exception {
        when(chatService.stream(anyString(), anyString())).thenReturn(Flux.concat(
                Flux.just("partial "),
                Flux.error(new RuntimeException("SENTINEL-PROVIDER-TEXT",
                        new ClientException(429, "RESOURCE_EXHAUSTED", "SENTINEL-PROVIDER-TEXT")))));

        String out = streamBody(BODY);

        assertThat(count(out, "token")).isEqualTo(1);
        assertThat(count(out, "error")).isEqualTo(1);
        assertThat(count(out, "done")).isEqualTo(0);
        assertThat(out).contains("\"code\":\"RATE_LIMITED\"");
        assertThat(out).contains("The assistant is busy right now. Please wait a moment and try again.");
        assertThat(out).doesNotContain("SENTINEL-PROVIDER-TEXT").doesNotContain("RESOURCE_EXHAUSTED");
    }

    @Test
    void aStreamThatProducesNothingIsAnEmptyReplyError() throws Exception {
        when(chatService.stream(anyString(), anyString()))
                .thenReturn(Flux.error(new ai.caramel.support.error.EmptyReplyException()));

        String out = streamBody(BODY);

        assertThat(count(out, "error")).isEqualTo(1);
        assertThat(count(out, "done")).isEqualTo(0);
        assertThat(out).contains("\"code\":\"EMPTY_REPLY\"");
    }

    @Test
    void anInvalidRequestIsRejectedBeforeAnyStreamStarts() throws Exception {
        MvcResult result = mvc.perform(post("/api/chat/stream")
                        .contentType(MediaType.APPLICATION_JSON)
                        .accept(MediaType.TEXT_EVENT_STREAM, MediaType.APPLICATION_PROBLEM_JSON)
                        .content("{\"sessionId\":\"abc\",\"message\":\"hello\"}"))
                .andReturn();

        assertThat(result.getResponse().getStatus()).isEqualTo(400);
        assertThat(result.getResponse().getContentType()).startsWith("application/problem+json");
        assertThat(result.getResponse().getContentAsString()).contains("\"code\":\"INVALID_REQUEST\"");
        verifyNoInteractions(chatService);
    }
}

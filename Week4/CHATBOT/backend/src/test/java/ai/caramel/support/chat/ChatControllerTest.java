package ai.caramel.support.chat;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import ai.caramel.support.config.ChatProperties;
import ai.caramel.support.error.ChatExceptionHandler;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(ChatController.class)
@EnableConfigurationProperties(ChatProperties.class)
@Import(ChatExceptionHandler.class)
@ActiveProfiles("test")
class ChatControllerTest {

    static final String SESSION = "3f2b8c1e-5d4a-4e9b-9a7c-1c2d3e4f5a6b";

    @Autowired
    MockMvc mvc;

    @MockitoBean
    ChatService chatService;

    static String body(String sessionId, String message) {
        return "{\"sessionId\":\"" + sessionId + "\",\"message\":\"" + message + "\"}";
    }

    @Test
    void validRequestReturnsTheReply() throws Exception {
        when(chatService.reply(anyString(), anyString())).thenReturn("Rate limited.");

        mvc.perform(post("/api/chat").contentType(MediaType.APPLICATION_JSON)
                        .content(body(SESSION, "What does a 429 mean?")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reply").value("Rate limited."));
    }

    @Test
    void blankMessageIsRejected() throws Exception {
        mvc.perform(post("/api/chat").contentType(MediaType.APPLICATION_JSON)
                        .content(body(SESSION, "   ")))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
        verifyNoInteractions(chatService);
    }

    @Test
    void messageOver4000CharactersIsRejectedAndNotEchoed() throws Exception {
        String tooLong = "x".repeat(4001);

        mvc.perform(post("/api/chat").contentType(MediaType.APPLICATION_JSON)
                        .content(body(SESSION, tooLong)))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"))
                .andExpect(content().string(not(containsString("xxxxxxxx"))));
        verifyNoInteractions(chatService);
    }

    @Test
    void messageOfExactly4000CharactersIsAccepted() throws Exception {
        when(chatService.reply(anyString(), any())).thenReturn("ok");

        mvc.perform(post("/api/chat").contentType(MediaType.APPLICATION_JSON)
                        .content(body(SESSION, "x".repeat(4000))))
                .andExpect(status().isOk());
    }

    @Test
    void sessionIdThatIsNotAUuidIsRejected() throws Exception {
        mvc.perform(post("/api/chat").contentType(MediaType.APPLICATION_JSON)
                        .content(body("abc", "hello")))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
        verifyNoInteractions(chatService);
    }
}

package community.ai;

import com.fasterxml.jackson.databind.ObjectMapper;
import community.ai.dto.AiChatDto;
import community.ai.service.OllamaChatService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AiControllerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockBean
    private OllamaChatService ollamaChatService;

    @Test
    @DisplayName("로그인 사용자는 AI 채팅 API를 호출할 수 있다")
    @WithMockUser(username = "user@test.com", roles = "USER")
    void authenticatedUserCanCallAiChat() throws Exception {
        AiChatDto.ChatRequest request = new AiChatDto.ChatRequest(
                null,
                List.of(new AiChatDto.Message("user", "안녕", null)),
                "",
                false,
                0.7
        );

        when(ollamaChatService.chat(any(AiChatDto.ChatRequest.class)))
                .thenReturn(AiChatDto.ChatResponse.builder()
                        .model("gemma4:e2b-it-q4_K_M")
                        .reply("안녕하세요.")
                        .finishReason("stop")
                        .latencyMs(123L)
                        .usage(AiChatDto.Usage.builder()
                                .promptTokens(10)
                                .completionTokens(5)
                                .totalTokens(15)
                                .build())
                        .build());

        mockMvc.perform(post("/ai/chat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.model").value("gemma4:e2b-it-q4_K_M"))
                .andExpect(jsonPath("$.data.reply").value("안녕하세요."))
                .andExpect(jsonPath("$.data.usage.total_tokens").value(15));
    }

    @Test
    @DisplayName("비로그인 사용자는 AI 채팅 API를 호출할 수 없다")
    void anonymousUserCannotCallAiChat() throws Exception {
        AiChatDto.ChatRequest request = new AiChatDto.ChatRequest(
                null,
                List.of(new AiChatDto.Message("user", "안녕", null)),
                "",
                false,
                0.7
        );

        mockMvc.perform(post("/ai/chat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("AI 채팅 메시지는 한 번에 20개까지만 받는다")
    @WithMockUser(username = "user@test.com", roles = "USER")
    void oversizedMessageListIsRejectedBeforeServiceCall() throws Exception {
        List<AiChatDto.Message> messages = java.util.stream.IntStream.rangeClosed(0, AiChatDto.CHAT_MESSAGE_COUNT_MAX)
                .mapToObj(index -> new AiChatDto.Message("user", "메시지 " + index, null))
                .collect(java.util.stream.Collectors.toList());
        AiChatDto.ChatRequest request = new AiChatDto.ChatRequest(null, messages, null, false, 0.7);

        mockMvc.perform(post("/ai/chat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(ollamaChatService);
    }
}

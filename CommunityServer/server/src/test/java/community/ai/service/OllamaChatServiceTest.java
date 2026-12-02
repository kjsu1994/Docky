package community.ai.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import community.ai.config.OllamaProperties;
import community.ai.dto.AiChatDto;
import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.client.RestTemplate;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class OllamaChatServiceTest {

    @Test
    void rejectsTooManyMessagesBeforeProviderCall() {
        OllamaChatService service = serviceWithProviderEnabled();
        List<AiChatDto.Message> messages = IntStream.rangeClosed(0, AiChatDto.CHAT_MESSAGE_COUNT_MAX)
                .mapToObj(index -> new AiChatDto.Message("user", "메시지 " + index, null))
                .collect(Collectors.toList());

        assertThatThrownBy(() -> service.chat(request(messages)))
                .isInstanceOfSatisfying(BusinessLogicException.class, exception ->
                        assertThat(exception.getExceptionCode()).isEqualTo(ExceptionCode.AI_INVALID_MESSAGE));
    }

    @Test
    void rejectsOversizedMessageContentBeforeProviderCall() {
        OllamaChatService service = serviceWithProviderEnabled();
        String oversizedContent = "가".repeat(AiChatDto.CHAT_MESSAGE_CONTENT_LENGTH_MAX + 1);

        assertThatThrownBy(() -> service.chat(request(List.of(new AiChatDto.Message("user", oversizedContent, null)))))
                .isInstanceOfSatisfying(BusinessLogicException.class, exception ->
                        assertThat(exception.getExceptionCode()).isEqualTo(ExceptionCode.AI_INVALID_MESSAGE));
    }

    @Test
    void rejectsOversizedEncodedImageBeforeDecode() {
        OllamaProperties properties = propertiesWithProviderEnabled();
        properties.setMaxImageBytes(8L);
        OllamaChatService service = new OllamaChatService(properties, new ObjectMapper());

        String oversizedImage = "a".repeat(200);
        assertThatThrownBy(() -> service.chat(request(List.of(new AiChatDto.Message("user", null, List.of(oversizedImage))))))
                .isInstanceOfSatisfying(BusinessLogicException.class, exception ->
                        assertThat(exception.getExceptionCode()).isEqualTo(ExceptionCode.AI_IMAGE_TOO_LARGE));
    }

    @Test
    void reusesConfiguredRestTemplateAcrossRequests() {
        OllamaChatService service = serviceWithProviderEnabled();

        RestTemplate first = ReflectionTestUtils.invokeMethod(service, "ollamaRestTemplate");
        RestTemplate second = ReflectionTestUtils.invokeMethod(service, "ollamaRestTemplate");

        assertThat(first).isSameAs(second);
    }

    @Test
    void sendsChatCompletionPostThroughBoundedReader() {
        OllamaChatService service = serviceWithProviderEnabled();
        RestTemplate restTemplate = ReflectionTestUtils.invokeMethod(service, "ollamaRestTemplate");
        MockRestServiceServer server = MockRestServiceServer.bindTo(restTemplate).build();

        server.expect(requestTo("http://localhost:11434/v1/chat/completions"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(content().json("{\"messages\":[{\"role\":\"user\",\"content\":\"hello\"}],\"stream\":false,\"temperature\":0.7}"))
                .andRespond(withSuccess("{\"model\":\"qwen3.5:2b-q4_K_M\",\"choices\":[{\"message\":{\"content\":\"hello back\"},\"finish_reason\":\"stop\"}],\"created\":1,\"usage\":{\"prompt_tokens\":1,\"completion_tokens\":2,\"total_tokens\":3}}",
                        MediaType.APPLICATION_JSON));

        AiChatDto.ChatResponse response = service.chat(request(List.of(new AiChatDto.Message("user", "hello", null))));

        assertThat(response.getReply()).isEqualTo("hello back");
        assertThat(response.getFinishReason()).isEqualTo("stop");
        assertThat(response.getUsage().getTotalTokens()).isEqualTo(3);
        server.verify();
    }

    @Test
    void usesBoundedResponseReaderForProviderResponse() throws Exception {
        String source = Files.readString(Path.of("src/main/java/community/ai/service/OllamaChatService.java"));

        assertThat(source)
                .contains("ExternalApiResponseReader.postJsonForUtf8")
                .contains("OLLAMA_RESPONSE_MAX_BYTES")
                .doesNotContain("postForEntity(")
                .doesNotContain("ResponseEntity<String>");
    }

    @Test
    void sendsReasoningEffortAndStripsThinkTagsForOrnithModel() {
        OllamaProperties properties = propertiesWithProviderEnabled();
        properties.setReasoningEffort("none");
        OllamaChatService service = new OllamaChatService(properties, new ObjectMapper());
        RestTemplate restTemplate = ReflectionTestUtils.invokeMethod(service, "ollamaRestTemplate");
        MockRestServiceServer server = MockRestServiceServer.bindTo(restTemplate).build();

        server.expect(requestTo("http://localhost:11434/v1/chat/completions"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(content().json("{\"model\":\"ornith:9b-q4_K_M\",\"reasoning_effort\":\"none\",\"stream\":false}"))
                .andRespond(withSuccess("{\"model\":\"ornith:9b-q4_K_M\",\"choices\":[{\"message\":{\"content\":\"<think>짧게 생각</think>안녕하세요!\"},\"finish_reason\":\"stop\"}],\"created\":1}",
                        MediaType.APPLICATION_JSON));

        AiChatDto.ChatResponse response = service.chat(request(List.of(new AiChatDto.Message("user", "안녕", null))));

        assertThat(response.getModel()).isEqualTo("ornith:9b-q4_K_M");
        assertThat(response.getReply()).isEqualTo("안녕하세요!");
        server.verify();
    }

    @Test
    void routesImageMessagesToVisionModelWithOpenAiImageUrlParts() {
        OllamaChatService service = serviceWithProviderEnabled();
        RestTemplate restTemplate = ReflectionTestUtils.invokeMethod(service, "ollamaRestTemplate");
        MockRestServiceServer server = MockRestServiceServer.bindTo(restTemplate).build();

        String tinyPngBase64 = "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+/p9sAAAAASUVORK5CYII=";
        server.expect(requestTo("http://localhost:11434/v1/chat/completions"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(content().json("{\"model\":\"ornith-1.5:9b\",\"messages\":[{\"role\":\"user\",\"content\":[{\"type\":\"text\",\"text\":\"이게 뭐야?\"},{\"type\":\"image_url\",\"image_url\":{\"url\":\"data:image/jpeg;base64," + tinyPngBase64 + "\"}}]}]}"))
                .andRespond(withSuccess("{\"model\":\"ornith-1.5:9b\",\"choices\":[{\"message\":{\"content\":\"흰색 점입니다.\"},\"finish_reason\":\"stop\"}]}",
                        MediaType.APPLICATION_JSON));

        AiChatDto.ChatResponse response = service.chat(request(List.of(new AiChatDto.Message("user", "이게 뭐야?", List.of(tinyPngBase64)))));

        assertThat(response.getModel()).isEqualTo("ornith-1.5:9b");
        assertThat(response.getReply()).isEqualTo("흰색 점입니다.");
        server.verify();
    }

    private OllamaChatService serviceWithProviderEnabled() {
        return new OllamaChatService(propertiesWithProviderEnabled(), new ObjectMapper());
    }

    private OllamaProperties propertiesWithProviderEnabled() {
        OllamaProperties properties = new OllamaProperties();
        properties.setEnabled(true);
        properties.setBaseUrl("http://localhost:11434");
        return properties;
    }

    private AiChatDto.ChatRequest request(List<AiChatDto.Message> messages) {
        return new AiChatDto.ChatRequest(null, messages, null, false, 0.7);
    }
}

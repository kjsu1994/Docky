package community.ai.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import community.ai.config.OllamaProperties;
import community.ai.dto.AiChatDto;
import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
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
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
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

    @Test
    void sendsBearerAuthAndCustomPathAndOmitsReasoningEffortForGoogleGemma() {
        OllamaProperties properties = new OllamaProperties();
        properties.setEnabled(true);
        properties.setBaseUrl("https://generativelanguage.googleapis.com/v1beta/openai");
        properties.setChatCompletionsPath("/chat/completions");
        properties.setApiKey("test-dummy-key");
        properties.setChatModel("gemma-4-31b-it");
        properties.setVisionModel("gemma-4-31b-it");
        properties.setReasoningEffort("none");

        OllamaChatService service = new OllamaChatService(properties, new ObjectMapper());
        RestTemplate restTemplate = ReflectionTestUtils.invokeMethod(service, "ollamaRestTemplate");
        MockRestServiceServer server = MockRestServiceServer.bindTo(restTemplate).build();

        server.expect(requestTo("https://generativelanguage.googleapis.com/v1beta/openai/chat/completions"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer test-dummy-key"))
                .andExpect(content().string(not(containsString("reasoning_effort"))))
                .andExpect(content().json("{\"model\":\"gemma-4-31b-it\",\"stream\":false}"))
                .andRespond(withSuccess("{\"model\":\"gemma-4-31b-it\",\"choices\":[{\"message\":{\"content\":\"<thought>Greeting analysis</thought>안녕하세요!\"},\"finish_reason\":\"stop\"}]}",
                        MediaType.APPLICATION_JSON));

        AiChatDto.ChatResponse response = service.chat(request(List.of(new AiChatDto.Message("user", "안녕", null))));

        assertThat(response.getModel()).isEqualTo("gemma-4-31b-it");
        assertThat(response.getReply()).isEqualTo("안녕하세요!");
        server.verify();
    }

    @Test
    void retriesTransient503AndSucceeds() {
        OllamaProperties properties = propertiesWithProviderEnabled();
        properties.setMaxRetries(1);
        OllamaChatService service = new OllamaChatService(properties, new ObjectMapper());
        RestTemplate restTemplate = ReflectionTestUtils.invokeMethod(service, "ollamaRestTemplate");
        MockRestServiceServer server = MockRestServiceServer.bindTo(restTemplate).build();

        server.expect(requestTo("http://localhost:11434/v1/chat/completions"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));
        server.expect(requestTo("http://localhost:11434/v1/chat/completions"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess("{\"model\":\"gemma-4-31b-it\",\"choices\":[{\"message\":{\"content\":\"재시도 성공\"},\"finish_reason\":\"stop\"}]}",
                        MediaType.APPLICATION_JSON));

        AiChatDto.ChatResponse response = service.chat(request(List.of(new AiChatDto.Message("user", "안녕", null))));

        assertThat(response.getReply()).isEqualTo("재시도 성공");
        server.verify();
    }

    @Test
    void generatesImageBytesFromGeminiNativeEndpointAndFallsBackOn429() {
        OllamaProperties properties = new OllamaProperties();
        properties.setEnabled(true);
        properties.setBaseUrl("https://generativelanguage.googleapis.com/v1beta/openai");
        properties.setApiKey("test-dummy-key");
        properties.setImageEnabled(true);
        properties.setImageProvider("gemini");
        properties.setImageBaseUrl("https://generativelanguage.googleapis.com/v1beta");
        properties.setImageModel("gemini-3.1-flash-lite-image");

        OllamaChatService service = new OllamaChatService(properties, new ObjectMapper());
        RestTemplate restTemplate = ReflectionTestUtils.invokeMethod(service, "ollamaRestTemplate");
        MockRestServiceServer server = MockRestServiceServer.bindTo(restTemplate).build();

        String tinyPngBase64 = "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+/p9sAAAAASUVORK5CYII=";
        server.expect(requestTo("https://generativelanguage.googleapis.com/v1beta/models/gemini-3.1-flash-lite-image:generateContent"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("x-goog-api-key", "test-dummy-key"))
                .andRespond(withSuccess("{\"candidates\":[{\"content\":{\"parts\":[{\"inlineData\":{\"mimeType\":\"image/png\",\"data\":\"" + tinyPngBase64 + "\"}}]}}]}",
                        MediaType.APPLICATION_JSON));

        byte[] bytes = service.generateImageBytes("cute crayon cat");
        assertThat(bytes).isNotNull();
        assertThat(bytes.length).isGreaterThan(20);
        server.verify();

        // 429 발생 시 예외 없이 null 반환 및 쿨다운 진입 확인
        server.reset();
        server.expect(requestTo("https://generativelanguage.googleapis.com/v1beta/models/gemini-3.1-flash-lite-image:generateContent"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));

        assertThat(service.generateImageBytes("cute crayon dog")).isNull();
        assertThat(service.isImageGenerationEnabled()).isFalse();
        server.verify();
    }

    @Test
    void generatesImageBytesFromLocalOpenAiEndpointWithoutApiKey() {
        OllamaProperties properties = new OllamaProperties();
        properties.setEnabled(true);
        properties.setBaseUrl("https://generativelanguage.googleapis.com/v1beta/openai");
        properties.setImageEnabled(true);
        properties.setImageProvider("openai");
        properties.setImageBaseUrl("http://host.docker.internal:7865");
        properties.setImageModel("sdxl-turbo");

        OllamaChatService service = new OllamaChatService(properties, new ObjectMapper());
        RestTemplate restTemplate = ReflectionTestUtils.invokeMethod(service, "ollamaRestTemplate");
        MockRestServiceServer server = MockRestServiceServer.bindTo(restTemplate).build();

        String tinyPngBase64 = "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+/p9sAAAAASUVORK5CYII=";
        server.expect(requestTo("http://host.docker.internal:7865/v1/images/generations"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(content().json("{\"model\":\"sdxl-turbo\",\"size\":\"512x384\",\"response_format\":\"b64_json\"}"))
                .andRespond(withSuccess("{\"created\":1,\"data\":[{\"b64_json\":\"" + tinyPngBase64 + "\"}]}",
                        MediaType.APPLICATION_JSON));

        byte[] bytes = service.generateImageBytes("cute MS Paint crayon cat");
        assertThat(bytes).isNotNull();
        assertThat(bytes.length).isGreaterThan(20);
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

package community.ai.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import community.ai.config.OllamaProperties;
import community.ai.dto.AiChatDto;
import community.common.http.ExternalApiResponseReader;
import community.common.http.ExternalApiRestTemplateFactory;
import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestTemplate;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class OllamaChatService {

    private static final String CHAT_COMPLETIONS_PATH = "/v1/chat/completions";
    private static final int OLLAMA_RESPONSE_MAX_BYTES = 2 * 1024 * 1024;

    private final OllamaProperties ollamaProperties;
    private final ObjectMapper objectMapper;
    private final Object restTemplateLock = new Object();
    private volatile RestTemplate restTemplate;

    public AiChatDto.ChatResponse chat(AiChatDto.ChatRequest request) {
        if (!ollamaProperties.isEnabled() || !StringUtils.hasText(ollamaProperties.getBaseUrl())) {
            throw new BusinessLogicException(ExceptionCode.AI_PROVIDER_NOT_CONFIGURED,
                    "Ollama 제공자 설정이 비활성화되었거나 기본 URL이 비어 있습니다.");
        }

        validateRequest(request);

        String model = resolveModel(request);
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("model", model);
        payload.put("messages", buildMessages(request.getMessages()));
        payload.put("stream", false);

        if (request.getTemperature() != null) {
            payload.put("temperature", request.getTemperature());
        }
        if (StringUtils.hasText(request.getTemplate())) {
            payload.put("template", request.getTemplate());
        }
        String reasoningEffort = resolveReasoningEffort(request);
        if (StringUtils.hasText(reasoningEffort)) {
            payload.put("reasoning_effort", reasoningEffort);
        }

        String baseUrl = trimTrailingSlash(ollamaProperties.getBaseUrl());
        String url = baseUrl + CHAT_COMPLETIONS_PATH;

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);

        long startedAt = System.currentTimeMillis();
        try {
            String responseBody = ExternalApiResponseReader.postJsonForUtf8(
                    ollamaRestTemplate(),
                    url,
                    headers,
                    objectMapper.writeValueAsString(payload),
                    OLLAMA_RESPONSE_MAX_BYTES
            );

            JsonNode root = objectMapper.readTree(responseBody);
            JsonNode choice = root.path("choices").path(0);
            JsonNode assistantMessage = choice.path("message");
            String reply = cleanAssistantReply(assistantMessage.path("content").asText(""));
            if (!StringUtils.hasText(reply)) {
                reply = cleanAssistantReply(assistantMessage.path("reasoning").asText(""));
            }
            if (!StringUtils.hasText(reply)) {
                throw new BusinessLogicException(ExceptionCode.UPSTREAM_API_ERROR,
                        "Ollama 응답에 답변 메시지가 포함되지 않았습니다.");
            }

            JsonNode usageNode = root.path("usage");
            return AiChatDto.ChatResponse.builder()
                    .model(readText(root, "model", model))
                    .reply(reply)
                    .finishReason(readText(choice, "finish_reason", null))
                    .created(root.path("created").isNumber() ? root.path("created").asLong() : null)
                    .latencyMs(System.currentTimeMillis() - startedAt)
                    .usage(AiChatDto.Usage.builder()
                            .promptTokens(readInt(usageNode, "prompt_tokens"))
                            .completionTokens(readInt(usageNode, "completion_tokens"))
                            .totalTokens(readInt(usageNode, "total_tokens"))
                            .build())
                    .build();
        } catch (BusinessLogicException ex) {
            throw ex;
        } catch (Exception ex) {
            log.warn("Ollama chat request failed. endpoint={}, modelLength={}, errorType={}",
                    CHAT_COMPLETIONS_PATH, safeLength(model), ex.getClass().getSimpleName(), ex);
            throw new BusinessLogicException(ExceptionCode.UPSTREAM_API_ERROR,
                    "Ollama 채팅 요청에 실패했습니다.");
        }
    }

    private int safeLength(String value) {
        return value == null ? 0 : value.length();
    }

    private void validateRequest(AiChatDto.ChatRequest request) {
        if (request == null) {
            throw new BusinessLogicException(ExceptionCode.AI_INVALID_MESSAGE,
                    "AI 채팅 요청 본문이 필요합니다.");
        }

        validateOptionalText(request.getModel(), AiChatDto.MODEL_NAME_LENGTH_MAX,
                "model은 100자 이하여야 합니다.");
        validateOptionalText(request.getTemplate(), AiChatDto.TEMPLATE_LENGTH_MAX,
                "template은 4,000자 이하여야 합니다.");

        if (Boolean.TRUE.equals(request.getStream())) {
            throw new BusinessLogicException(ExceptionCode.AI_STREAM_NOT_SUPPORTED,
                    "이 엔드포인트는 아직 스트리밍 응답을 지원하지 않습니다.");
        }

        if (request.getMessages() == null || request.getMessages().isEmpty()) {
            throw new BusinessLogicException(ExceptionCode.AI_INVALID_MESSAGE,
                    "메시지를 1개 이상 입력해주세요.");
        }
        if (request.getMessages().size() > AiChatDto.CHAT_MESSAGE_COUNT_MAX) {
            throw new BusinessLogicException(ExceptionCode.AI_INVALID_MESSAGE,
                    "메시지는 한 번에 20개까지만 보낼 수 있습니다.");
        }

        int imageCount = 0;
        for (AiChatDto.Message message : request.getMessages()) {
            if (message == null) {
                throw new BusinessLogicException(ExceptionCode.AI_INVALID_MESSAGE,
                        "메시지 항목은 비어 있을 수 없습니다.");
            }
            if (!isSupportedRole(message.getRole())) {
                throw new BusinessLogicException(ExceptionCode.AI_INVALID_MESSAGE,
                        "role은 system, user, assistant 중 하나여야 합니다.");
            }
            validateOptionalText(message.getContent(), AiChatDto.CHAT_MESSAGE_CONTENT_LENGTH_MAX,
                    "메시지 본문은 8,000자 이하여야 합니다.");

            boolean hasContent = StringUtils.hasText(message.getContent());
            boolean hasImages = message.getImages() != null && !message.getImages().isEmpty();
            if (!hasContent && !hasImages) {
                throw new BusinessLogicException(ExceptionCode.AI_INVALID_MESSAGE,
                        "각 메시지에는 텍스트 또는 이미지가 1개 이상 포함되어야 합니다.");
            }

            if (hasImages) {
                if (message.getImages().size() > AiChatDto.CHAT_MESSAGE_IMAGE_COUNT_MAX) {
                    throw new BusinessLogicException(ExceptionCode.AI_INVALID_MESSAGE,
                            "메시지 하나에는 이미지를 4개까지만 첨부할 수 있습니다.");
                }
                imageCount += message.getImages().size();
                for (String image : message.getImages()) {
                    validateBase64Image(image);
                }
            }
        }

        if (imageCount > ollamaProperties.getMaxImagesPerRequest()) {
            throw new BusinessLogicException(ExceptionCode.AI_INVALID_MESSAGE,
                    "한 번에 첨부할 수 있는 이미지 수를 초과했습니다. max_images_per_request="
                            + ollamaProperties.getMaxImagesPerRequest());
        }
    }

    private void validateOptionalText(String value, int maxLength, String message) {
        if (value != null && value.length() > maxLength) {
            throw new BusinessLogicException(ExceptionCode.AI_INVALID_MESSAGE, message);
        }
    }

    private boolean isSupportedRole(String role) {
        return "system".equals(role) || "user".equals(role) || "assistant".equals(role);
    }

    private List<Map<String, Object>> buildMessages(List<AiChatDto.Message> messages) {
        List<Map<String, Object>> items = new ArrayList<>();
        for (AiChatDto.Message message : messages) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("role", message.getRole());
            boolean hasImages = message.getImages() != null && !message.getImages().isEmpty();
            if (hasImages) {
                List<Map<String, Object>> contentParts = new ArrayList<>();
                if (StringUtils.hasText(message.getContent())) {
                    Map<String, Object> textPart = new LinkedHashMap<>();
                    textPart.put("type", "text");
                    textPart.put("text", message.getContent());
                    contentParts.add(textPart);
                }
                for (String image : message.getImages()) {
                    Map<String, Object> imagePart = new LinkedHashMap<>();
                    imagePart.put("type", "image_url");
                    Map<String, Object> imageUrl = new LinkedHashMap<>();
                    imageUrl.put("url", toImageDataUrl(image));
                    imagePart.put("image_url", imageUrl);
                    contentParts.add(imagePart);
                }
                item.put("content", contentParts);
            } else {
                item.put("content", message.getContent() == null ? "" : message.getContent());
            }
            items.add(item);
        }
        return items;
    }

    private String resolveModel(AiChatDto.ChatRequest request) {
        if (StringUtils.hasText(request.getModel())) {
            return request.getModel().trim();
        }
        boolean hasImages = request.getMessages().stream()
                .anyMatch(message -> message.getImages() != null && !message.getImages().isEmpty());
        return hasImages ? ollamaProperties.getVisionModel() : ollamaProperties.getChatModel();
    }

    private String resolveReasoningEffort(AiChatDto.ChatRequest request) {
        if (request != null && StringUtils.hasText(request.getReasoningEffort())) {
            return request.getReasoningEffort().trim().toLowerCase();
        }
        if (StringUtils.hasText(ollamaProperties.getReasoningEffort())) {
            return ollamaProperties.getReasoningEffort().trim().toLowerCase();
        }
        return "";
    }

    private String cleanAssistantReply(String raw) {
        if (!StringUtils.hasText(raw)) {
            return "";
        }
        String stripped = raw.replaceAll("(?s)<think>.*?</think>", "").trim();
        return StringUtils.hasText(stripped) ? stripped : raw.trim();
    }

    private String toImageDataUrl(String imageValue) {
        String trimmed = imageValue.trim();
        if (trimmed.startsWith("data:") && trimmed.contains("base64,")) {
            return trimmed;
        }
        return "data:image/jpeg;base64," + normalizeBase64Image(trimmed);
    }

    private void validateBase64Image(String imageValue) {
        if (!StringUtils.hasText(imageValue)) {
            throw new BusinessLogicException(ExceptionCode.AI_INVALID_MESSAGE,
                    "이미지 값은 비어 있을 수 없습니다.");
        }

        String normalized = normalizeBase64Image(imageValue);
        if (normalized.length() > maxEncodedImageChars()) {
            throw new BusinessLogicException(ExceptionCode.AI_IMAGE_TOO_LARGE,
                    "이미지가 허용 바이트 크기를 초과했습니다: " + ollamaProperties.getMaxImageBytes());
        }
        // 전체 이미지를 byte[]로 디코딩 복사하지 않고 스트리밍 스캔으로 Base64 유효성과 디코딩 바이트 크기를 검증한다.
        long decodedBytes = computeValidatedBase64ByteLength(normalized);
        if (decodedBytes < 0L) {
            throw new BusinessLogicException(ExceptionCode.AI_INVALID_MESSAGE,
                    "이미지는 올바른 base64 문자열이어야 합니다.");
        }
        if (decodedBytes > ollamaProperties.getMaxImageBytes()) {
            throw new BusinessLogicException(ExceptionCode.AI_IMAGE_TOO_LARGE,
                    "이미지가 허용 바이트 크기를 초과했습니다: " + ollamaProperties.getMaxImageBytes());
        }
    }

    private long computeValidatedBase64ByteLength(String encoded) {
        int len = encoded.length();
        if (len == 0) {
            return 0L;
        }
        int padding = 0;
        int end = len;
        if (encoded.charAt(end - 1) == '=') {
            padding++;
            end--;
            if (end > 0 && encoded.charAt(end - 1) == '=') {
                padding++;
                end--;
            }
        }
        // 패딩이 포함된 경우 전체 길이는 4의 배수여야 하고, 비패딩 데이터 길이는 4로 나눈 나머지가 1일 수 없다.
        if (padding > 0 && (len % 4) != 0) {
            return -1L;
        }
        if (end == 0 || (end % 4) == 1) {
            return -1L;
        }
        for (int i = 0; i < end; i++) {
            if (!isBase64Char(encoded.charAt(i))) {
                return -1L;
            }
        }
        int fullGroups = end / 4;
        int remainder = end % 4;
        long extraBytes = remainder == 0 ? 0L : (remainder - 1L);
        return (long) fullGroups * 3L + extraBytes;
    }

    private boolean isBase64Char(char ch) {
        return (ch >= 'A' && ch <= 'Z')
                || (ch >= 'a' && ch <= 'z')
                || (ch >= '0' && ch <= '9')
                || ch == '+'
                || ch == '/';
    }

    private String normalizeBase64Image(String imageValue) {
        String trimmed = imageValue.trim();
        int markerIndex = trimmed.indexOf("base64,");
        if (trimmed.startsWith("data:") && markerIndex >= 0) {
            return trimmed.substring(markerIndex + "base64,".length());
        }
        return trimmed;
    }

    private long maxEncodedImageChars() {
        long maxBytes = Math.max(0L, ollamaProperties.getMaxImageBytes());
        return ((maxBytes + 2L) / 3L) * 4L + 128L;
    }

    private RestTemplate ollamaRestTemplate() {
        RestTemplate current = restTemplate;
        if (current != null) {
            return current;
        }

        synchronized (restTemplateLock) {
            current = restTemplate;
            if (current == null) {
                current = ExternalApiRestTemplateFactory.create(
                        ollamaProperties.getConnectTimeoutMs(),
                        ollamaProperties.getReadTimeoutMs()
                );
                restTemplate = current;
            }
            return current;
        }
    }

    private String trimTrailingSlash(String value) {
        if (value == null) {
            return "";
        }
        return value.endsWith("/") ? value.substring(0, value.length() - 1) : value;
    }

    private String readText(JsonNode node, String fieldName, String fallback) {
        JsonNode value = node.path(fieldName);
        return value.isMissingNode() || value.isNull() || !StringUtils.hasText(value.asText())
                ? fallback
                : value.asText();
    }

    private Integer readInt(JsonNode node, String fieldName) {
        JsonNode value = node.path(fieldName);
        return value.isNumber() ? value.asInt() : null;
    }
}

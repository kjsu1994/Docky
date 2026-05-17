package community.ai.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import community.ai.config.OllamaProperties;
import community.ai.dto.AiChatDto;
import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestTemplate;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class OllamaChatService {

    private static final String CHAT_COMPLETIONS_PATH = "/v1/chat/completions";

    private final OllamaProperties ollamaProperties;
    private final ObjectMapper objectMapper;

    public AiChatDto.ChatResponse chat(AiChatDto.ChatRequest request) {
        if (!ollamaProperties.isEnabled() || !StringUtils.hasText(ollamaProperties.getBaseUrl())) {
            throw new BusinessLogicException(ExceptionCode.AI_PROVIDER_NOT_CONFIGURED,
                    "Ollama is disabled or base URL is empty.");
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
        if (request.getTemplate() != null) {
            payload.put("template", request.getTemplate());
        }

        String baseUrl = trimTrailingSlash(ollamaProperties.getBaseUrl());
        String url = baseUrl + CHAT_COMPLETIONS_PATH;

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);

        long startedAt = System.currentTimeMillis();
        try {
            RestTemplate restTemplate = buildRestTemplate();
            ResponseEntity<String> response = restTemplate.postForEntity(
                    url,
                    new HttpEntity<>(payload, headers),
                    String.class
            );

            JsonNode root = objectMapper.readTree(response.getBody());
            JsonNode choice = root.path("choices").path(0);
            String reply = choice.path("message").path("content").asText("");
            if (!StringUtils.hasText(reply)) {
                throw new BusinessLogicException(ExceptionCode.UPSTREAM_API_ERROR,
                        "Ollama response did not include a reply message.");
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
            log.warn("Ollama chat request failed. model={}, url={}", model, url, ex);
            throw new BusinessLogicException(ExceptionCode.UPSTREAM_API_ERROR,
                    "Ollama chat request failed.");
        }
    }

    private void validateRequest(AiChatDto.ChatRequest request) {
        if (Boolean.TRUE.equals(request.getStream())) {
            throw new BusinessLogicException(ExceptionCode.AI_STREAM_NOT_SUPPORTED,
                    "Streaming is not supported by this endpoint yet.");
        }

        if (request.getMessages() == null || request.getMessages().isEmpty()) {
            throw new BusinessLogicException(ExceptionCode.AI_INVALID_MESSAGE,
                    "At least one message is required.");
        }

        int imageCount = 0;
        for (AiChatDto.Message message : request.getMessages()) {
            boolean hasContent = StringUtils.hasText(message.getContent());
            boolean hasImages = message.getImages() != null && !message.getImages().isEmpty();
            if (!hasContent && !hasImages) {
                throw new BusinessLogicException(ExceptionCode.AI_INVALID_MESSAGE,
                        "Each message must include content or at least one image.");
            }

            if (hasImages) {
                imageCount += message.getImages().size();
                for (String image : message.getImages()) {
                    validateBase64Image(image);
                }
            }
        }

        if (imageCount > ollamaProperties.getMaxImagesPerRequest()) {
            throw new BusinessLogicException(ExceptionCode.AI_INVALID_MESSAGE,
                    "Too many images in one request. max_images_per_request="
                            + ollamaProperties.getMaxImagesPerRequest());
        }
    }

    private List<Map<String, Object>> buildMessages(List<AiChatDto.Message> messages) {
        List<Map<String, Object>> items = new ArrayList<>();
        for (AiChatDto.Message message : messages) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("role", message.getRole());
            item.put("content", message.getContent() == null ? "" : message.getContent());
            if (message.getImages() != null && !message.getImages().isEmpty()) {
                List<String> normalizedImages = new ArrayList<>();
                for (String image : message.getImages()) {
                    normalizedImages.add(normalizeBase64Image(image));
                }
                item.put("images", normalizedImages);
            }
            items.add(item);
        }
        return items;
    }

    private String resolveModel(AiChatDto.ChatRequest request) {
        boolean hasImages = request.getMessages().stream()
                .anyMatch(message -> message.getImages() != null && !message.getImages().isEmpty());
        return hasImages ? ollamaProperties.getVisionModel() : ollamaProperties.getChatModel();
    }

    private void validateBase64Image(String imageValue) {
        if (!StringUtils.hasText(imageValue)) {
            throw new BusinessLogicException(ExceptionCode.AI_INVALID_MESSAGE,
                    "Image must not be blank.");
        }

        String normalized = normalizeBase64Image(imageValue);
        try {
            byte[] bytes = Base64.getDecoder().decode(normalized.getBytes(StandardCharsets.UTF_8));
            if (bytes.length > ollamaProperties.getMaxImageBytes()) {
                throw new BusinessLogicException(ExceptionCode.AI_IMAGE_TOO_LARGE,
                        "Image exceeds max allowed bytes: " + ollamaProperties.getMaxImageBytes());
            }
        } catch (IllegalArgumentException ex) {
            throw new BusinessLogicException(ExceptionCode.AI_INVALID_MESSAGE,
                    "Image must be a valid base64 string.");
        }
    }

    private String normalizeBase64Image(String imageValue) {
        String trimmed = imageValue.trim();
        int markerIndex = trimmed.indexOf("base64,");
        if (trimmed.startsWith("data:") && markerIndex >= 0) {
            return trimmed.substring(markerIndex + "base64,".length());
        }
        return trimmed;
    }

    private RestTemplate buildRestTemplate() {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(ollamaProperties.getConnectTimeoutMs());
        factory.setReadTimeout(ollamaProperties.getReadTimeoutMs());
        return new RestTemplate(factory);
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

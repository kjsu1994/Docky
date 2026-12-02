package community.ai.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import javax.validation.Valid;
import javax.validation.constraints.DecimalMax;
import javax.validation.constraints.DecimalMin;
import javax.validation.constraints.NotEmpty;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Pattern;
import javax.validation.constraints.Size;
import java.util.List;

public class AiChatDto {

    public static final int MODEL_NAME_LENGTH_MAX = 100;
    public static final int TEMPLATE_LENGTH_MAX = 4000;
    public static final int CHAT_MESSAGE_COUNT_MAX = 20;
    public static final int CHAT_MESSAGE_CONTENT_LENGTH_MAX = 8000;
    public static final int CHAT_MESSAGE_IMAGE_COUNT_MAX = 4;

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ChatRequest {
        @Size(max = MODEL_NAME_LENGTH_MAX, message = "model은 100자 이하여야 합니다.")
        private String model;

        @Valid
        @NotEmpty(message = "메시지는 1개 이상 필요합니다.")
        @Size(max = CHAT_MESSAGE_COUNT_MAX, message = "메시지는 한 번에 20개까지만 보낼 수 있습니다.")
        private List<@Valid @NotNull(message = "메시지 항목은 비어 있을 수 없습니다.") Message> messages;

        @Size(max = TEMPLATE_LENGTH_MAX, message = "template은 4,000자 이하여야 합니다.")
        private String template;
        private Boolean stream;

        @DecimalMin(value = "0.0", message = "temperature는 0 이상이어야 합니다.")
        @DecimalMax(value = "2.0", message = "temperature는 2 이하여야 합니다.")
        private Double temperature;

        @Size(max = 16, message = "reasoningEffort는 16자 이하여야 합니다.")
        private String reasoningEffort;

        public ChatRequest(String model, List<Message> messages, String template, Boolean stream, Double temperature) {
            this(model, messages, template, stream, temperature, null);
        }
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Message {
        @NotBlank(message = "role을 입력해주세요.")
        @Pattern(regexp = "system|user|assistant", message = "role은 system, user, assistant 중 하나여야 합니다.")
        private String role;

        @Size(max = CHAT_MESSAGE_CONTENT_LENGTH_MAX, message = "메시지 본문은 8,000자 이하여야 합니다.")
        private String content;

        @Size(max = CHAT_MESSAGE_IMAGE_COUNT_MAX, message = "메시지 하나에는 이미지를 4개까지만 첨부할 수 있습니다.")
        private List<String> images;
    }

    @Getter
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ChatResponse {
        private String model;
        private String reply;
        private String finishReason;
        private Long created;
        private Long latencyMs;
        private Usage usage;
    }

    @Getter
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Usage {
        private Integer promptTokens;
        private Integer completionTokens;
        private Integer totalTokens;
    }
}

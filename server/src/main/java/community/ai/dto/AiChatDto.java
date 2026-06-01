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
import javax.validation.constraints.Pattern;
import java.util.List;

public class AiChatDto {

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ChatRequest {
        private String model;

        @Valid
        @NotEmpty(message = "메시지는 1개 이상 필요합니다.")
        private List<Message> messages;

        private String template;
        private Boolean stream;

        @DecimalMin(value = "0.0", message = "temperature는 0 이상이어야 합니다.")
        @DecimalMax(value = "2.0", message = "temperature는 2 이하여야 합니다.")
        private Double temperature;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Message {
        @NotBlank(message = "role을 입력해주세요.")
        @Pattern(regexp = "system|user|assistant", message = "role은 system, user, assistant 중 하나여야 합니다.")
        private String role;

        private String content;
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

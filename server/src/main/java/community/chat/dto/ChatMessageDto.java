package community.chat.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import community.chat.entity.ChatMessage.MessageType;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class ChatMessageDto {
    @JsonProperty("roomId")
    private Long roomId;

    @JsonProperty("senderId")
    private Long senderId;

    @JsonProperty("senderName")
    private String senderName;

    private String message;
    private MessageType type;
    private String createdAt;
}

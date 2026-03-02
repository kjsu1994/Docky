package community.chat.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonAlias;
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

    @JsonProperty("fileUrl")
    @JsonAlias("file_url")
    private String fileUrl;

    @JsonProperty("fileName")
    @JsonAlias("file_name")
    private String fileName;

    @JsonProperty("fileContentType")
    @JsonAlias("file_content_type")
    private String fileContentType;

    @JsonProperty("fileSize")
    @JsonAlias("file_size")
    private Long fileSize;

    @JsonProperty("fileImage")
    @JsonAlias("file_image")
    private Boolean fileImage;
}

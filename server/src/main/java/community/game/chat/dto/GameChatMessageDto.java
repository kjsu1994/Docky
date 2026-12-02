package community.game.chat.dto;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class GameChatMessageDto {
    @JsonProperty("messageId")
    @JsonAlias("message_id")
    private String messageId;

    @JsonProperty("gameCode")
    @JsonAlias("game_code")
    private String gameCode;

    @JsonProperty("roomId")
    @JsonAlias("room_id")
    private Long roomId;

    @JsonProperty("senderId")
    @JsonAlias("sender_id")
    private Long senderId;

    @JsonProperty("senderName")
    @JsonAlias("sender_name")
    private String senderName;

    @JsonProperty("senderProfileUrl")
    @JsonAlias("sender_profile_url")
    private String senderProfileUrl;

    @JsonProperty("senderLevel")
    @JsonAlias("sender_level")
    private Integer senderLevel;

    private String message;
    private String type;
    private String createdAt;
}

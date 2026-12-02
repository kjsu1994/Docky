package community.chat.dto;

import com.fasterxml.jackson.annotation.JsonAlias;
import community.chat.entity.ChatRoom.ChatRoomType;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.List;

import javax.validation.constraints.Positive;
import javax.validation.constraints.Size;

public class ChatRoomDto {

    @Getter
    @Setter
    @AllArgsConstructor
    @NoArgsConstructor
    public static class Post {
        @Size(max = 120)
        private String title;
        private ChatRoomType type;
        @JsonAlias({"memberIds", "member_ids"})
        @Size(max = 50)
        private List<@Positive Long> memberIds;
    }

    @Getter
    @Setter
    @AllArgsConstructor
    @NoArgsConstructor
    public static class Patch {
        @Size(max = 120)
        private String title;
    }

    @Getter
    @Setter
    @Builder
    @AllArgsConstructor
    @NoArgsConstructor
    public static class Response {
        private Long chatRoomId;
        private String title;
        private ChatRoomType type;
        private String lastMessage;
        private String lastMessageTime;
        private int unreadCount;
    }
}

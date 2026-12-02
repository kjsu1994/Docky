package community.chat.dto;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import community.chat.entity.ChatMessage;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ChatMessageDtoContractTest {
    private final ObjectMapper objectMapper = new ObjectMapper()
            .setPropertyNamingStrategy(PropertyNamingStrategies.SNAKE_CASE);

    @Test
    void messageAcceptsSnakeCaseAndLegacyCamelFields() throws Exception {
        ChatMessageDto snakeCase = objectMapper.readValue(
                "{\"room_id\":3,\"sender_id\":7,\"sender_name\":\"사용자\",\"message\":\"안녕하세요\",\"type\":\"TALK\",\"file_url\":\"/api/file\",\"file_name\":\"a.png\",\"file_content_type\":\"image/png\",\"file_size\":123,\"file_image\":true}",
                ChatMessageDto.class
        );
        ChatMessageDto legacyCamel = objectMapper.readValue(
                "{\"roomId\":4,\"senderId\":8,\"senderName\":\"운영자\",\"message\":\"확인했습니다\",\"type\":\"TALK\"}",
                ChatMessageDto.class
        );

        assertThat(snakeCase.getRoomId()).isEqualTo(3L);
        assertThat(snakeCase.getSenderId()).isEqualTo(7L);
        assertThat(snakeCase.getSenderName()).isEqualTo("사용자");
        assertThat(snakeCase.getFileUrl()).isEqualTo("/api/file");
        assertThat(snakeCase.getFileImage()).isTrue();
        assertThat(legacyCamel.getRoomId()).isEqualTo(4L);
        assertThat(legacyCamel.getSenderId()).isEqualTo(8L);
    }

    @Test
    void messageSerializesExistingCamelWebsocketContract() throws Exception {
        ChatMessageDto message = ChatMessageDto.builder()
                .messageId(11L)
                .roomId(3L)
                .senderId(7L)
                .senderName("사용자")
                .message("안녕하세요")
                .type(ChatMessage.MessageType.TALK)
                .build();

        String json = objectMapper.writeValueAsString(message);

        assertThat(json).contains("\"messageId\":11");
        assertThat(json).contains("\"roomId\":3");
        assertThat(json).contains("\"senderId\":7");
        assertThat(json).doesNotContain("room_id");
        assertThat(json).doesNotContain("sender_id");
    }
}

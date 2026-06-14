package community.game.video.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import javax.validation.constraints.Size;
import java.time.LocalDateTime;
import java.util.Map;

public class VideoGameSignalDto {
    private static final int SIGNAL_TYPE_MAX_LENGTH = 40;

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Request {
        @Size(max = SIGNAL_TYPE_MAX_LENGTH)
        private String signalType;
        private Long clientSeq;
        private Map<String, Object> payload;
    }

    @Getter
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Payload {
        private String signalType;
        private String eventId;
        private String serverSentAt;
        private Long clientSeq;
        private String gameCode;
        private Long roomId;
        private String roomCode;
        private Long senderMemberId;
        private Integer senderSeatNo;
        private String senderNickname;
        private Boolean host;
        private Map<String, Object> payload;
        private LocalDateTime sentAt;
    }
}

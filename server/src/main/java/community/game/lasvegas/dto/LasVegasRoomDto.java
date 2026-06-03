package community.game.lasvegas.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.List;

public class LasVegasRoomDto {

    @Getter
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CreateRequest {
        private String title;
        private Integer roundCount;
        private Integer turnTimeSeconds;
    }

    @Getter
    @NoArgsConstructor
    @AllArgsConstructor
    public static class UpdateSettingsRequest {
        private Integer roundCount;
        private Integer turnTimeSeconds;
    }

    @Getter
    @NoArgsConstructor
    @AllArgsConstructor
    public static class JoinByCodeRequest {
        private String roomCode;
    }

    @Getter
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class PlayerSummary {
        private Long memberId;
        private String nickname;
        private String profileUrl;
        private Integer seatNo;
        private Boolean ready;
    }

    @Getter
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class RoomSummary {
        private Long roomId;
        private String roomCode;
        private String title;
        private String roomStatus;
        private Long hostMemberId;
        private Long chatRoomId;
        private Integer minPlayers;
        private Integer maxPlayers;
        private Integer roundCount;
        private Integer turnTimeSeconds;
        private Integer currentRoundNo;
        private List<PlayerSummary> players;
    }
}

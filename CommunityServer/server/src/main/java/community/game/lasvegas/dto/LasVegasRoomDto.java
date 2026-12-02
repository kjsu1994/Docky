package community.game.lasvegas.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.List;

import javax.validation.constraints.Max;
import javax.validation.constraints.Min;
import javax.validation.constraints.Size;

public class LasVegasRoomDto {
    private static final int TITLE_MAX_LENGTH = 120;
    private static final int ROOM_CODE_MAX_LENGTH = 32;

    @Getter
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CreateRequest {
        @Size(max = TITLE_MAX_LENGTH)
        private String title;
        @Min(1)
        @Max(10)
        private Integer roundCount;
        @Min(5)
        @Max(180)
        private Integer turnTimeSeconds;
    }

    @Getter
    @NoArgsConstructor
    @AllArgsConstructor
    public static class UpdateSettingsRequest {
        @Min(1)
        @Max(10)
        private Integer roundCount;
        @Min(5)
        @Max(180)
        private Integer turnTimeSeconds;
    }

    @Getter
    @NoArgsConstructor
    @AllArgsConstructor
    public static class JoinByCodeRequest {
        @Size(max = ROOM_CODE_MAX_LENGTH)
        private String roomCode;
    }

    @Getter
    @NoArgsConstructor
    @AllArgsConstructor
    public static class StartRequest {
        @Min(0)
        @Max(20)
        private Integer botCount;
    }

    @Getter
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class PlayerSummary {
        private Long memberId;
        private String nickname;
        private String profileUrl;
        private Integer level;
        private String rewardTier;
        private String frameCode;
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

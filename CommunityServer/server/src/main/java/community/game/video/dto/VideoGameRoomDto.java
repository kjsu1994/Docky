package community.game.video.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import javax.validation.constraints.Max;
import javax.validation.constraints.Min;
import javax.validation.constraints.Size;
import java.util.List;

public class VideoGameRoomDto {
    private static final int TITLE_MAX_LENGTH = 120;
    private static final int ROOM_CODE_MAX_LENGTH = 32;

    @Getter
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CreateRequest {
        @Size(max = TITLE_MAX_LENGTH)
        private String title;
        @Min(1)
        @Max(12)
        private Integer maxPlayers;
        @Min(5)
        @Max(180)
        private Integer turnTimeSeconds;
    }

    @Getter
    @NoArgsConstructor
    @AllArgsConstructor
    public static class UpdateSettingsRequest {
        @Min(1)
        @Max(12)
        private Integer maxPlayers;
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
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class GameSummary {
        private String code;
        private String displayName;
        private Integer minPlayers;
        private Integer maxPlayers;
        private String summary;
        private Boolean soloOnly;
        private String storagePolicy;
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
        private String gameCode;
        private String gameName;
        private String roomCode;
        private String title;
        private String roomStatus;
        private Long hostMemberId;
        private Long chatRoomId;
        private Integer minPlayers;
        private Integer maxPlayers;
        private Integer turnTimeSeconds;
        private List<PlayerSummary> players;
    }

    @Getter
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class StatePayload {
        private String eventType;
        private String eventId;
        private String serverSentAt;
        private String message;
        private RoomSummary room;
        private GameSummary game;
        private Object gameState;
    }
}

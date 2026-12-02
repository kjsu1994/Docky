package community.game.resume;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;

public class GameResumeDto {

    @Getter
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ResumeResponse {
        private boolean verified;
        private int ttlHours;
        private List<ActiveRoomEntry> rooms;
    }

    @Getter
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ActiveRoomEntry {
        private String gameKey;
        private String storageKey;
        private Long roomId;
        private String title;
        private String roomStatus;
        private LocalDateTime lastActivityAt;
    }
}

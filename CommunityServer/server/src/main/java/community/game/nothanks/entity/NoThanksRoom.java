package community.game.nothanks.entity;

import community.config.AuditingFields;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.EnumType;
import javax.persistence.Enumerated;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.Index;
import javax.persistence.Lob;
import javax.persistence.SequenceGenerator;
import javax.persistence.Table;
import javax.persistence.Version;
import java.time.LocalDateTime;

@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(
        name = "NO_THANKS_ROOM_TB",
        indexes = {
                @Index(
                        name = "idx_nt_room_status_created_id",
                        columnList = "ROOM_STATUS, createdAt, NO_THANKS_ROOM_ID"
                ),
                @Index(
                        name = "idx_nt_room_last_activity",
                        columnList = "ROOM_STATUS, LAST_ACTIVITY_AT"
                )
        }
)
public class NoThanksRoom extends AuditingFields {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "no_thanks_room_seq_gen")
    @SequenceGenerator(
            name = "no_thanks_room_seq_gen",
            sequenceName = "NO_THANKS_ROOM_SEQ",
            allocationSize = 1
    )
    @Column(name = "NO_THANKS_ROOM_ID")
    private Long noThanksRoomId;

    @Column(name = "ROOM_CODE", nullable = false, length = 36, unique = true)
    private String roomCode;

    @Column(name = "TITLE", nullable = false, length = 120)
    private String title;

    @Column(name = "HOST_MEMBER_ID", nullable = false)
    private Long hostMemberId;

    @Column(name = "CHAT_ROOM_ID", nullable = false)
    private Long chatRoomId;

    @Column(name = "MIN_PLAYERS", nullable = false)
    private int minPlayers;

    @Column(name = "MAX_PLAYERS", nullable = false)
    private int maxPlayers;

    @Column(name = "START_CHIP_COUNT", nullable = false)
    private int startChipCount;

    @Column(name = "TURN_TIME_SECONDS", nullable = false)
    private int turnTimeSeconds;

    @Enumerated(EnumType.STRING)
    @Column(name = "ROOM_STATUS", nullable = false, length = 20)
    private RoomStatus roomStatus;

    @Column(name = "STARTED_AT")
    private LocalDateTime startedAt;

    @Column(name = "ENDED_AT")
    private LocalDateTime endedAt;

    @Column(name = "LAST_ACTIVITY_AT", nullable = false)
    private LocalDateTime lastActivityAt;

    @Lob
    @Column(name = "GAME_STATE_JSON", columnDefinition = "CLOB")
    private String gameStateJson;

    @Version
    @Column(name = "STATE_VERSION", nullable = false)
    private Long stateVersion;

    @Builder
    public NoThanksRoom(String roomCode,
                        String title,
                        Long hostMemberId,
                        Long chatRoomId,
                        int minPlayers,
                        int maxPlayers,
                        int startChipCount,
                        int turnTimeSeconds,
                        RoomStatus roomStatus) {
        this.roomCode = roomCode;
        this.title = title;
        this.hostMemberId = hostMemberId;
        this.chatRoomId = chatRoomId;
        this.minPlayers = minPlayers;
        this.maxPlayers = maxPlayers;
        this.startChipCount = startChipCount;
        this.turnTimeSeconds = turnTimeSeconds;
        this.roomStatus = roomStatus;
        this.lastActivityAt = LocalDateTime.now();
    }

    public void updateSettings(int startChipCount, int turnTimeSeconds) {
        this.startChipCount = startChipCount;
        this.turnTimeSeconds = turnTimeSeconds;
        touchActivity();
    }

    public void changeHost(Long nextHostMemberId) {
        this.hostMemberId = nextHostMemberId;
        touchActivity();
    }

    public void markStarted() {
        this.roomStatus = RoomStatus.PLAYING;
        this.startedAt = LocalDateTime.now();
        this.endedAt = null;
        touchActivity();
    }

    public void markFinished() {
        markFinished(true);
    }

    public void markFinished(boolean touchActivity) {
        this.roomStatus = RoomStatus.FINISHED;
        this.endedAt = LocalDateTime.now();
        if (touchActivity) {
            touchActivity();
        }
    }

    public void reopenWaiting() {
        this.roomStatus = RoomStatus.WAITING;
        this.startedAt = null;
        this.endedAt = null;
        this.gameStateJson = null;
        touchActivity();
    }

    public void markCancelled() {
        this.roomStatus = RoomStatus.CANCELLED;
        this.endedAt = LocalDateTime.now();
        this.gameStateJson = null;
        touchActivity();
    }

    public void updateGameStateJson(String gameStateJson) {
        updateGameStateJson(gameStateJson, true);
    }

    public void updateGameStateJson(String gameStateJson, boolean touchActivity) {
        this.gameStateJson = gameStateJson;
        if (touchActivity) {
            touchActivity();
        }
    }

    public void clearGameStateJson() {
        this.gameStateJson = null;
        touchActivity();
    }

    public void touchActivity() {
        this.lastActivityAt = LocalDateTime.now();
    }

    public enum RoomStatus {
        WAITING,
        PLAYING,
        FINISHED,
        CANCELLED
    }
}

package community.game.tabletop.entity;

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
import java.time.LocalDateTime;

@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(
        name = "TABLETOP_GAME_ROOM_TB",
        indexes = {
                @Index(
                        name = "idx_tg_room_game_status_created_id",
                        columnList = "GAME_CODE, ROOM_STATUS, createdAt, TABLETOP_GAME_ROOM_ID"
                ),
                @Index(
                        name = "idx_tg_room_last_activity",
                        columnList = "ROOM_STATUS, LAST_ACTIVITY_AT"
                )
        }
)
public class TabletopGameRoom extends AuditingFields {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "tabletop_game_room_seq_gen")
    @SequenceGenerator(
            name = "tabletop_game_room_seq_gen",
            sequenceName = "TABLETOP_GAME_ROOM_SEQ",
            allocationSize = 1
    )
    @Column(name = "TABLETOP_GAME_ROOM_ID")
    private Long tabletopGameRoomId;

    @Enumerated(EnumType.STRING)
    @Column(name = "GAME_CODE", nullable = false, length = 30)
    private TabletopGameCode gameCode;

    @Enumerated(EnumType.STRING)
    @Column(name = "VARIANT_CODE", nullable = false, length = 50)
    private TabletopGameVariant variantCode;

    @Column(name = "ROOM_CODE", nullable = false, length = 36)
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

    @Builder
    public TabletopGameRoom(TabletopGameCode gameCode,
                            TabletopGameVariant variantCode,
                            String roomCode,
                            String title,
                            Long hostMemberId,
                            Long chatRoomId,
                            int minPlayers,
                            int maxPlayers,
                            int turnTimeSeconds,
                            RoomStatus roomStatus) {
        this.gameCode = gameCode;
        this.variantCode = variantCode;
        this.roomCode = roomCode;
        this.title = title;
        this.hostMemberId = hostMemberId;
        this.chatRoomId = chatRoomId;
        this.minPlayers = minPlayers;
        this.maxPlayers = maxPlayers;
        this.turnTimeSeconds = turnTimeSeconds;
        this.roomStatus = roomStatus;
        this.lastActivityAt = LocalDateTime.now();
    }

    public void updateSettings(TabletopGameVariant variant, int turnTimeSeconds) {
        this.variantCode = variant;
        this.minPlayers = variant.getMinPlayers();
        this.maxPlayers = variant.getMaxPlayers();
        this.turnTimeSeconds = turnTimeSeconds;
        this.gameStateJson = null;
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
        this.roomStatus = RoomStatus.FINISHED;
        this.endedAt = LocalDateTime.now();
        touchActivity();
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
        touchActivity();
    }

    public void updateGameStateJson(String gameStateJson) {
        this.gameStateJson = gameStateJson;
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

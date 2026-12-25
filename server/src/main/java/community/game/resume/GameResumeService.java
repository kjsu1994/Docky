package community.game.resume;

import community.game.lasvegas.entity.LasVegasRoom;
import community.game.lasvegas.service.LasVegasGameService;
import community.game.nothanks.entity.NoThanksRoom;
import community.game.nothanks.service.NoThanksGameService;
import community.game.tabletop.entity.TabletopGameCode;
import community.game.tabletop.entity.TabletopGameRoom;
import community.game.tabletop.service.TabletopGameRoomService;
import community.game.video.entity.VideoGameRoom;
import community.game.video.service.VideoGameRoomService;
import community.member.entity.Member;
import community.member.service.MemberService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class GameResumeService {
    private static final int ROOM_TTL_HOURS = 24;

    private final MemberService memberService;
    private final TabletopGameRoomService tabletopGameRoomService;
    private final LasVegasGameService lasVegasGameService;
    private final NoThanksGameService noThanksGameService;
    private final VideoGameRoomService videoGameRoomService;

    @Transactional
    public GameResumeDto.ResumeResponse getMyResumeRooms() {
        Member me = memberService.loginMemberFindByToken();
        Long memberId = me.getMemberId();

        List<GameResumeDto.ActiveRoomEntry> collected = new ArrayList<>();

        for (TabletopGameRoom room : tabletopGameRoomService.findActiveRoomsForMember(memberId)) {
            String storageKey = tabletopStorageKey(room.getGameCode());
            if (storageKey == null) {
                continue;
            }
            collected.add(GameResumeDto.ActiveRoomEntry.builder()
                    .gameKey(room.getGameCode().getPath())
                    .storageKey(storageKey)
                    .roomId(room.getTabletopGameRoomId())
                    .title(room.getTitle())
                    .roomStatus(room.getRoomStatus().name())
                    .lastActivityAt(resolveActivityAt(room.getLastActivityAt(), room.getModifiedAt()))
                    .build());
        }

        for (LasVegasRoom room : lasVegasGameService.findActiveRoomsForMember(memberId)) {
            collected.add(GameResumeDto.ActiveRoomEntry.builder()
                    .gameKey("las-vegas")
                    .storageKey("las_vegas_last_room_id")
                    .roomId(room.getLasVegasRoomId())
                    .title(room.getTitle())
                    .roomStatus(room.getRoomStatus().name())
                    .lastActivityAt(resolveActivityAt(room.getLastActivityAt(), room.getModifiedAt()))
                    .build());
        }

        for (NoThanksRoom room : noThanksGameService.findActiveRoomsForMember(memberId)) {
            collected.add(GameResumeDto.ActiveRoomEntry.builder()
                    .gameKey("no-thanks")
                    .storageKey("no_thanks_last_room_id")
                    .roomId(room.getNoThanksRoomId())
                    .title(room.getTitle())
                    .roomStatus(room.getRoomStatus().name())
                    .lastActivityAt(resolveActivityAt(room.getLastActivityAt(), room.getModifiedAt()))
                    .build());
        }

        for (VideoGameRoom room : videoGameRoomService.findActiveRoomsForMember(memberId)) {
            if (room.getGameCode() == null) {
                continue;
            }
            String path = room.getGameCode().getPath();
            collected.add(GameResumeDto.ActiveRoomEntry.builder()
                    .gameKey("video-" + path)
                    .storageKey("good_etc_video_" + path + "_last_room_id")
                    .roomId(room.getVideoGameRoomId())
                    .title(room.getTitle())
                    .roomStatus(room.getRoomStatus().name())
                    .lastActivityAt(resolveActivityAt(room.getLastActivityAt(), room.getModifiedAt()))
                    .build());
        }

        collected.sort(Comparator.comparing(
                GameResumeDto.ActiveRoomEntry::getLastActivityAt,
                Comparator.nullsLast(Comparator.reverseOrder())
        ));

        // 게임당 가장 최근 활동한 1개 방만 대표 이어하기로 반환한다.
        Map<String, GameResumeDto.ActiveRoomEntry> dedupByGame = new LinkedHashMap<>();
        for (GameResumeDto.ActiveRoomEntry entry : collected) {
            dedupByGame.putIfAbsent(entry.getStorageKey(), entry);
        }

        return GameResumeDto.ResumeResponse.builder()
                .verified(true)
                .ttlHours(ROOM_TTL_HOURS)
                .rooms(new ArrayList<>(dedupByGame.values()))
                .build();
    }

    private LocalDateTime resolveActivityAt(LocalDateTime lastActivityAt, LocalDateTime modifiedAt) {
        return lastActivityAt != null ? lastActivityAt : modifiedAt;
    }

    static String tabletopStorageKey(TabletopGameCode gameCode) {
        if (gameCode == null) {
            return null;
        }
        switch (gameCode) {
            case POKER:
                return "poker_last_room_id";
            case CATAN:
                return "catan_last_room_id";
            case BLOKUS:
                return "blokus_last_room_id";
            case MAHE:
                return "mahe_last_room_id";
            case DALMUTI:
                return "dalmuti_last_room_id";
            case SIX_NIMMT:
                return "six_nimmt_last_room_id";
            case TELESTRATIONS:
                return "telestrations_last_room_id";
            case MAFIA:
                return "mafia_last_room_id";
            case CITADELS:
                return "citadels_last_room_id";
            case SPLENDOR:
                return "splendor_last_room_id";
            default:
                return null;
        }
    }
}

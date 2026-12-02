package community.game.resume;

import community.game.lasvegas.entity.LasVegasRoom;
import community.game.lasvegas.service.LasVegasGameService;
import community.game.nothanks.entity.NoThanksRoom;
import community.game.nothanks.service.NoThanksGameService;
import community.game.tabletop.entity.TabletopGameCode;
import community.game.tabletop.entity.TabletopGameRoom;
import community.game.tabletop.service.TabletopGameRoomService;
import community.game.video.service.VideoGameRoomService;
import community.member.entity.Member;
import community.member.service.MemberService;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class GameResumeServiceTest {

    @Test
    void getMyResumeRoomsReturnsVerifiedActiveRoomsSortedAndDeduplicated() {
        MemberService memberService = mock(MemberService.class);
        TabletopGameRoomService tabletopService = mock(TabletopGameRoomService.class);
        LasVegasGameService lasVegasService = mock(LasVegasGameService.class);
        NoThanksGameService noThanksService = mock(NoThanksGameService.class);
        VideoGameRoomService videoService = mock(VideoGameRoomService.class);

        Member me = new Member();
        me.setMemberId(7L);
        when(memberService.loginMemberFindByToken()).thenReturn(me);

        TabletopGameRoom olderPoker = TabletopGameRoom.builder()
                .gameCode(TabletopGameCode.POKER)
                .title("예전 포커 방")
                .roomStatus(TabletopGameRoom.RoomStatus.PLAYING)
                .build();
        ReflectionTestUtils.setField(olderPoker, "tabletopGameRoomId", 10L);
        ReflectionTestUtils.setField(olderPoker, "lastActivityAt", LocalDateTime.now().minusHours(5));

        TabletopGameRoom newerPoker = TabletopGameRoom.builder()
                .gameCode(TabletopGameCode.POKER)
                .title("최신 포커 방")
                .roomStatus(TabletopGameRoom.RoomStatus.PLAYING)
                .build();
        ReflectionTestUtils.setField(newerPoker, "tabletopGameRoomId", 11L);
        ReflectionTestUtils.setField(newerPoker, "lastActivityAt", LocalDateTime.now().minusMinutes(10));

        LasVegasRoom vegas = LasVegasRoom.builder()
                .title("라스베가스 방")
                .roomStatus(LasVegasRoom.RoomStatus.WAITING)
                .build();
        ReflectionTestUtils.setField(vegas, "lasVegasRoomId", 21L);
        ReflectionTestUtils.setField(vegas, "lastActivityAt", LocalDateTime.now().minusHours(1));

        NoThanksRoom noThanks = NoThanksRoom.builder()
                .title("노땡스 방")
                .roomStatus(NoThanksRoom.RoomStatus.PLAYING)
                .build();
        ReflectionTestUtils.setField(noThanks, "noThanksRoomId", 31L);
        ReflectionTestUtils.setField(noThanks, "lastActivityAt", LocalDateTime.now().minusMinutes(30));

        when(tabletopService.findActiveRoomsForMember(7L)).thenReturn(List.of(olderPoker, newerPoker));
        when(lasVegasService.findActiveRoomsForMember(7L)).thenReturn(List.of(vegas));
        when(noThanksService.findActiveRoomsForMember(7L)).thenReturn(List.of(noThanks));
        when(videoService.findActiveRoomsForMember(7L)).thenReturn(List.of());

        GameResumeService service = new GameResumeService(
                memberService,
                tabletopService,
                lasVegasService,
                noThanksService,
                videoService
        );

        GameResumeDto.ResumeResponse response = service.getMyResumeRooms();

        assertThat(response.isVerified()).isTrue();
        assertThat(response.getTtlHours()).isEqualTo(24);
        assertThat(response.getRooms()).hasSize(3);
        assertThat(response.getRooms().get(0).getStorageKey()).isEqualTo("poker_last_room_id");
        assertThat(response.getRooms().get(0).getRoomId()).isEqualTo(11L);
        assertThat(response.getRooms().get(1).getStorageKey()).isEqualTo("no_thanks_last_room_id");
        assertThat(response.getRooms().get(2).getStorageKey()).isEqualTo("las_vegas_last_room_id");
    }
}

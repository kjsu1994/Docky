package community.game.lasvegas.service;

import community.chat.repository.ChatRoomMemberRepository;
import community.chat.repository.ChatRoomRepository;
import community.chat.service.ChatService;
import community.game.lasvegas.entity.LasVegasRoom;
import community.game.lasvegas.repository.LasVegasRoomMemberRepository;
import community.game.lasvegas.repository.LasVegasRoomRepository;
import community.member.service.MemberService;
import org.junit.jupiter.api.Test;
import org.springframework.messaging.simp.SimpMessagingTemplate;

import java.lang.reflect.Field;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class LasVegasGameServiceTest {

    private final LasVegasRoomRepository roomRepository = mock(LasVegasRoomRepository.class);
    private final LasVegasRoomMemberRepository roomMemberRepository = mock(LasVegasRoomMemberRepository.class);
    private final LasVegasGameService service = new LasVegasGameService(
            roomRepository,
            roomMemberRepository,
            mock(MemberService.class),
            mock(ChatRoomRepository.class),
            mock(ChatRoomMemberRepository.class),
            mock(ChatService.class),
            mock(SimpMessagingTemplate.class)
    );

    @Test
    void cleanupInactiveRoomsDeletesRoomMembersBeforeRooms() {
        LasVegasRoom room = LasVegasRoom.builder()
                .roomCode("ROOMCODE")
                .title("라스베가스 테스트 방")
                .hostMemberId(100L)
                .chatRoomId(1L)
                .minPlayers(2)
                .maxPlayers(6)
                .roundCount(3)
                .turnTimeSeconds(30)
                .roomStatus(LasVegasRoom.RoomStatus.PLAYING)
                .build();
        setRoomIdUnchecked(room, 10L);
        LocalDateTime cutoff = LocalDateTime.of(2026, 5, 31, 0, 0);
        List<LasVegasRoom.RoomStatus> statuses = List.of(
                LasVegasRoom.RoomStatus.WAITING,
                LasVegasRoom.RoomStatus.PLAYING,
                LasVegasRoom.RoomStatus.FINISHED
        );
        when(roomRepository.findInactiveRooms(eq(cutoff), eq(statuses))).thenReturn(List.of(room));

        int deletedCount = service.cleanupInactiveRooms(cutoff);

        assertThat(deletedCount).isEqualTo(1);
        verify(roomMemberRepository).deleteByRoomLasVegasRoomId(10L);
        verify(roomRepository).deleteAll(List.of(room));
    }

    private void setRoomIdUnchecked(LasVegasRoom room, Long roomId) {
        try {
            Field field = LasVegasRoom.class.getDeclaredField("lasVegasRoomId");
            field.setAccessible(true);
            field.set(room, roomId);
        } catch (Exception exception) {
            throw new AssertionError(exception);
        }
    }
}

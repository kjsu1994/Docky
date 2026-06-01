package community.game.nothanks.service;

import community.chat.repository.ChatRoomMemberRepository;
import community.chat.repository.ChatRoomRepository;
import community.chat.service.ChatService;
import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;
import community.game.nothanks.dto.NoThanksGameWsDto;
import community.game.nothanks.dto.NoThanksRoomDto;
import community.game.nothanks.entity.NoThanksRoom;
import community.game.nothanks.repository.NoThanksRoomMemberRepository;
import community.game.nothanks.repository.NoThanksRoomRepository;
import community.member.entity.Member;
import community.member.service.MemberService;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageRequest;
import org.springframework.messaging.simp.SimpMessagingTemplate;

import java.lang.reflect.Field;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class NoThanksGameServiceTest {

    private final NoThanksRoomRepository roomRepository = mock(NoThanksRoomRepository.class);
    private final NoThanksRoomMemberRepository roomMemberRepository = mock(NoThanksRoomMemberRepository.class);
    private final MemberService memberService = mock(MemberService.class);
    private final NoThanksGameService service = new NoThanksGameService(
            roomRepository,
            roomMemberRepository,
            memberService,
            mock(ChatRoomRepository.class),
            mock(ChatRoomMemberRepository.class),
            mock(ChatService.class),
            mock(SimpMessagingTemplate.class)
    );

    @Test
    void listWaitingRoomsUsesBoundedRecentQuery() {
        NoThanksRoom room = NoThanksRoom.builder()
                .roomCode("ROOMCODE")
                .title("노땡스 테스트 방")
                .hostMemberId(100L)
                .chatRoomId(1L)
                .minPlayers(3)
                .maxPlayers(6)
                .startChipCount(11)
                .turnTimeSeconds(30)
                .roomStatus(NoThanksRoom.RoomStatus.WAITING)
                .build();
        setRoomIdUnchecked(room, 10L);
        PageRequest firstFifty = PageRequest.of(0, 50);
        when(roomRepository.findByRoomStatusOrderByCreatedAtDesc(NoThanksRoom.RoomStatus.WAITING, firstFifty))
                .thenReturn(List.of(room));
        when(roomMemberRepository.findByRoomNoThanksRoomIdOrderBySeatNoAsc(10L)).thenReturn(List.of());

        List<NoThanksRoomDto.RoomSummary> rooms = service.listWaitingRooms();

        assertThat(rooms).hasSize(1);
        verify(roomRepository).findByRoomStatusOrderByCreatedAtDesc(NoThanksRoom.RoomStatus.WAITING, firstFifty);
    }

    @Test
    void cleanupInactiveRoomsDeletesRoomMembersBeforeRooms() {
        NoThanksRoom room = NoThanksRoom.builder()
                .roomCode("ROOMCODE")
                .title("노땡스 테스트 방")
                .hostMemberId(100L)
                .chatRoomId(1L)
                .minPlayers(3)
                .maxPlayers(6)
                .startChipCount(11)
                .turnTimeSeconds(30)
                .roomStatus(NoThanksRoom.RoomStatus.WAITING)
                .build();
        setRoomIdUnchecked(room, 10L);
        LocalDateTime cutoff = LocalDateTime.of(2026, 5, 31, 0, 0);
        List<NoThanksRoom.RoomStatus> statuses = List.of(
                NoThanksRoom.RoomStatus.WAITING,
                NoThanksRoom.RoomStatus.PLAYING,
                NoThanksRoom.RoomStatus.FINISHED
        );
        when(roomRepository.findInactiveRooms(eq(cutoff), eq(statuses))).thenReturn(List.of(room));

        int deletedCount = service.cleanupInactiveRooms(cutoff);

        assertThat(deletedCount).isEqualTo(1);
        verify(roomMemberRepository).deleteByRoomNoThanksRoomId(10L);
        verify(roomRepository).deleteAll(List.of(room));
    }

    @Test
    void principalEmailOverridesSpoofedActionMemberId() {
        Member member = new Member();
        member.setMemberId(7L);
        member.setEmail("player@example.com");
        NoThanksRoom room = NoThanksRoom.builder()
                .roomCode("ROOMCODE")
                .title("No Thanks")
                .hostMemberId(7L)
                .chatRoomId(1L)
                .minPlayers(3)
                .maxPlayers(6)
                .startChipCount(11)
                .turnTimeSeconds(30)
                .roomStatus(NoThanksRoom.RoomStatus.PLAYING)
                .build();
        setRoomIdUnchecked(room, 10L);
        NoThanksGameWsDto.ActionRequest action = new NoThanksGameWsDto.ActionRequest("PASS", 999L);
        when(memberService.findActiveMemberByEmail("player@example.com")).thenReturn(member);
        when(roomRepository.findById(10L)).thenReturn(Optional.of(room));

        assertThatThrownBy(() -> service.handleAction(10L, action, "player@example.com"))
                .isInstanceOfSatisfying(BusinessLogicException.class, exception ->
                        assertThat(exception.getExceptionCode()).isEqualTo(ExceptionCode.INVALID_INPUT_VALUE));
        assertThat(action.getMemberId()).isEqualTo(7L);
    }

    private void setRoomIdUnchecked(NoThanksRoom room, Long roomId) {
        try {
            Field field = NoThanksRoom.class.getDeclaredField("noThanksRoomId");
            field.setAccessible(true);
            field.set(room, roomId);
        } catch (Exception exception) {
            throw new AssertionError(exception);
        }
    }
}

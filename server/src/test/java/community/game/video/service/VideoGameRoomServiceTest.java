package community.game.video.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import community.chat.repository.ChatRoomMemberRepository;
import community.chat.service.ChatService;
import community.game.chat.service.GameRoomChatService;
import community.game.video.dto.VideoGameRoomDto;
import community.game.video.entity.VideoGameCode;
import community.game.video.entity.VideoGameRoom;
import community.game.video.entity.VideoGameRoomMember;
import community.game.video.repository.VideoGameRoomMemberRepository;
import community.game.video.repository.VideoGameRoomRepository;
import community.member.entity.Member;
import community.member.service.LevelService;
import community.member.service.MemberService;
import community.realtime.RealtimeFanoutPublisher;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.data.domain.PageRequest;

import java.lang.reflect.Field;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class VideoGameRoomServiceTest {

    private final VideoGameRoomRepository roomRepository = mock(VideoGameRoomRepository.class);
    private final VideoGameRoomMemberRepository roomMemberRepository = mock(VideoGameRoomMemberRepository.class);
    private final MemberService memberService = mock(MemberService.class);
    private final ChatRoomMemberRepository chatRoomMemberRepository = mock(ChatRoomMemberRepository.class);
    private final ChatService chatService = mock(ChatService.class);
    private final GameRoomChatService gameRoomChatService = mock(GameRoomChatService.class);
    private final RealtimeFanoutPublisher realtimeFanoutPublisher = mock(RealtimeFanoutPublisher.class);
    private final LevelService levelService = mock(LevelService.class);
    private final VideoGameRoomService service = new VideoGameRoomService(
            roomRepository,
            roomMemberRepository,
            memberService,
            chatRoomMemberRepository,
            chatService,
            gameRoomChatService,
            realtimeFanoutPublisher,
            levelService,
            new ObjectMapper()
    );

    @Test
    void createRoomUsesSeparatedGameRoomChatWithoutLegacyChatRoom() {
        Member host = member(100L, "host");
        when(memberService.loginMemberFindByToken()).thenReturn(host);
        when(roomRepository.save(any(VideoGameRoom.class))).thenAnswer(invocation -> {
            VideoGameRoom room = invocation.getArgument(0);
            setRoomIdUnchecked(room, 10L);
            return room;
        });
        when(roomMemberRepository.findByRoomVideoGameRoomIdOrderBySeatNoAsc(10L)).thenReturn(List.of(
                VideoGameRoomMember.builder()
                        .room(VideoGameRoom.builder()
                                .gameCode(VideoGameCode.ARENA)
                                .roomCode("ABCDEFGH")
                                .title("Arena room")
                                .hostMemberId(host.getMemberId())
                                .chatRoomId(0L)
                                .minPlayers(1)
                                .maxPlayers(8)
                                .turnTimeSeconds(30)
                                .roomStatus(VideoGameRoom.RoomStatus.WAITING)
                                .build())
                        .member(host)
                        .seatNo(1)
                        .ready(false)
                        .build()
        ));

        VideoGameRoomDto.RoomSummary summary = service.createRoom("arena", new VideoGameRoomDto.CreateRequest("Arena room", 8, 30));

        assertThat(summary.getRoomId()).isEqualTo(10L);
        assertThat(summary.getChatRoomId()).isZero();
        verify(roomMemberRepository).save(any(VideoGameRoomMember.class));
        verifyNoInteractions(chatRoomMemberRepository, chatService, gameRoomChatService);
    }

    @Test
    void forceFinishAwardsCompletionExperienceToAllPlayers() {
        Member host = member(100L, "host");
        Member guest = member(200L, "guest");
        VideoGameRoom room = VideoGameRoom.builder()
                .gameCode(VideoGameCode.ARENA)
                .roomCode("ABCDEFGH")
                .title("Arena room")
                .hostMemberId(host.getMemberId())
                .chatRoomId(1L)
                .minPlayers(1)
                .maxPlayers(8)
                .turnTimeSeconds(30)
                .roomStatus(VideoGameRoom.RoomStatus.WAITING)
                .build();
        setRoomIdUnchecked(room, 10L);
        room.markStarted("{\"started\":true}");
        VideoGameRoomMember hostSeat = VideoGameRoomMember.builder()
                .room(room)
                .member(host)
                .seatNo(1)
                .ready(true)
                .build();
        VideoGameRoomMember guestSeat = VideoGameRoomMember.builder()
                .room(room)
                .member(guest)
                .seatNo(2)
                .ready(true)
                .build();
        List<VideoGameRoomMember> members = List.of(hostSeat, guestSeat);

        when(memberService.loginMemberFindByToken()).thenReturn(host);
        when(memberService.findVerifiedMemberForUpdate(host.getMemberId())).thenReturn(host);
        when(memberService.findVerifiedMemberForUpdate(guest.getMemberId())).thenReturn(guest);
        when(roomRepository.findById(10L)).thenReturn(Optional.of(room));
        when(roomMemberRepository.findByRoomVideoGameRoomIdOrderBySeatNoAsc(10L)).thenReturn(members);

        VideoGameRoomDto.RoomSummary summary = service.forceFinish("arena", 10L);

        assertThat(summary.getRoomStatus()).isEqualTo("WAITING");
        assertThat(hostSeat.isReady()).isFalse();
        assertThat(guestSeat.isReady()).isFalse();
        verify(levelService).grantGameCompleteExp(host, "VIDEO:arena:10");
        verify(levelService).grantGameCompleteExp(guest, "VIDEO:arena:10");
        verify(roomMemberRepository).saveAll(members);
        verify(roomRepository).save(room);
    }

    @Test
    void getStateIncludesRealtimeEventMetadata() {
        Member host = member(100L, "host");
        VideoGameRoom room = VideoGameRoom.builder()
                .gameCode(VideoGameCode.ARENA)
                .roomCode("ABCDEFGH")
                .title("Arena room")
                .hostMemberId(host.getMemberId())
                .chatRoomId(0L)
                .minPlayers(1)
                .maxPlayers(8)
                .turnTimeSeconds(30)
                .roomStatus(VideoGameRoom.RoomStatus.PLAYING)
                .build();
        setRoomIdUnchecked(room, 10L);
        room.updateGameStateJson("{\"started\":true}");
        VideoGameRoomMember hostSeat = VideoGameRoomMember.builder()
                .room(room)
                .member(host)
                .seatNo(1)
                .ready(true)
                .build();
        when(memberService.loginMemberFindByToken()).thenReturn(host);
        when(roomRepository.findById(10L)).thenReturn(Optional.of(room));
        when(roomMemberRepository.findByRoomVideoGameRoomIdAndMemberMemberId(10L, host.getMemberId())).thenReturn(Optional.of(hostSeat));
        when(roomMemberRepository.findByRoomVideoGameRoomIdOrderBySeatNoAsc(10L)).thenReturn(List.of(hostSeat));

        VideoGameRoomDto.StatePayload state = service.getState("arena", 10L);

        assertThat(state.getEventId()).isNotBlank();
        assertThat(state.getServerSentAt()).isNotBlank();
        assertThat(state.getEventType()).isEqualTo("snapshot");
        assertThat(state.getRoom().getRoomId()).isEqualTo(10L);
    }

    @Test
    void cleanupInactiveRoomsDeletesRoomMembersAndChatMembersBeforeRooms() {
        VideoGameRoom room = VideoGameRoom.builder()
                .gameCode(VideoGameCode.ARENA)
                .roomCode("ABCDEFGH")
                .title("Arena room")
                .hostMemberId(100L)
                .chatRoomId(1L)
                .minPlayers(1)
                .maxPlayers(8)
                .turnTimeSeconds(30)
                .roomStatus(VideoGameRoom.RoomStatus.PLAYING)
                .build();
        setRoomIdUnchecked(room, 10L);
        LocalDateTime cutoff = LocalDateTime.of(2026, 5, 31, 0, 0);
        List<VideoGameRoom.RoomStatus> statuses = List.of(
                VideoGameRoom.RoomStatus.WAITING,
                VideoGameRoom.RoomStatus.PLAYING,
                VideoGameRoom.RoomStatus.FINISHED,
                VideoGameRoom.RoomStatus.CANCELLED
        );
        PageRequest cleanupBatch = PageRequest.of(0, 100);
        when(roomRepository.findInactiveRooms(eq(cutoff), eq(statuses), eq(cleanupBatch))).thenReturn(List.of(room));

        int deletedCount = service.cleanupInactiveRooms(cutoff);

        assertThat(deletedCount).isEqualTo(1);
        InOrder inOrder = inOrder(roomRepository, roomMemberRepository, chatRoomMemberRepository, chatService, gameRoomChatService);
        inOrder.verify(roomRepository).findInactiveRooms(cutoff, statuses, cleanupBatch);
        inOrder.verify(roomMemberRepository).deleteByRoomVideoGameRoomId(10L);
        inOrder.verify(chatRoomMemberRepository).deleteByChatRoomChatRoomId(1L);
        inOrder.verify(chatService).releaseTopicIfRoomUnused(1L);
        inOrder.verify(gameRoomChatService).clearRoom("arena", 10L);
        inOrder.verify(roomRepository).deleteAll(List.of(room));
    }

    @Test
    void leavingLastSeparatedChatRoomClearsOnlyGameRoomChat() {
        Member host = member(100L, "host");
        VideoGameRoom room = VideoGameRoom.builder()
                .gameCode(VideoGameCode.ARENA)
                .roomCode("ABCDEFGH")
                .title("Arena room")
                .hostMemberId(host.getMemberId())
                .chatRoomId(0L)
                .minPlayers(1)
                .maxPlayers(8)
                .turnTimeSeconds(30)
                .roomStatus(VideoGameRoom.RoomStatus.WAITING)
                .build();
        setRoomIdUnchecked(room, 10L);
        VideoGameRoomMember hostSeat = VideoGameRoomMember.builder()
                .room(room)
                .member(host)
                .seatNo(1)
                .ready(false)
                .build();
        when(memberService.loginMemberFindByToken()).thenReturn(host);
        when(roomRepository.findById(10L)).thenReturn(Optional.of(room));
        when(roomMemberRepository.findByRoomVideoGameRoomIdAndMemberMemberId(10L, host.getMemberId())).thenReturn(Optional.of(hostSeat));
        when(roomMemberRepository.findByRoomVideoGameRoomIdOrderBySeatNoAsc(10L)).thenReturn(List.of(), List.of());

        VideoGameRoomDto.RoomSummary summary = service.leaveRoom("arena", 10L);

        assertThat(summary.getRoomStatus()).isEqualTo("CANCELLED");
        assertThat(summary.getChatRoomId()).isZero();
        verify(roomMemberRepository).delete(hostSeat);
        verify(gameRoomChatService).clearRoom("arena", 10L);
        verify(roomRepository).delete(room);
        verifyNoInteractions(chatRoomMemberRepository, chatService);
    }

    private Member member(Long memberId, String name) {
        Member member = new Member();
        member.setMemberId(memberId);
        member.setName(name);
        return member;
    }

    private void setRoomIdUnchecked(VideoGameRoom room, Long roomId) {
        try {
            Field field = VideoGameRoom.class.getDeclaredField("videoGameRoomId");
            field.setAccessible(true);
            field.set(room, roomId);
        } catch (ReflectiveOperationException ex) {
            throw new AssertionError(ex);
        }
    }
}

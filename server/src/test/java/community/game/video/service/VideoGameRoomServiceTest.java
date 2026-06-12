package community.game.video.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import community.chat.repository.ChatRoomMemberRepository;
import community.chat.repository.ChatRoomRepository;
import community.chat.service.ChatService;
import community.game.video.dto.VideoGameRoomDto;
import community.game.video.entity.VideoGameCode;
import community.game.video.entity.VideoGameRoom;
import community.game.video.entity.VideoGameRoomMember;
import community.game.video.repository.VideoGameRoomMemberRepository;
import community.game.video.repository.VideoGameRoomRepository;
import community.member.entity.Member;
import community.member.service.LevelService;
import community.member.service.MemberService;
import org.junit.jupiter.api.Test;
import org.springframework.messaging.simp.SimpMessagingTemplate;

import java.lang.reflect.Field;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class VideoGameRoomServiceTest {

    private final VideoGameRoomRepository roomRepository = mock(VideoGameRoomRepository.class);
    private final VideoGameRoomMemberRepository roomMemberRepository = mock(VideoGameRoomMemberRepository.class);
    private final MemberService memberService = mock(MemberService.class);
    private final ChatRoomRepository chatRoomRepository = mock(ChatRoomRepository.class);
    private final ChatRoomMemberRepository chatRoomMemberRepository = mock(ChatRoomMemberRepository.class);
    private final ChatService chatService = mock(ChatService.class);
    private final SimpMessagingTemplate messagingTemplate = mock(SimpMessagingTemplate.class);
    private final LevelService levelService = mock(LevelService.class);
    private final VideoGameRoomService service = new VideoGameRoomService(
            roomRepository,
            roomMemberRepository,
            memberService,
            chatRoomRepository,
            chatRoomMemberRepository,
            chatService,
            messagingTemplate,
            levelService,
            new ObjectMapper()
    );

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

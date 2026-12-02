package community.game.video.service;

import community.game.video.dto.VideoGameSignalDto;
import community.game.video.entity.VideoGameCode;
import community.game.video.entity.VideoGameRoom;
import community.game.video.entity.VideoGameRoomMember;
import community.game.video.repository.VideoGameRoomMemberRepository;
import community.game.video.repository.VideoGameRoomRepository;
import community.member.entity.Member;
import community.member.service.MemberService;
import community.realtime.RealtimeFanoutPublisher;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.lang.reflect.Field;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class VideoGameSignalServiceTest {
    private final VideoGameRoomRepository roomRepository = mock(VideoGameRoomRepository.class);
    private final VideoGameRoomMemberRepository roomMemberRepository = mock(VideoGameRoomMemberRepository.class);
    private final MemberService memberService = mock(MemberService.class);
    private final RealtimeFanoutPublisher realtimeFanoutPublisher = mock(RealtimeFanoutPublisher.class);
    private final VideoGameSignalService service = new VideoGameSignalService(
            roomRepository,
            roomMemberRepository,
            memberService,
            realtimeFanoutPublisher
    );

    @Test
    void relayUsesWebSocketPrincipalEmailForSender() {
        Member sender = member(100L, "player@test.com", "Player");
        VideoGameRoom room = VideoGameRoom.builder()
                .gameCode(VideoGameCode.ARENA)
                .roomCode("ABCDEFGH")
                .title("Arena room")
                .hostMemberId(sender.getMemberId())
                .chatRoomId(0L)
                .minPlayers(1)
                .maxPlayers(8)
                .turnTimeSeconds(30)
                .roomStatus(VideoGameRoom.RoomStatus.PLAYING)
                .build();
        setRoomIdUnchecked(room, 10L);
        VideoGameRoomMember roomMember = VideoGameRoomMember.builder()
                .room(room)
                .member(sender)
                .seatNo(2)
                .ready(true)
                .build();
        VideoGameSignalDto.Request request = new VideoGameSignalDto.Request(
                "move",
                7L,
                Map.of("x", 12, "y", 34)
        );
        when(memberService.findActiveMemberByEmail("player@test.com")).thenReturn(sender);
        when(roomRepository.findById(10L)).thenReturn(Optional.of(room));
        when(roomMemberRepository.findByRoomVideoGameRoomIdAndMemberMemberId(10L, 100L)).thenReturn(Optional.of(roomMember));

        service.relay("arena", 10L, request, "player@test.com");

        ArgumentCaptor<VideoGameSignalDto.Payload> payloadCaptor = ArgumentCaptor.forClass(VideoGameSignalDto.Payload.class);
        verify(realtimeFanoutPublisher).convertAndSend(
                eq("/sub/game/video/arena/room/10/signal"),
                payloadCaptor.capture()
        );
        VideoGameSignalDto.Payload payload = payloadCaptor.getValue();
        assertThat(payload.getEventId()).isNotBlank();
        assertThat(payload.getServerSentAt()).isNotBlank();
        assertThat(payload.getSenderMemberId()).isEqualTo(100L);
        assertThat(payload.getSenderSeatNo()).isEqualTo(2);
        assertThat(payload.getSenderNickname()).isEqualTo("Player");
        assertThat(payload.getSignalType()).isEqualTo("move");
        assertThat(payload.getClientSeq()).isEqualTo(7L);
        assertThat(payload.getPayload()).containsEntry("x", 12).containsEntry("y", 34);
        verify(memberService).findActiveMemberByEmail("player@test.com");
        verify(memberService, never()).loginMemberFindByToken();
    }

    private Member member(Long memberId, String email, String name) {
        Member member = new Member();
        member.setMemberId(memberId);
        member.setEmail(email);
        member.setName(name);
        member.setMemberStatus(Member.MemberStatus.MEMBER_ACTIVE);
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

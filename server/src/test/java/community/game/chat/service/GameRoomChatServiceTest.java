package community.game.chat.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;
import community.game.chat.dto.GameChatMessageDto;
import community.member.entity.Level;
import community.member.entity.Member;
import community.member.service.MemberService;
import community.realtime.RealtimeDestinationAccessService;
import community.realtime.RealtimeFanoutPublisher;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.redis.core.ListOperations;
import org.springframework.data.redis.core.RedisTemplate;

import java.security.Principal;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@SuppressWarnings("unchecked")
class GameRoomChatServiceTest {

    @Test
    void sendMessageUsesCommonRoomAccessAndKeepsExistingFanoutDestination() {
        Fixture fixture = fixture();
        Member sender = member(77L, "player@test.com", "Player");
        when(fixture.memberService.findActiveMemberByEmail("player@test.com")).thenReturn(sender);
        when(fixture.destinationAccessService.requireGameRoomAccess(" CATAN ", 13L, 77L)).thenReturn("catan");

        fixture.service.sendMessage(" CATAN ", 13L, GameChatMessageDto.builder()
                .message("hello")
                .build(), principal("player@test.com"));

        ArgumentCaptor<GameChatMessageDto> payloadCaptor = ArgumentCaptor.forClass(GameChatMessageDto.class);
        verify(fixture.listOperations).rightPush(eq("game-chat:catan:13:messages"), payloadCaptor.capture());
        verify(fixture.listOperations).trim("game-chat:catan:13:messages", -80, -1);
        verify(fixture.redisTemplate).expire("game-chat:catan:13:messages", 12L, TimeUnit.HOURS);
        verify(fixture.realtimeFanoutPublisher).convertAndSend("/sub/game/catan/room/13/chat", payloadCaptor.getValue());
        assertThat(payloadCaptor.getValue().getGameCode()).isEqualTo("catan");
        assertThat(payloadCaptor.getValue().getRoomId()).isEqualTo(13L);
        assertThat(payloadCaptor.getValue().getSenderId()).isEqualTo(77L);
        assertThat(payloadCaptor.getValue().getSenderLevel()).isEqualTo(5);
        assertThat(payloadCaptor.getValue().getMessage()).isEqualTo("hello");
    }

    @Test
    void sendMessageRejectsNonMemberBeforeRedisWrite() {
        Fixture fixture = fixture();
        Member sender = member(77L, "player@test.com", "Player");
        when(fixture.memberService.findActiveMemberByEmail("player@test.com")).thenReturn(sender);
        when(fixture.destinationAccessService.requireGameRoomAccess("catan", 13L, 77L))
                .thenThrow(new BusinessLogicException(ExceptionCode.ACCESS_DENIED));

        assertThatThrownBy(() -> fixture.service.sendMessage("catan", 13L, GameChatMessageDto.builder()
                .message("hello")
                .build(), principal("player@test.com")))
                .isInstanceOf(BusinessLogicException.class);

        verifyNoInteractions(fixture.listOperations);
        verifyNoInteractions(fixture.realtimeFanoutPublisher);
    }

    @Test
    void getMessagesUsesCommonRoomAccessBeforeReadingHistory() {
        Fixture fixture = fixture();
        Member sender = member(77L, "player@test.com", "Player");
        when(fixture.memberService.loginMemberFindByToken()).thenReturn(sender);
        when(fixture.destinationAccessService.requireGameRoomAccess("catan", 13L, 77L)).thenReturn("catan");
        when(fixture.listOperations.range("game-chat:catan:13:messages", 0, -1)).thenReturn(List.of(
                GameChatMessageDto.builder()
                        .messageId("m1")
                        .message("hello")
                        .build()
        ));

        List<GameChatMessageDto> messages = fixture.service.getMessages("catan", 13L);

        assertThat(messages).hasSize(1);
        assertThat(messages.get(0).getMessageId()).isEqualTo("m1");
        assertThat(messages.get(0).getMessage()).isEqualTo("hello");
    }

    private Fixture fixture() {
        RedisTemplate<String, Object> redisTemplate = mock(RedisTemplate.class);
        ListOperations<String, Object> listOperations = mock(ListOperations.class);
        when(redisTemplate.opsForList()).thenReturn(listOperations);
        MemberService memberService = mock(MemberService.class);
        RealtimeDestinationAccessService destinationAccessService = mock(RealtimeDestinationAccessService.class);
        RealtimeFanoutPublisher realtimeFanoutPublisher = mock(RealtimeFanoutPublisher.class);
        return new Fixture(
                new GameRoomChatService(
                        redisTemplate,
                        new ObjectMapper(),
                        memberService,
                        destinationAccessService,
                        realtimeFanoutPublisher
                ),
                redisTemplate,
                listOperations,
                memberService,
                destinationAccessService,
                realtimeFanoutPublisher
        );
    }

    private Member member(Long memberId, String email, String name) {
        Member member = new Member();
        member.setMemberId(memberId);
        member.setEmail(email);
        member.setName(name);
        member.setMemberStatus(Member.MemberStatus.MEMBER_ACTIVE);
        Level level = new Level();
        level.setLevel(5);
        member.setLevel(level);
        return member;
    }

    private Principal principal(String email) {
        return () -> email;
    }

    private static class Fixture {
        private final GameRoomChatService service;
        private final RedisTemplate<String, Object> redisTemplate;
        private final ListOperations<String, Object> listOperations;
        private final MemberService memberService;
        private final RealtimeDestinationAccessService destinationAccessService;
        private final RealtimeFanoutPublisher realtimeFanoutPublisher;

        private Fixture(GameRoomChatService service,
                        RedisTemplate<String, Object> redisTemplate,
                        ListOperations<String, Object> listOperations,
                        MemberService memberService,
                        RealtimeDestinationAccessService destinationAccessService,
                        RealtimeFanoutPublisher realtimeFanoutPublisher) {
            this.service = service;
            this.redisTemplate = redisTemplate;
            this.listOperations = listOperations;
            this.memberService = memberService;
            this.destinationAccessService = destinationAccessService;
            this.realtimeFanoutPublisher = realtimeFanoutPublisher;
        }
    }
}

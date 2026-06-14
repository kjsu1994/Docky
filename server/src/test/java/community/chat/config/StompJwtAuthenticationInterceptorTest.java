package community.chat.config;

import community.auth.jwt.JwtTokenizer;
import community.auth.utils.CustomAuthorityUtils;
import community.chat.repository.ChatRoomMemberRepository;
import community.game.lasvegas.repository.LasVegasRoomMemberRepository;
import community.game.nothanks.repository.NoThanksRoomMemberRepository;
import community.game.tabletop.entity.TabletopGameCode;
import community.game.tabletop.repository.TabletopGameRoomMemberRepository;
import community.game.video.entity.VideoGameCode;
import community.game.video.repository.VideoGameRoomMemberRepository;
import community.member.entity.Member;
import community.member.repository.MemberRepository;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jws;
import io.jsonwebtoken.Jwts;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.messaging.Message;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@SuppressWarnings("unchecked")
class StompJwtAuthenticationInterceptorTest {
    private JwtTokenizer jwtTokenizer;
    private RedisTemplate<String, String> redisTemplate;
    private MemberRepository memberRepository;
    private ChatRoomMemberRepository chatRoomMemberRepository;
    private LasVegasRoomMemberRepository lasVegasRoomMemberRepository;
    private NoThanksRoomMemberRepository noThanksRoomMemberRepository;
    private TabletopGameRoomMemberRepository tabletopGameRoomMemberRepository;
    private VideoGameRoomMemberRepository videoGameRoomMemberRepository;
    private StompJwtAuthenticationInterceptor interceptor;

    @BeforeEach
    void setUp() {
        jwtTokenizer = mock(JwtTokenizer.class);
        CustomAuthorityUtils authorityUtils = new CustomAuthorityUtils();
        redisTemplate = mock(RedisTemplate.class);
        memberRepository = mock(MemberRepository.class);
        chatRoomMemberRepository = mock(ChatRoomMemberRepository.class);
        lasVegasRoomMemberRepository = mock(LasVegasRoomMemberRepository.class);
        noThanksRoomMemberRepository = mock(NoThanksRoomMemberRepository.class);
        tabletopGameRoomMemberRepository = mock(TabletopGameRoomMemberRepository.class);
        videoGameRoomMemberRepository = mock(VideoGameRoomMemberRepository.class);
        interceptor = new StompJwtAuthenticationInterceptor(
                jwtTokenizer,
                authorityUtils,
                redisTemplate,
                memberRepository,
                chatRoomMemberRepository,
                lasVegasRoomMemberRepository,
                noThanksRoomMemberRepository,
                tabletopGameRoomMemberRepository,
                videoGameRoomMemberRepository
        );

        when(jwtTokenizer.getSecretKey()).thenReturn("test-secret");
        when(jwtTokenizer.encodeBase64SecretKey("test-secret")).thenReturn("encoded-secret");
    }

    @Test
    void connectSetsPrincipalFromValidBearerToken() {
        Claims claims = Jwts.claims();
        claims.put("username", "chat-user@test.com");
        claims.put("roles", List.of("ROLE_USER"));
        Jws<Claims> parsedClaims = mock(Jws.class);
        when(parsedClaims.getBody()).thenReturn(claims);
        when(redisTemplate.hasKey("valid-token")).thenReturn(false);
        when(jwtTokenizer.getClaims("valid-token", "encoded-secret")).thenReturn(parsedClaims);

        Message<?> result = interceptor.preSend(connectMessage("Bearer valid-token"), null);

        StompHeaderAccessor accessor = MessageHeaderAccessor.getAccessor(result, StompHeaderAccessor.class);
        assertThat(accessor.getUser()).isNotNull();
        assertThat(accessor.getUser().getName()).isEqualTo("chat-user@test.com");
        assertThat(((org.springframework.security.core.Authentication) accessor.getUser()).getAuthorities())
                .extracting(GrantedAuthority::getAuthority)
                .containsExactly("ROLE_USER");
    }

    @Test
    void connectRejectsMissingBearerToken() {
        assertThatThrownBy(() -> interceptor.preSend(connectMessage(null), null))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void connectRejectsMalformedBearerToken() {
        assertThatThrownBy(() -> interceptor.preSend(connectMessage("Bearervalid-token"), null))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void connectRejectsLoggedOutToken() {
        when(redisTemplate.hasKey("logged-out-token")).thenReturn(true);

        assertThatThrownBy(() -> interceptor.preSend(connectMessage("Bearer logged-out-token"), null))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void subscribeAllowsChatRoomMember() {
        Member member = activeMember(77L, "chat-user@test.com");
        when(memberRepository.findByEmail("chat-user@test.com")).thenReturn(Optional.of(member));
        when(chatRoomMemberRepository.existsByChatRoomChatRoomIdAndMemberMemberId(10L, 77L)).thenReturn(true);

        Message<?> result = interceptor.preSend(
                subscribeMessage("/sub/chat/room/10", "chat-user@test.com"),
                null
        );

        assertThat(result).isNotNull();
    }

    @Test
    void subscribeRejectsChatRoomNonMember() {
        Member member = activeMember(77L, "chat-user@test.com");
        when(memberRepository.findByEmail("chat-user@test.com")).thenReturn(Optional.of(member));
        when(chatRoomMemberRepository.existsByChatRoomChatRoomIdAndMemberMemberId(10L, 77L)).thenReturn(false);

        assertThatThrownBy(() -> interceptor.preSend(
                subscribeMessage("/sub/chat/room/10", "chat-user@test.com"),
                null
        )).isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void subscribeRejectsMissingDestination() {
        assertThatThrownBy(() -> interceptor.preSend(
                subscribeMessage(null, "chat-user@test.com"),
                null
        )).isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void subscribeRejectsUnknownBrokerDestination() {
        assertThatThrownBy(() -> interceptor.preSend(
                subscribeMessage("/sub/admin/notifications", "chat-user@test.com"),
                null
        )).isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void subscribeAllowsGameRoomMembersOnly() {
        Member member = activeMember(77L, "player@test.com");
        when(memberRepository.findByEmail("player@test.com")).thenReturn(Optional.of(member));
        when(lasVegasRoomMemberRepository.existsByRoomLasVegasRoomIdAndMemberMemberId(11L, 77L)).thenReturn(true);
        when(noThanksRoomMemberRepository.existsByRoomNoThanksRoomIdAndMemberMemberId(12L, 77L)).thenReturn(true);
        when(tabletopGameRoomMemberRepository.existsByRoomTabletopGameRoomIdAndRoomGameCodeAndMemberMemberId(
                13L,
                TabletopGameCode.CATAN,
                77L
        )).thenReturn(true);
        when(videoGameRoomMemberRepository.existsByRoomVideoGameRoomIdAndRoomGameCodeAndMemberMemberId(
                14L,
                VideoGameCode.ARENA,
                77L
        )).thenReturn(true);

        assertThat(interceptor.preSend(subscribeMessage("/sub/game/las-vegas/room/11", "player@test.com"), null)).isNotNull();
        assertThat(interceptor.preSend(subscribeMessage("/sub/game/no-thanks/room/12", "player@test.com"), null)).isNotNull();
        assertThat(interceptor.preSend(subscribeMessage("/sub/game/catan/room/13", "player@test.com"), null)).isNotNull();
        assertThat(interceptor.preSend(subscribeMessage("/sub/game/video/arena/room/14", "player@test.com"), null)).isNotNull();
        assertThat(interceptor.preSend(subscribeMessage("/sub/game/video/arena/room/14/signal", "player@test.com"), null)).isNotNull();
        assertThat(interceptor.preSend(subscribeMessage("/sub/game/arena/room/14/chat", "player@test.com"), null)).isNotNull();
        assertThatThrownBy(() -> interceptor.preSend(
                subscribeMessage("/sub/game/not-a-game/room/13", "player@test.com"),
                null
        )).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> interceptor.preSend(
                subscribeMessage("/sub/game/las-vegas/room/99", "player@test.com"),
                null
        )).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> interceptor.preSend(
                subscribeMessage("/sub/game/video/arena/room/99/signal", "player@test.com"),
                null
        )).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> interceptor.preSend(
                subscribeMessage("/sub/game/arena/room/99/chat", "player@test.com"),
                null
        )).isInstanceOf(AccessDeniedException.class);
    }

    private Message<byte[]> connectMessage(String authorization) {
        StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.CONNECT);
        accessor.setLeaveMutable(true);
        if (authorization != null) {
            accessor.addNativeHeader("Authorization", authorization);
        }
        return MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());
    }

    private Message<byte[]> subscribeMessage(String destination, String email) {
        StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.SUBSCRIBE);
        accessor.setLeaveMutable(true);
        accessor.setDestination(destination);
        accessor.setUser(new UsernamePasswordAuthenticationToken(email, null, List.of()));
        return MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());
    }

    private Member activeMember(Long memberId, String email) {
        Member member = new Member();
        member.setMemberId(memberId);
        member.setEmail(email);
        member.setMemberStatus(Member.MemberStatus.MEMBER_ACTIVE);
        return member;
    }
}

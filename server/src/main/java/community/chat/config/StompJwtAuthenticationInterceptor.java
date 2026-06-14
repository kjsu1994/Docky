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
import io.jsonwebtoken.JwtException;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.http.HttpHeaders;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.security.Principal;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component
@RequiredArgsConstructor
public class StompJwtAuthenticationInterceptor implements ChannelInterceptor {
    private static final String BEARER_PREFIX = "Bearer ";
    private static final Pattern CHAT_ROOM_SUBSCRIPTION = Pattern.compile("^/sub/chat/room/(\\d+)$");
    private static final Pattern LAS_VEGAS_ROOM_SUBSCRIPTION = Pattern.compile("^/sub/game/las-vegas/room/(\\d+)(?:/chat)?$");
    private static final Pattern NO_THANKS_ROOM_SUBSCRIPTION = Pattern.compile("^/sub/game/no-thanks/room/(\\d+)(?:/chat)?$");
    private static final Pattern VIDEO_GAME_ROOM_SUBSCRIPTION = Pattern.compile("^/sub/game/video/([a-z0-9-]+)/room/(\\d+)(?:/signal)?$");
    private static final Pattern VIDEO_GAME_CHAT_SUBSCRIPTION = Pattern.compile("^/sub/game/([a-z0-9-]+)/room/(\\d+)/chat$");
    private static final Pattern TABLETOP_ROOM_SUBSCRIPTION = Pattern.compile("^/sub/game/([a-z0-9-]+)/room/(\\d+)(?:/chat)?$");
    private static final String AUTHENTICATION_REQUIRED_MESSAGE = "채팅 연결 인증이 필요합니다.";
    private static final String SUBSCRIPTION_DESTINATION_REQUIRED_MESSAGE = "실시간 구독 대상이 필요합니다.";
    private static final String SUBSCRIPTION_NOT_ALLOWED_MESSAGE = "이 방의 실시간 구독 권한이 없습니다.";

    private final JwtTokenizer jwtTokenizer;
    private final CustomAuthorityUtils authorityUtils;
    private final RedisTemplate<String, String> redisTemplate;
    private final MemberRepository memberRepository;
    private final ChatRoomMemberRepository chatRoomMemberRepository;
    private final LasVegasRoomMemberRepository lasVegasRoomMemberRepository;
    private final NoThanksRoomMemberRepository noThanksRoomMemberRepository;
    private final TabletopGameRoomMemberRepository tabletopGameRoomMemberRepository;
    private final VideoGameRoomMemberRepository videoGameRoomMemberRepository;

    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        StompHeaderAccessor accessor = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
        if (accessor == null || accessor.getCommand() == null) {
            return message;
        }

        if (StompCommand.CONNECT.equals(accessor.getCommand())) {
            accessor.setUser(authenticate(accessor));
            return message;
        }

        if (requiresAuthenticatedSession(accessor) && accessor.getUser() == null) {
            throw new AccessDeniedException(AUTHENTICATION_REQUIRED_MESSAGE);
        }

        if (StompCommand.SUBSCRIBE.equals(accessor.getCommand())) {
            authorizeSubscription(accessor);
        }

        return message;
    }

    private Principal authenticate(StompHeaderAccessor accessor) {
        String token = extractBearerToken(accessor.getFirstNativeHeader(HttpHeaders.AUTHORIZATION));
        if (!StringUtils.hasText(token) || Boolean.TRUE.equals(redisTemplate.hasKey(token))) {
            throw new AccessDeniedException(AUTHENTICATION_REQUIRED_MESSAGE);
        }

        try {
            String encodedSecretKey = jwtTokenizer.encodeBase64SecretKey(jwtTokenizer.getSecretKey());
            Claims claims = jwtTokenizer.getClaims(token, encodedSecretKey).getBody();
            String username = claims.get("username", String.class);
            if (!StringUtils.hasText(username)) {
                throw new AccessDeniedException(AUTHENTICATION_REQUIRED_MESSAGE);
            }
            List<GrantedAuthority> authorities = authorityUtils.createAuthorities(extractRoleNames(claims.get("roles")));
            return new UsernamePasswordAuthenticationToken(username, null, authorities);
        } catch (JwtException | IllegalArgumentException ex) {
            throw new AccessDeniedException(AUTHENTICATION_REQUIRED_MESSAGE, ex);
        }
    }

    private String extractBearerToken(String authorization) {
        if (!StringUtils.hasText(authorization)
                || !authorization.regionMatches(true, 0, BEARER_PREFIX, 0, BEARER_PREFIX.length())) {
            return null;
        }
        return authorization.substring(BEARER_PREFIX.length()).trim();
    }

    private boolean requiresAuthenticatedSession(StompHeaderAccessor accessor) {
        return StompCommand.SEND.equals(accessor.getCommand()) || StompCommand.SUBSCRIBE.equals(accessor.getCommand());
    }

    private void authorizeSubscription(StompHeaderAccessor accessor) {
        String destination = accessor.getDestination();
        if (!StringUtils.hasText(destination)) {
            throw new AccessDeniedException(SUBSCRIPTION_DESTINATION_REQUIRED_MESSAGE);
        }

        Long chatRoomId = matchRoomId(CHAT_ROOM_SUBSCRIPTION, destination);
        Long lasVegasRoomId = matchRoomId(LAS_VEGAS_ROOM_SUBSCRIPTION, destination);
        Long noThanksRoomId = matchRoomId(NO_THANKS_ROOM_SUBSCRIPTION, destination);
        VideoGameSubscription videoGameSubscription = matchVideoGameSubscription(VIDEO_GAME_ROOM_SUBSCRIPTION, destination);
        if (videoGameSubscription == null && lasVegasRoomId == null && noThanksRoomId == null) {
            videoGameSubscription = matchVideoGameSubscription(VIDEO_GAME_CHAT_SUBSCRIPTION, destination);
        }
        TabletopSubscription tabletopSubscription = lasVegasRoomId == null && noThanksRoomId == null
                && videoGameSubscription == null
                ? matchTabletopSubscription(destination)
                : null;
        Long videoGameRoomId = videoGameSubscription == null ? null : videoGameSubscription.roomId;
        Long tabletopRoomId = tabletopSubscription == null ? null : tabletopSubscription.roomId;
        if (chatRoomId == null && lasVegasRoomId == null && noThanksRoomId == null && videoGameRoomId == null && tabletopRoomId == null) {
            if (destination.startsWith("/sub/")) {
                throw new AccessDeniedException(SUBSCRIPTION_NOT_ALLOWED_MESSAGE);
            }
            return;
        }

        Long memberId = resolveActiveMemberId(accessor.getUser());
        boolean authorized =
                chatRoomId != null && chatRoomMemberRepository.existsByChatRoomChatRoomIdAndMemberMemberId(chatRoomId, memberId)
                        || lasVegasRoomId != null && lasVegasRoomMemberRepository.existsByRoomLasVegasRoomIdAndMemberMemberId(lasVegasRoomId, memberId)
                        || noThanksRoomId != null && noThanksRoomMemberRepository.existsByRoomNoThanksRoomIdAndMemberMemberId(noThanksRoomId, memberId)
                        || videoGameSubscription != null
                        && videoGameRoomMemberRepository.existsByRoomVideoGameRoomIdAndRoomGameCodeAndMemberMemberId(
                        videoGameRoomId,
                        videoGameSubscription.gameCode,
                        memberId
                )
                        || tabletopSubscription != null
                        && tabletopGameRoomMemberRepository.existsByRoomTabletopGameRoomIdAndRoomGameCodeAndMemberMemberId(
                        tabletopRoomId,
                        tabletopSubscription.gameCode,
                        memberId
                );
        if (!authorized) {
            throw new AccessDeniedException(SUBSCRIPTION_NOT_ALLOWED_MESSAGE);
        }
    }

    private Long resolveActiveMemberId(Principal principal) {
        if (principal == null || !StringUtils.hasText(principal.getName())) {
            throw new AccessDeniedException(SUBSCRIPTION_NOT_ALLOWED_MESSAGE);
        }
        Member member = memberRepository.findByEmail(principal.getName())
                .filter(foundMember -> foundMember.getMemberStatus() == Member.MemberStatus.MEMBER_ACTIVE)
                .orElseThrow(() -> new AccessDeniedException(SUBSCRIPTION_NOT_ALLOWED_MESSAGE));
        return member.getMemberId();
    }

    private Long matchRoomId(Pattern pattern, String destination) {
        Matcher matcher = pattern.matcher(destination);
        if (!matcher.matches()) {
            return null;
        }
        try {
            return Long.parseLong(matcher.group(1));
        } catch (NumberFormatException ex) {
            throw new AccessDeniedException(SUBSCRIPTION_NOT_ALLOWED_MESSAGE, ex);
        }
    }

    private TabletopSubscription matchTabletopSubscription(String destination) {
        Matcher matcher = TABLETOP_ROOM_SUBSCRIPTION.matcher(destination);
        if (!matcher.matches()) {
            return null;
        }
        String gamePath = matcher.group(1);
        TabletopGameCode gameCode = resolveTabletopGamePath(gamePath);
        try {
            return new TabletopSubscription(gameCode, Long.parseLong(matcher.group(2)));
        } catch (NumberFormatException ex) {
            throw new AccessDeniedException(SUBSCRIPTION_NOT_ALLOWED_MESSAGE, ex);
        }
    }

    private VideoGameSubscription matchVideoGameSubscription(Pattern pattern, String destination) {
        Matcher matcher = pattern.matcher(destination);
        if (!matcher.matches()) {
            return null;
        }
        VideoGameCode gameCode = resolveVideoGamePath(matcher.group(1));
        if (gameCode == null) {
            return null;
        }
        try {
            return new VideoGameSubscription(gameCode, Long.parseLong(matcher.group(2)));
        } catch (NumberFormatException ex) {
            throw new AccessDeniedException(SUBSCRIPTION_NOT_ALLOWED_MESSAGE, ex);
        }
    }

    private VideoGameCode resolveVideoGamePath(String gamePath) {
        for (VideoGameCode code : VideoGameCode.values()) {
            if (code.getPath().equals(gamePath)) {
                return code;
            }
        }
        return null;
    }

    private TabletopGameCode resolveTabletopGamePath(String gamePath) {
        for (TabletopGameCode code : TabletopGameCode.values()) {
            if (code.getPath().equals(gamePath)) {
                return code;
            }
        }
        throw new AccessDeniedException(SUBSCRIPTION_NOT_ALLOWED_MESSAGE);
    }

    private List<String> extractRoleNames(Object rolesClaim) {
        if (!(rolesClaim instanceof List<?>)) {
            return List.of();
        }
        return ((List<?>) rolesClaim).stream()
                .filter(String.class::isInstance)
                .map(String.class::cast)
                .toList();
    }

    private static class TabletopSubscription {
        private final TabletopGameCode gameCode;
        private final Long roomId;

        private TabletopSubscription(TabletopGameCode gameCode, Long roomId) {
            this.gameCode = gameCode;
            this.roomId = roomId;
        }
    }

    private static class VideoGameSubscription {
        private final VideoGameCode gameCode;
        private final Long roomId;

        private VideoGameSubscription(VideoGameCode gameCode, Long roomId) {
            this.gameCode = gameCode;
            this.roomId = roomId;
        }
    }
}

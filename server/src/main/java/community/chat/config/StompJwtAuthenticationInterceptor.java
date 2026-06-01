package community.chat.config;

import community.auth.jwt.JwtTokenizer;
import community.auth.utils.CustomAuthorityUtils;
import community.chat.repository.ChatRoomMemberRepository;
import community.game.lasvegas.repository.LasVegasRoomMemberRepository;
import community.game.nothanks.repository.NoThanksRoomMemberRepository;
import community.game.tabletop.repository.TabletopGameRoomMemberRepository;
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
    private static final Pattern LAS_VEGAS_ROOM_SUBSCRIPTION = Pattern.compile("^/sub/game/las-vegas/room/(\\d+)$");
    private static final Pattern NO_THANKS_ROOM_SUBSCRIPTION = Pattern.compile("^/sub/game/no-thanks/room/(\\d+)$");
    private static final Pattern TABLETOP_ROOM_SUBSCRIPTION = Pattern.compile("^/sub/game/[^/]+/room/(\\d+)$");

    private final JwtTokenizer jwtTokenizer;
    private final CustomAuthorityUtils authorityUtils;
    private final RedisTemplate<String, String> redisTemplate;
    private final MemberRepository memberRepository;
    private final ChatRoomMemberRepository chatRoomMemberRepository;
    private final LasVegasRoomMemberRepository lasVegasRoomMemberRepository;
    private final NoThanksRoomMemberRepository noThanksRoomMemberRepository;
    private final TabletopGameRoomMemberRepository tabletopGameRoomMemberRepository;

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
            throw new AccessDeniedException("채팅 연결 인증이 필요합니다.");
        }

        if (StompCommand.SUBSCRIBE.equals(accessor.getCommand())) {
            authorizeSubscription(accessor);
        }

        return message;
    }

    private Principal authenticate(StompHeaderAccessor accessor) {
        String token = extractBearerToken(accessor.getFirstNativeHeader(HttpHeaders.AUTHORIZATION));
        if (!StringUtils.hasText(token) || Boolean.TRUE.equals(redisTemplate.hasKey(token))) {
            throw new AccessDeniedException("채팅 연결 인증이 필요합니다.");
        }

        try {
            String encodedSecretKey = jwtTokenizer.encodeBase64SecretKey(jwtTokenizer.getSecretKey());
            Claims claims = jwtTokenizer.getClaims(token, encodedSecretKey).getBody();
            String username = claims.get("username", String.class);
            if (!StringUtils.hasText(username)) {
                throw new AccessDeniedException("채팅 연결 인증이 필요합니다.");
            }
            List<GrantedAuthority> authorities = authorityUtils.createAuthorities(extractRoleNames(claims.get("roles")));
            return new UsernamePasswordAuthenticationToken(username, null, authorities);
        } catch (JwtException | IllegalArgumentException ex) {
            throw new AccessDeniedException("채팅 연결 인증이 필요합니다.", ex);
        }
    }

    private String extractBearerToken(String authorization) {
        if (!StringUtils.hasText(authorization) || !authorization.startsWith(BEARER_PREFIX)) {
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
            throw new AccessDeniedException("Realtime subscription destination is required.");
        }

        Long chatRoomId = matchRoomId(CHAT_ROOM_SUBSCRIPTION, destination);
        Long lasVegasRoomId = matchRoomId(LAS_VEGAS_ROOM_SUBSCRIPTION, destination);
        Long noThanksRoomId = matchRoomId(NO_THANKS_ROOM_SUBSCRIPTION, destination);
        Long tabletopRoomId = lasVegasRoomId == null && noThanksRoomId == null
                ? matchRoomId(TABLETOP_ROOM_SUBSCRIPTION, destination)
                : null;
        if (chatRoomId == null && lasVegasRoomId == null && noThanksRoomId == null && tabletopRoomId == null) {
            return;
        }

        Long memberId = resolveActiveMemberId(accessor.getUser());
        boolean authorized =
                chatRoomId != null && chatRoomMemberRepository.existsByChatRoomChatRoomIdAndMemberMemberId(chatRoomId, memberId)
                        || lasVegasRoomId != null && lasVegasRoomMemberRepository.existsByRoomLasVegasRoomIdAndMemberMemberId(lasVegasRoomId, memberId)
                        || noThanksRoomId != null && noThanksRoomMemberRepository.existsByRoomNoThanksRoomIdAndMemberMemberId(noThanksRoomId, memberId)
                        || tabletopRoomId != null && tabletopGameRoomMemberRepository.existsByRoomTabletopGameRoomIdAndMemberMemberId(tabletopRoomId, memberId);
        if (!authorized) {
            throw new AccessDeniedException("Realtime subscription is not allowed.");
        }
    }

    private Long resolveActiveMemberId(Principal principal) {
        if (principal == null || !StringUtils.hasText(principal.getName())) {
            throw new AccessDeniedException("Realtime subscription is not allowed.");
        }
        Member member = memberRepository.findByEmail(principal.getName())
                .filter(foundMember -> foundMember.getMemberStatus() == Member.MemberStatus.MEMBER_ACTIVE)
                .orElseThrow(() -> new AccessDeniedException("Realtime subscription is not allowed."));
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
            throw new AccessDeniedException("Realtime subscription is not allowed.", ex);
        }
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
}

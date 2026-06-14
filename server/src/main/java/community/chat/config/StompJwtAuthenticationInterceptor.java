package community.chat.config;

import community.auth.jwt.JwtTokenizer;
import community.auth.utils.CustomAuthorityUtils;
import community.member.entity.Member;
import community.member.repository.MemberRepository;
import community.realtime.RealtimeDestinationAccessService;
import community.realtime.RealtimeOperationsService;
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

@Component
@RequiredArgsConstructor
public class StompJwtAuthenticationInterceptor implements ChannelInterceptor {
    private static final String BEARER_PREFIX = "Bearer ";
    private static final String AUTHENTICATION_REQUIRED_MESSAGE = "Realtime authentication is required.";
    private static final String SUBSCRIPTION_DESTINATION_REQUIRED_MESSAGE = "Realtime subscription destination is required.";
    private static final String SUBSCRIPTION_NOT_ALLOWED_MESSAGE = "Realtime subscription destination is not allowed.";
    private static final String SEND_DESTINATION_REQUIRED_MESSAGE = "Realtime send destination is required.";
    private static final String SEND_NOT_ALLOWED_MESSAGE = "Realtime send destination is not allowed.";
    private static final String APPLICATION_DESTINATION_PREFIX = "/pub/";
    private static final String BROKER_DESTINATION_PREFIX = "/sub/";

    private final JwtTokenizer jwtTokenizer;
    private final CustomAuthorityUtils authorityUtils;
    private final RedisTemplate<String, String> redisTemplate;
    private final MemberRepository memberRepository;
    private final RealtimeDestinationAccessService destinationAccessService;
    private final RealtimeOperationsService realtimeOperationsService;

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

        if (StompCommand.SEND.equals(accessor.getCommand())) {
            authorizeSend(accessor);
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

    private void authorizeSend(StompHeaderAccessor accessor) {
        String destination = accessor.getDestination();
        if (!StringUtils.hasText(destination)) {
            denySend(destination, SEND_DESTINATION_REQUIRED_MESSAGE);
        }

        if ("/pub/chat/message".equals(destination)) {
            return;
        }

        if (!destination.startsWith(APPLICATION_DESTINATION_PREFIX)) {
            denySend(destination, SEND_NOT_ALLOWED_MESSAGE);
        }

        Long memberId;
        try {
            memberId = resolveActiveMemberId(accessor.getUser(), SEND_NOT_ALLOWED_MESSAGE);
        } catch (AccessDeniedException ex) {
            recordClientSendRejected(destination);
            throw ex;
        }
        if (!destinationAccessService.isSendAllowed(destination, memberId)) {
            denySend(destination, SEND_NOT_ALLOWED_MESSAGE);
        }
    }

    private void authorizeSubscription(StompHeaderAccessor accessor) {
        String destination = accessor.getDestination();
        if (!StringUtils.hasText(destination)) {
            denySubscription(destination, SUBSCRIPTION_DESTINATION_REQUIRED_MESSAGE);
        }

        if (!destination.startsWith(BROKER_DESTINATION_PREFIX)) {
            denySubscription(destination, SUBSCRIPTION_NOT_ALLOWED_MESSAGE);
        }

        Long memberId;
        try {
            memberId = resolveActiveMemberId(accessor.getUser(), SUBSCRIPTION_NOT_ALLOWED_MESSAGE);
        } catch (AccessDeniedException ex) {
            recordClientSubscribeRejected(destination);
            throw ex;
        }
        if (!destinationAccessService.isSubscriptionAllowed(destination, memberId)) {
            denySubscription(destination, SUBSCRIPTION_NOT_ALLOWED_MESSAGE);
        }
    }

    private void denySend(String destination, String message) {
        recordClientSendRejected(destination);
        throw new AccessDeniedException(message);
    }

    private void denySubscription(String destination, String message) {
        recordClientSubscribeRejected(destination);
        throw new AccessDeniedException(message);
    }

    private void recordClientSendRejected(String destination) {
        realtimeOperationsService.recordClientSendRejected(destination);
    }

    private void recordClientSubscribeRejected(String destination) {
        realtimeOperationsService.recordClientSubscribeRejected(destination);
    }

    private Long resolveActiveMemberId(Principal principal, String deniedMessage) {
        if (principal == null || !StringUtils.hasText(principal.getName())) {
            throw new AccessDeniedException(deniedMessage);
        }
        Member member = memberRepository.findByEmail(principal.getName())
                .filter(foundMember -> foundMember.getMemberStatus() == Member.MemberStatus.MEMBER_ACTIVE)
                .orElseThrow(() -> new AccessDeniedException(deniedMessage));
        return member.getMemberId();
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

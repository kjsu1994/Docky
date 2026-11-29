package community.chat.config;

import community.auth.jwt.JwtTokenizer;
import community.auth.service.MemberAuthCacheService;
import community.auth.utils.CustomAuthorityUtils;
import community.member.repository.MemberRepository;
import community.realtime.RealtimeDestinationAccessService;
import community.realtime.RealtimeOperationsService;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import org.springframework.beans.factory.annotation.Autowired;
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
import java.util.Map;

@Component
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
    private final MemberAuthCacheService memberAuthCacheService;
    private final RealtimeDestinationAccessService destinationAccessService;
    private final RealtimeOperationsService realtimeOperationsService;

    @Autowired
    public StompJwtAuthenticationInterceptor(JwtTokenizer jwtTokenizer,
                                             CustomAuthorityUtils authorityUtils,
                                             RedisTemplate<String, String> redisTemplate,
                                             MemberAuthCacheService memberAuthCacheService,
                                             RealtimeDestinationAccessService destinationAccessService,
                                             RealtimeOperationsService realtimeOperationsService) {
        this.jwtTokenizer = jwtTokenizer;
        this.authorityUtils = authorityUtils;
        this.redisTemplate = redisTemplate;
        this.memberAuthCacheService = memberAuthCacheService;
        this.destinationAccessService = destinationAccessService;
        this.realtimeOperationsService = realtimeOperationsService;
    }

    public StompJwtAuthenticationInterceptor(JwtTokenizer jwtTokenizer,
                                             CustomAuthorityUtils authorityUtils,
                                             RedisTemplate<String, String> redisTemplate,
                                             MemberRepository memberRepository,
                                             RealtimeDestinationAccessService destinationAccessService,
                                             RealtimeOperationsService realtimeOperationsService) {
        this(
                jwtTokenizer,
                authorityUtils,
                redisTemplate,
                MemberAuthCacheService.direct(memberRepository),
                destinationAccessService,
                realtimeOperationsService
        );
    }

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
            cacheSessionMemberId(accessor, username);
            return new UsernamePasswordAuthenticationToken(username, null, authorities);
        } catch (JwtException | IllegalArgumentException ex) {
            throw new AccessDeniedException(AUTHENTICATION_REQUIRED_MESSAGE, ex);
        }
    }

    private void cacheSessionMemberId(StompHeaderAccessor accessor, String username) {
        Map<String, Object> sessionAttributes = accessor.getSessionAttributes();
        if (sessionAttributes == null) {
            return;
        }
        memberAuthCacheService.findByEmail(username)
                .filter(MemberAuthCacheService.AuthMemberSnapshot::isActive)
                .ifPresent(member -> sessionAttributes.put(
                        MemberAuthCacheService.STOMP_SESSION_MEMBER_ID_ATTRIBUTE,
                        member.getMemberId()
                ));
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
            memberId = resolveActiveMemberId(accessor, SEND_NOT_ALLOWED_MESSAGE);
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
            memberId = resolveActiveMemberId(accessor, SUBSCRIPTION_NOT_ALLOWED_MESSAGE);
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

    private Long resolveActiveMemberId(StompHeaderAccessor accessor, String deniedMessage) {
        Principal principal = accessor.getUser();
        if (principal == null || !StringUtils.hasText(principal.getName())) {
            throw new AccessDeniedException(deniedMessage);
        }
        // Redis 단기 인증 캐시로 활성 회원 ID를 조회하고, 세션 속성에도 보관해 반복 DB 조회를 방지한다.
        MemberAuthCacheService.AuthMemberSnapshot member = memberAuthCacheService.findByEmail(principal.getName())
                .filter(MemberAuthCacheService.AuthMemberSnapshot::isActive)
                .orElseThrow(() -> new AccessDeniedException(deniedMessage));
        Map<String, Object> sessionAttributes = accessor.getSessionAttributes();
        if (sessionAttributes != null) {
            sessionAttributes.put(MemberAuthCacheService.STOMP_SESSION_MEMBER_ID_ATTRIBUTE, member.getMemberId());
        }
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

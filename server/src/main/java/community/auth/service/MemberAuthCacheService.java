package community.auth.service;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import community.member.entity.Member;
import community.member.repository.MemberRepository;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.util.StringUtils;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * 인증 필터와 STOMP 인터셉터가 매 요청마다 Oracle DB를 반복 조회하지 않도록
 * 최소 인증 상태 스냅샷을 Redis에 단기 캐싱한다.
 */
@Slf4j
@Service
public class MemberAuthCacheService {
    public static final String REQUEST_ATTRIBUTE = "community.auth.memberSnapshot";
    public static final String STOMP_SESSION_MEMBER_ID_ATTRIBUTE = "community.stomp.memberId";
    private static final String CACHE_KEY_PREFIX = "auth:member:";
    private static final Duration CACHE_TTL = Duration.ofSeconds(60);

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper()
            .registerModule(new JavaTimeModule())
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);

    private final MemberRepository memberRepository;
    private final RedisTemplate<String, String> redisTemplate;

    @Autowired
    public MemberAuthCacheService(MemberRepository memberRepository,
                                  RedisTemplate<String, String> redisTemplate) {
        this.memberRepository = memberRepository;
        this.redisTemplate = redisTemplate;
    }

    // 기존 단위 테스트 생성자 호환을 위한 Redis 미사용 직접 조회 팩토리
    public static MemberAuthCacheService direct(MemberRepository memberRepository) {
        return new MemberAuthCacheService(memberRepository, null);
    }

    public Optional<AuthMemberSnapshot> findByEmail(String email) {
        if (!StringUtils.hasText(email)) {
            return Optional.empty();
        }
        String key = cacheKey(email);

        if (redisTemplate != null) {
            try {
                String cached = redisTemplate.opsForValue().get(key);
                if (StringUtils.hasText(cached)) {
                    return Optional.of(OBJECT_MAPPER.readValue(cached, AuthMemberSnapshot.class));
                }
            } catch (Exception ex) {
                log.debug("Auth member cache read skipped. errorType={}", ex.getClass().getSimpleName());
            }
        }

        Optional<Member> found = memberRepository.findByEmail(email);
        if (found.isEmpty()) {
            return Optional.empty();
        }

        AuthMemberSnapshot snapshot = AuthMemberSnapshot.from(found.get());
        if (redisTemplate != null) {
            try {
                redisTemplate.opsForValue().set(key, OBJECT_MAPPER.writeValueAsString(snapshot), CACHE_TTL);
            } catch (Exception ex) {
                log.debug("Auth member cache write skipped. errorType={}", ex.getClass().getSimpleName());
            }
        }
        return Optional.of(snapshot);
    }

    public void evict(String email) {
        if (redisTemplate == null || !StringUtils.hasText(email)) {
            return;
        }
        String key = cacheKey(email);
        deleteQuietly(key);
        // 트랜잭션 진행 중 다른 스레드가 이전 상태를 다시 캐싱할 수 있으므로 커밋 직후에도 한 번 더 제거한다.
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    deleteQuietly(key);
                }
            });
        }
    }

    private void deleteQuietly(String key) {
        try {
            redisTemplate.delete(key);
        } catch (Exception ex) {
            log.debug("Auth member cache evict skipped. errorType={}", ex.getClass().getSimpleName());
        }
    }

    private String cacheKey(String email) {
        return CACHE_KEY_PREFIX + email.trim().toLowerCase(Locale.ROOT);
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class AuthMemberSnapshot {
        private long memberId;
        private String email;
        private Member.MemberStatus memberStatus;
        private boolean passwordResetRequired;
        private LocalDateTime credentialsInvalidatedAt;
        private List<String> roles = new ArrayList<>();

        public static AuthMemberSnapshot from(Member member) {
            List<String> copiedRoles = member.getRoles() == null
                    ? new ArrayList<>()
                    : new ArrayList<>(member.getRoles());
            return new AuthMemberSnapshot(
                    member.getMemberId(),
                    member.getEmail(),
                    member.getMemberStatus(),
                    member.isPasswordResetRequired(),
                    member.getCredentialsInvalidatedAt(),
                    copiedRoles
            );
        }

        @JsonIgnore
        public boolean isActive() {
            return memberStatus == Member.MemberStatus.MEMBER_ACTIVE;
        }

        @JsonIgnore
        public boolean isQuit() {
            return memberStatus == Member.MemberStatus.MEMBER_QUIT;
        }

        @JsonIgnore
        public boolean isAdmin() {
            return roles != null
                    && roles.stream().anyMatch(role -> "ROLE_ADMIN".equals(role) || "ROLE_MASTER".equals(role));
        }
    }
}

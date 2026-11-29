package community.auth.service;

import community.member.entity.Member;
import community.member.repository.MemberRepository;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@SuppressWarnings("unchecked")
class MemberAuthCacheServiceTest {

    @Test
    void findByEmailCachesSnapshotAndSkipsSubsequentDbLookups() {
        MemberRepository memberRepository = mock(MemberRepository.class);
        RedisTemplate<String, String> redisTemplate = mock(RedisTemplate.class);
        ValueOperations<String, String> valueOps = mock(ValueOperations.class);
        when(redisTemplate.opsForValue()).thenReturn(valueOps);

        AtomicReference<String> storedJson = new AtomicReference<>();
        when(valueOps.get("auth:member:user@test.com")).thenAnswer(inv -> storedJson.get());
        doAnswer(inv -> {
            storedJson.set(inv.getArgument(1));
            return null;
        }).when(valueOps).set(eq("auth:member:user@test.com"), any(String.class), any(Duration.class));

        Member member = new Member();
        member.setMemberId(15L);
        member.setEmail("user@test.com");
        member.setMemberStatus(Member.MemberStatus.MEMBER_ACTIVE);
        member.setPasswordResetRequired(false);
        member.setCredentialsInvalidatedAt(LocalDateTime.of(2026, 6, 1, 10, 0));
        member.setRoles(List.of("ROLE_USER", "ROLE_ADMIN"));
        when(memberRepository.findByEmail("user@test.com")).thenReturn(Optional.of(member));

        MemberAuthCacheService cacheService = new MemberAuthCacheService(memberRepository, redisTemplate);

        Optional<MemberAuthCacheService.AuthMemberSnapshot> first = cacheService.findByEmail("user@test.com");
        Optional<MemberAuthCacheService.AuthMemberSnapshot> second = cacheService.findByEmail("user@test.com");

        assertThat(first).isPresent();
        assertThat(second).isPresent();
        assertThat(second.get().getMemberId()).isEqualTo(15L);
        assertThat(second.get().isAdmin()).isTrue();
        assertThat(second.get().getCredentialsInvalidatedAt()).isEqualTo(LocalDateTime.of(2026, 6, 1, 10, 0));
        verify(memberRepository, times(1)).findByEmail("user@test.com");
    }

    @Test
    void findByEmailFallsBackToDbWhenRedisFails() {
        MemberRepository memberRepository = mock(MemberRepository.class);
        RedisTemplate<String, String> redisTemplate = mock(RedisTemplate.class);
        ValueOperations<String, String> valueOps = mock(ValueOperations.class);
        when(redisTemplate.opsForValue()).thenReturn(valueOps);
        when(valueOps.get(any())).thenThrow(new RuntimeException("redis down"));

        Member member = new Member();
        member.setMemberId(21L);
        member.setEmail("fallback@test.com");
        member.setMemberStatus(Member.MemberStatus.MEMBER_ACTIVE);
        member.setRoles(List.of("ROLE_USER"));
        when(memberRepository.findByEmail("fallback@test.com")).thenReturn(Optional.of(member));

        MemberAuthCacheService cacheService = new MemberAuthCacheService(memberRepository, redisTemplate);

        Optional<MemberAuthCacheService.AuthMemberSnapshot> snapshot = cacheService.findByEmail("fallback@test.com");

        assertThat(snapshot).isPresent();
        assertThat(snapshot.get().getMemberId()).isEqualTo(21L);
    }

    @Test
    void evictDeletesNormalizedRedisKey() {
        MemberRepository memberRepository = mock(MemberRepository.class);
        RedisTemplate<String, String> redisTemplate = mock(RedisTemplate.class);

        MemberAuthCacheService cacheService = new MemberAuthCacheService(memberRepository, redisTemplate);
        cacheService.evict("  Admin@Test.COM ");

        verify(redisTemplate).delete("auth:member:admin@test.com");
    }
}

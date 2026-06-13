package community.member.service;

import community.auth.jwt.JwtTokenizer;
import community.auth.utils.CustomAuthorityUtils;
import community.member.entity.Member;
import community.member.repository.MemberRepository;
import community.notification.service.MemberNotificationService;
import community.utils.CustomBeanUtils;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class MemberServiceTest {

    @Test
    void findMembersNormalizesKeywordBeforeRepositorySearch() {
        MemberRepository memberRepository = mock(MemberRepository.class);
        MemberService service = service(memberRepository);
        String rawKeyword = "  Jane   DOE   " + "a".repeat(100);
        String expectedKeyword = MemberService.normalizeSearchKeyword(rawKeyword);

        when(memberRepository.findByNameContainingOrEmailContaining(any(), any(), any()))
                .thenReturn(new PageImpl<Member>(List.of()));

        service.findMembers(rawKeyword, PageRequest.of(0, 20));

        ArgumentCaptor<String> keywordCaptor = ArgumentCaptor.forClass(String.class);
        verify(memberRepository).findByNameContainingOrEmailContaining(
                keywordCaptor.capture(),
                keywordCaptor.capture(),
                any()
        );
        assertThat(expectedKeyword).hasSize(MemberService.SEARCH_KEYWORD_MAX_LENGTH);
        assertThat(keywordCaptor.getAllValues()).containsExactly(expectedKeyword, expectedKeyword);
    }

    @Test
    void findMembersUsesPagedListWhenKeywordIsBlank() {
        MemberRepository memberRepository = mock(MemberRepository.class);
        MemberService service = service(memberRepository);
        PageRequest pageable = PageRequest.of(0, 20);

        when(memberRepository.findAll(pageable)).thenReturn(new PageImpl<Member>(List.of()));

        service.findMembers("   ", pageable);

        verify(memberRepository).findAll(pageable);
    }

    @Test
    void findMembersCanUseNameOnlySearchForRegularMemberList() {
        MemberRepository memberRepository = mock(MemberRepository.class);
        MemberService service = service(memberRepository);
        String keyword = "private@example.com";
        PageRequest pageable = PageRequest.of(0, 20);

        when(memberRepository.findByNameContaining(any(), any()))
                .thenReturn(new PageImpl<Member>(List.of()));

        service.findMembers(keyword, pageable, false);

        verify(memberRepository).findByNameContaining(keyword, pageable);
    }

    @SuppressWarnings("unchecked")
    private MemberService service(MemberRepository memberRepository) {
        RedisTemplate<String, String> redisTemplate = mock(RedisTemplate.class);
        return new MemberService(
                memberRepository,
                mock(CustomBeanUtils.class),
                mock(CustomAuthorityUtils.class),
                mock(JwtTokenizer.class),
                mock(PasswordEncoder.class),
                redisTemplate,
                mock(SignupVerificationService.class),
                mock(PasswordHistoryService.class),
                mock(MemberNotificationService.class)
        );
    }
}

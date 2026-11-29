package community.member.service;

import community.auth.jwt.JwtTokenizer;
import community.auth.service.MemberAuthCacheService;
import community.auth.utils.CustomAuthorityUtils;
import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;
import community.member.entity.Level;
import community.member.entity.Member;
import community.member.repository.MemberRepository;
import community.notification.service.MemberNotificationService;
import community.utils.CustomBeanUtils;
import lombok.RequiredArgsConstructor;
import lombok.ToString;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.TimeUnit;

@Service
@Transactional
@ToString
@RequiredArgsConstructor
public class MemberService {
    private static final String WITHDRAW_REAUTH_PREFIX = "withdraw:reauth:";
    public static final int SEARCH_KEYWORD_MAX_LENGTH = 80;

    private final MemberRepository memberRepository;
    private final CustomBeanUtils customBeanUtils;
    private final CustomAuthorityUtils authorityUtils;
    private final JwtTokenizer jwtTokenizer;
    private final PasswordEncoder passwordEncoder;
    private final RedisTemplate<String, String> redisTemplate;
    private final SignupVerificationService signupVerificationService;
    private final PasswordHistoryService passwordHistoryService;
    private final MemberNotificationService memberNotificationService;

    @Autowired(required = false)
    private MemberAuthCacheService memberAuthCacheService;

    public Member createMember(Member member) {
        Optional<Member> existingMember = memberRepository.findByEmail(member.getEmail());
        if (existingMember.isPresent()) {
            Member foundMember = existingMember.get();
            if (foundMember.getMemberStatus() == Member.MemberStatus.MEMBER_QUIT) {
                signupVerificationService.assertVerifiedEmailForSignup(member.getEmail());
                Member reactivatedMember = reactivateQuitMember(foundMember, member);
                signupVerificationService.consumeVerifiedEmail(member.getEmail());
                return reactivatedMember;
            }
            throw new BusinessLogicException(ExceptionCode.MEMBER_EXISTS);
        }
        signupVerificationService.assertVerifiedEmailForSignup(member.getEmail());
        Member createdMember = registerNewMember(member);
        signupVerificationService.consumeVerifiedEmail(member.getEmail());
        return createdMember;
    }

    private Member registerNewMember(Member member) {
        String encodedPassword = passwordEncoder.encode(member.getPassword());
        member.setPassword(encodedPassword);
        member.setAuthProvider(Member.AuthProvider.LOCAL);
        List<String> roles = authorityUtils.createRoles(member.getEmail());
        member.setRoles(new ArrayList<>(roles));
        Member savedMember = memberRepository.save(member);
        passwordHistoryService.recordPassword(savedMember.getMemberId(), encodedPassword);
        memberNotificationService.createNotification(
                savedMember.getMemberId(),
                "WELCOME",
                "INFO",
                "회원가입이 완료되었습니다.",
                "Docky에 오신 것을 환영합니다.",
                "/app/mypage",
                null
        );

        Level level = new Level();
        level.setMember(savedMember);
        level.setUserName(savedMember.getName());
        savedMember.setLevel(level);

        return savedMember;
    }

    private Member reactivateQuitMember(Member quitMember, Member requestMember) {
        // 기존 row를 재활성화해 이력과 FK 정합성을 보존한다.
        quitMember.setMemberStatus(Member.MemberStatus.MEMBER_ACTIVE);
        quitMember.setName(requestMember.getName());
        quitMember.setPhone(requestMember.getPhone());
        quitMember.setAddress(requestMember.getAddress());
        quitMember.setAuthProvider(Member.AuthProvider.LOCAL);
        quitMember.setPasswordResetRequired(false);
        quitMember.setTemporaryPasswordExpiresAt(null);
        quitMember.setCredentialsInvalidatedAt(null);

        String rawPassword = requestMember.getPassword();
        if (rawPassword != null && !rawPassword.isBlank()) {
            passwordHistoryService.assertNotRecentlyUsed(quitMember.getMemberId(), rawPassword, quitMember.getPassword());
            String encodedPassword = passwordEncoder.encode(rawPassword);
            quitMember.setPassword(encodedPassword);
            passwordHistoryService.recordPassword(quitMember.getMemberId(), encodedPassword);
        }

        List<String> roles = authorityUtils.createRoles(quitMember.getEmail());
        quitMember.setRoles(new ArrayList<>(roles));
        Member savedMember = memberRepository.save(quitMember);
        evictAuthCache(savedMember.getEmail());
        memberNotificationService.createNotification(
                savedMember.getMemberId(),
                "ACCOUNT",
                "INFO",
                "계정이 재활성화되었습니다.",
                "휴면 또는 탈퇴 처리된 계정이 다시 활성화되었습니다.",
                "/app/mypage",
                null
        );
        return savedMember;
    }

    public Member updateMember(Member member) {
        Member findMember = findVerifiedMember(member.getMemberId());

        if (member.getPassword() != null) {
            if (member.getPassword().isBlank()) {
                member.setPassword(null);
            } else {
                passwordHistoryService.assertNotRecentlyUsed(findMember.getMemberId(), member.getPassword(), findMember.getPassword());
                String encodedPassword = passwordEncoder.encode(member.getPassword());
                member.setPassword(encodedPassword);
                findMember.setCredentialsInvalidatedAt(java.time.LocalDateTime.now().minusSeconds(1));
                redisTemplate.delete(findMember.getEmail());
                evictAuthCache(findMember.getEmail());
                passwordHistoryService.recordPassword(findMember.getMemberId(), encodedPassword);
                memberNotificationService.createNotification(
                        findMember.getMemberId(),
                        "SECURITY",
                        "INFO",
                        "비밀번호가 변경되었습니다.",
                        "본인이 변경하지 않았다면 즉시 비밀번호를 다시 설정해주세요.",
                        "/app/mypage",
                        null
                );
            }
        }

        // 활동 카운트와 포인트는 프로필 수정 요청으로 덮어쓰지 않는다.
        Optional.of(findMember.getBoardCount()).ifPresent(member::setBoardCount);
        Optional.of(findMember.getPoint()).ifPresent(member::setPoint);
        Optional.of(findMember.getCommentCount()).ifPresent(member::setCommentCount);

        customBeanUtils.copyNonNullProperties(member, findMember);
        return findMember;
    }

    public void deleteMember() {
        Member findMember = loginMemberFindByToken();
        if (findMember.getMemberStatus() == Member.MemberStatus.MEMBER_QUIT) {
            return;
        }
        if (isOauthMember(findMember)) {
            String key = withdrawReauthKey(findMember.getMemberId());
            Boolean reauthGranted = redisTemplate.hasKey(key);
            if (!Boolean.TRUE.equals(reauthGranted)) {
                throw new BusinessLogicException(ExceptionCode.ACCOUNT_REAUTH_REQUIRED);
            }
            redisTemplate.delete(key);
        }
        findMember.setMemberStatus(Member.MemberStatus.MEMBER_QUIT);
        evictAuthCache(findMember.getEmail());
    }

    private void evictAuthCache(String email) {
        if (memberAuthCacheService != null) {
            memberAuthCacheService.evict(email);
        }
    }

    public void grantWithdrawReauth(long memberId) {
        redisTemplate.opsForValue().set(withdrawReauthKey(memberId), "1", 5, TimeUnit.MINUTES);
    }

    private String withdrawReauthKey(long memberId) {
        return WITHDRAW_REAUTH_PREFIX + memberId;
    }

    private boolean isOauthMember(Member member) {
        return member.getAuthProvider() != null && member.getAuthProvider() != Member.AuthProvider.LOCAL;
    }

    @Transactional(readOnly = true)
    public Member findMember(long memberId) {
        return findVerifiedMember(memberId);
    }

    @Transactional(readOnly = true)
    public Member findVerifiedMember(long memberId) {
        Optional<Member> optionalMember = memberRepository.findById(memberId);
        return optionalMember.orElseThrow(() -> new BusinessLogicException(ExceptionCode.MEMBER_NOT_FOUND));
    }

    @Transactional(readOnly = true)
    public List<Member> findVerifiedMembers(List<Long> memberIds) {
        if (memberIds == null || memberIds.isEmpty()) {
            return List.of();
        }
        // 다건 초대/생성 시 단건 findById 반복을 단일 IN 조회로 통합한다.
        java.util.Map<Long, Member> foundById = new java.util.HashMap<>();
        for (Member member : memberRepository.findAllById(memberIds)) {
            foundById.put(member.getMemberId(), member);
        }
        List<Member> ordered = new java.util.ArrayList<>(memberIds.size());
        for (Long memberId : memberIds) {
            Member member = foundById.get(memberId);
            if (member == null) {
                throw new BusinessLogicException(ExceptionCode.MEMBER_NOT_FOUND);
            }
            ordered.add(member);
        }
        return ordered;
    }

    public Member findVerifiedMemberForUpdate(long memberId) {
        Optional<Member> optionalMember = memberRepository.findByIdForUpdate(memberId);
        return optionalMember.orElseThrow(() -> new BusinessLogicException(ExceptionCode.MEMBER_NOT_FOUND));
    }

    @Transactional(readOnly = true)
    public Member findActiveMemberByEmail(String email) {
        Member member = findVerifiedEmail(email);
        verifyActiveMember(member);
        return member;
    }

    private Member findVerifiedEmail(String email) {
        Optional<Member> findMember = memberRepository.findByEmail(email);
        return findMember.orElseThrow(() -> new BusinessLogicException(ExceptionCode.MEMBER_NOT_FOUND));
    }

    @Transactional(readOnly = true)
    public Page<Member> findMembers(String keyword, Pageable pageable) {
        return findMembers(keyword, pageable, true);
    }

    @Transactional(readOnly = true)
    public Page<Member> findMembers(String keyword, Pageable pageable, boolean includeEmailSearch) {
        String normalizedKeyword = normalizeSearchKeyword(keyword);
        if (normalizedKeyword != null) {
            if (includeEmailSearch) {
                return memberRepository.findByNameContainingOrEmailContaining(normalizedKeyword, normalizedKeyword, pageable);
            }
            return memberRepository.findByNameContaining(normalizedKeyword, pageable);
        }
        return memberRepository.findAll(pageable);
    }

    public static String normalizeSearchKeyword(String keyword) {
        if (keyword == null || keyword.isBlank()) {
            return null;
        }
        String normalized = keyword.trim().replaceAll("\\s+", " ");
        if (normalized.length() > SEARCH_KEYWORD_MAX_LENGTH) {
            normalized = normalized.substring(0, SEARCH_KEYWORD_MAX_LENGTH);
        }
        return normalized;
    }

    private void verifyExistsEmail(String email) {
        Optional<Member> member = memberRepository.findByEmail(email);
        if (member.isPresent()) {
            throw new BusinessLogicException(ExceptionCode.MEMBER_EXISTS);
        }
    }

    @Transactional(readOnly = true)
    public boolean isEmailAvailable(String email) {
        Optional<Member> member = memberRepository.findByEmail(email);
        if (member.isEmpty()) {
            return true;
        }
        return member.get().getMemberStatus() == Member.MemberStatus.MEMBER_QUIT;
    }

    @Transactional(readOnly = true)
    public Member loginMemberFindByToken() {
        String loginEmail = SecurityContextHolder.getContext().getAuthentication().getName();
        Member member = findVerifiedEmail(loginEmail);
        verifyActiveMember(member);
        return member;
    }

    private void verifyActiveMember(Member member) {
        if (member.getMemberStatus() == Member.MemberStatus.MEMBER_QUIT) {
            throw new BusinessLogicException(ExceptionCode.ACCOUNT_DISABLED);
        }
    }
}

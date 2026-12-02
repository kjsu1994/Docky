package community.auth.userdetails;

import community.admin.sanction.service.AdminSanctionService;
import community.auth.service.MemberAuthCacheService;
import community.auth.utils.CustomAuthorityUtils;
import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;
import community.member.entity.Member;
import community.member.repository.MemberRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.authentication.CredentialsExpiredException;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;
import java.time.LocalDateTime;

import static community.exception.ExceptionCode.*;

@Component
public class MemberDetailsService implements UserDetailsService { // 계정정보, 유저 인증 데이터를 불러옴
    private final MemberRepository memberRepository;
    private final CustomAuthorityUtils authorityUtils;
    private final AdminSanctionService adminSanctionService;

    @Autowired(required = false)
    private MemberAuthCacheService memberAuthCacheService;

    public MemberDetailsService(MemberRepository memberRepository,
                                CustomAuthorityUtils authorityUtils,
                                AdminSanctionService adminSanctionService) {
        this.memberRepository = memberRepository;
        this.authorityUtils = authorityUtils;
        this.adminSanctionService = adminSanctionService;
    }

    @Override
    public UserDetails loadUserByUsername(String username) throws UsernameNotFoundException {
        // 로그인 성공 응답에서 level을 즉시 사용하므로 LAZY 전환 이후에도 안전하게 level을 함께 조회한다.
        Optional<Member> memberByEmail = memberRepository.findWithLevelByEmail(username);
        if (memberByEmail.isEmpty()) {
            memberByEmail = memberRepository.findByEmail(username);
        }
        Member findMember = memberByEmail.orElseThrow(() ->
                new BusinessLogicException(MEMBER_NOT_FOUND));
        if (findMember.getMemberStatus() == Member.MemberStatus.MEMBER_QUIT) {
            throw new DisabledException(ExceptionCode.ACCOUNT_DISABLED.getMessage());
        }
        if (adminSanctionService.isMemberSanctionActive(findMember.getMemberId())) {
            throw new LockedException(ExceptionCode.ACCOUNT_LOCKED.getMessage());
        }
        if (findMember.isPasswordResetRequired()
                && findMember.getTemporaryPasswordExpiresAt() != null
                && findMember.getTemporaryPasswordExpiresAt().isBefore(LocalDateTime.now())) {
            throw new CredentialsExpiredException(ExceptionCode.TEMPORARY_PASSWORD_EXPIRED.getMessage());
        }

        // 일반 로그인에서도 master 메일 계정은 ROLE_MASTER를 항상 보장한다.
        if (authorityUtils.isMasterEmail(findMember.getEmail())) {
            List<String> roles = findMember.getRoles() == null ? new ArrayList<>() : new ArrayList<>(findMember.getRoles());
            boolean changed = false;
            if (!roles.contains("ROLE_USER")) {
                roles.add("ROLE_USER");
                changed = true;
            }
            if (!roles.contains("ROLE_MASTER")) {
                roles.add("ROLE_MASTER");
                changed = true;
            }
            if (changed) {
                findMember.setRoles(roles.stream().distinct().sorted().collect(Collectors.toList()));
                memberRepository.save(findMember);
                if (memberAuthCacheService != null) {
                    memberAuthCacheService.evict(findMember.getEmail());
                }
            }
        }

        return new MemberDetails(findMember);
    }
    
    /*멤버 정보를 세팅해주는 부분*/
    private final class MemberDetails extends Member implements UserDetails {

        MemberDetails(Member member) {
            setMemberId(member.getMemberId());
            setEmail(member.getEmail());
            setPassword(member.getPassword());
            setRoles(member.getRoles());
            setName(member.getName());
            setLevel(member.getLevel());
            setPoint(member.getPoint());
            setAuthProvider(member.getAuthProvider());
            setMemberStatus(member.getMemberStatus());
            setPasswordResetRequired(member.isPasswordResetRequired());
            setTemporaryPasswordExpiresAt(member.getTemporaryPasswordExpiresAt());
            setCredentialsInvalidatedAt(member.getCredentialsInvalidatedAt());
        }

        @Override
        public Collection<? extends GrantedAuthority> getAuthorities() {
            return authorityUtils.createAuthorities(this.getRoles());
        }

        @Override
        public String getUsername() {
            return getEmail();
        }

        @Override
        public boolean isAccountNonExpired() {
            return true;
        }

        @Override
        public boolean isAccountNonLocked() {
            return true;
        }

        @Override
        public boolean isCredentialsNonExpired() {
            return true;
        }

        @Override
        public boolean isEnabled() {
            return true;
        }
    }
}

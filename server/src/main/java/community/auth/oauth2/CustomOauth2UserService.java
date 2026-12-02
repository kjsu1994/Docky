package community.auth.oauth2;

import community.auth.dto.OauthAttributes;
import community.auth.service.MemberAuthCacheService;
import community.auth.utils.CustomAuthorityUtils;
import community.member.entity.Level;
import community.member.entity.Member;
import community.member.repository.MemberRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.client.userinfo.DefaultOAuth2UserService;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserRequest;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserService;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.user.DefaultOAuth2User;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@RequiredArgsConstructor
@Service
public class CustomOauth2UserService implements OAuth2UserService<OAuth2UserRequest, OAuth2User> {
    private final MemberRepository memberRepository;
    private final CustomAuthorityUtils authorityUtils;

    @Autowired(required = false)
    private MemberAuthCacheService memberAuthCacheService;

    public PasswordEncoder getPasswordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Override
    @Transactional
    public OAuth2User loadUser(OAuth2UserRequest request) throws OAuth2AuthenticationException {
        OAuth2UserService<OAuth2UserRequest, OAuth2User> delegate = new DefaultOAuth2UserService();
        OAuth2User oAuth2User = delegate.loadUser(request);

        String registrationId = request.getClientRegistration().getRegistrationId();
        String usernameAttributeName = request.getClientRegistration().getProviderDetails().getUserInfoEndpoint().getUserNameAttributeName();
        OauthAttributes attributes = OauthAttributes.of(registrationId, usernameAttributeName, oAuth2User.getAttributes());
        if (!StringUtils.hasText(attributes.getEmail())) {
            throw new OAuth2AuthenticationException("oauth2_email_missing");
        }

        Optional<Member> repository = memberRepository.findByEmail(attributes.getEmail());
        Member member;

        if (repository.isEmpty()) {
            member = saveMember(attributes);
        } else {
            member = repository.get();
            ensureOAuthLinked(member, attributes);
            syncRoles(member);
        }

        Set<SimpleGrantedAuthority> authorities = member.getRoles().stream()
                .map(this::normalizeRole)
                .map(SimpleGrantedAuthority::new)
                .collect(Collectors.toSet());

        return new DefaultOAuth2User(authorities, attributes.getAttributes(), attributes.getNameAttributeKey());
    }

    @Transactional
    Member saveMember(OauthAttributes attributes) {
        Member member = new Member();
        member.setEmail(attributes.getEmail());
        member.setAuthProvider(resolveProvider(attributes));
        member.setName(resolveName(attributes));
        member.setPhone(attributes.getPhone());
        member.setProfileUrl(attributes.getProfileUrl());
        member.setPassword(getPasswordEncoder().encode(UUID.randomUUID().toString()));
        member.setRoles(new ArrayList<>(authorityUtils.createRoles(attributes.getEmail())));
        member.setPoint(10000);

        Member savedMember = memberRepository.save(member);
        savedMember.setPoint(10000);

        Level level = new Level();
        level.setMember(savedMember);
        level.setUserName(savedMember.getName());
        savedMember.setLevel(level);

        return savedMember;
    }

    private void syncRoles(Member member) {
        List<String> currentRoles = member.getRoles();
        if (currentRoles != null && currentRoles.contains("BAN")) {
            return;
        }
        boolean changed = false;

        // 운영 중 부여된 관리자 권한은 유지하고 기본 사용자 권한만 보정한다.
        if (currentRoles == null || currentRoles.isEmpty()) {
            currentRoles = authorityUtils.createRoles(member.getEmail());
            changed = true;
        } else if (!currentRoles.contains("ROLE_USER")) {
            currentRoles.add("ROLE_USER");
            changed = true;
        }

        // master 메일은 로그인 때 ROLE_MASTER를 보장한다.
        if (authorityUtils.isMasterEmail(member.getEmail()) && !currentRoles.contains("ROLE_MASTER")) {
            currentRoles.add("ROLE_MASTER");
            changed = true;
        }

        if (changed) {
            member.setRoles(currentRoles.stream().distinct().sorted().collect(Collectors.toList()));
            memberRepository.save(member);
            if (memberAuthCacheService != null) {
                memberAuthCacheService.evict(member.getEmail());
            }
        }
    }

    private void ensureOAuthLinked(Member member, OauthAttributes attributes) {
        boolean changed = false;
        Member.AuthProvider provider = resolveProvider(attributes);
        if (member.getAuthProvider() != provider) {
            member.setAuthProvider(provider);
            changed = true;
        }
        if (!StringUtils.hasText(member.getProfileUrl()) && StringUtils.hasText(attributes.getProfileUrl())) {
            member.setProfileUrl(attributes.getProfileUrl());
            changed = true;
        }
        if (shouldFillName(member.getName(), member.getEmail()) && StringUtils.hasText(attributes.getName())) {
            member.setName(attributes.getName());
            if (member.getLevel() != null) {
                member.getLevel().setUserName(attributes.getName());
            }
            changed = true;
        }
        if (!StringUtils.hasText(member.getPhone()) && StringUtils.hasText(attributes.getPhone())) {
            member.setPhone(attributes.getPhone());
            changed = true;
        }
        if (changed) {
            memberRepository.save(member);
        }
    }

    private Member.AuthProvider resolveProvider(OauthAttributes attributes) {
        return attributes.getAuthProvider() == null ? Member.AuthProvider.GOOGLE : attributes.getAuthProvider();
    }

    private String resolveName(OauthAttributes attributes) {
        if (StringUtils.hasText(attributes.getName())) {
            return attributes.getName();
        }
        String email = attributes.getEmail();
        if (StringUtils.hasText(email) && email.contains("@")) {
            return email.substring(0, email.indexOf('@'));
        }
        return "oauth-user";
    }

    private boolean shouldFillName(String currentName, String email) {
        if (!StringUtils.hasText(currentName)) {
            return true;
        }
        if ("oauth-user".equals(currentName)) {
            return true;
        }
        return StringUtils.hasText(email)
                && email.contains("@")
                && currentName.equals(email.substring(0, email.indexOf('@')));
    }

    private void ensureGoogleLinked(Member member) {
        // 기존 계정의 최초 OAuth 로그인 시 Google 연동 상태를 보정한다.
        if (member.getAuthProvider() != Member.AuthProvider.GOOGLE) {
            member.setAuthProvider(Member.AuthProvider.GOOGLE);
            memberRepository.save(member);
        }
    }

    private String normalizeRole(String role) {
        return role.startsWith("ROLE_") ? role : "ROLE_" + role;
    }
}

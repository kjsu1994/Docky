package community.auth.dto;

import community.auth.support.OauthProfile;
import community.auth.support.OauthProfileExtractor;
import community.member.entity.Member;
import lombok.Builder;
import lombok.Getter;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Map;
import java.util.UUID;

@Getter
public class OauthAttributes {
    private Map<String, Object> attributes;
    private String nameAttributeKey;
    private String name;
    private String email;
    private String phone;
    private String profileUrl;
    private String providerUserId;
    private Member.AuthProvider authProvider;

    public PasswordEncoder getPasswordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Builder
    public OauthAttributes(Map<String, Object> attributes,
                           String nameAttributeKey,
                           String name,
                           String email,
                           String phone,
                           String profileUrl,
                           String providerUserId,
                           Member.AuthProvider authProvider) {
        this.attributes = attributes;
        this.nameAttributeKey = nameAttributeKey;
        this.name = name;
        this.email = email;
        this.phone = phone;
        this.profileUrl = profileUrl;
        this.providerUserId = providerUserId;
        this.authProvider = authProvider;
    }

    public static OauthAttributes of(String registrationId, String userNameAttributeName, Map<String, Object> attributes) {
        OauthProfile profile = OauthProfileExtractor.from(registrationId, attributes);
        return OauthAttributes.builder()
                .name(profile.resolveDisplayName())
                .email(profile.getEmail())
                .phone(profile.getPhone())
                .profileUrl(profile.getProfileUrl())
                .providerUserId(profile.getProviderUserId())
                .attributes(attributes)
                .nameAttributeKey(resolveNameAttributeKey(registrationId, userNameAttributeName))
                .authProvider(profile.getAuthProvider())
                .build();
    }

    private static String resolveNameAttributeKey(String registrationId, String userNameAttributeName) {
        if (userNameAttributeName == null || userNameAttributeName.isBlank()) {
            return "naver".equalsIgnoreCase(registrationId) ? "response" : "sub";
        }
        return userNameAttributeName;
    }

    public Member toEntity() {
        Member member = new Member();
        member.setEmail(email);
        member.setName(name);
        member.setPhone(phone);
        member.setProfileUrl(profileUrl);
        member.setAuthProvider(authProvider);
        member.setPassword(getPasswordEncoder().encode(UUID.randomUUID().toString()));
        return member;
    }
}

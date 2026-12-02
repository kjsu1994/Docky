package community.auth.support;

import community.member.entity.Member;
import org.springframework.util.StringUtils;

public final class OauthProfile {
    private final Member.AuthProvider authProvider;
    private final String providerUserId;
    private final String email;
    private final String name;
    private final String phone;
    private final String profileUrl;

    public OauthProfile(Member.AuthProvider authProvider,
                        String providerUserId,
                        String email,
                        String name,
                        String phone,
                        String profileUrl) {
        this.authProvider = authProvider;
        this.providerUserId = providerUserId;
        this.email = email;
        this.name = name;
        this.phone = phone;
        this.profileUrl = profileUrl;
    }

    public Member.AuthProvider getAuthProvider() {
        return authProvider;
    }

    public String getProviderUserId() {
        return providerUserId;
    }

    public String getEmail() {
        return email;
    }

    public String getName() {
        return name;
    }

    public String getPhone() {
        return phone;
    }

    public String getProfileUrl() {
        return profileUrl;
    }

    public String resolveDisplayName() {
        if (StringUtils.hasText(name)) {
            return name.trim();
        }
        if (StringUtils.hasText(email) && email.contains("@")) {
            return email.substring(0, email.indexOf('@'));
        }
        return "oauth-user";
    }
}

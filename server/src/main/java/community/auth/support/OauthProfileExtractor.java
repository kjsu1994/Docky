package community.auth.support;

import community.member.entity.Member;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.util.StringUtils;

import java.util.Collections;
import java.util.Map;

public final class OauthProfileExtractor {
    private static final String OAUTH_EMAIL_DOMAIN = "oauth.ctfmon.local";

    private OauthProfileExtractor() {
    }

    public static OauthProfile from(Authentication authentication, OAuth2User oauth2User) {
        String registrationId = null;
        if (authentication instanceof OAuth2AuthenticationToken) {
            registrationId = ((OAuth2AuthenticationToken) authentication).getAuthorizedClientRegistrationId();
        }
        return from(registrationId, oauth2User.getAttributes());
    }

    public static OauthProfile from(String registrationId, Map<String, Object> attributes) {
        if ("naver".equalsIgnoreCase(registrationId)) {
            return fromNaver(attributes);
        }
        return fromGoogle(attributes);
    }

    private static OauthProfile fromGoogle(Map<String, Object> attributes) {
        String providerUserId = firstText(attributes.get("sub"), attributes.get("id"));
        String email = firstText(attributes.get("email"));
        return new OauthProfile(
                Member.AuthProvider.GOOGLE,
                providerUserId,
                fallbackEmail("google", email, providerUserId),
                firstText(attributes.get("name"), attributes.get("given_name")),
                null,
                firstText(attributes.get("picture"))
        );
    }

    private static OauthProfile fromNaver(Map<String, Object> attributes) {
        Map<String, Object> response = nestedResponse(attributes);
        String providerUserId = firstText(response.get("id"), attributes.get("id"));
        String email = firstText(response.get("email"));
        return new OauthProfile(
                Member.AuthProvider.NAVER,
                providerUserId,
                fallbackEmail("naver", email, providerUserId),
                firstText(response.get("name"), response.get("nickname")),
                normalizeKoreanMobile(firstText(response.get("mobile"), response.get("mobile_e164"))),
                firstText(response.get("profile_image"))
        );
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> nestedResponse(Map<String, Object> attributes) {
        Object response = attributes.get("response");
        return response instanceof Map ? (Map<String, Object>) response : Collections.emptyMap();
    }

    private static String fallbackEmail(String provider, String email, String providerUserId) {
        if (StringUtils.hasText(email)) {
            return email.trim();
        }
        if (!StringUtils.hasText(providerUserId)) {
            return null;
        }
        String safeId = providerUserId.trim().replaceAll("[^A-Za-z0-9._-]", "-");
        return provider.toLowerCase() + "-" + safeId + "@" + OAUTH_EMAIL_DOMAIN;
    }

    private static String normalizeKoreanMobile(String rawPhone) {
        if (!StringUtils.hasText(rawPhone)) {
            return null;
        }
        String text = rawPhone.trim();
        String digits = text.replaceAll("\\D", "");
        if (digits.startsWith("82") && digits.length() >= 11) {
            digits = "0" + digits.substring(2);
        }
        if (digits.startsWith("010") && digits.length() == 11) {
            return digits.substring(0, 3) + "-" + digits.substring(3, 7) + "-" + digits.substring(7);
        }
        if (digits.startsWith("010") && digits.length() == 10) {
            return digits.substring(0, 3) + "-" + digits.substring(3, 6) + "-" + digits.substring(6);
        }
        return text;
    }

    private static String firstText(Object... values) {
        for (Object value : values) {
            if (value == null) {
                continue;
            }
            String text = String.valueOf(value).trim();
            if (StringUtils.hasText(text)) {
                return text;
            }
        }
        return null;
    }
}

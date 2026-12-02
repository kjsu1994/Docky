package community.auth.support;

import community.member.entity.Member;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class OauthProfileExtractorTest {

    @Test
    void naverProfileUsesConsentValuesWhenPresent() {
        Map<String, Object> response = new HashMap<>();
        response.put("id", "naver-id");
        response.put("email", "naver-user@test.com");
        response.put("name", "naver-user");
        response.put("mobile", "01012345678");
        response.put("profile_image", "https://ssl.pstatic.net/profile.jpg");

        OauthProfile profile = OauthProfileExtractor.from("naver", Map.of("response", response));

        assertThat(profile.getAuthProvider()).isEqualTo(Member.AuthProvider.NAVER);
        assertThat(profile.getEmail()).isEqualTo("naver-user@test.com");
        assertThat(profile.resolveDisplayName()).isEqualTo("naver-user");
        assertThat(profile.getPhone()).isEqualTo("010-1234-5678");
        assertThat(profile.getProfileUrl()).isEqualTo("https://ssl.pstatic.net/profile.jpg");
    }

    @Test
    void naverProfileFallsBackToProviderIdEmailAndNormalizesE164Phone() {
        Map<String, Object> response = new HashMap<>();
        response.put("id", "naver id 123");
        response.put("nickname", "fallback-name");
        response.put("mobile_e164", "+821012345678");

        OauthProfile profile = OauthProfileExtractor.from("naver", Map.of("response", response));

        assertThat(profile.getEmail()).isEqualTo("naver-naver-id-123@oauth.ctfmon.local");
        assertThat(profile.resolveDisplayName()).isEqualTo("fallback-name");
        assertThat(profile.getPhone()).isEqualTo("010-1234-5678");
    }
}

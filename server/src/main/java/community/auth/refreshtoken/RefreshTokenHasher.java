package community.auth.refreshtoken;

import community.common.support.HashUtils;
import org.springframework.util.StringUtils;

public final class RefreshTokenHasher {
    private RefreshTokenHasher() {
    }

    public static String hash(String refreshToken) {
        if (!StringUtils.hasText(refreshToken)) {
            throw new IllegalArgumentException("refreshToken must not be blank");
        }
        return HashUtils.sha256Hex(refreshToken);
    }
}

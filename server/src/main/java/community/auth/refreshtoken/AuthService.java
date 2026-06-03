package community.auth.refreshtoken;

import community.auth.jwt.JwtTokenizer;
import community.auth.oauth2.Oauth2MemberSuccessHandler;
import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;
import community.member.entity.Member;
import community.member.repository.MemberRepository;
import io.jsonwebtoken.JwtException;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.json.BasicJsonParser;
import org.springframework.boot.json.JsonParser;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class AuthService {
    private static final int MAX_REFRESH_TOKEN_LENGTH = 4096;

    private final JwtTokenizer jwtTokenizer;
    private final RefreshTokenRepository refreshTokenRepository;
    private final MemberRepository memberRepository;
    private final Oauth2MemberSuccessHandler oauth2MemberSuccessHandler;

    public Map<String, String> refresh(String refreshToken) {
        if (!StringUtils.hasText(refreshToken)) {
            throw new BusinessLogicException(ExceptionCode.REFRESH_TOKEN_NOT_FOUND);
        }
        if (refreshToken.length() > MAX_REFRESH_TOKEN_LENGTH) {
            throw new BusinessLogicException(ExceptionCode.NOT_VALIDATE);
        }

        try {
            if (!jwtTokenizer.validateToken(refreshToken)) {
                throw new BusinessLogicException(ExceptionCode.NOT_VALIDATE);
            }
        } catch (JwtException | IllegalArgumentException e) {
            throw new BusinessLogicException(ExceptionCode.NOT_VALIDATE);
        }

        Map<String, Object> payload = parseRefreshPayload(refreshToken);
        String email = payload.get("sub") instanceof String ? (String) payload.get("sub") : null;
        Object expValue = payload.get("exp");
        if (!StringUtils.hasText(email) || !(expValue instanceof Number)) {
            throw new BusinessLogicException(ExceptionCode.NOT_VALIDATE);
        }

        RefreshToken storedRefreshToken = findStoredRefreshToken(refreshToken);
        Member member = memberRepository.findByEmail(email)
                .orElseThrow(() -> new BusinessLogicException(ExceptionCode.MEMBER_NOT_FOUND));
        if (member.getMemberStatus() == Member.MemberStatus.MEMBER_QUIT) {
            throw new BusinessLogicException(ExceptionCode.ACCOUNT_DISABLED);
        }

        String accessToken = oauth2MemberSuccessHandler.delegateAccessToken(member);
        Map<String, String> response = new HashMap<>();

        long now = System.currentTimeMillis();
        long refreshExpireTime = ((Number) expValue).longValue() * 1000;
        long diffDays = (refreshExpireTime - now) / 1000 / (24 * 3600);
        migratePlainRefreshTokenIfNeeded(storedRefreshToken, refreshToken);
        if (diffDays < 1) {
            response.put("Refresh", refreshToken);
            storedRefreshToken.setRefreshToken(RefreshTokenHasher.hash(refreshToken));
            refreshTokenRepository.save(storedRefreshToken);
        }
        response.put("Authorization", "Bearer " + accessToken);
        return response;
    }

    private Map<String, Object> parseRefreshPayload(String refreshToken) {
        String[] tokenParts = refreshToken.split("\\.");
        if (tokenParts.length < 2) {
            throw new BusinessLogicException(ExceptionCode.NOT_VALIDATE);
        }

        try {
            String payloadJwt = tokenParts[1];
            String json = new String(Base64.getUrlDecoder().decode(payloadJwt), StandardCharsets.UTF_8);
            JsonParser jsonParser = new BasicJsonParser();
            return jsonParser.parseMap(json);
        } catch (IllegalArgumentException e) {
            throw new BusinessLogicException(ExceptionCode.NOT_VALIDATE);
        }
    }

    private RefreshToken findStoredRefreshToken(String refreshToken) {
        String hashedRefreshToken = RefreshTokenHasher.hash(refreshToken);
        return refreshTokenRepository.findByRefreshToken(hashedRefreshToken)
                .or(() -> refreshTokenRepository.findByRefreshToken(refreshToken))
                .orElseThrow(() -> new BusinessLogicException(ExceptionCode.REFRESH_TOKEN_NOT_FOUND));
    }

    private void migratePlainRefreshTokenIfNeeded(RefreshToken storedRefreshToken, String refreshToken) {
        String hashedRefreshToken = RefreshTokenHasher.hash(refreshToken);
        if (!hashedRefreshToken.equals(storedRefreshToken.getRefreshToken())) {
            storedRefreshToken.setRefreshToken(hashedRefreshToken);
            refreshTokenRepository.save(storedRefreshToken);
        }
    }
}

package community.auth.refreshtoken;

import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.util.StringUtils;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.util.Map;

@RestController
@RequestMapping("/auth")
@RequiredArgsConstructor
public class AuthController {
    private final AuthService authService;
    private final RefreshTokenRepository refreshTokenRepository;

    @RequestMapping(value = "/reissue", method = {RequestMethod.GET, RequestMethod.POST})
    public ResponseEntity<Map<String, String>> reIssueAccessToken(HttpServletRequest request, HttpServletResponse response) {
        String refreshToken = resolveRefreshToken(request);
        Map<String, String> tokens = authService.refresh(refreshToken);
        response.setHeader("Authorization", tokens.get("Authorization"));
        if(tokens.get("Refresh") != null) {
            response.setHeader("Refresh", tokens.get("Refresh"));
        }
        return ResponseEntity.ok(null);
    }

    @DeleteMapping("deleteRefreshToken")
    public ResponseEntity deleteRefreshToken(HttpServletRequest request){
        String requestedRefreshToken = resolveRefreshToken(request);
        RefreshToken refreshToken = refreshTokenRepository.findByRefreshToken(requestedRefreshToken)
                .orElseThrow(() -> new BusinessLogicException(ExceptionCode.REFRESH_TOKEN_NOT_FOUND));
        refreshTokenRepository.delete(refreshToken);
        return new ResponseEntity<>(HttpStatus.NO_CONTENT);
    }

    private String resolveRefreshToken(HttpServletRequest request) {
        String refreshHeader = stripBearerPrefix(request.getHeader("Refresh"));
        if (StringUtils.hasText(refreshHeader)) {
            return refreshHeader;
        }

        String authorizationHeader = stripBearerPrefix(request.getHeader("Authorization"));
        if (StringUtils.hasText(authorizationHeader)) {
            return authorizationHeader;
        }

        throw new BusinessLogicException(ExceptionCode.REFRESH_TOKEN_NOT_FOUND, "재발급 토큰이 없습니다.");
    }

    private String stripBearerPrefix(String value) {
        if (!StringUtils.hasText(value)) {
            return null;
        }
        return value.replaceFirst("(?i)^Bearer\\s+", "").trim();
    }
}

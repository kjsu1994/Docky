package community.auth.jwt;

import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jws;
import io.jsonwebtoken.JwtParser;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.io.Encoders;
import io.jsonwebtoken.security.Keys;
import lombok.Getter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.Key;
import java.util.Calendar;
import java.util.Date;
import java.util.Map;
@Component
public class JwtTokenizer {     // 헤더로
    @Getter
    @Value("${jwt.secret-key}")
    private String secretKey;

    @Getter
    @Value("${jwt.access-token-expiration-minutes}")
    private int accessTokenExpirationMinutes;

    @Getter
    @Value("${jwt.refresh-token-expiration-minutes}")
    private int refreshTokenExpirationMinutes;

    @Getter
    @Value("${jwt.session-refresh-token-expiration-minutes:${jwt.refresh-token-expiration-minutes:480}}")
    private int sessionRefreshTokenExpirationMinutes;

    @Getter
    @Value("${jwt.remember-refresh-token-expiration-minutes:${jwt.refresh-token-expiration-minutes:20160}}")
    private int rememberRefreshTokenExpirationMinutes;

    // 매 요청마다 Base64 인코딩/디코딩과 HMAC Key·JwtParser 생성을 반복하지 않도록 불변 캐시를 유지한다.
    private volatile String cachedRawSecret;
    private volatile String cachedEncodedSecret;
    private volatile String cachedParserEncodedSecret;
    private volatile Key cachedSigningKey;
    private volatile JwtParser cachedJwtParser;

    public String encodeBase64SecretKey(String secretKey) {
        if (secretKey != null && secretKey.equals(cachedRawSecret) && cachedEncodedSecret != null) {
            return cachedEncodedSecret;
        }
        String encoded = Encoders.BASE64.encode(secretKey.getBytes(StandardCharsets.UTF_8));
        cachedRawSecret = secretKey;
        cachedEncodedSecret = encoded;
        return encoded;
    }

    public String generateAccessToken(Map<String, Object> claims,
                                      String subject,
                                      Date expiration,
                                      String base64EncodedSecretKey){
        Key key=getKeyFromBase64EncodedKey(base64EncodedSecretKey);

        return Jwts.builder()
                .setClaims(claims)
                .setSubject(subject)
                .setIssuedAt(Calendar.getInstance().getTime())
                .setExpiration(expiration)
                .signWith(key)
                .compact();
    }

    public String generateRefreshToken(String subject,
                                       Date expiration,
                                       String base64EncodedSecretKey) {
        return generateRefreshToken(Map.of(), subject, expiration, base64EncodedSecretKey);
    }

    public String generateRefreshToken(Map<String, Object> claims,
                                       String subject,
                                       Date expiration,
                                       String base64EncodedSecretKey) {
        Key key = getKeyFromBase64EncodedKey(base64EncodedSecretKey);

        return Jwts.builder()  //기존에 있는 JWT라는 클래스에서 세팅하는 작업
                .setClaims(claims)
                .setSubject(subject)
                .setIssuedAt(Calendar.getInstance().getTime())
                .setExpiration(expiration)
                .signWith(key)
                .compact();
    }

    public int getRefreshTokenExpirationMinutes(boolean remember) {
        return remember ? rememberRefreshTokenExpirationMinutes : sessionRefreshTokenExpirationMinutes;
    }

    public Jws<Claims> getClaims(String jws, String base64EncodedSecretKey){
        JwtParser parser = getParserForEncodedKey(base64EncodedSecretKey);
        return parser.parseClaimsJws(jws);
    }

    public Date getTokenExpiration(int expirationMinutes){
        Calendar calendar=Calendar.getInstance();
        calendar.add(Calendar.MINUTE, expirationMinutes);
        Date expiration=calendar.getTime();
        return expiration;
    }

    private Key getKeyFromBase64EncodedKey(String base64EncodedSecretKey){
        if (base64EncodedSecretKey != null
                && base64EncodedSecretKey.equals(cachedParserEncodedSecret)
                && cachedSigningKey != null) {
            return cachedSigningKey;
        }
        byte[] decodedKey= Decoders.BASE64.decode(base64EncodedSecretKey);
        Key key= Keys.hmacShaKeyFor(decodedKey);
        if (base64EncodedSecretKey != null && base64EncodedSecretKey.equals(cachedEncodedSecret)) {
            cachedSigningKey = key;
            cachedJwtParser = Jwts.parserBuilder().setSigningKey(key).build();
            cachedParserEncodedSecret = base64EncodedSecretKey;
        }
        return key;
    }

    private JwtParser getParserForEncodedKey(String base64EncodedSecretKey) {
        if (base64EncodedSecretKey != null
                && base64EncodedSecretKey.equals(cachedParserEncodedSecret)
                && cachedJwtParser != null) {
            return cachedJwtParser;
        }
        Key key = getKeyFromBase64EncodedKey(base64EncodedSecretKey);
        JwtParser parser = Jwts.parserBuilder()
                .setSigningKey(key)
                .build();
        if (base64EncodedSecretKey != null) {
            cachedSigningKey = key;
            cachedJwtParser = parser;
            cachedParserEncodedSecret = base64EncodedSecretKey;
        }
        return parser;
    }

    /*토큰 유효성 검증*/
    public boolean validateToken(String token){
        if(getClaims(token,encodeBase64SecretKey(secretKey)) == null){
            throw new BusinessLogicException(ExceptionCode.NOT_LOGIN);
        }
        else return true;
    }

}

package community.auth.jwt;

import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jws;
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

    public String encodeBase64SecretKey(String secretKey) {
        return Encoders.BASE64.encode(secretKey.getBytes(StandardCharsets.UTF_8));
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
        Key key=getKeyFromBase64EncodedKey(base64EncodedSecretKey);

        Jws<Claims> claims=Jwts.parserBuilder()
                .setSigningKey(key)
                .build()
                .parseClaimsJws(jws);

        return claims;
    }

    public Date getTokenExpiration(int expirationMinutes){
        Calendar calendar=Calendar.getInstance();
        calendar.add(Calendar.MINUTE, expirationMinutes);
        Date expiration=calendar.getTime();
        return expiration;
    }

    private Key getKeyFromBase64EncodedKey(String base64EncodedSecretKey){
        byte[] decodedKey= Decoders.BASE64.decode(base64EncodedSecretKey);
        Key key= Keys.hmacShaKeyFor(decodedKey);

        return key;
    }

    /*토큰 유효성 검증*/
    public boolean validateToken(String token){
        if(getClaims(token,encodeBase64SecretKey(secretKey)) == null){
            throw new BusinessLogicException(ExceptionCode.NOT_LOGIN);
        }
        else return true;
    }

}

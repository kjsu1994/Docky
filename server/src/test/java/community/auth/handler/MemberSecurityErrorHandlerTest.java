package community.auth.handler;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import community.exception.ExceptionCode;
import io.jsonwebtoken.ExpiredJwtException;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.InsufficientAuthenticationException;

import static org.junit.jupiter.api.Assertions.assertEquals;

class MemberSecurityErrorHandlerTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void authenticationEntryPointUsesKoreanUtf8DefaultMessage() throws Exception {
        MemberAuthenticationEntryPoint entryPoint = new MemberAuthenticationEntryPoint();
        MockHttpServletResponse response = new MockHttpServletResponse();

        entryPoint.commence(
                new MockHttpServletRequest(),
                response,
                new InsufficientAuthenticationException("Full authentication is required to access this resource")
        );

        JsonNode node = objectMapper.readTree(response.getContentAsString());
        assertEquals(ExceptionCode.UNAUTHORIZED.getStatus(), response.getStatus());
        assertEquals("UTF-8", response.getCharacterEncoding());
        assertEquals("application/json;charset=UTF-8", response.getContentType());
        assertEquals(ExceptionCode.UNAUTHORIZED.name(), node.path("code").asText());
        assertEquals("로그인이 필요합니다.", node.path("message").asText());
    }

    @Test
    void authenticationEntryPointMapsInvalidJwtToKoreanAuthenticationFailed() throws Exception {
        MemberAuthenticationEntryPoint entryPoint = new MemberAuthenticationEntryPoint();
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();
        request.setAttribute("exception", new RuntimeException("JWT signature does not match"));

        entryPoint.commence(
                request,
                response,
                new InsufficientAuthenticationException("Full authentication is required to access this resource")
        );

        JsonNode node = objectMapper.readTree(response.getContentAsString());
        assertEquals(ExceptionCode.AUTHENTICATION_FAILED.getStatus(), response.getStatus());
        assertEquals(ExceptionCode.AUTHENTICATION_FAILED.name(), node.path("code").asText());
        assertEquals("인증에 실패했습니다.", node.path("message").asText());
    }

    @Test
    void authenticationEntryPointMapsExpiredJwtToKoreanCredentialsExpired() throws Exception {
        MemberAuthenticationEntryPoint entryPoint = new MemberAuthenticationEntryPoint();
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();
        request.setAttribute("exception", new ExpiredJwtException(null, null, "JWT expired"));

        entryPoint.commence(
                request,
                response,
                new InsufficientAuthenticationException("Full authentication is required to access this resource")
        );

        JsonNode node = objectMapper.readTree(response.getContentAsString());
        assertEquals(ExceptionCode.CREDENTIALS_EXPIRED.getStatus(), response.getStatus());
        assertEquals(ExceptionCode.CREDENTIALS_EXPIRED.name(), node.path("code").asText());
        assertEquals("인증 정보 유효기간이 만료되었습니다.", node.path("message").asText());
    }

    @Test
    void accessDeniedHandlerUsesKoreanUtf8DefaultMessage() throws Exception {
        MemberAccessDeniedHandler handler = new MemberAccessDeniedHandler();
        MockHttpServletResponse response = new MockHttpServletResponse();

        handler.handle(new MockHttpServletRequest(), response, new AccessDeniedException("Access is denied"));

        JsonNode node = objectMapper.readTree(response.getContentAsString());
        assertEquals(ExceptionCode.ACCESS_DENIED.getStatus(), response.getStatus());
        assertEquals("UTF-8", response.getCharacterEncoding());
        assertEquals("application/json;charset=UTF-8", response.getContentType());
        assertEquals(ExceptionCode.ACCESS_DENIED.name(), node.path("code").asText());
        assertEquals("접근 권한이 없습니다.", node.path("message").asText());
    }
}

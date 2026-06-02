package community.auth.utils;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import community.exception.ExceptionCode;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ErrorResponderTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void sendErrorResponse_withHttpStatus_writesExpectedJsonShape() throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();

        ErrorResponder.sendErrorResponse(response, HttpStatus.FORBIDDEN);

        JsonNode node = objectMapper.readTree(response.getContentAsString());
        assertEquals(403, response.getStatus());
        assertEquals("UTF-8", response.getCharacterEncoding());
        assertEquals("application/json;charset=UTF-8", response.getContentType());
        assertEquals(403, node.path("status").asInt());
        assertEquals("FORBIDDEN", node.path("code").asText());
        assertEquals("접근 권한이 없습니다.", node.path("message").asText());
        assertFalse(node.has("valueErrors"));
        assertFalse(node.has("fieldErrors"));
        assertFalse(node.has("violationErrors"));
    }

    @Test
    void sendErrorResponse_withExceptionCode_writesExpectedJsonShape() throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();

        ErrorResponder.sendErrorResponse(response, ExceptionCode.UNAUTHORIZED);

        JsonNode node = objectMapper.readTree(response.getContentAsString());
        assertEquals(ExceptionCode.UNAUTHORIZED.getStatus(), response.getStatus());
        assertEquals(ExceptionCode.UNAUTHORIZED.getStatus(), node.path("status").asInt());
        assertEquals(ExceptionCode.UNAUTHORIZED.name(), node.path("code").asText());
        assertEquals("로그인이 필요합니다.", node.path("message").asText());
        assertFalse(node.has("fieldErrors"));
        assertFalse(node.has("violationErrors"));
    }

    @Test
    void sendErrorResponse_withEnglishCustomMessage_fallsBackToKoreanExceptionMessage() throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();

        ErrorResponder.sendErrorResponse(response, ExceptionCode.ACCESS_DENIED, "custom deny message");

        JsonNode node = objectMapper.readTree(response.getContentAsString());
        assertEquals(ExceptionCode.ACCESS_DENIED.getStatus(), response.getStatus());
        assertEquals(ExceptionCode.ACCESS_DENIED.getStatus(), node.path("status").asInt());
        assertEquals(ExceptionCode.ACCESS_DENIED.name(), node.path("code").asText());
        assertEquals("접근 권한이 없습니다.", node.path("message").asText());
    }

    @Test
    void sendErrorResponse_withKoreanCustomMessage_preservesUserFacingMessage() throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();

        ErrorResponder.sendErrorResponse(response, ExceptionCode.ACCESS_DENIED, "관리자 권한이 필요합니다.");

        JsonNode node = objectMapper.readTree(response.getContentAsString());
        assertEquals(ExceptionCode.ACCESS_DENIED.getStatus(), response.getStatus());
        assertEquals(ExceptionCode.ACCESS_DENIED.name(), node.path("code").asText());
        assertEquals("관리자 권한이 필요합니다.", node.path("message").asText());
    }

    @Test
    void sendErrorResponse_withTechnicalCustomMessage_fallsBackToKoreanExceptionMessage() throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();

        ErrorResponder.sendErrorResponse(response, ExceptionCode.INTERNAL_SERVER_ERROR, "root_cause: java.lang.NullPointerException");

        JsonNode node = objectMapper.readTree(response.getContentAsString());
        assertEquals(ExceptionCode.INTERNAL_SERVER_ERROR.getStatus(), response.getStatus());
        assertEquals(ExceptionCode.INTERNAL_SERVER_ERROR.name(), node.path("code").asText());
        assertEquals("서버 내부 오류가 발생했습니다.", node.path("message").asText());
    }

    @Test
    void sendErrorResponse_withDirectHttpStatus_usesKoreanFallbackForCommonStatuses() throws Exception {
        MockHttpServletResponse conflictResponse = new MockHttpServletResponse();
        MockHttpServletResponse rateLimitResponse = new MockHttpServletResponse();

        ErrorResponder.sendErrorResponse(conflictResponse, HttpStatus.CONFLICT);
        ErrorResponder.sendErrorResponse(rateLimitResponse, HttpStatus.TOO_MANY_REQUESTS);

        JsonNode conflictNode = objectMapper.readTree(conflictResponse.getContentAsString());
        JsonNode rateLimitNode = objectMapper.readTree(rateLimitResponse.getContentAsString());
        assertEquals(409, conflictResponse.getStatus());
        assertEquals("CONFLICT", conflictNode.path("code").asText());
        assertEquals("요청이 현재 상태와 충돌했습니다.", conflictNode.path("message").asText());
        assertEquals(429, rateLimitResponse.getStatus());
        assertEquals("TOO_MANY_REQUESTS", rateLimitNode.path("code").asText());
        assertEquals("요청이 너무 많습니다. 잠시 후 다시 시도해주세요.", rateLimitNode.path("message").asText());
    }

    @Test
    void sendAccountLockedResponse_writesExpectedPayload() throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();
        ErrorResponder.sendAccountLockedResponse(response, null);

        JsonNode node = objectMapper.readTree(response.getContentAsString());
        assertEquals(ExceptionCode.ACCOUNT_LOCKED.getStatus(), response.getStatus());
        assertEquals(ExceptionCode.ACCOUNT_LOCKED.getStatus(), node.path("status").asInt());
        assertEquals(ExceptionCode.ACCOUNT_LOCKED.name(), node.path("code").asText());
        assertEquals("계정이 잠금 상태입니다.", node.path("message").asText());
        if (node.has("sanction_info")) {
            assertTrue(node.path("sanction_info").isNull());
        }
    }
}

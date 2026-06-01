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
    void sendErrorResponse_withCustomMessage_writesExpectedJsonShape() throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();

        ErrorResponder.sendErrorResponse(response, ExceptionCode.ACCESS_DENIED, "custom deny message");

        JsonNode node = objectMapper.readTree(response.getContentAsString());
        assertEquals(ExceptionCode.ACCESS_DENIED.getStatus(), response.getStatus());
        assertEquals(ExceptionCode.ACCESS_DENIED.getStatus(), node.path("status").asInt());
        assertEquals(ExceptionCode.ACCESS_DENIED.name(), node.path("code").asText());
        assertEquals("custom deny message", node.path("message").asText());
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

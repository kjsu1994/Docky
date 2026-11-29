package community.auth.utils;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import community.admin.sanction.dto.AdminSanctionDto;
import community.exception.ErrorResponse;
import community.exception.ExceptionCode;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;

import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

public class ErrorResponder {
    // 오류 응답 직렬화에 매번 Gson 인스턴스를 만들지 않고 공유 Jackson ObjectMapper를 재사용한다.
    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper()
            .registerModule(new JavaTimeModule())
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
            .setPropertyNamingStrategy(PropertyNamingStrategies.SNAKE_CASE);

    public static void sendErrorResponse(HttpServletResponse response, HttpStatus httpStatus) throws IOException {
        ErrorResponse errorResponse = ErrorResponse.of(httpStatus, koreanReasonPhrase(httpStatus));
        prepareJsonResponse(response, httpStatus.value());
        response.getWriter().write(OBJECT_MAPPER.writeValueAsString(errorResponse));
    }

    public static void sendErrorResponse(HttpServletResponse response, ExceptionCode exceptionCode) throws IOException {
        ErrorResponse errorResponse = ErrorResponse.of(exceptionCode);
        prepareJsonResponse(response, exceptionCode.getStatus());
        response.getWriter().write(OBJECT_MAPPER.writeValueAsString(errorResponse));
    }

    public static void sendErrorResponse(HttpServletResponse response, ExceptionCode exceptionCode, String message) throws IOException {
        ErrorResponse errorResponse = ErrorResponse.of(exceptionCode, message);
        prepareJsonResponse(response, exceptionCode.getStatus());
        response.getWriter().write(OBJECT_MAPPER.writeValueAsString(errorResponse));
    }

    public static void sendAccountLockedResponse(HttpServletResponse response, AdminSanctionDto.ActiveInfoResponse sanctionInfo) throws IOException {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("status", ExceptionCode.ACCOUNT_LOCKED.getStatus());
        payload.put("code", ExceptionCode.ACCOUNT_LOCKED.name());
        payload.put("message", ExceptionCode.ACCOUNT_LOCKED.getMessage());
        payload.put("sanction_info", sanctionInfo);

        prepareJsonResponse(response, ExceptionCode.ACCOUNT_LOCKED.getStatus());
        response.getWriter().write(OBJECT_MAPPER.writeValueAsString(payload));
    }

    private static void prepareJsonResponse(HttpServletResponse response, int status) {
        response.setContentType(MediaType.APPLICATION_JSON_VALUE + ";charset=" + StandardCharsets.UTF_8.name());
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setStatus(status);
    }

    private static String koreanReasonPhrase(HttpStatus httpStatus) {
        if (httpStatus == HttpStatus.UNAUTHORIZED) {
            return ExceptionCode.UNAUTHORIZED.getMessage();
        }
        if (httpStatus == HttpStatus.FORBIDDEN) {
            return ExceptionCode.ACCESS_DENIED.getMessage();
        }
        if (httpStatus == HttpStatus.NOT_FOUND) {
            return "요청한 리소스를 찾을 수 없습니다.";
        }
        if (httpStatus == HttpStatus.BAD_REQUEST) {
            return ExceptionCode.INVALID_INPUT_VALUE.getMessage();
        }
        if (httpStatus == HttpStatus.CONFLICT) {
            return "요청이 현재 상태와 충돌했습니다.";
        }
        if (httpStatus == HttpStatus.PAYLOAD_TOO_LARGE) {
            return "요청한 파일 또는 데이터가 허용 크기를 초과했습니다.";
        }
        if (httpStatus == HttpStatus.TOO_MANY_REQUESTS) {
            return "요청이 너무 많습니다. 잠시 후 다시 시도해주세요.";
        }
        if (httpStatus == HttpStatus.METHOD_NOT_ALLOWED) {
            return ExceptionCode.METHOD_NOT_ALLOWED.getMessage();
        }
        if (httpStatus == HttpStatus.UNSUPPORTED_MEDIA_TYPE) {
            return ExceptionCode.UNSUPPORTED_MEDIA_TYPE.getMessage();
        }
        if (httpStatus == HttpStatus.NOT_ACCEPTABLE) {
            return ExceptionCode.NOT_ACCEPTABLE.getMessage();
        }
        if (httpStatus.is5xxServerError()) {
            return ExceptionCode.INTERNAL_SERVER_ERROR.getMessage();
        }
        if (httpStatus.is4xxClientError()) {
            return ExceptionCode.INVALID_INPUT_VALUE.getMessage();
        }
        return "요청을 처리했습니다.";
    }
}

package community.auth.utils;

import com.google.gson.Gson;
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
    public static void sendErrorResponse(HttpServletResponse response, HttpStatus httpStatus) throws IOException {
        Gson gson = new Gson();
        ErrorResponse errorResponse = ErrorResponse.of(httpStatus, koreanReasonPhrase(httpStatus));
        prepareJsonResponse(response, httpStatus.value());
        response.getWriter().write(gson.toJson(errorResponse, ErrorResponse.class));
    }

    public static void sendErrorResponse(HttpServletResponse response, ExceptionCode exceptionCode) throws IOException {
        Gson gson = new Gson();
        ErrorResponse errorResponse = ErrorResponse.of(exceptionCode);
        prepareJsonResponse(response, exceptionCode.getStatus());
        response.getWriter().write(gson.toJson(errorResponse, ErrorResponse.class));
    }

    public static void sendErrorResponse(HttpServletResponse response, ExceptionCode exceptionCode, String message) throws IOException {
        Gson gson = new Gson();
        ErrorResponse errorResponse = ErrorResponse.of(exceptionCode, message);
        prepareJsonResponse(response, exceptionCode.getStatus());
        response.getWriter().write(gson.toJson(errorResponse, ErrorResponse.class));
    }

    public static void sendAccountLockedResponse(HttpServletResponse response, AdminSanctionDto.ActiveInfoResponse sanctionInfo) throws IOException {
        Gson gson = new Gson();
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("status", ExceptionCode.ACCOUNT_LOCKED.getStatus());
        payload.put("code", ExceptionCode.ACCOUNT_LOCKED.name());
        payload.put("message", ExceptionCode.ACCOUNT_LOCKED.getMessage());
        payload.put("sanction_info", sanctionInfo);

        prepareJsonResponse(response, ExceptionCode.ACCOUNT_LOCKED.getStatus());
        response.getWriter().write(gson.toJson(payload));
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
        if (httpStatus.is5xxServerError()) {
            return ExceptionCode.INTERNAL_SERVER_ERROR.getMessage();
        }
        return httpStatus.getReasonPhrase();
    }
}

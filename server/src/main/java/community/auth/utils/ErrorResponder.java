package community.auth.utils;

import com.google.gson.Gson;
import community.admin.sanction.dto.AdminSanctionDto;
import community.exception.ErrorResponse;
import community.exception.ExceptionCode;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;

import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;

public class ErrorResponder {
    public static void sendErrorResponse(HttpServletResponse response, HttpStatus httpStatus) throws IOException {
        Gson gson = new Gson();
        ErrorResponse errorResponse = ErrorResponse.of(httpStatus, httpStatus.getReasonPhrase());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setStatus(httpStatus.value());
        response.getWriter().write(gson.toJson(errorResponse, ErrorResponse.class));
    }

    public static void sendErrorResponse(HttpServletResponse response, ExceptionCode exceptionCode) throws IOException {
        Gson gson = new Gson();
        ErrorResponse errorResponse = ErrorResponse.of(exceptionCode);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setStatus(exceptionCode.getStatus());
        response.getWriter().write(gson.toJson(errorResponse, ErrorResponse.class));
    }

    public static void sendErrorResponse(HttpServletResponse response, ExceptionCode exceptionCode, String message) throws IOException {
        Gson gson = new Gson();
        ErrorResponse errorResponse = ErrorResponse.of(exceptionCode, message);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setStatus(exceptionCode.getStatus());
        response.getWriter().write(gson.toJson(errorResponse, ErrorResponse.class));
    }

    public static void sendAccountLockedResponse(HttpServletResponse response, AdminSanctionDto.ActiveInfoResponse sanctionInfo) throws IOException {
        Gson gson = new Gson();
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("status", ExceptionCode.ACCOUNT_LOCKED.getStatus());
        payload.put("code", ExceptionCode.ACCOUNT_LOCKED.name());
        payload.put("message", ExceptionCode.ACCOUNT_LOCKED.getMessage());
        payload.put("sanction_info", sanctionInfo);

        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setStatus(ExceptionCode.ACCOUNT_LOCKED.getStatus());
        response.getWriter().write(gson.toJson(payload));
    }
}

package community.config;

import community.board.service.S3Service;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import javax.servlet.FilterChain;
import javax.servlet.ServletException;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class UploadRequestSizeFilter extends OncePerRequestFilter {
    private static final long MIB = 1024L * 1024L;
    private static final long SMALL_MULTIPART_OVERHEAD_BYTES = 1L * MIB;
    private static final long BOARD_MULTIPART_OVERHEAD_BYTES = 2L * MIB;
    private static final long INLINE_IMAGE_REQUEST_MAX_BYTES = S3Service.INLINE_IMAGE_MAX_SIZE + SMALL_MULTIPART_OVERHEAD_BYTES;
    private static final long CHAT_FILE_REQUEST_MAX_BYTES = S3Service.CHAT_FILE_MAX_SIZE + SMALL_MULTIPART_OVERHEAD_BYTES;
    private static final long BOARD_ATTACHMENT_REQUEST_MAX_BYTES =
            S3Service.BOARD_ATTACHMENT_MAX_FILES * S3Service.BOARD_ATTACHMENT_MAX_SIZE + BOARD_MULTIPART_OVERHEAD_BYTES;
    private static final long SMALL_JSON_REQUEST_MAX_BYTES = 16L * 1024L;
    private static final long MEDIUM_JSON_REQUEST_MAX_BYTES = 64L * 1024L;
    private static final long OPTIMIZER_JSON_REQUEST_MAX_BYTES = 16L * 1024L;
    private static final long AI_CHAT_JSON_REQUEST_MAX_BYTES = 32L * MIB;

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return request.getContentLengthLong() < 0 || resolveLimit(request) == Long.MAX_VALUE;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        long limit = resolveLimit(request);
        if (request.getContentLengthLong() > limit) {
            response.setStatus(HttpServletResponse.SC_REQUEST_ENTITY_TOO_LARGE);
            response.setCharacterEncoding(StandardCharsets.UTF_8.name());
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.getWriter().write("{\"message\":\"" + errorMessage(request) + "\"}");
            return;
        }

        filterChain.doFilter(request, response);
    }

    private boolean isMultipartWrite(HttpServletRequest request) {
        String method = request.getMethod();
        if (!"POST".equalsIgnoreCase(method) && !"PATCH".equalsIgnoreCase(method) && !"PUT".equalsIgnoreCase(method)) {
            return false;
        }
        String contentType = request.getContentType();
        return contentType != null && contentType.toLowerCase().startsWith("multipart/");
    }

    private long resolveLimit(HttpServletRequest request) {
        String method = request.getMethod();
        String path = normalizedPath(request);

        if (isMultipartWrite(request) && "POST".equalsIgnoreCase(method) && ("/image/upload".equals(path)
                || "/members/uploadProfile".equals(path)
                || "/admin/banners/image".equals(path))) {
            return INLINE_IMAGE_REQUEST_MAX_BYTES;
        }
        if (isMultipartWrite(request) && "POST".equalsIgnoreCase(method) && path.matches("/chat/room/\\d+/file")) {
            return CHAT_FILE_REQUEST_MAX_BYTES;
        }
        if (isMultipartWrite(request) && "POST".equalsIgnoreCase(method) && "/boards".equals(path)) {
            return BOARD_ATTACHMENT_REQUEST_MAX_BYTES;
        }
        if (isMultipartWrite(request) && "PATCH".equalsIgnoreCase(method) && path.matches("/boards/\\d+")) {
            return BOARD_ATTACHMENT_REQUEST_MAX_BYTES;
        }
        if (isJsonWrite(request)) {
            return resolveJsonLimit(method, path);
        }
        return Long.MAX_VALUE;
    }

    private boolean isJsonWrite(HttpServletRequest request) {
        String method = request.getMethod();
        if (!"POST".equalsIgnoreCase(method) && !"PATCH".equalsIgnoreCase(method) && !"PUT".equalsIgnoreCase(method)) {
            return false;
        }
        String contentType = request.getContentType();
        return contentType != null && contentType.toLowerCase().contains("json");
    }

    private long resolveJsonLimit(String method, String path) {
        if ("POST".equalsIgnoreCase(method) && ("/optimizer/optimize".equals(path) || "/api/optimizer/optimize".equals(path))) {
            return OPTIMIZER_JSON_REQUEST_MAX_BYTES;
        }
        if ("POST".equalsIgnoreCase(method) && "/ai/chat".equals(path)) {
            return AI_CHAT_JSON_REQUEST_MAX_BYTES;
        }
        if ("POST".equalsIgnoreCase(method) && ("/banners/events".equals(path)
                || "/members/email-verification/send".equals(path)
                || "/members/email-verification/confirm".equals(path)
                || "/members/account-recovery/find-id".equals(path)
                || "/members/account-recovery/password-reset/send".equals(path)
                || "/members/account-recovery/password-reset/confirm".equals(path)
                || "/members/account-recovery/password-reset/temporary-password".equals(path)
                || "/members/password/change-required".equals(path))) {
            return SMALL_JSON_REQUEST_MAX_BYTES;
        }
        if ("POST".equalsIgnoreCase(method) && ("/members".equals(path)
                || "/reports".equals(path)
                || "/sanctions/release-request".equals(path))) {
            return MEDIUM_JSON_REQUEST_MAX_BYTES;
        }
        return Long.MAX_VALUE;
    }

    private String errorMessage(HttpServletRequest request) {
        return isMultipartWrite(request) ? "upload request is too large" : "request is too large";
    }

    private String normalizedPath(HttpServletRequest request) {
        String uri = request.getRequestURI();
        String contextPath = request.getContextPath();
        if (contextPath != null && !contextPath.isBlank() && uri.startsWith(contextPath)) {
            return uri.substring(contextPath.length());
        }
        return uri;
    }
}

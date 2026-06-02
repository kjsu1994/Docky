package community.admin.notification.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import community.admin.notification.dto.AdminNotificationDto;
import community.admin.notification.entity.AdminNotification;
import community.admin.notification.repository.AdminNotificationRepository;
import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional
public class AdminNotificationService {
    private static final int PAGE_SIZE_MAX = 50;
    private static final int NOTIFICATION_TYPE_MAX_LENGTH = 60;
    private static final int SEVERITY_MAX_LENGTH = 20;
    private static final int TITLE_MAX_LENGTH = 200;
    private static final int LINK_URL_MAX_LENGTH = 300;
    private static final int MESSAGE_MAX_LENGTH = 1_000;
    private static final int PAYLOAD_JSON_MAX_LENGTH = 4_000;
    private static final String DEFAULT_NOTIFICATION_TYPE = "SYSTEM";
    private static final String DEFAULT_SEVERITY = "INFO";
    private static final String DEFAULT_TITLE = "관리자 알림";
    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    private final AdminNotificationRepository adminNotificationRepository;

    public void createNotification(String notificationType,
                                   String severity,
                                   String title,
                                   String message,
                                   String linkUrl,
                                   String payloadJson) {
        AdminNotification notification = new AdminNotification();
        notification.setNotificationType(normalizeRequiredToken(notificationType, NOTIFICATION_TYPE_MAX_LENGTH, DEFAULT_NOTIFICATION_TYPE));
        notification.setSeverity(normalizeRequiredToken(severity, SEVERITY_MAX_LENGTH, DEFAULT_SEVERITY));
        notification.setTitle(normalizeRequiredText(title, TITLE_MAX_LENGTH, DEFAULT_TITLE));
        notification.setMessage(normalizeBoundedNullableText(message, MESSAGE_MAX_LENGTH));
        notification.setLinkUrl(normalizeInternalLink(linkUrl));
        notification.setPayloadJson(normalizePayloadJson(payloadJson));
        notification.setReadYn(false);
        adminNotificationRepository.save(notification);
    }

    @Transactional(readOnly = true)
    public AdminNotificationDto.PageResponse getNotifications(Boolean readYn, int page, int size) {
        int safePage = Math.max(1, page);
        int safeSize = Math.min(Math.max(size, 1), PAGE_SIZE_MAX);
        Pageable pageable = PageRequest.of(safePage - 1, safeSize);
        Page<AdminNotification> result;

        if (readYn == null) {
            result = adminNotificationRepository.findAllByOrderByCreatedAtDescNotificationIdDesc(pageable);
        } else {
            result = adminNotificationRepository.findByReadYnOrderByCreatedAtDescNotificationIdDesc(readYn, pageable);
        }

        List<AdminNotificationDto.Response> items = result.getContent().stream()
                .map(this::toResponse)
                .collect(Collectors.toList());

        return new AdminNotificationDto.PageResponse(
                items,
                safePage,
                safeSize,
                result.getTotalElements(),
                result.getTotalPages(),
                adminNotificationRepository.countByReadYn(false)
        );
    }

    public AdminNotificationDto.Response markRead(long notificationId, boolean readYn) {
        AdminNotification notification = adminNotificationRepository.findById(notificationId)
                .orElseThrow(() -> new BusinessLogicException(ExceptionCode.ADMIN_NOTIFICATION_NOT_FOUND));
        notification.setReadYn(readYn);
        return toResponse(adminNotificationRepository.save(notification));
    }

    public void markAllRead() {
        adminNotificationRepository.markUnreadAsRead();
    }

    @Transactional(readOnly = true)
    public long getUnreadCount() {
        return adminNotificationRepository.countByReadYn(false);
    }

    private String normalizeRequiredToken(String value, int maxLength, String defaultValue) {
        String normalized = normalizeNullableText(value);
        if (normalized == null) {
            return defaultValue;
        }
        return truncate(normalized.toUpperCase(Locale.ROOT), maxLength);
    }

    private String normalizeRequiredText(String value, int maxLength, String defaultValue) {
        String normalized = normalizeNullableText(value);
        if (normalized == null) {
            return defaultValue;
        }
        return truncate(normalized, maxLength);
    }

    private String normalizeNullableText(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isBlank() ? null : trimmed;
    }

    private String truncate(String value, int maxLength) {
        if (value.length() <= maxLength) {
            return value;
        }
        return value.substring(0, maxLength);
    }

    private String normalizeBoundedNullableText(String value, int maxLength) {
        String normalized = normalizeNullableText(value);
        if (normalized == null) {
            return null;
        }
        return truncate(normalized, maxLength);
    }

    private String normalizeInternalLink(String value) {
        String normalized = normalizeNullableText(value);
        if (normalized == null || normalized.length() > LINK_URL_MAX_LENGTH) {
            return null;
        }
        // 알림 링크는 관리자 내부 화면으로만 이동시켜 외부 redirect/XSS surface를 막는다.
        if (!"/app".equals(normalized) && !normalized.startsWith("/app/")) {
            return null;
        }
        if (normalized.startsWith("//")
                || normalized.contains("\\")
                || normalized.contains("\r")
                || normalized.contains("\n")
                || normalized.contains("\"")
                || normalized.contains("'")
                || normalized.contains("<")
                || normalized.contains(">")) {
            return null;
        }
        return normalized;
    }

    private String normalizePayloadJson(String value) {
        String normalized = normalizeNullableText(value);
        if (normalized == null || normalized.length() > PAYLOAD_JSON_MAX_LENGTH) {
            return null;
        }
        try {
            JsonNode payload = OBJECT_MAPPER.readTree(normalized);
            // 현재 알림 소비자는 key-value payload만 처리하므로 object가 아닌 JSON은 저장하지 않는다.
            return payload != null && payload.isObject() ? normalized : null;
        } catch (Exception e) {
            return null;
        }
    }

    private AdminNotificationDto.Response toResponse(AdminNotification notification) {
        return new AdminNotificationDto.Response(
                notification.getNotificationId(),
                notification.getNotificationType(),
                notification.getSeverity(),
                notification.getTitle(),
                notification.getMessage(),
                notification.getLinkUrl(),
                notification.getPayloadJson(),
                notification.isReadYn(),
                notification.getCreatedAt()
        );
    }
}

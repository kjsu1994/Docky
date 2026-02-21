package community.admin.notification.service;

import community.admin.notification.dto.AdminNotificationDto;
import community.admin.notification.entity.AdminNotification;
import community.admin.notification.repository.AdminNotificationRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional
public class AdminNotificationService {

    private final AdminNotificationRepository adminNotificationRepository;

    public void createNotification(String notificationType,
                                   String severity,
                                   String title,
                                   String message,
                                   String linkUrl,
                                   String payloadJson) {
        AdminNotification notification = new AdminNotification();
        notification.setNotificationType(notificationType);
        notification.setSeverity(severity);
        notification.setTitle(title);
        notification.setMessage(message);
        notification.setLinkUrl(linkUrl);
        notification.setPayloadJson(payloadJson);
        notification.setReadYn(false);
        adminNotificationRepository.save(notification);
    }

    @Transactional(readOnly = true)
    public AdminNotificationDto.PageResponse getNotifications(Boolean readYn, int page, int size) {
        Pageable pageable = PageRequest.of(Math.max(0, page - 1), size);
        Page<AdminNotification> result;

        if (readYn == null) {
            result = adminNotificationRepository.findAllByOrderByCreatedAtDesc(pageable);
        } else {
            result = adminNotificationRepository.findByReadYnOrderByCreatedAtDesc(readYn, pageable);
        }

        List<AdminNotificationDto.Response> items = result.getContent().stream()
                .map(this::toResponse)
                .collect(Collectors.toList());

        return new AdminNotificationDto.PageResponse(
                items,
                page,
                size,
                result.getTotalElements(),
                result.getTotalPages(),
                adminNotificationRepository.countByReadYn(false)
        );
    }

    public AdminNotificationDto.Response markRead(long notificationId, boolean readYn) {
        AdminNotification notification = adminNotificationRepository.findById(notificationId)
                .orElseThrow(() -> new IllegalArgumentException("Notification not found: " + notificationId));
        notification.setReadYn(readYn);
        return toResponse(adminNotificationRepository.save(notification));
    }

    public void markAllRead() {
        List<AdminNotification> notifications = adminNotificationRepository.findAll();
        for (AdminNotification notification : notifications) {
            if (!notification.isReadYn()) {
                notification.setReadYn(true);
            }
        }
    }

    @Transactional(readOnly = true)
    public long getUnreadCount() {
        return adminNotificationRepository.countByReadYn(false);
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

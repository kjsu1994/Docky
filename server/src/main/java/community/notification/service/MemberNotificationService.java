package community.notification.service;

import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;
import community.member.entity.Member;
import community.notification.dto.MemberNotificationDto;
import community.notification.entity.MemberNotification;
import community.notification.repository.MemberNotificationRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.List;
import java.util.stream.Collectors;

@Service
@Transactional
@RequiredArgsConstructor
public class MemberNotificationService {
    private static final int TYPE_MAX_LENGTH = 60;
    private static final int SEVERITY_MAX_LENGTH = 20;
    private static final int TITLE_MAX_LENGTH = 200;
    private static final int MESSAGE_MAX_LENGTH = 1000;
    private static final int LINK_MAX_LENGTH = 300;
    private static final int PAYLOAD_MAX_LENGTH = 4000;
    private static final int PAGE_SIZE_MAX = 100;

    private final MemberNotificationRepository memberNotificationRepository;

    public void createNotification(Long memberId,
                                   String notificationType,
                                   String severity,
                                   String title,
                                   String message,
                                   String linkUrl,
                                   String payloadJson) {
        if (memberId == null || memberId <= 0) {
            return;
        }
        MemberNotification notification = new MemberNotification();
        notification.setMemberId(memberId);
        notification.setNotificationType(normalizeToken(notificationType, TYPE_MAX_LENGTH, "SYSTEM"));
        notification.setSeverity(normalizeToken(severity, SEVERITY_MAX_LENGTH, "INFO"));
        notification.setTitle(normalizeText(title, TITLE_MAX_LENGTH, "알림"));
        notification.setMessage(trimToNull(message, MESSAGE_MAX_LENGTH));
        notification.setLinkUrl(normalizeLink(linkUrl));
        notification.setPayloadJson(trimToNull(payloadJson, PAYLOAD_MAX_LENGTH));
        notification.setReadYn(false);
        memberNotificationRepository.save(notification);
    }

    @Transactional(readOnly = true)
    public MemberNotificationDto.PageResponse getNotifications(Member member, Boolean readYn, int page, int size) {
        Long memberId = requireMemberId(member);
        PageRequest pageable = PageRequest.of(Math.max(0, page - 1), Math.min(Math.max(1, size), PAGE_SIZE_MAX));
        Page<MemberNotification> result = readYn == null
                ? memberNotificationRepository.findByMemberIdOrderByCreatedAtDescNotificationIdDesc(memberId, pageable)
                : memberNotificationRepository.findByMemberIdAndReadYnOrderByCreatedAtDescNotificationIdDesc(memberId, readYn, pageable);
        List<MemberNotificationDto.Response> items = result.getContent().stream()
                .map(this::toResponse)
                .collect(Collectors.toList());
        return new MemberNotificationDto.PageResponse(
                items,
                result.getNumber() + 1,
                result.getSize(),
                result.getTotalElements(),
                result.getTotalPages(),
                memberNotificationRepository.countByMemberIdAndReadYn(memberId, false)
        );
    }

    public MemberNotificationDto.Response markRead(Member member, long notificationId, boolean readYn) {
        Long memberId = requireMemberId(member);
        MemberNotification notification = memberNotificationRepository
                .findByNotificationIdAndMemberId(notificationId, memberId)
                .orElseThrow(() -> new BusinessLogicException(ExceptionCode.MEMBER_NOTIFICATION_NOT_FOUND));
        notification.setReadYn(readYn);
        return toResponse(memberNotificationRepository.save(notification));
    }

    public int markAllRead(Member member) {
        return memberNotificationRepository.markUnreadAsReadByMemberId(requireMemberId(member));
    }

    @Transactional(readOnly = true)
    public long getUnreadCount(Member member) {
        return memberNotificationRepository.countByMemberIdAndReadYn(requireMemberId(member), false);
    }

    private Long requireMemberId(Member member) {
        if (member == null || member.getMemberId() <= 0) {
            throw new BusinessLogicException(ExceptionCode.MEMBER_NOT_FOUND);
        }
        return member.getMemberId();
    }

    private MemberNotificationDto.Response toResponse(MemberNotification notification) {
        return new MemberNotificationDto.Response(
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

    private String normalizeToken(String value, int maxLength, String fallback) {
        if (!StringUtils.hasText(value)) {
            return fallback;
        }
        String normalized = value.trim().replaceAll("[^A-Za-z0-9_\\-]", "_").toUpperCase();
        return trim(normalized, maxLength);
    }

    private String normalizeText(String value, int maxLength, String fallback) {
        String normalized = trimToNull(value, maxLength);
        return StringUtils.hasText(normalized) ? normalized : fallback;
    }

    private String normalizeLink(String value) {
        String link = trimToNull(value, LINK_MAX_LENGTH);
        if (!StringUtils.hasText(link)) {
            return null;
        }
        return link.startsWith("/app") ? link : null;
    }

    private String trimToNull(String value, int maxLength) {
        if (!StringUtils.hasText(value)) {
            return null;
        }
        return trim(value.trim().replaceAll("\\s+", " "), maxLength);
    }

    private String trim(String value, int maxLength) {
        if (value == null || value.length() <= maxLength) {
            return value;
        }
        return value.substring(0, maxLength);
    }
}

package community.admin.notification.service;

import community.admin.notification.entity.AdminNotification;
import community.admin.notification.repository.AdminNotificationRepository;
import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AdminNotificationServiceTest {

    @Test
    void createNotificationNormalizesBoundedFieldsAndInternalLink() {
        AdminNotificationRepository notificationRepository = mock(AdminNotificationRepository.class);
        AdminNotificationService service = new AdminNotificationService(notificationRepository);
        String longTitle = "가".repeat(210);

        service.createNotification(
                "  anomaly_incident_created  ",
                " medium ",
                "  " + longTitle + "  ",
                "  message  ",
                "  /app/admin/anomalies?tab=notifications  ",
                "  {\"ok\":true}  "
        );

        ArgumentCaptor<AdminNotification> captor = ArgumentCaptor.forClass(AdminNotification.class);
        verify(notificationRepository).save(captor.capture());
        AdminNotification saved = captor.getValue();

        assertThat(saved.getNotificationType()).isEqualTo("ANOMALY_INCIDENT_CREATED");
        assertThat(saved.getSeverity()).isEqualTo("MEDIUM");
        assertThat(saved.getTitle()).hasSize(200);
        assertThat(saved.getMessage()).isEqualTo("message");
        assertThat(saved.getLinkUrl()).isEqualTo("/app/admin/anomalies?tab=notifications");
        assertThat(saved.getPayloadJson()).isEqualTo("{\"ok\":true}");
        assertThat(saved.isReadYn()).isFalse();
    }

    @Test
    void createNotificationFallsBackAndDropsUnsafeExternalLink() {
        AdminNotificationRepository notificationRepository = mock(AdminNotificationRepository.class);
        AdminNotificationService service = new AdminNotificationService(notificationRepository);

        service.createNotification(
                null,
                " ",
                "",
                null,
                "https://evil.example/phish",
                null
        );

        ArgumentCaptor<AdminNotification> captor = ArgumentCaptor.forClass(AdminNotification.class);
        verify(notificationRepository).save(captor.capture());
        AdminNotification saved = captor.getValue();

        assertThat(saved.getNotificationType()).isEqualTo("SYSTEM");
        assertThat(saved.getSeverity()).isEqualTo("INFO");
        assertThat(saved.getTitle()).isEqualTo("관리자 알림");
        assertThat(saved.getLinkUrl()).isNull();
        assertThat(saved.isReadYn()).isFalse();
    }

    @Test
    void createNotificationBoundsMessageAndDropsNonObjectPayload() {
        AdminNotificationRepository notificationRepository = mock(AdminNotificationRepository.class);
        AdminNotificationService service = new AdminNotificationService(notificationRepository);
        String longMessage = "m".repeat(1_050);

        service.createNotification(
                "EVENT",
                "HIGH",
                "제목",
                longMessage,
                "/app/admin/anomalies",
                "[\"not-object\"]"
        );

        ArgumentCaptor<AdminNotification> captor = ArgumentCaptor.forClass(AdminNotification.class);
        verify(notificationRepository).save(captor.capture());
        AdminNotification saved = captor.getValue();

        assertThat(saved.getMessage()).hasSize(1_000);
        assertThat(saved.getPayloadJson()).isNull();
    }

    @Test
    void createNotificationDropsInvalidOrOversizedPayload() {
        AdminNotificationRepository notificationRepository = mock(AdminNotificationRepository.class);
        AdminNotificationService service = new AdminNotificationService(notificationRepository);

        service.createNotification(
                "EVENT",
                "HIGH",
                "제목",
                "메시지",
                "/app/admin/anomalies",
                "{\"payload\":\"" + "x".repeat(4_100) + "\"}"
        );

        ArgumentCaptor<AdminNotification> captor = ArgumentCaptor.forClass(AdminNotification.class);
        verify(notificationRepository).save(captor.capture());
        AdminNotification saved = captor.getValue();

        assertThat(saved.getPayloadJson()).isNull();
    }

    @Test
    void markReadReturnsDomainNotFoundForMissingNotification() {
        AdminNotificationRepository notificationRepository = mock(AdminNotificationRepository.class);
        AdminNotificationService service = new AdminNotificationService(notificationRepository);
        when(notificationRepository.findById(999L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.markRead(999L, true))
                .isInstanceOfSatisfying(BusinessLogicException.class, exception ->
                        assertThat(exception.getExceptionCode()).isEqualTo(ExceptionCode.ADMIN_NOTIFICATION_NOT_FOUND));
    }
}

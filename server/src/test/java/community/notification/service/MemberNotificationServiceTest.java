package community.notification.service;

import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;
import community.member.entity.Member;
import community.notification.dto.MemberNotificationDto;
import community.notification.entity.MemberNotification;
import community.notification.repository.MemberNotificationRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class MemberNotificationServiceTest {

    @Test
    void createNotificationNormalizesTypeAndRejectsExternalLinks() {
        MemberNotificationRepository repository = mock(MemberNotificationRepository.class);
        MemberNotificationService service = new MemberNotificationService(repository);

        service.createNotification(
                7L,
                "security alert",
                "warning",
                "Title",
                "Message",
                "https://example.com/phishing",
                "{\"safe\":true}"
        );

        ArgumentCaptor<MemberNotification> captor = ArgumentCaptor.forClass(MemberNotification.class);
        verify(repository).save(captor.capture());
        MemberNotification saved = captor.getValue();
        assertThat(saved.getMemberId()).isEqualTo(7L);
        assertThat(saved.getNotificationType()).isEqualTo("SECURITY_ALERT");
        assertThat(saved.getSeverity()).isEqualTo("WARNING");
        assertThat(saved.getLinkUrl()).isNull();
        assertThat(saved.isReadYn()).isFalse();
    }

    @Test
    void getNotificationsReturnsMemberScopedPageAndUnreadCount() {
        MemberNotificationRepository repository = mock(MemberNotificationRepository.class);
        MemberNotificationService service = new MemberNotificationService(repository);
        MemberNotification notification = new MemberNotification();
        notification.setNotificationId(11L);
        notification.setMemberId(7L);
        notification.setNotificationType("SECURITY");
        notification.setSeverity("INFO");
        notification.setTitle("Password changed");
        notification.setReadYn(false);
        when(repository.findByMemberIdAndReadYnOrderByCreatedAtDescNotificationIdDesc(eq(7L), eq(false), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(notification), PageRequest.of(0, 20), 1));
        when(repository.countByMemberIdAndReadYn(7L, false)).thenReturn(3L);

        MemberNotificationDto.PageResponse response = service.getNotifications(member(7L), false, 1, 20);

        assertThat(response.getItems()).hasSize(1);
        assertThat(response.getItems().get(0).getNotificationId()).isEqualTo(11L);
        assertThat(response.getUnreadCount()).isEqualTo(3L);
    }

    @Test
    void markReadRejectsNotificationsOwnedByAnotherMember() {
        MemberNotificationRepository repository = mock(MemberNotificationRepository.class);
        MemberNotificationService service = new MemberNotificationService(repository);
        when(repository.findByNotificationIdAndMemberId(11L, 7L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.markRead(member(7L), 11L, true))
                .isInstanceOfSatisfying(BusinessLogicException.class, exception ->
                        assertThat(exception.getExceptionCode()).isEqualTo(ExceptionCode.MEMBER_NOTIFICATION_NOT_FOUND));
    }

    private Member member(long memberId) {
        Member member = new Member();
        member.setMemberId(memberId);
        return member;
    }
}

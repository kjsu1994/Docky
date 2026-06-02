package community.admin.sanction.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import community.admin.notification.repository.AdminNotificationRepository;
import community.admin.notification.service.AdminNotificationService;
import community.admin.sanction.dto.AdminSanctionDto;
import community.admin.sanction.entity.AdminSanction;
import community.admin.sanction.repository.AdminSanctionRepository;
import community.member.entity.Member;
import community.member.repository.MemberRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AdminSanctionServiceTest {

    @Test
    void releaseRequestCreatesKoreanAdminNotificationAndResponseMessage() {
        AdminSanctionRepository sanctionRepository = mock(AdminSanctionRepository.class);
        MemberRepository memberRepository = mock(MemberRepository.class);
        AdminNotificationService notificationService = mock(AdminNotificationService.class);
        AdminSanctionService service = new AdminSanctionService(
                sanctionRepository,
                memberRepository,
                notificationService,
                mock(AdminNotificationRepository.class),
                new ObjectMapper()
        );

        Member target = new Member();
        target.setMemberId(7L);
        target.setEmail("sanction-target@test.com");

        AdminSanction active = new AdminSanction();
        active.setSanctionId(13L);
        active.setReason("반복 신고");
        active.setStartsAt(LocalDateTime.now().minusDays(1));
        active.setEndsAt(null);

        AdminSanctionDto.ReleaseRequestCreateRequest request = new AdminSanctionDto.ReleaseRequestCreateRequest();
        ReflectionTestUtils.setField(request, "email", "sanction-target@test.com");
        ReflectionTestUtils.setField(request, "requestReason", "소명 완료");

        when(memberRepository.findByEmail("sanction-target@test.com")).thenReturn(Optional.of(target));
        when(sanctionRepository.findTopByTargetMemberMemberIdAndSanctionStatusOrderByCreatedAtDescSanctionIdDesc(
                7L, AdminSanction.SanctionStatus.ACTIVE
        )).thenReturn(Optional.of(active));

        AdminSanctionDto.ReleaseRequestCreateResponse response = service.createReleaseRequest(request);

        ArgumentCaptor<String> messageCaptor = ArgumentCaptor.forClass(String.class);
        verify(notificationService).createNotification(
                eq("MEMBER_SANCTION_RELEASE_REQUESTED"),
                eq("MEDIUM"),
                eq("회원 제재 해제 요청"),
                messageCaptor.capture(),
                eq("/app/admin/anomalies"),
                org.mockito.ArgumentMatchers.contains("\"sanctionId\":13")
        );
        assertThat(messageCaptor.getValue())
                .contains("제재 대상: sanction-target@test.com")
                .contains("제재 ID: 13")
                .contains("제재 사유: 반복 신고")
                .contains("해제 요청 사유: 소명 완료");
        assertThat(response.getMessage()).isEqualTo("제재 해제 요청이 접수되었습니다.");
    }
}

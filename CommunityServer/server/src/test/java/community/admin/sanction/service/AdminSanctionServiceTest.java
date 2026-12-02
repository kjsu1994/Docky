package community.admin.sanction.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import community.admin.notification.entity.AdminNotification;
import community.admin.notification.repository.AdminNotificationRepository;
import community.admin.notification.service.AdminNotificationService;
import community.admin.sanction.dto.AdminSanctionDto;
import community.admin.sanction.entity.AdminSanction;
import community.admin.sanction.repository.AdminSanctionRepository;
import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;
import community.member.entity.Member;
import community.member.repository.MemberRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AdminSanctionServiceTest {

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void releaseRequestCreatesAdminNotificationForActiveSanction() {
        AdminSanctionRepository sanctionRepository = mock(AdminSanctionRepository.class);
        MemberRepository memberRepository = mock(MemberRepository.class);
        AdminNotificationService notificationService = mock(AdminNotificationService.class);
        RedisFixture redisFixture = redisFixture();
        AdminSanctionService service = service(sanctionRepository, memberRepository, notificationService, redisFixture);

        Member target = new Member();
        target.setMemberId(7L);
        target.setEmail("sanction-target@test.com");

        AdminSanction active = new AdminSanction();
        active.setSanctionId(13L);
        active.setReason("repeated report");
        active.setStartsAt(LocalDateTime.now().minusDays(1));
        active.setEndsAt(null);

        AdminSanctionDto.ReleaseRequestCreateRequest request = releaseRequest(
                "sanction-target@test.com",
                "explanation"
        );

        when(memberRepository.findByEmail("sanction-target@test.com")).thenReturn(Optional.of(target));
        when(sanctionRepository.findTopByTargetMemberMemberIdAndSanctionStatusOrderByCreatedAtDescSanctionIdDesc(
                7L, AdminSanction.SanctionStatus.ACTIVE
        )).thenReturn(Optional.of(active));

        AdminSanctionDto.ReleaseRequestCreateResponse response = service.createReleaseRequest(request, "203.0.113.10");

        ArgumentCaptor<String> messageCaptor = ArgumentCaptor.forClass(String.class);
        verify(notificationService).createNotification(
                eq("MEMBER_SANCTION_RELEASE_REQUESTED"),
                eq("MEDIUM"),
                anyString(),
                messageCaptor.capture(),
                eq("/app/admin/anomalies"),
                org.mockito.ArgumentMatchers.contains("\"sanctionId\":13")
        );
        assertThat(messageCaptor.getValue())
                .contains("sanction-target@test.com")
                .contains("13")
                .contains("repeated report")
                .contains("explanation");
        assertThat(response.isAccepted()).isTrue();
        assertThat(response.getEmail()).isEqualTo("sanction-target@test.com");
    }

    @Test
    void releaseRequestDoesNotRevealMissingMemberOrCreateNotification() {
        AdminSanctionRepository sanctionRepository = mock(AdminSanctionRepository.class);
        MemberRepository memberRepository = mock(MemberRepository.class);
        AdminNotificationService notificationService = mock(AdminNotificationService.class);
        RedisFixture redisFixture = redisFixture();
        AdminSanctionService service = service(sanctionRepository, memberRepository, notificationService, redisFixture);

        AdminSanctionDto.ReleaseRequestCreateRequest request = releaseRequest("missing@test.com", "reason");
        when(memberRepository.findByEmail("missing@test.com")).thenReturn(Optional.empty());

        AdminSanctionDto.ReleaseRequestCreateResponse response = service.createReleaseRequest(request, "203.0.113.20");

        assertThat(response.isAccepted()).isTrue();
        assertThat(response.getEmail()).isEqualTo("missing@test.com");
        verify(sanctionRepository, never())
                .findTopByTargetMemberMemberIdAndSanctionStatusOrderByCreatedAtDescSanctionIdDesc(
                        any(Long.class),
                        any(AdminSanction.SanctionStatus.class)
                );
        verify(notificationService, never()).createNotification(
                anyString(), anyString(), anyString(), anyString(), anyString(), anyString()
        );
    }

    @Test
    void releaseSanctionMarksMatchingReleaseRequestReadAndCreatesReleaseNotification() {
        AdminSanctionRepository sanctionRepository = mock(AdminSanctionRepository.class);
        MemberRepository memberRepository = mock(MemberRepository.class);
        AdminNotificationService notificationService = mock(AdminNotificationService.class);
        AdminNotificationRepository notificationRepository = mock(AdminNotificationRepository.class);
        RedisFixture redisFixture = redisFixture();
        AdminSanctionService service = service(
                sanctionRepository,
                memberRepository,
                notificationService,
                notificationRepository,
                redisFixture
        );

        Member actor = member(1L, "admin@test.com");
        Member target = member(7L, "sanction-target@test.com");
        AdminSanction sanction = activeSanction(13L, target, "repeated abuse");
        AdminNotification releaseRequestNotification = releaseRequestNotification(99L, 13L);
        AdminSanctionDto.ReleaseRequest request = releaseRequest("appeal accepted", 99L);

        authenticateAs("admin@test.com");
        when(memberRepository.findByEmail("admin@test.com")).thenReturn(Optional.of(actor));
        when(sanctionRepository.findById(13L)).thenReturn(Optional.of(sanction));
        when(sanctionRepository.save(sanction)).thenReturn(sanction);
        when(notificationRepository.findById(99L)).thenReturn(Optional.of(releaseRequestNotification));

        AdminSanctionDto.Response response = service.releaseSanction(13L, request);

        assertThat(response.getSanctionStatus()).isEqualTo("RELEASED");
        assertThat(response.getReleaseReason()).isEqualTo("appeal accepted");
        assertThat(response.getReleasedByEmail()).isEqualTo("admin@test.com");
        assertThat(releaseRequestNotification.isReadYn()).isTrue();
        verify(notificationRepository).save(releaseRequestNotification);
        verify(notificationService).createNotification(
                eq("MEMBER_SANCTION_RELEASED"),
                eq("MEDIUM"),
                anyString(),
                org.mockito.ArgumentMatchers.contains("sanction-target@test.com"),
                eq("/app/admin/anomalies"),
                org.mockito.ArgumentMatchers.contains("\"sanctionId\":13")
        );
    }

    @Test
    void releaseSanctionDoesNotReadMismatchedReleaseRequestNotification() {
        AdminSanctionRepository sanctionRepository = mock(AdminSanctionRepository.class);
        MemberRepository memberRepository = mock(MemberRepository.class);
        AdminNotificationService notificationService = mock(AdminNotificationService.class);
        AdminNotificationRepository notificationRepository = mock(AdminNotificationRepository.class);
        RedisFixture redisFixture = redisFixture();
        AdminSanctionService service = service(
                sanctionRepository,
                memberRepository,
                notificationService,
                notificationRepository,
                redisFixture
        );

        Member actor = member(1L, "admin@test.com");
        Member target = member(7L, "sanction-target@test.com");
        AdminSanction sanction = activeSanction(13L, target, "repeated abuse");
        AdminNotification releaseRequestNotification = releaseRequestNotification(99L, 777L);
        AdminSanctionDto.ReleaseRequest request = releaseRequest("appeal accepted", 99L);

        authenticateAs("admin@test.com");
        when(memberRepository.findByEmail("admin@test.com")).thenReturn(Optional.of(actor));
        when(sanctionRepository.findById(13L)).thenReturn(Optional.of(sanction));
        when(sanctionRepository.save(sanction)).thenReturn(sanction);
        when(notificationRepository.findById(99L)).thenReturn(Optional.of(releaseRequestNotification));

        service.releaseSanction(13L, request);

        assertThat(releaseRequestNotification.isReadYn()).isFalse();
        verify(notificationRepository, never()).save(any(AdminNotification.class));
        verify(notificationService).createNotification(
                eq("MEMBER_SANCTION_RELEASED"),
                eq("MEDIUM"),
                anyString(),
                anyString(),
                eq("/app/admin/anomalies"),
                org.mockito.ArgumentMatchers.contains("\"sanctionId\":13")
        );
    }

    @Test
    void releaseSanctionIsIdempotentForAlreadyReleasedSanction() {
        AdminSanctionRepository sanctionRepository = mock(AdminSanctionRepository.class);
        MemberRepository memberRepository = mock(MemberRepository.class);
        AdminNotificationService notificationService = mock(AdminNotificationService.class);
        AdminNotificationRepository notificationRepository = mock(AdminNotificationRepository.class);
        RedisFixture redisFixture = redisFixture();
        AdminSanctionService service = service(
                sanctionRepository,
                memberRepository,
                notificationService,
                notificationRepository,
                redisFixture
        );

        Member actor = member(1L, "admin@test.com");
        Member target = member(7L, "sanction-target@test.com");
        AdminSanction sanction = activeSanction(13L, target, "repeated abuse");
        sanction.setSanctionStatus(AdminSanction.SanctionStatus.RELEASED);
        sanction.setReleaseReason("already handled");
        sanction.setReleasedByEmail("previous-admin@test.com");
        sanction.setReleasedByMemberId(2L);
        sanction.setReleasedAt(LocalDateTime.now().minusHours(1));
        AdminNotification releaseRequestNotification = releaseRequestNotification(99L, 13L);
        AdminSanctionDto.ReleaseRequest request = releaseRequest("duplicate click", 99L);

        authenticateAs("admin@test.com");
        when(memberRepository.findByEmail("admin@test.com")).thenReturn(Optional.of(actor));
        when(sanctionRepository.findById(13L)).thenReturn(Optional.of(sanction));
        when(notificationRepository.findById(99L)).thenReturn(Optional.of(releaseRequestNotification));

        AdminSanctionDto.Response response = service.releaseSanction(13L, request);

        assertThat(response.getReleaseReason()).isEqualTo("already handled");
        assertThat(response.getReleasedByEmail()).isEqualTo("previous-admin@test.com");
        assertThat(releaseRequestNotification.isReadYn()).isTrue();
        verify(notificationRepository).save(releaseRequestNotification);
        verify(sanctionRepository, never()).save(any(AdminSanction.class));
        verify(notificationService, never()).createNotification(
                anyString(), anyString(), anyString(), anyString(), anyString(), anyString()
        );
    }

    @Test
    void releaseRequestDoesNotRevealMemberWithoutActiveSanctionOrCreateNotification() {
        AdminSanctionRepository sanctionRepository = mock(AdminSanctionRepository.class);
        MemberRepository memberRepository = mock(MemberRepository.class);
        AdminNotificationService notificationService = mock(AdminNotificationService.class);
        RedisFixture redisFixture = redisFixture();
        AdminSanctionService service = service(sanctionRepository, memberRepository, notificationService, redisFixture);

        Member target = new Member();
        target.setMemberId(11L);
        target.setEmail("normal@test.com");
        AdminSanctionDto.ReleaseRequestCreateRequest request = releaseRequest("normal@test.com", "reason");

        when(memberRepository.findByEmail("normal@test.com")).thenReturn(Optional.of(target));
        when(sanctionRepository.findTopByTargetMemberMemberIdAndSanctionStatusOrderByCreatedAtDescSanctionIdDesc(
                11L, AdminSanction.SanctionStatus.ACTIVE
        )).thenReturn(Optional.empty());

        AdminSanctionDto.ReleaseRequestCreateResponse response = service.createReleaseRequest(request, "203.0.113.21");

        assertThat(response.isAccepted()).isTrue();
        verify(notificationService, never()).createNotification(
                anyString(), anyString(), anyString(), anyString(), anyString(), anyString()
        );
    }

    @Test
    void releaseRequestRateLimitRunsBeforeMemberLookup() {
        AdminSanctionRepository sanctionRepository = mock(AdminSanctionRepository.class);
        MemberRepository memberRepository = mock(MemberRepository.class);
        AdminNotificationService notificationService = mock(AdminNotificationService.class);
        RedisFixture redisFixture = redisFixture();
        AdminSanctionService service = service(sanctionRepository, memberRepository, notificationService, redisFixture);

        AdminSanctionDto.ReleaseRequestCreateRequest request = releaseRequest("Scan@Test.com", "reason");
        when(redisFixture.valueOperations.get("admin:sanction-release-request:email-hourly:scan@test.com"))
                .thenReturn("3");

        assertThatThrownBy(() -> service.createReleaseRequest(request, "203.0.113.22"))
                .isInstanceOfSatisfying(BusinessLogicException.class, exception ->
                        assertThat(exception.getExceptionCode()).isEqualTo(ExceptionCode.PUBLIC_REQUEST_RATE_LIMITED));

        verify(memberRepository, never()).findByEmail(anyString());
        verify(redisFixture.valueOperations, never()).increment(anyString());
    }

    @Test
    void releaseRequestDuplicateNotificationIsSuppressedWithinCooldown() {
        AdminSanctionRepository sanctionRepository = mock(AdminSanctionRepository.class);
        MemberRepository memberRepository = mock(MemberRepository.class);
        AdminNotificationService notificationService = mock(AdminNotificationService.class);
        RedisFixture redisFixture = redisFixture();
        AdminSanctionService service = service(sanctionRepository, memberRepository, notificationService, redisFixture);

        Member target = new Member();
        target.setMemberId(9L);
        target.setEmail("cooldown@test.com");
        AdminSanction active = new AdminSanction();
        active.setSanctionId(44L);
        active.setReason("reason");
        active.setStartsAt(LocalDateTime.now().minusDays(1));

        AdminSanctionDto.ReleaseRequestCreateRequest request = releaseRequest("cooldown@test.com", "reason");

        when(memberRepository.findByEmail("cooldown@test.com")).thenReturn(Optional.of(target));
        when(sanctionRepository.findTopByTargetMemberMemberIdAndSanctionStatusOrderByCreatedAtDescSanctionIdDesc(
                9L, AdminSanction.SanctionStatus.ACTIVE
        )).thenReturn(Optional.of(active));
        when(redisFixture.valueOperations.setIfAbsent(
                "admin:sanction-release-request:notification:44",
                "1",
                Duration.ofHours(1)
        )).thenReturn(false);

        AdminSanctionDto.ReleaseRequestCreateResponse response = service.createReleaseRequest(request, "203.0.113.23");

        assertThat(response.isAccepted()).isTrue();
        verify(notificationService, never()).createNotification(
                anyString(), anyString(), anyString(), anyString(), anyString(), anyString()
        );
    }

    private AdminSanctionService service(AdminSanctionRepository sanctionRepository,
                                         MemberRepository memberRepository,
                                         AdminNotificationService notificationService,
                                         RedisFixture redisFixture) {
        return service(
                sanctionRepository,
                memberRepository,
                notificationService,
                mock(AdminNotificationRepository.class),
                redisFixture
        );
    }

    private AdminSanctionService service(AdminSanctionRepository sanctionRepository,
                                         MemberRepository memberRepository,
                                         AdminNotificationService notificationService,
                                         AdminNotificationRepository notificationRepository,
                                         RedisFixture redisFixture) {
        AdminSanctionService service = new AdminSanctionService(
                sanctionRepository,
                memberRepository,
                notificationService,
                notificationRepository,
                new ObjectMapper(),
                redisFixture.redisTemplate
        );
        ReflectionTestUtils.setField(service, "maxReleaseRequestsPerEmailPerHour", 3L);
        ReflectionTestUtils.setField(service, "maxReleaseRequestsPerIpPerHour", 30L);
        return service;
    }

    private void authenticateAs(String email) {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(email, null));
    }

    private Member member(long memberId, String email) {
        Member member = new Member();
        member.setMemberId(memberId);
        member.setEmail(email);
        return member;
    }

    private AdminSanction activeSanction(long sanctionId, Member target, String reason) {
        AdminSanction sanction = new AdminSanction();
        sanction.setSanctionId(sanctionId);
        sanction.setTargetMember(target);
        sanction.setSanctionType(AdminSanction.SanctionType.ACCOUNT_SUSPEND);
        sanction.setSanctionStatus(AdminSanction.SanctionStatus.ACTIVE);
        sanction.setReason(reason);
        sanction.setStartsAt(LocalDateTime.now().minusDays(1));
        return sanction;
    }

    private AdminNotification releaseRequestNotification(long notificationId, long sanctionId) {
        AdminNotification notification = new AdminNotification();
        notification.setNotificationId(notificationId);
        notification.setNotificationType("MEMBER_SANCTION_RELEASE_REQUESTED");
        notification.setPayloadJson("{\"sanctionId\":" + sanctionId + "}");
        notification.setReadYn(false);
        return notification;
    }

    private AdminSanctionDto.ReleaseRequest releaseRequest(String reason, Long notificationId) {
        AdminSanctionDto.ReleaseRequest request = new AdminSanctionDto.ReleaseRequest();
        ReflectionTestUtils.setField(request, "reason", reason);
        ReflectionTestUtils.setField(request, "notificationId", notificationId);
        return request;
    }

    private AdminSanctionDto.ReleaseRequestCreateRequest releaseRequest(String email, String reason) {
        AdminSanctionDto.ReleaseRequestCreateRequest request = new AdminSanctionDto.ReleaseRequestCreateRequest();
        request.setEmail(email);
        request.setRequestReason(reason);
        return request;
    }

    private RedisFixture redisFixture() {
        @SuppressWarnings("unchecked")
        RedisTemplate<String, String> redisTemplate = mock(RedisTemplate.class);
        @SuppressWarnings("unchecked")
        ValueOperations<String, String> valueOperations = mock(ValueOperations.class);
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.get(anyString())).thenReturn(null);
        when(valueOperations.increment(anyString())).thenReturn(1L);
        when(valueOperations.setIfAbsent(anyString(), eq("1"), any(Duration.class))).thenReturn(true);
        return new RedisFixture(redisTemplate, valueOperations);
    }

    private static class RedisFixture {
        private final RedisTemplate<String, String> redisTemplate;
        private final ValueOperations<String, String> valueOperations;

        private RedisFixture(RedisTemplate<String, String> redisTemplate,
                             ValueOperations<String, String> valueOperations) {
            this.redisTemplate = redisTemplate;
            this.valueOperations = valueOperations;
        }
    }
}

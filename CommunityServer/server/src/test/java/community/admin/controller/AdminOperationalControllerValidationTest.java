package community.admin.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.SerializationFeature;
import community.admin.audit.controller.AdminAuditController;
import community.admin.audit.dto.AdminAuditDto;
import community.admin.audit.service.AdminAuditService;
import community.admin.banner.controller.AdminBannerController;
import community.admin.banner.service.AdminBannerService;
import community.admin.member.controller.AdminMemberController;
import community.admin.member.service.AdminMemberService;
import community.admin.moderation.controller.AdminModerationController;
import community.admin.moderation.service.AdminModerationService;
import community.admin.notification.controller.AdminNotificationController;
import community.admin.notification.service.AdminNotificationService;
import community.admin.report.controller.AdminReportController;
import community.admin.report.service.ReportService;
import community.admin.role.controller.AdminRoleController;
import community.admin.role.service.AdminRoleService;
import community.admin.sanction.controller.AdminSanctionController;
import community.admin.sanction.dto.AdminSanctionDto;
import community.admin.sanction.service.AdminSanctionService;
import community.board.service.S3Service;
import community.common.web.ClientIpResolver;
import community.exception.ExceptionController;
import community.realtime.RealtimeOperationsDto;
import community.realtime.RealtimeOperationsService;
import community.stats.admin.AdminAnomalyService;
import community.stats.controller.AdminAnomalyController;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.MediaType;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;
import org.springframework.validation.beanvalidation.MethodValidationPostProcessor;

import java.util.List;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AdminOperationalControllerValidationTest {

    @Test
    void anomalyDetailRejectsNonPositiveIncidentIdBeforeServiceCall() throws Exception {
        AdminAnomalyService service = mock(AdminAnomalyService.class);
        RealtimeOperationsService realtimeOperationsService = mock(RealtimeOperationsService.class);
        MockMvc mockMvc = mockMvc(new AdminAnomalyController(service, realtimeOperationsService), "adminAnomalyController");

        mockMvc.perform(get("/admin/anomalies/incidents/0"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(service, realtimeOperationsService);
    }

    @Test
    void anomalyActionRejectsNonPositiveIncidentIdBeforeServiceCall() throws Exception {
        AdminAnomalyService service = mock(AdminAnomalyService.class);
        RealtimeOperationsService realtimeOperationsService = mock(RealtimeOperationsService.class);
        MockMvc mockMvc = mockMvc(new AdminAnomalyController(service, realtimeOperationsService), "adminAnomalyController");

        mockMvc.perform(post("/admin/anomalies/incidents/0/actions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"action_type\":\"회원 경고\",\"description\":\"확인\"}"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(service, realtimeOperationsService);
    }

    @Test
    void realtimeOperationsResponseKeepsSnakeCaseNonSuccessEventsContract() throws Exception {
        AdminAnomalyService service = mock(AdminAnomalyService.class);
        RealtimeOperationsService realtimeOperationsService = mock(RealtimeOperationsService.class);
        when(realtimeOperationsService.summary(30)).thenReturn(RealtimeOperationsDto.SummaryResponse.builder()
                .minutes(30)
                .sampledAt("2026-06-15T09:10:00+09:00")
                .redisAvailable(true)
                .totalEvents(9L)
                .nonSuccessEvents(5L)
                .fullSyncRequiredEvents(2L)
                .counters(List.of(RealtimeOperationsDto.Counter.builder()
                        .operation("client_send")
                        .outcome("rejected")
                        .route("chat.room")
                        .count(5L)
                        .build()))
                .lastFailure(RealtimeOperationsDto.LastFailure.builder()
                        .operation("client_send")
                        .route("chat.room")
                        .errorType("AccessDeniedException")
                        .occurredAt("2026-06-15T09:09:00+09:00")
                        .build())
                .build());
        MockMvc mockMvc = mockMvc(new AdminAnomalyController(service, realtimeOperationsService), "adminAnomalyController");

        mockMvc.perform(get("/admin/anomalies/operations/realtime")
                        .param("minutes", "30"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.minutes").value(30))
                .andExpect(jsonPath("$.data.redis_available").value(true))
                .andExpect(jsonPath("$.data.total_events").value(9))
                .andExpect(jsonPath("$.data.non_success_events").value(5))
                .andExpect(jsonPath("$.data.full_sync_required_events").value(2))
                .andExpect(jsonPath("$.data.nonSuccessEvents").doesNotExist())
                .andExpect(jsonPath("$.data.fullSyncRequiredEvents").doesNotExist())
                .andExpect(jsonPath("$.data.counters[0].operation").value("client_send"))
                .andExpect(jsonPath("$.data.counters[0].outcome").value("rejected"))
                .andExpect(jsonPath("$.data.counters[0].route").value("chat.room"))
                .andExpect(jsonPath("$.data.counters[0].count").value(5))
                .andExpect(jsonPath("$.data.last_failure.error_type").value("AccessDeniedException"));

        verify(realtimeOperationsService).summary(30);
        verifyNoInteractions(service);
    }

    @Test
    void realtimeOperationsUnavailableResponseKeepsSnakeCaseContract() throws Exception {
        AdminAnomalyService service = mock(AdminAnomalyService.class);
        RealtimeOperationsService realtimeOperationsService = mock(RealtimeOperationsService.class);
        when(realtimeOperationsService.summary(60)).thenReturn(RealtimeOperationsDto.SummaryResponse.builder()
                .minutes(60)
                .sampledAt("2026-06-15T09:11:00+09:00")
                .redisAvailable(false)
                .readError("RedisConnectionFailureException")
                .totalEvents(0L)
                .nonSuccessEvents(0L)
                .fullSyncRequiredEvents(0L)
                .counters(List.of())
                .lastFailure(null)
                .build());
        MockMvc mockMvc = mockMvc(new AdminAnomalyController(service, realtimeOperationsService), "adminAnomalyController");

        mockMvc.perform(get("/admin/anomalies/operations/realtime")
                        .param("minutes", "60"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.minutes").value(60))
                .andExpect(jsonPath("$.data.redis_available").value(false))
                .andExpect(jsonPath("$.data.read_error").value("RedisConnectionFailureException"))
                .andExpect(jsonPath("$.data.total_events").value(0))
                .andExpect(jsonPath("$.data.non_success_events").value(0))
                .andExpect(jsonPath("$.data.full_sync_required_events").value(0))
                .andExpect(jsonPath("$.data.counters").isArray())
                .andExpect(jsonPath("$.data.counters").isEmpty())
                .andExpect(jsonPath("$.data.last_failure").doesNotExist())
                .andExpect(jsonPath("$.data.redisAvailable").doesNotExist())
                .andExpect(jsonPath("$.data.readError").doesNotExist());

        verify(realtimeOperationsService).summary(60);
        verifyNoInteractions(service);
    }

    @Test
    void sanctionAuditResponseKeepsSnakeCaseActionTimeContract() throws Exception {
        AdminAuditService service = mock(AdminAuditService.class);
        LocalDateTime releasedAt = LocalDateTime.of(2026, 6, 15, 9, 30);
        when(service.getAudits("SANCTION", 1, 20)).thenReturn(new AdminAuditDto.PageResponse(
                List.of(new AdminAuditDto.ItemResponse(
                        "SANCTION",
                        "RELEASED",
                        "release-admin@test.com",
                        "member=sanctioned@test.com",
                        "appeal accepted",
                        releasedAt
                )),
                1,
                20,
                1L,
                1
        ));
        MockMvc mockMvc = mockMvc(new AdminAuditController(service), "adminAuditController");

        mockMvc.perform(get("/admin/audits")
                        .param("type", "SANCTION")
                        .param("page", "1")
                        .param("size", "20"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].audit_type").value("SANCTION"))
                .andExpect(jsonPath("$.data.items[0].action_type").value("RELEASED"))
                .andExpect(jsonPath("$.data.items[0].actor").value("release-admin@test.com"))
                .andExpect(jsonPath("$.data.items[0].summary").value("member=sanctioned@test.com"))
                .andExpect(jsonPath("$.data.items[0].detail").value("appeal accepted"))
                .andExpect(jsonPath("$.data.items[0].created_at").value("2026-06-15T09:30:00"))
                .andExpect(jsonPath("$.data.items[0].createdAt").doesNotExist())
                .andExpect(jsonPath("$.data.total_elements").value(1))
                .andExpect(jsonPath("$.data.totalPages").doesNotExist());

        verify(service).getAudits("SANCTION", 1, 20);
    }

    @Test
    void notificationReadRejectsNonPositiveNotificationIdBeforeServiceCall() throws Exception {
        AdminNotificationService service = mock(AdminNotificationService.class);
        MockMvc mockMvc = mockMvc(new AdminNotificationController(service), "adminNotificationController");

        mockMvc.perform(patch("/admin/notifications/0/read")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"read_yn\":true}"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(service);
    }

    @Test
    void bannerDeleteRejectsNonPositiveBannerIdBeforeServiceCall() throws Exception {
        AdminBannerService service = mock(AdminBannerService.class);
        MockMvc mockMvc = mockMvc(new AdminBannerController(service, mock(S3Service.class)), "adminBannerController");

        mockMvc.perform(delete("/admin/banners/0"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(service);
    }

    @Test
    void moderationBoardRejectsNonPositiveBoardIdBeforeServiceCall() throws Exception {
        AdminModerationService service = mock(AdminModerationService.class);
        MockMvc mockMvc = mockMvc(new AdminModerationController(service), "adminModerationController");

        mockMvc.perform(patch("/admin/moderation/boards/0")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"hidden_yn\":true,\"reason\":\"checked\"}"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(service);
    }

    @Test
    void adminMemberDetailRejectsNonPositiveMemberIdBeforeServiceCall() throws Exception {
        AdminMemberService service = mock(AdminMemberService.class);
        ClientIpResolver clientIpResolver = mock(ClientIpResolver.class);
        MockMvc mockMvc = mockMvc(new AdminMemberController(service, clientIpResolver), "adminMemberController");

        mockMvc.perform(get("/admin/members/0"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(service, clientIpResolver);
    }

    @Test
    void adminRoleUpdateRejectsNonPositiveMemberIdBeforeServiceCall() throws Exception {
        AdminRoleService service = mock(AdminRoleService.class);
        MockMvc mockMvc = mockMvc(new AdminRoleController(service), "adminRoleController");

        mockMvc.perform(patch("/admin/roles/members/0")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"roles\":[\"USER\"],\"reason\":\"checked\"}"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(service);
    }

    @Test
    void adminReportDetailRejectsNonPositiveReportIdBeforeServiceCall() throws Exception {
        ReportService service = mock(ReportService.class);
        MockMvc mockMvc = mockMvc(new AdminReportController(service), "adminReportController");

        mockMvc.perform(get("/admin/reports/0"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(service);
    }

    @Test
    void adminSanctionReleaseRejectsNonPositiveSanctionIdBeforeServiceCall() throws Exception {
        AdminSanctionService service = mock(AdminSanctionService.class);
        MockMvc mockMvc = mockMvc(new AdminSanctionController(service), "adminSanctionController");

        mockMvc.perform(patch("/admin/sanctions/0/release")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"checked\"}"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(service);
    }

    @Test
    void adminSanctionReleasePassesNotificationIdToService() throws Exception {
        AdminSanctionService service = mock(AdminSanctionService.class);
        when(service.releaseSanction(eq(13L), any(AdminSanctionDto.ReleaseRequest.class)))
                .thenReturn(new AdminSanctionDto.Response(
                        13L,
                        7L,
                        "target@example.com",
                        "ACCOUNT_SUSPEND",
                        "RELEASED",
                        "repeated abuse",
                        null,
                        null,
                        "appeal accepted",
                        "admin@example.com",
                        null,
                        null
                ));
        MockMvc mockMvc = mockMvc(new AdminSanctionController(service), "adminSanctionController");

        mockMvc.perform(patch("/admin/sanctions/13/release")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"appeal accepted\",\"notification_id\":99}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.sanction_id").value(13))
                .andExpect(jsonPath("$.data.sanction_status").value("RELEASED"));

        ArgumentCaptor<AdminSanctionDto.ReleaseRequest> requestCaptor = ArgumentCaptor.forClass(AdminSanctionDto.ReleaseRequest.class);
        verify(service).releaseSanction(eq(13L), requestCaptor.capture());
        assertThat(requestCaptor.getValue().getReason()).isEqualTo("appeal accepted");
        assertThat(requestCaptor.getValue().getNotificationId()).isEqualTo(99L);
    }

    private MockMvc mockMvc(Object controller, String beanName) {
        return MockMvcBuilders
                .standaloneSetup(methodValidatedController(controller, beanName))
                .setMessageConverters(new MappingJackson2HttpMessageConverter(snakeCaseObjectMapper()))
                .setControllerAdvice(new ExceptionController())
                .build();
    }

    private ObjectMapper snakeCaseObjectMapper() {
        return new ObjectMapper()
                .findAndRegisterModules()
                .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
                .setPropertyNamingStrategy(PropertyNamingStrategies.SNAKE_CASE);
    }

    private Object methodValidatedController(Object controller, String beanName) {
        LocalValidatorFactoryBean validator = new LocalValidatorFactoryBean();
        validator.afterPropertiesSet();
        MethodValidationPostProcessor processor = new MethodValidationPostProcessor();
        processor.setValidator(validator);
        processor.setProxyTargetClass(true);
        processor.afterPropertiesSet();
        return processor.postProcessAfterInitialization(controller, beanName);
    }
}

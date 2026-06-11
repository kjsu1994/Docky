package community.admin.controller;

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
import community.admin.sanction.service.AdminSanctionService;
import community.board.service.S3Service;
import community.common.web.ClientIpResolver;
import community.exception.ExceptionController;
import community.stats.admin.AdminAnomalyService;
import community.stats.controller.AdminAnomalyController;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;
import org.springframework.validation.beanvalidation.MethodValidationPostProcessor;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AdminOperationalControllerValidationTest {

    @Test
    void anomalyDetailRejectsNonPositiveIncidentIdBeforeServiceCall() throws Exception {
        AdminAnomalyService service = mock(AdminAnomalyService.class);
        MockMvc mockMvc = mockMvc(new AdminAnomalyController(service), "adminAnomalyController");

        mockMvc.perform(get("/admin/anomalies/incidents/0"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(service);
    }

    @Test
    void anomalyActionRejectsNonPositiveIncidentIdBeforeServiceCall() throws Exception {
        AdminAnomalyService service = mock(AdminAnomalyService.class);
        MockMvc mockMvc = mockMvc(new AdminAnomalyController(service), "adminAnomalyController");

        mockMvc.perform(post("/admin/anomalies/incidents/0/actions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"action_type\":\"회원 경고\",\"description\":\"확인\"}"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(service);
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

    private MockMvc mockMvc(Object controller, String beanName) {
        return MockMvcBuilders
                .standaloneSetup(methodValidatedController(controller, beanName))
                .setControllerAdvice(new ExceptionController())
                .build();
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

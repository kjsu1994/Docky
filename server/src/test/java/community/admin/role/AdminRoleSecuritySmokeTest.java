package community.admin.role;

import com.fasterxml.jackson.databind.ObjectMapper;
import community.admin.role.dto.AdminRoleDto;
import community.admin.role.service.AdminRoleService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDateTime;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.nullable;
import static org.mockito.Mockito.when;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AdminRoleSecuritySmokeTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockBean
    private AdminRoleService adminRoleService;

    @Test
    @DisplayName("ROLE_MASTER 는 권한관리 목록 API 접근 가능")
    @WithMockUser(username = "master@test.com", roles = "MASTER")
    void roleMasterCanAccessRoleMembers() throws Exception {
        when(adminRoleService.getRoleMembers(nullable(String.class), anyInt(), anyInt()))
                .thenReturn(new AdminRoleDto.RoleMemberPageResponse(List.of(), 1, 20, 0, 0));

        mockMvc.perform(get("/admin/roles/members")
                        .param("page", "1")
                        .param("size", "20"))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("ROLE_ADMIN 은 권한관리 목록 API 접근 불가(403)")
    @WithMockUser(username = "admin@test.com", roles = "ADMIN")
    void roleAdminCannotAccessRoleMembers() throws Exception {
        mockMvc.perform(get("/admin/roles/members")
                        .param("page", "1")
                        .param("size", "20"))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("ROLE_MASTER 는 권한 변경 API 접근 가능")
    @WithMockUser(username = "master@test.com", roles = "MASTER")
    void roleMasterCanPatchRoleMember() throws Exception {
        when(adminRoleService.updateMemberRoles(anyLong(), any(AdminRoleDto.RoleUpdateRequest.class)))
                .thenReturn(new AdminRoleDto.RoleUpdateResponse(
                        1L,
                        "target@test.com",
                        List.of("ROLE_USER"),
                        List.of("ROLE_ADMIN", "ROLE_USER"),
                        "smoke-test",
                        "master@test.com",
                        LocalDateTime.now()
                ));

        String body = objectMapper.writeValueAsString(
                new RoleUpdateRequestPayload(List.of("ROLE_USER", "ROLE_ADMIN"), "smoke-test")
        );

        mockMvc.perform(patch("/admin/roles/members/1")
                        .contentType(APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("ROLE_ADMIN 은 권한 변경 API 접근 불가(403)")
    @WithMockUser(username = "admin@test.com", roles = "ADMIN")
    void roleAdminCannotPatchRoleMember() throws Exception {
        String body = objectMapper.writeValueAsString(
                new RoleUpdateRequestPayload(List.of("ROLE_USER", "ROLE_ADMIN"), "smoke-test")
        );

        mockMvc.perform(patch("/admin/roles/members/1")
                        .contentType(APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isForbidden());
    }

    private static class RoleUpdateRequestPayload {
        public List<String> roles;
        public String reason;

        public RoleUpdateRequestPayload(List<String> roles, String reason) {
            this.roles = roles;
            this.reason = reason;
        }
    }
}

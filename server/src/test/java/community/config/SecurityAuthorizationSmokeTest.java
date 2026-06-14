package community.config;

import community.board.repository.BoardRepository;
import community.common.web.RequestCorrelationFilter;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.rest.core.annotation.RepositoryRestResource;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;

import javax.annotation.Resource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SecurityAuthorizationSmokeTest {

    @Resource
    private MockMvc mockMvc;

    @Test
    @DisplayName("public signup support endpoints stay reachable without login")
    void publicSignupSupportEndpointsStayReachable() throws Exception {
        mockMvc.perform(get("/members/check-email")
                        .param("email", "security-smoke-" + System.nanoTime() + "@test.com"))
                .andExpect(status().isOk());

        mockMvc.perform(post("/members/email-verification/send")
                        .contentType(APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("websocket handshake endpoints stay reachable without HTTP bearer auth")
    void websocketHandshakeEndpointsStayReachableWithoutHttpBearerAuth() throws Exception {
        mockMvc.perform(get("/ws/chat/info"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/ws/chat-native"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("sensitive member, chat, game, and realtime endpoints require login")
    void sensitiveApplicationEndpointsRequireLogin() throws Exception {
        mockMvc.perform(get("/members"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/chat/rooms"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/game/no-thanks/rooms"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/game/citadels/variants"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/parking/lots"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/news"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/addresses/suggest"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/realtime/replay/game/catan/rooms/1"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("unknown auth endpoints are not broadly public")
    void unknownAuthEndpointsRequireLogin() throws Exception {
        mockMvc.perform(get("/auth/unexpected"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("actuator health is public but detailed metrics require login")
    void actuatorHealthIsPublicButMetricsRequireLogin() throws Exception {
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/actuator/prometheus"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("request id is returned and exposed to browser clients")
    void requestIdIsReturnedAndExposedToBrowserClients() throws Exception {
        MockHttpServletResponse response = mockMvc.perform(get("/members/check-email")
                        .header("Origin", "https://docky.co.kr")
                        .param("email", "request-id-smoke-" + System.nanoTime() + "@test.com"))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse();

        assertThat(response.getHeader(RequestCorrelationFilter.REQUEST_ID_HEADER)).isNotBlank();
        String exposeHeaders = response.getHeader("Access-Control-Expose-Headers");
        assertThat(exposeHeaders).contains(RequestCorrelationFilter.REQUEST_ID_HEADER);
    }

    @Test
    @DisplayName("board repository is not exported through Spring Data REST")
    @WithMockUser(username = "security-smoke@test.com", roles = "USER")
    void boardRepositoryRestExportIsDisabled() throws Exception {
        RepositoryRestResource annotation = BoardRepository.class.getAnnotation(RepositoryRestResource.class);
        assertThat(annotation).isNotNull();
        assertThat(annotation.exported()).isFalse();

        mockMvc.perform(get("/api/boards"))
                .andExpect(status().isNotFound());
    }
}

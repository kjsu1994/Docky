package community.queue;

import community.queue.service.QueueService;
import community.queue.scheduler.QueueScheduler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * 가상 대기열 통합 테스트
 * (API 호출부터 Redis 데이터 변화까지 전체 흐름 검증)
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestPropertySource(properties = "queue.admission.mode=FORCED")
public class QueueControllerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private RedisTemplate<String, Object> redisTemplate;

    @Autowired
    private QueueService queueService;

    @MockBean
    private QueueScheduler queueScheduler;

    private static final String WAITING_KEY = "queue:waiting";
    private static final String ACTIVE_KEY = "queue:active";
    private static final String ACTIVE_EXPIRES_KEY = "queue:active:expires";
    private static final String RESUME_SCORE_PREFIX = "queue:resume:score:";
    private static final String TEST_USER_ID = "tester1";

    @BeforeEach
    void cleanUp() {
        // 테스트 전 Redis 데이터 초기화
        redisTemplate.delete(WAITING_KEY);
        redisTemplate.delete(ACTIVE_KEY);
        redisTemplate.delete(ACTIVE_EXPIRES_KEY);
        redisTemplate.delete(RESUME_SCORE_PREFIX + TEST_USER_ID);
    }

    @Test
    @DisplayName("대기열 진입 및 상태 조회 테스트")
    @WithMockUser(username = "tester1", roles = "USER")
    void joinAndStatusTest() throws Exception {
        // 1. 대기열 진입 (POST /api/queue/join)
        // 프로젝트 설정에 의해 응답 필드명이 SNAKE_CASE로 변환됨을 고려
        mockMvc.perform(post("/queue/join")
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user_id").value("tester1"))
                .andExpect(jsonPath("$.status").value("WAITING"))
                .andExpect(jsonPath("$.rank").value(1))
                .andExpect(jsonPath("$.poll_interval_seconds").value(2));

        // 2. 상태 조회 (GET /api/queue/status)
        mockMvc.perform(get("/queue/status"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rank").value(1))
                .andExpect(jsonPath("$.status").value("WAITING"));
    }

    @Test
    @DisplayName("입장 허용 상태 변화 테스트")
    @WithMockUser(username = "tester1", roles = "USER")
    void allowEntryTest() throws Exception {
        // 1. 먼저 줄을 선다
        mockMvc.perform(post("/queue/join")).andExpect(status().isOk());

        // 2. 관리자가 입장 허용 (서비스 로직 수동 호출)
        queueService.allowEntry(1);

        // 3. 상태 조회 시 ALLOWED로 변했는지 확인
        mockMvc.perform(get("/queue/status"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ALLOWED"))
                .andExpect(jsonPath("$.rank").value(-1));
    }

    @Test
    @DisplayName("명시적 퇴장 테스트")
    @WithMockUser(username = "tester1", roles = "USER")
    void leaveQueueTest() throws Exception {
        // 1. 줄을 서고 입장 허용
        mockMvc.perform(post("/queue/join")).andExpect(status().isOk());
        queueService.allowEntry(1);

        // 2. 퇴장 처리 (DELETE /api/queue/leave)
        mockMvc.perform(delete("/queue/leave"))
                .andExpect(status().isOk());

        // 3. 다시 조회하면 새로 줄을 서게 됨 (사용자 표시 순번은 1번)
        mockMvc.perform(get("/queue/status"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("WAITING"))
                .andExpect(jsonPath("$.rank").value(1));
    }

    @Test
    @DisplayName("legacy api-prefixed queue path remains compatible")
    @WithMockUser(username = "tester1", roles = "USER")
    void apiPrefixedQueuePathStillWorks() throws Exception {
        mockMvc.perform(post("/api/queue/join"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("WAITING"));
    }
}

package community.queue;

import community.queue.scheduler.QueueScheduler;
import community.queue.service.QueueService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.Execution;
import org.junit.jupiter.api.parallel.ExecutionMode;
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

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestPropertySource(properties = {
        "queue.admission.mode=FORCED",
        "spring.redis.database=15"
})
@Execution(ExecutionMode.SAME_THREAD)
class QueueControllerIntegrationTest {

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
    private static final String JOIN_USER_ID = "queue-join-user";
    private static final String ALLOW_USER_ID = "queue-allow-user";
    private static final String LEAVE_USER_ID = "queue-leave-user";
    private static final String LEGACY_USER_ID = "queue-legacy-user";
    private static final String[] TEST_USER_IDS = {
            JOIN_USER_ID,
            ALLOW_USER_ID,
            LEAVE_USER_ID,
            LEGACY_USER_ID
    };

    @BeforeEach
    void cleanUp() {
        redisTemplate.delete(WAITING_KEY);
        redisTemplate.delete(ACTIVE_KEY);
        redisTemplate.delete(ACTIVE_EXPIRES_KEY);
        for (String userId : TEST_USER_IDS) {
            redisTemplate.delete(RESUME_SCORE_PREFIX + userId);
        }
    }

    @AfterEach
    void cleanUpAfterEach() {
        cleanUp();
    }

    @Test
    @DisplayName("queue join and status keep user waiting in forced mode")
    @WithMockUser(username = JOIN_USER_ID, roles = "USER")
    void joinAndStatusTest() throws Exception {
        mockMvc.perform(post("/queue/join")
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user_id").value(JOIN_USER_ID))
                .andExpect(jsonPath("$.status").value("WAITING"))
                .andExpect(jsonPath("$.rank").value(1))
                .andExpect(jsonPath("$.poll_interval_seconds").value(2));

        mockMvc.perform(get("/queue/status"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rank").value(1))
                .andExpect(jsonPath("$.status").value("WAITING"));
    }

    @Test
    @DisplayName("manual queue admission changes status to allowed")
    @WithMockUser(username = ALLOW_USER_ID, roles = "USER")
    void allowEntryTest() throws Exception {
        mockMvc.perform(post("/queue/join")).andExpect(status().isOk());

        queueService.allowEntry(1);

        mockMvc.perform(get("/queue/status"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ALLOWED"))
                .andExpect(jsonPath("$.rank").value(-1));
    }

    @Test
    @DisplayName("leaving allowed queue state permits a fresh waiting join")
    @WithMockUser(username = LEAVE_USER_ID, roles = "USER")
    void leaveQueueTest() throws Exception {
        mockMvc.perform(post("/queue/join")).andExpect(status().isOk());
        queueService.allowEntry(1);

        mockMvc.perform(delete("/queue/leave"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/queue/status"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("WAITING"))
                .andExpect(jsonPath("$.rank").value(1));
    }

    @Test
    @DisplayName("legacy api-prefixed queue path remains compatible")
    @WithMockUser(username = LEGACY_USER_ID, roles = "USER")
    void apiPrefixedQueuePathStillWorks() throws Exception {
        mockMvc.perform(post("/api/queue/join"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("WAITING"));
    }
}

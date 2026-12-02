package community.facility.medical.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import community.facility.medical.dto.MedicalDto;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class MedicalImportJobServiceTest {
    private static final String STATUS_KEY = "medical:import:job:status";
    private static final String START_LOCK_KEY = "medical:import:job:start-lock";

    private final ObjectMapper objectMapper = new ObjectMapper();
    private MedicalService medicalService;
    private RedisTemplate<String, String> redisTemplate;
    private ValueOperations<String, String> valueOperations;
    private MedicalImportJobService service;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        medicalService = mock(MedicalService.class);
        redisTemplate = mock(RedisTemplate.class);
        valueOperations = mock(ValueOperations.class);
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        service = new MedicalImportJobService(medicalService, redisTemplate, objectMapper, 200, 120);
    }

    @AfterEach
    void tearDown() {
        service.shutdownExecutor();
    }

    @Test
    void startDoesNotPersistRunningWhenOnlyStartLockIsHeld() throws Exception {
        AtomicReference<String> savedStatusJson = new AtomicReference<>();
        doAnswer(invocation -> {
            savedStatusJson.set(invocation.getArgument(1));
            return null;
        }).when(valueOperations).set(eq(STATUS_KEY), anyString());
        when(valueOperations.setIfAbsent(eq(START_LOCK_KEY), anyString(), eq(120L), eq(TimeUnit.MINUTES)))
                .thenReturn(false);

        MedicalDto.ImportJobResponse response = service.start("Medical_Dataset.csv", "Medical_Location_Dataset.csv");

        assertThat(response.getStatus()).isEqualTo("IDLE");
        assertThat(response.getPhase()).isEqualTo("WAITING_LOCK");
        assertThat(response.getStartedAt()).isNull();
        assertThat(response.getMessage()).contains("시작 잠금");

        MedicalDto.ImportJobResponse persisted = objectMapper.readValue(
                savedStatusJson.get(),
                MedicalDto.ImportJobResponse.class
        );
        assertThat(persisted.getStatus()).isEqualTo("IDLE");
        assertThat(persisted.getPhase()).isEqualTo("WAITING_LOCK");
        verifyNoInteractions(medicalService);
    }

    @Test
    void startReturnsRunningSnapshotWhenStartLockMatchesActiveJob() throws Exception {
        MedicalDto.ImportJobResponse running = MedicalDto.ImportJobResponse.builder()
                .status("RUNNING")
                .phase("GEOCODING")
                .message("의료기관 좌표를 확인하는 중입니다.")
                .build();
        when(valueOperations.get(STATUS_KEY))
                .thenReturn(null, objectMapper.writeValueAsString(running));
        when(valueOperations.setIfAbsent(eq(START_LOCK_KEY), anyString(), eq(120L), eq(TimeUnit.MINUTES)))
                .thenReturn(false);

        MedicalDto.ImportJobResponse response = service.start("Medical_Dataset.csv", "Medical_Location_Dataset.csv");

        assertThat(response.getStatus()).isEqualTo("RUNNING");
        assertThat(response.getPhase()).isEqualTo("GEOCODING");
        verifyNoInteractions(medicalService);
    }

    @Test
    void importWorkerUsesSingleThreadAndBoundedQueue() {
        Object executor = ReflectionTestUtils.getField(service, "executor");

        assertThat(executor).isInstanceOf(ThreadPoolExecutor.class);
        ThreadPoolExecutor pool = (ThreadPoolExecutor) executor;
        assertThat(pool.getCorePoolSize()).isEqualTo(1);
        assertThat(pool.getMaximumPoolSize()).isEqualTo(1);
        assertThat(pool.getQueue().remainingCapacity()).isEqualTo(1);
    }
}

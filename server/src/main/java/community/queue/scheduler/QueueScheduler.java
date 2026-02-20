package community.queue.scheduler;

import community.queue.service.QueueService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 대기열 관리 스케줄러 (백그라운드 워커)
 * (일정 주기마다 대기열의 유저를 입장 허용 상태로 변경)
 */
@Slf4j
@Component
@EnableScheduling
@RequiredArgsConstructor
public class QueueScheduler {

    private final QueueService queueService;

    // 초당 입장 허용 인원 설정 (필요에 따라 조절 가능)
    private static final int ENTRY_COUNT_PER_SECOND = 10;

    /**
     * 1초마다 실행 (fixedDelay = 1000ms)
     * 대기열 상위 인원을 입장 허용(Active)으로 이동시킴
     */
    @Scheduled(fixedDelay = 1000)
    public void processQueue() {
        queueService.allowEntry(ENTRY_COUNT_PER_SECOND);
    }
}

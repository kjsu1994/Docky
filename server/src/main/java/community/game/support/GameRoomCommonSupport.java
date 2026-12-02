package community.game.support;

import community.member.dto.LevelDto;
import community.member.entity.Level;
import community.member.entity.Member;
import community.member.service.LevelService;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.UUID;

/**
 * 게임 4종 서비스(Tabletop·LasVegas·NoThanks·Video)의 공통 유틸리티.
 */
public final class GameRoomCommonSupport {
    public static final ZoneId KST = ZoneId.of("Asia/Seoul");
    public static final DateTimeFormatter TIME_FORMATTER = DateTimeFormatter.ISO_OFFSET_DATE_TIME;

    private GameRoomCommonSupport() {
    }

    public static String newEventId() {
        return UUID.randomUUID().toString();
    }

    public static String serverSentAt() {
        return OffsetDateTime.now(KST).format(TIME_FORMATTER);
    }

    public static LevelDto levelSnapshot(Member member, LevelService levelService) {
        Level level = member == null ? null : member.getLevel();
        return level == null ? null : levelService.toLevelDto(level);
    }

    /**
     * 활성 트랜잭션이 있으면 커밋 이후에 작업을 실행하고, 없으면(단위 테스트 등) 즉시 실행한다.
     */
    public static void runAfterCommit(Runnable task) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            task.run();
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                task.run();
            }
        });
    }
}

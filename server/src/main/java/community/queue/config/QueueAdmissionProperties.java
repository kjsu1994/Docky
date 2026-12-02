package community.queue.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "queue.admission")
public class QueueAdmissionProperties {
    public enum Mode {
        AUTO,
        FORCED,
        OFF
    }

    private Mode mode = Mode.AUTO;
    private int maxActiveUsers = 200;
    private int entryCountPerSecond = 10;
    private long activeTtlSeconds = 180;
    private long rejoinGraceSeconds = 60;
    private long averageProcessSeconds = 2;
    private long starvationWaitSeconds = 120;
    private long starvationBonusMillis = 30_000;
    private long activeCleanupBatchSize = 200;
    private long minPollIntervalSeconds = 2;
    private long maxPollIntervalSeconds = 8;

    public Mode getMode() {
        return mode == null ? Mode.AUTO : mode;
    }

    public boolean isForced() {
        return getMode() == Mode.FORCED;
    }

    public boolean isOff() {
        return getMode() == Mode.OFF;
    }

    public int getMaxActiveUsers() {
        return Math.max(1, maxActiveUsers);
    }

    public int getEntryCountPerSecond() {
        return Math.max(1, entryCountPerSecond);
    }

    public long getActiveTtlSeconds() {
        return Math.max(1L, activeTtlSeconds);
    }

    public long getRejoinGraceSeconds() {
        return Math.max(1L, rejoinGraceSeconds);
    }

    public long getAverageProcessSeconds() {
        return Math.max(1L, averageProcessSeconds);
    }

    public long getStarvationWaitSeconds() {
        return Math.max(1L, starvationWaitSeconds);
    }

    public long getStarvationBonusMillis() {
        return Math.max(0L, starvationBonusMillis);
    }

    public long getActiveCleanupBatchSize() {
        return Math.max(1L, activeCleanupBatchSize);
    }

    public long getMinPollIntervalSeconds() {
        return Math.max(1L, minPollIntervalSeconds);
    }

    public long getMaxPollIntervalSeconds() {
        return Math.max(getMinPollIntervalSeconds(), maxPollIntervalSeconds);
    }
}

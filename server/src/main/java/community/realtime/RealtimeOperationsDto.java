package community.realtime;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.List;

public class RealtimeOperationsDto {
    @Getter
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class SummaryResponse {
        private Integer minutes;
        private String sampledAt;
        private Boolean redisAvailable;
        private String readError;
        private Long totalEvents;
        private Long nonSuccessEvents;
        private Long fullSyncRequiredEvents;
        private List<Counter> counters;
        private LastFailure lastFailure;
    }

    @Getter
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Counter {
        private String operation;
        private String outcome;
        private String route;
        private Long count;
    }

    @Getter
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class LastFailure {
        private String operation;
        private String route;
        private String errorType;
        private String occurredAt;
    }
}

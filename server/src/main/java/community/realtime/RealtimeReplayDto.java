package community.realtime;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.List;

public class RealtimeReplayDto {
    @Getter
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Response {
        private String destination;
        private Integer limit;
        private String afterMessageId;
        private Boolean afterMessageIdFound;
        private Boolean fullSyncRequired;
        private String replayedAt;
        private Integer returnedCount;
        private List<Event> events;
    }

    @Getter
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Event {
        private String messageId;
        private String publishedAt;
        private String publisherId;
        private Object payload;
    }
}

package community.stats.dto;

import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.List;

public class StatsDto {

    @Getter
    @AllArgsConstructor
    public static class SummaryResponse {
        // Total member count
        private long totalMembers;
        // Total board count
        private long totalBoards;
        // Total comment count
        private long totalComments;
        // Today's unique visitors
        private long todayVisitors;
        // Active member count
        private long activeMembers;
        // Quit member count
        private long quitMembers;
    }

    @Getter
    @AllArgsConstructor
    public static class VisitorCompareResponse {
        // Today's unique visitors
        private long todayVisitors;
        // Yesterday's unique visitors
        private long yesterdayVisitors;
        // Day-over-day change in percent
        private double dayOverDayChangeRate;
    }

    @Getter
    @AllArgsConstructor
    public static class DashboardResponse {
        // Dashboard summary metrics
        private SummaryResponse summary;
        // Today's and yesterday's visitor comparison
        private VisitorCompareResponse visitorsCompare;
    }

    @Getter
    @AllArgsConstructor
    public static class TrendResponse {
        // Number of days included in the trend
        private int days;
        // Daily trend bucket list
        private List<DailyTrend> items;
    }

    @Getter
    @AllArgsConstructor
    public static class DailyTrend {
        // Date key (yyyy-MM-dd)
        private String date;
        // New board count on date
        private long newBoards;
        // New comment count on date
        private long newComments;
        // Unique visitors on date
        private long visitors;
    }

    @Getter
    @AllArgsConstructor
    public static class AnomalyEventResponse {
        private String metric;
        private String actorId;
        private long count;
        private double zScore;
        private long limit;
        private boolean limitExceeded;
        private boolean zScoreExceeded;
        private String detectedAt;
    }
}

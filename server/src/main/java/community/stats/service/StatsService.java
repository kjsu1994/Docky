package community.stats.service;

import community.board.repository.BoardRepository;
import community.comment.repository.CommentRepository;
import community.common.projection.DailyCountProjection;
import community.member.entity.Member;
import community.member.repository.MemberRepository;
import community.stats.dto.StatsDto;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Service
@RequiredArgsConstructor
@Slf4j
public class StatsService {
    private static final DateTimeFormatter REDIS_DATE_KEY_FORMAT = DateTimeFormatter.BASIC_ISO_DATE;
    private static final DateTimeFormatter RESPONSE_DATE_FORMAT = DateTimeFormatter.ISO_LOCAL_DATE;
    private static final String DAILY_VISITOR_KEY_PREFIX = "stats:visitors:";
    private static final long DASHBOARD_CACHE_TTL_MILLIS = 5_000L;

    private final MemberRepository memberRepository;
    private final BoardRepository boardRepository;
    private final CommentRepository commentRepository;
    private final RedisTemplate<String, String> redisTemplate;
    private final Object dashboardCacheLock = new Object();
    private final Object trendCacheLock = new Object();
    private volatile CachedValue<StatsDto.SummaryResponse> summaryCache;
    private volatile CachedValue<StatsDto.VisitorCompareResponse> visitorCompareCache;
    private final Map<Integer, CachedValue<StatsDto.TrendResponse>> trendCache = new ConcurrentHashMap<>();

    public StatsDto.DashboardResponse getDashboard() {
        long now = System.currentTimeMillis();
        CachedValue<StatsDto.SummaryResponse> summary = summaryCache;
        CachedValue<StatsDto.VisitorCompareResponse> visitorCompare = visitorCompareCache;
        if (isFresh(summary, now) && isFresh(visitorCompare, now)) {
            return new StatsDto.DashboardResponse(summary.value, visitorCompare.value);
        }

        synchronized (dashboardCacheLock) {
            summary = summaryCache;
            visitorCompare = visitorCompareCache;
            boolean summaryFresh = isFresh(summary, now);
            boolean visitorCompareFresh = isFresh(visitorCompare, now);
            if (!summaryFresh || !visitorCompareFresh) {
                LocalDate today = LocalDate.now();
                long todayVisitors = getDailyVisitorCount(today);

                if (!summaryFresh) {
                    StatsDto.SummaryResponse response = loadSummary(todayVisitors);
                    summary = new CachedValue<>(response, now + DASHBOARD_CACHE_TTL_MILLIS);
                    summaryCache = summary;
                }
                if (!visitorCompareFresh) {
                    long yesterdayVisitors = getDailyVisitorCount(today.minusDays(1));
                    StatsDto.VisitorCompareResponse response = loadVisitorCompare(todayVisitors, yesterdayVisitors);
                    visitorCompare = new CachedValue<>(response, now + DASHBOARD_CACHE_TTL_MILLIS);
                    visitorCompareCache = visitorCompare;
                }
            }
            return new StatsDto.DashboardResponse(summary.value, visitorCompare.value);
        }
    }

    public StatsDto.SummaryResponse getSummary() {
        long now = System.currentTimeMillis();
        CachedValue<StatsDto.SummaryResponse> cached = summaryCache;
        if (isFresh(cached, now)) {
            return cached.value;
        }

        synchronized (dashboardCacheLock) {
            cached = summaryCache;
            if (isFresh(cached, now)) {
                return cached.value;
            }
            StatsDto.SummaryResponse response = loadSummary();
            summaryCache = new CachedValue<>(response, now + DASHBOARD_CACHE_TTL_MILLIS);
            return response;
        }
    }

    private StatsDto.SummaryResponse loadSummary() {
        return loadSummary(getDailyVisitorCount(LocalDate.now()));
    }

    private StatsDto.SummaryResponse loadSummary(long todayVisitors) {
        long totalMembers = memberRepository.count();
        long totalBoards = boardRepository.count();
        long totalComments = commentRepository.count();

        long activeMembers = memberRepository.countByMemberStatus(Member.MemberStatus.MEMBER_ACTIVE);
        long quitMembers = memberRepository.countByMemberStatus(Member.MemberStatus.MEMBER_QUIT);

        return new StatsDto.SummaryResponse(
                totalMembers,
                totalBoards,
                totalComments,
                todayVisitors,
                activeMembers,
                quitMembers
        );
    }

    public StatsDto.VisitorCompareResponse getVisitorCompare() {
        long now = System.currentTimeMillis();
        CachedValue<StatsDto.VisitorCompareResponse> cached = visitorCompareCache;
        if (isFresh(cached, now)) {
            return cached.value;
        }

        synchronized (dashboardCacheLock) {
            cached = visitorCompareCache;
            if (isFresh(cached, now)) {
                return cached.value;
            }
            StatsDto.VisitorCompareResponse response = loadVisitorCompare();
            visitorCompareCache = new CachedValue<>(response, now + DASHBOARD_CACHE_TTL_MILLIS);
            return response;
        }
    }

    private StatsDto.VisitorCompareResponse loadVisitorCompare() {
        LocalDate today = LocalDate.now();
        long todayVisitors = getDailyVisitorCount(today);
        long yesterdayVisitors = getDailyVisitorCount(today.minusDays(1));
        return loadVisitorCompare(todayVisitors, yesterdayVisitors);
    }

    private StatsDto.VisitorCompareResponse loadVisitorCompare(long todayVisitors, long yesterdayVisitors) {
        double dayOverDayChangeRate = calculateChangeRate(todayVisitors, yesterdayVisitors);

        return new StatsDto.VisitorCompareResponse(todayVisitors, yesterdayVisitors, dayOverDayChangeRate);
    }

    public StatsDto.TrendResponse getTrend(int days) {
        long now = System.currentTimeMillis();
        CachedValue<StatsDto.TrendResponse> cached = trendCache.get(days);
        if (isFresh(cached, now)) {
            return cached.value;
        }

        synchronized (trendCacheLock) {
            cached = trendCache.get(days);
            if (isFresh(cached, now)) {
                return cached.value;
            }
            StatsDto.TrendResponse response = loadTrend(days);
            trendCache.put(days, new CachedValue<>(response, now + DASHBOARD_CACHE_TTL_MILLIS));
            return response;
        }
    }

    private StatsDto.TrendResponse loadTrend(int days) {
        List<StatsDto.DailyTrend> items = new ArrayList<>();
        LocalDate today = LocalDate.now();
        LocalDateTime startDateTime = today.minusDays(days - 1L).atStartOfDay();
        LocalDateTime endDateTime = today.plusDays(1).atStartOfDay();
        Map<LocalDate, Long> boardCounts = toDailyCountMap(
                boardRepository.countDailyCreatedAtBetween(startDateTime, endDateTime)
        );
        Map<LocalDate, Long> commentCounts = toDailyCountMap(
                commentRepository.countDailyCreatedAtBetween(startDateTime, endDateTime)
        );

        // Oldest to newest ordering for chart rendering
        for (int i = days - 1; i >= 0; i--) {
            LocalDate date = today.minusDays(i);
            long newBoards = boardCounts.getOrDefault(date, 0L);
            long newComments = commentCounts.getOrDefault(date, 0L);
            long visitors = getDailyVisitorCount(date);

            items.add(new StatsDto.DailyTrend(
                    date.format(RESPONSE_DATE_FORMAT),
                    newBoards,
                    newComments,
                    visitors
            ));
        }

        return new StatsDto.TrendResponse(days, items);
    }

    private Map<LocalDate, Long> toDailyCountMap(List<DailyCountProjection> rows) {
        Map<LocalDate, Long> counts = new HashMap<>();
        for (DailyCountProjection row : rows) {
            if (row.getBucketYear() == null || row.getBucketMonth() == null || row.getBucketDay() == null) {
                continue;
            }
            LocalDate date = LocalDate.of(row.getBucketYear(), row.getBucketMonth(), row.getBucketDay());
            counts.merge(date, row.getTotalCount() == null ? 0L : row.getTotalCount(), Long::sum);
        }
        return counts;
    }

    private long getDailyVisitorCount(LocalDate date) {
        String key = DAILY_VISITOR_KEY_PREFIX + date.format(REDIS_DATE_KEY_FORMAT);
        try {
            Long visitors = redisTemplate.opsForSet().size(key);
            return visitors == null ? 0L : visitors;
        } catch (RuntimeException redisError) {
            log.warn("Visitor count Redis lookup failed. date={}", date, redisError);
            return 0L;
        }
    }

    private boolean isFresh(CachedValue<?> cached, long now) {
        return cached != null && cached.expiresAtMillis > now;
    }

    private double calculateChangeRate(long current, long previous) {
        if (previous == 0L) {
            return current == 0L ? 0.0 : 100.0;
        }
        return ((double) (current - previous) / previous) * 100.0;
    }

    private static class CachedValue<T> {
        private final T value;
        private final long expiresAtMillis;

        private CachedValue(T value, long expiresAtMillis) {
            this.value = value;
            this.expiresAtMillis = expiresAtMillis;
        }
    }
}

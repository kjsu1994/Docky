package community.stats.service;

import community.board.repository.BoardRepository;
import community.comment.repository.CommentRepository;
import community.common.projection.DailyCountProjection;
import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;
import community.member.entity.Member;
import community.member.repository.MemberRepository;
import community.stats.dto.StatsDto;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
@Slf4j
public class StatsService {
    private static final DateTimeFormatter REDIS_DATE_KEY_FORMAT = DateTimeFormatter.BASIC_ISO_DATE;
    private static final DateTimeFormatter RESPONSE_DATE_FORMAT = DateTimeFormatter.ISO_LOCAL_DATE;
    private static final String DAILY_VISITOR_KEY_PREFIX = "stats:visitors:";
    private static final long DASHBOARD_CACHE_TTL_MILLIS = 30_000L;
    private static final int TREND_CACHE_MAX_SIZE = 64;
    private static final int TREND_DAYS_MIN = 1;
    private static final int TREND_DAYS_MAX = 365;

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
        long totalBoards = boardRepository.count();
        long totalComments = commentRepository.count();

        long totalMembers = 0L;
        long activeMembers = 0L;
        long quitMembers = 0L;
        List<Object[]> grouped = memberRepository.countGroupedByMemberStatus();
        if (grouped != null && !grouped.isEmpty()) {
            for (Object[] row : grouped) {
                if (row == null || row.length < 2 || row[1] == null) {
                    continue;
                }
                long count = ((Number) row[1]).longValue();
                totalMembers += count;
                if (row[0] == Member.MemberStatus.MEMBER_ACTIVE) {
                    activeMembers = count;
                } else if (row[0] == Member.MemberStatus.MEMBER_QUIT) {
                    quitMembers = count;
                }
            }
        } else {
            totalMembers = memberRepository.count();
            activeMembers = memberRepository.countByMemberStatus(Member.MemberStatus.MEMBER_ACTIVE);
            quitMembers = memberRepository.countByMemberStatus(Member.MemberStatus.MEMBER_QUIT);
        }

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
        int normalizedDays = normalizeTrendDays(days);
        long now = System.currentTimeMillis();
        CachedValue<StatsDto.TrendResponse> cached = trendCache.get(normalizedDays);
        if (isFresh(cached, now)) {
            return cached.value;
        }

        synchronized (trendCacheLock) {
            cached = trendCache.get(normalizedDays);
            if (isFresh(cached, now)) {
                return cached.value;
            }
            trimTrendCache(now, normalizedDays);
            StatsDto.TrendResponse response = loadTrend(normalizedDays);
            trendCache.put(normalizedDays, new CachedValue<>(response, now + DASHBOARD_CACHE_TTL_MILLIS));
            return response;
        }
    }

    private int normalizeTrendDays(int days) {
        if (days < TREND_DAYS_MIN || days > TREND_DAYS_MAX) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        return days;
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
        List<LocalDate> trendDates = new ArrayList<>();
        for (int i = days - 1; i >= 0; i--) {
            trendDates.add(today.minusDays(i));
        }
        Map<LocalDate, Long> visitorCounts = getDailyVisitorCounts(trendDates);

        // Oldest to newest ordering for chart rendering
        for (LocalDate date : trendDates) {
            long newBoards = boardCounts.getOrDefault(date, 0L);
            long newComments = commentCounts.getOrDefault(date, 0L);
            long visitors = visitorCounts.getOrDefault(date, 0L);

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
        String key = dailyVisitorKey(date);
        try {
            Long visitors = redisTemplate.opsForSet().size(key);
            return visitors == null ? 0L : visitors;
        } catch (RuntimeException redisError) {
            log.warn("Visitor count Redis lookup failed. date={}", date, redisError);
            return 0L;
        }
    }

    private Map<LocalDate, Long> getDailyVisitorCounts(List<LocalDate> dates) {
        Map<LocalDate, Long> counts = new HashMap<>();
        if (dates.isEmpty()) {
            return counts;
        }

        try {
            List<Object> results = redisTemplate.executePipelined((RedisCallback<Object>) connection -> {
                for (LocalDate date : dates) {
                    connection.sCard(rawDailyVisitorKey(date));
                }
                return null;
            });
            if (results != null && results.size() == dates.size()) {
                for (int i = 0; i < dates.size(); i++) {
                    counts.put(dates.get(i), toVisitorCount(results.get(i)));
                }
                return counts;
            }
        } catch (RuntimeException redisError) {
            log.warn("Visitor trend Redis pipeline lookup failed. days={}", dates.size(), redisError);
        }

        for (LocalDate date : dates) {
            counts.put(date, getDailyVisitorCount(date));
        }
        return counts;
    }

    private String dailyVisitorKey(LocalDate date) {
        return DAILY_VISITOR_KEY_PREFIX + date.format(REDIS_DATE_KEY_FORMAT);
    }

    private byte[] rawDailyVisitorKey(LocalDate date) {
        return dailyVisitorKey(date).getBytes(StandardCharsets.UTF_8);
    }

    private long toVisitorCount(Object value) {
        return value instanceof Number ? ((Number) value).longValue() : 0L;
    }

    private boolean isFresh(CachedValue<?> cached, long now) {
        return cached != null && cached.expiresAtMillis > now;
    }

    private void trimTrendCache(long now, int nextDays) {
        trendCache.entrySet().removeIf(entry -> !isFresh(entry.getValue(), now));
        if (trendCache.size() >= TREND_CACHE_MAX_SIZE && !trendCache.containsKey(nextDays)) {
            trendCache.clear();
        }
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

package community.stats.service;

import community.board.repository.BoardRepository;
import community.comment.repository.CommentRepository;
import community.member.entity.Member;
import community.member.repository.MemberRepository;
import community.stats.dto.StatsDto;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
public class StatsService {
    private static final DateTimeFormatter REDIS_DATE_KEY_FORMAT = DateTimeFormatter.BASIC_ISO_DATE;
    private static final DateTimeFormatter RESPONSE_DATE_FORMAT = DateTimeFormatter.ISO_LOCAL_DATE;
    private static final String DAILY_VISITOR_KEY_PREFIX = "stats:visitors:";

    private final MemberRepository memberRepository;
    private final BoardRepository boardRepository;
    private final CommentRepository commentRepository;
    private final RedisTemplate<String, String> redisTemplate;

    public StatsDto.SummaryResponse getSummary() {
        long totalMembers = memberRepository.count();
        long totalBoards = boardRepository.count();
        long totalComments = commentRepository.count();
        long todayVisitors = getDailyVisitorCount(LocalDate.now());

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
        long todayVisitors = getDailyVisitorCount(LocalDate.now());
        long yesterdayVisitors = getDailyVisitorCount(LocalDate.now().minusDays(1));
        double dayOverDayChangeRate = calculateChangeRate(todayVisitors, yesterdayVisitors);

        return new StatsDto.VisitorCompareResponse(todayVisitors, yesterdayVisitors, dayOverDayChangeRate);
    }

    public StatsDto.TrendResponse getTrend(int days) {
        List<StatsDto.DailyTrend> items = new ArrayList<>();
        LocalDate today = LocalDate.now();

        // Oldest to newest ordering for chart rendering
        for (int i = days - 1; i >= 0; i--) {
            LocalDate date = today.minusDays(i);
            LocalDateTime startDateTime = date.atStartOfDay();
            LocalDateTime endDateTime = date.plusDays(1).atStartOfDay();

            long newBoards = boardRepository.countByCreatedAtBetween(startDateTime, endDateTime);
            long newComments = commentRepository.countByCreatedAtBetween(startDateTime, endDateTime);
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

    private long getDailyVisitorCount(LocalDate date) {
        String key = DAILY_VISITOR_KEY_PREFIX + date.format(REDIS_DATE_KEY_FORMAT);
        Long visitors = redisTemplate.opsForSet().size(key);
        return visitors == null ? 0L : visitors;
    }

    private double calculateChangeRate(long current, long previous) {
        if (previous == 0L) {
            return current == 0L ? 0.0 : 100.0;
        }
        return ((double) (current - previous) / previous) * 100.0;
    }
}

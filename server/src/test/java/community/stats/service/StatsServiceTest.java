package community.stats.service;

import community.board.repository.BoardRepository;
import community.comment.repository.CommentRepository;
import community.common.projection.DailyCountProjection;
import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;
import community.member.entity.Member;
import community.member.repository.MemberRepository;
import community.stats.dto.StatsDto;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.SetOperations;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class StatsServiceTest {

    @Test
    void summaryUsesShortInstanceCache() {
        MemberRepository memberRepository = mock(MemberRepository.class);
        BoardRepository boardRepository = mock(BoardRepository.class);
        CommentRepository commentRepository = mock(CommentRepository.class);
        RedisTemplate<String, String> redisTemplate = mockRedisTemplate();
        StatsService statsService = new StatsService(memberRepository, boardRepository, commentRepository, redisTemplate);

        when(memberRepository.count()).thenReturn(10L);
        when(boardRepository.count()).thenReturn(20L);
        when(commentRepository.count()).thenReturn(30L);
        when(memberRepository.countByMemberStatus(Member.MemberStatus.MEMBER_ACTIVE)).thenReturn(8L);
        when(memberRepository.countByMemberStatus(Member.MemberStatus.MEMBER_QUIT)).thenReturn(2L);

        StatsDto.SummaryResponse first = statsService.getSummary();
        StatsDto.SummaryResponse second = statsService.getSummary();

        assertThat(second).isSameAs(first);
        assertThat(first.getTotalMembers()).isEqualTo(10L);
        verify(memberRepository, times(1)).count();
        verify(boardRepository, times(1)).count();
        verify(commentRepository, times(1)).count();
        verify(memberRepository, times(1)).countByMemberStatus(Member.MemberStatus.MEMBER_ACTIVE);
        verify(memberRepository, times(1)).countByMemberStatus(Member.MemberStatus.MEMBER_QUIT);
    }

    @Test
    @SuppressWarnings("unchecked")
    void visitorCompareUsesShortInstanceCache() {
        MemberRepository memberRepository = mock(MemberRepository.class);
        BoardRepository boardRepository = mock(BoardRepository.class);
        CommentRepository commentRepository = mock(CommentRepository.class);
        RedisTemplate<String, String> redisTemplate = mock(RedisTemplate.class);
        SetOperations<String, String> setOperations = mock(SetOperations.class);
        StatsService statsService = new StatsService(memberRepository, boardRepository, commentRepository, redisTemplate);

        when(redisTemplate.opsForSet()).thenReturn(setOperations);
        when(setOperations.size(anyString())).thenReturn(10L, 8L);

        StatsDto.VisitorCompareResponse first = statsService.getVisitorCompare();
        StatsDto.VisitorCompareResponse second = statsService.getVisitorCompare();

        assertThat(second).isSameAs(first);
        assertThat(first.getTodayVisitors()).isEqualTo(10L);
        assertThat(first.getYesterdayVisitors()).isEqualTo(8L);
        verify(setOperations, times(2)).size(anyString());
    }

    @Test
    @SuppressWarnings("unchecked")
    void dashboardCombinesSummaryAndVisitorCompareWithSharedTodayVisitorLookup() {
        MemberRepository memberRepository = mock(MemberRepository.class);
        BoardRepository boardRepository = mock(BoardRepository.class);
        CommentRepository commentRepository = mock(CommentRepository.class);
        RedisTemplate<String, String> redisTemplate = mock(RedisTemplate.class);
        SetOperations<String, String> setOperations = mock(SetOperations.class);
        StatsService statsService = new StatsService(memberRepository, boardRepository, commentRepository, redisTemplate);

        when(memberRepository.count()).thenReturn(10L);
        when(boardRepository.count()).thenReturn(20L);
        when(commentRepository.count()).thenReturn(30L);
        when(memberRepository.countByMemberStatus(Member.MemberStatus.MEMBER_ACTIVE)).thenReturn(8L);
        when(memberRepository.countByMemberStatus(Member.MemberStatus.MEMBER_QUIT)).thenReturn(2L);
        when(redisTemplate.opsForSet()).thenReturn(setOperations);
        when(setOperations.size(anyString())).thenReturn(12L, 9L);

        StatsDto.DashboardResponse response = statsService.getDashboard();

        assertThat(response.getSummary().getTodayVisitors()).isEqualTo(12L);
        assertThat(response.getVisitorsCompare().getTodayVisitors()).isEqualTo(12L);
        assertThat(response.getVisitorsCompare().getYesterdayVisitors()).isEqualTo(9L);
        verify(setOperations, times(2)).size(anyString());
        verify(memberRepository, times(1)).count();
        verify(boardRepository, times(1)).count();
        verify(commentRepository, times(1)).count();
    }

    @Test
    @SuppressWarnings("unchecked")
    void dashboardKeepsSummaryAvailableWhenRedisVisitorCountFails() {
        MemberRepository memberRepository = mock(MemberRepository.class);
        BoardRepository boardRepository = mock(BoardRepository.class);
        CommentRepository commentRepository = mock(CommentRepository.class);
        RedisTemplate<String, String> redisTemplate = mock(RedisTemplate.class);
        SetOperations<String, String> setOperations = mock(SetOperations.class);
        StatsService statsService = new StatsService(memberRepository, boardRepository, commentRepository, redisTemplate);

        when(memberRepository.count()).thenReturn(10L);
        when(boardRepository.count()).thenReturn(20L);
        when(commentRepository.count()).thenReturn(30L);
        when(memberRepository.countByMemberStatus(Member.MemberStatus.MEMBER_ACTIVE)).thenReturn(8L);
        when(memberRepository.countByMemberStatus(Member.MemberStatus.MEMBER_QUIT)).thenReturn(2L);
        when(redisTemplate.opsForSet()).thenReturn(setOperations);
        when(setOperations.size(anyString())).thenThrow(new RuntimeException("redis down"));

        StatsDto.DashboardResponse response = statsService.getDashboard();

        assertThat(response.getSummary().getTotalMembers()).isEqualTo(10L);
        assertThat(response.getSummary().getTotalBoards()).isEqualTo(20L);
        assertThat(response.getSummary().getTotalComments()).isEqualTo(30L);
        assertThat(response.getSummary().getTodayVisitors()).isZero();
        assertThat(response.getVisitorsCompare().getTodayVisitors()).isZero();
        assertThat(response.getVisitorsCompare().getYesterdayVisitors()).isZero();
        verify(setOperations, times(2)).size(anyString());
    }

    @Test
    void trendUsesShortInstanceCacheByDays() {
        MemberRepository memberRepository = mock(MemberRepository.class);
        BoardRepository boardRepository = mock(BoardRepository.class);
        CommentRepository commentRepository = mock(CommentRepository.class);
        RedisTemplate<String, String> redisTemplate = mockRedisTemplate();
        StatsService statsService = new StatsService(memberRepository, boardRepository, commentRepository, redisTemplate);
        LocalDate today = LocalDate.now();

        when(boardRepository.countDailyCreatedAtBetween(any(LocalDateTime.class), any(LocalDateTime.class)))
                .thenReturn(List.of(dailyCount(today.minusDays(1), 3L), dailyCount(today, 1L)));
        when(commentRepository.countDailyCreatedAtBetween(any(LocalDateTime.class), any(LocalDateTime.class)))
                .thenReturn(List.of(dailyCount(today.minusDays(1), 4L), dailyCount(today, 2L)));

        StatsDto.TrendResponse first = statsService.getTrend(2);
        StatsDto.TrendResponse second = statsService.getTrend(2);

        assertThat(second).isSameAs(first);
        assertThat(first.getItems()).hasSize(2);
        assertThat(first.getItems()).extracting(StatsDto.DailyTrend::getNewBoards).containsExactly(3L, 1L);
        assertThat(first.getItems()).extracting(StatsDto.DailyTrend::getNewComments).containsExactly(4L, 2L);
        verify(boardRepository, times(1)).countDailyCreatedAtBetween(any(LocalDateTime.class), any(LocalDateTime.class));
        verify(commentRepository, times(1)).countDailyCreatedAtBetween(any(LocalDateTime.class), any(LocalDateTime.class));
    }

    @Test
    @SuppressWarnings("unchecked")
    void trendPipelinesVisitorCountsForRequestedDates() {
        MemberRepository memberRepository = mock(MemberRepository.class);
        BoardRepository boardRepository = mock(BoardRepository.class);
        CommentRepository commentRepository = mock(CommentRepository.class);
        RedisTemplate<String, String> redisTemplate = mock(RedisTemplate.class);
        SetOperations<String, String> setOperations = mock(SetOperations.class);
        StatsService statsService = new StatsService(memberRepository, boardRepository, commentRepository, redisTemplate);

        when(redisTemplate.opsForSet()).thenReturn(setOperations);
        when(redisTemplate.executePipelined(any(RedisCallback.class))).thenReturn(List.of(7L, 8L, 9L));
        when(boardRepository.countDailyCreatedAtBetween(any(LocalDateTime.class), any(LocalDateTime.class)))
                .thenReturn(List.of());
        when(commentRepository.countDailyCreatedAtBetween(any(LocalDateTime.class), any(LocalDateTime.class)))
                .thenReturn(List.of());

        StatsDto.TrendResponse response = statsService.getTrend(3);

        assertThat(response.getItems()).extracting(StatsDto.DailyTrend::getVisitors).containsExactly(7L, 8L, 9L);
        verify(redisTemplate).executePipelined(any(RedisCallback.class));
        verify(setOperations, never()).size(anyString());
    }

    @Test
    @SuppressWarnings("unchecked")
    void trendCacheResetsWhenKeySpaceExceedsSafetyLimit() {
        MemberRepository memberRepository = mock(MemberRepository.class);
        BoardRepository boardRepository = mock(BoardRepository.class);
        CommentRepository commentRepository = mock(CommentRepository.class);
        RedisTemplate<String, String> redisTemplate = mockRedisTemplate();
        StatsService statsService = new StatsService(memberRepository, boardRepository, commentRepository, redisTemplate);

        when(boardRepository.countDailyCreatedAtBetween(any(LocalDateTime.class), any(LocalDateTime.class)))
                .thenReturn(List.of());
        when(commentRepository.countDailyCreatedAtBetween(any(LocalDateTime.class), any(LocalDateTime.class)))
                .thenReturn(List.of());

        for (int days = 1; days <= 64; days++) {
            statsService.getTrend(days);
        }

        Map<Integer, ?> trendCache = (Map<Integer, ?>) ReflectionTestUtils.getField(statsService, "trendCache");
        assertThat(trendCache).isNotNull();
        assertThat(trendCache).hasSize(64);

        statsService.getTrend(65);

        assertThat(trendCache).hasSize(1);
        assertThat(trendCache).containsKey(65);
    }

    @Test
    void trendRejectsOutOfRangeDaysBeforeRepositoryLookup() {
        MemberRepository memberRepository = mock(MemberRepository.class);
        BoardRepository boardRepository = mock(BoardRepository.class);
        CommentRepository commentRepository = mock(CommentRepository.class);
        RedisTemplate<String, String> redisTemplate = mockRedisTemplate();
        StatsService statsService = new StatsService(memberRepository, boardRepository, commentRepository, redisTemplate);

        assertThatThrownBy(() -> statsService.getTrend(0))
                .isInstanceOfSatisfying(BusinessLogicException.class, exception ->
                        assertThat(exception.getExceptionCode()).isEqualTo(ExceptionCode.INVALID_INPUT_VALUE));
        assertThatThrownBy(() -> statsService.getTrend(366))
                .isInstanceOfSatisfying(BusinessLogicException.class, exception ->
                        assertThat(exception.getExceptionCode()).isEqualTo(ExceptionCode.INVALID_INPUT_VALUE));

        verify(boardRepository, times(0)).countDailyCreatedAtBetween(any(LocalDateTime.class), any(LocalDateTime.class));
        verify(commentRepository, times(0)).countDailyCreatedAtBetween(any(LocalDateTime.class), any(LocalDateTime.class));
    }

    @Test
    void dashboardDoesNotWaitForSlowTrendCacheRefresh() throws Exception {
        MemberRepository memberRepository = mock(MemberRepository.class);
        BoardRepository boardRepository = mock(BoardRepository.class);
        CommentRepository commentRepository = mock(CommentRepository.class);
        RedisTemplate<String, String> redisTemplate = mockRedisTemplate();
        StatsService statsService = new StatsService(memberRepository, boardRepository, commentRepository, redisTemplate);
        CountDownLatch trendStarted = new CountDownLatch(1);
        CountDownLatch releaseTrend = new CountDownLatch(1);
        ExecutorService trendExecutor = Executors.newSingleThreadExecutor();
        ExecutorService dashboardExecutor = Executors.newSingleThreadExecutor();

        when(memberRepository.count()).thenReturn(10L);
        when(boardRepository.count()).thenReturn(20L);
        when(commentRepository.count()).thenReturn(30L);
        when(memberRepository.countByMemberStatus(Member.MemberStatus.MEMBER_ACTIVE)).thenReturn(8L);
        when(memberRepository.countByMemberStatus(Member.MemberStatus.MEMBER_QUIT)).thenReturn(2L);
        when(boardRepository.countDailyCreatedAtBetween(any(LocalDateTime.class), any(LocalDateTime.class)))
                .thenAnswer(invocation -> {
                    trendStarted.countDown();
                    assertThat(releaseTrend.await(2, TimeUnit.SECONDS)).isTrue();
                    return List.of();
                });
        when(commentRepository.countDailyCreatedAtBetween(any(LocalDateTime.class), any(LocalDateTime.class)))
                .thenReturn(List.of());

        try {
            Future<StatsDto.TrendResponse> trendFuture = trendExecutor.submit(() -> statsService.getTrend(30));
            assertThat(trendStarted.await(1, TimeUnit.SECONDS)).isTrue();

            Future<StatsDto.DashboardResponse> dashboardFuture = dashboardExecutor.submit(statsService::getDashboard);
            StatsDto.DashboardResponse dashboard = dashboardFuture.get(500, TimeUnit.MILLISECONDS);

            assertThat(dashboard.getSummary().getTotalMembers()).isEqualTo(10L);
            assertThat(dashboard.getSummary().getTotalBoards()).isEqualTo(20L);
            releaseTrend.countDown();
            assertThat(trendFuture.get(1, TimeUnit.SECONDS).getItems()).hasSize(30);
        } finally {
            releaseTrend.countDown();
            trendExecutor.shutdownNow();
            dashboardExecutor.shutdownNow();
        }
    }

    private DailyCountProjection dailyCount(LocalDate date, long totalCount) {
        return new DailyCountProjection() {
            @Override
            public Integer getBucketYear() {
                return date.getYear();
            }

            @Override
            public Integer getBucketMonth() {
                return date.getMonthValue();
            }

            @Override
            public Integer getBucketDay() {
                return date.getDayOfMonth();
            }

            @Override
            public Long getTotalCount() {
                return totalCount;
            }
        };
    }

    @SuppressWarnings("unchecked")
    private RedisTemplate<String, String> mockRedisTemplate() {
        RedisTemplate<String, String> redisTemplate = mock(RedisTemplate.class);
        SetOperations<String, String> setOperations = mock(SetOperations.class);
        when(redisTemplate.opsForSet()).thenReturn(setOperations);
        when(setOperations.size(anyString())).thenReturn(0L);
        return redisTemplate;
    }
}

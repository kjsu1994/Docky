package community.performance;

import com.amazonaws.services.s3.AmazonS3Client;
import community.admin.notification.service.AdminNotificationService;
import community.board.dto.BoardDto;
import community.board.entity.Board;
import community.board.repository.BoardRepository;
import community.board.service.BoardService;
import community.board.service.RankingScoreService;
import community.config.StreamingProperties;
import community.member.dto.LevelDto;
import community.member.entity.Level;
import community.member.entity.Member;
import community.member.repository.LevelExperienceLedgerRepository;
import community.member.repository.LevelRepository;
import community.member.service.LevelService;
import community.member.service.MemberService;
import community.queue.config.QueueAdmissionProperties;
import community.queue.service.QueueService;
import community.stats.admin.AdminAnomalyDto;
import community.stats.admin.AdminAnomalyService;
import community.stats.entity.AnomalyRule;
import community.stats.repository.AnomalyActionLogRepository;
import community.stats.repository.AnomalyIncidentRepository;
import community.stats.repository.AnomalyRuleRepository;
import community.stats.service.AnomalyDetectionService;
import community.streaming.entity.StreamingVideo;
import community.streaming.repository.StreamingVideoRepository;
import community.streaming.service.StreamingProcessingService;
import community.streaming.service.StreamingStorageService;
import community.streaming.service.StreamingVideoService;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.redis.core.DefaultTypedTuple;
import org.springframework.data.redis.core.RedisOperations;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.SessionCallback;
import org.springframework.data.redis.core.SetOperations;
import org.springframework.data.redis.core.ZSetOperations;

import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@SuppressWarnings("unchecked")
class Phase2HotPathOptimizationTest {

    @Test
    void levelRankDtosUsesSingleProjectionAndCachesResult() {
        LevelRepository levelRepository = mock(LevelRepository.class);
        LevelExperienceLedgerRepository ledgerRepository = mock(LevelExperienceLedgerRepository.class);
        LevelService levelService = new LevelService(levelRepository, ledgerRepository);

        LevelRepository.LevelRankProjection row = mock(LevelRepository.LevelRankProjection.class);
        when(row.getLevelId()).thenReturn(1L);
        when(row.getMemberId()).thenReturn(7L);
        when(row.getUserName()).thenReturn("tester");
        when(row.getProfileUrl()).thenReturn("/api/image/view?path=profile/a.png");
        when(row.getLevel()).thenReturn(5);
        when(row.getLevelExp()).thenReturn(40);
        when(row.getTotalExp()).thenReturn(720);
        when(row.getRequiredExp()).thenReturn(850);

        when(levelRepository.findRankRows(any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(row), PageRequest.of(0, 10), 1));

        List<LevelDto> first = levelService.levelRankDtos(PageRequest.of(0, 10));
        List<LevelDto> second = levelService.levelRankDtos(PageRequest.of(0, 10));

        assertThat(first).hasSize(1);
        assertThat(second).hasSize(1);
        assertThat(first.get(0).getMemberId()).isEqualTo(7L);
        verify(levelRepository, times(1)).findRankRows(any(Pageable.class));
        verify(levelRepository, never()).findAll(any(Pageable.class));
    }

    @Test
    void memberlevelSkipsFullLedgerSumWhenAlreadySynced() {
        LevelRepository levelRepository = mock(LevelRepository.class);
        LevelExperienceLedgerRepository ledgerRepository = mock(LevelExperienceLedgerRepository.class);
        LevelService levelService = new LevelService(levelRepository, ledgerRepository);

        Member member = new Member();
        member.setMemberId(9L);
        member.setName("alpha");
        member.setBoardCount(3);
        Level level = new Level();
        level.setUserName("alpha");
        level.setTotalExp(54);
        when(levelRepository.findByMemberMemberId(9L)).thenReturn(level);

        Level resolved = levelService.memberlevel(member);

        assertThat(resolved.getTotalExp()).isEqualTo(54);
        verify(ledgerRepository, never()).sumGrantedExpByMemberId(anyLong());
    }

    @Test
    void boardRankDtosUsesLightweightProjectionAndSelectiveKindEviction() {
        BoardRepository boardRepository = mock(BoardRepository.class);
        BoardService boardService = new BoardService(
                boardRepository,
                mock(MemberService.class),
                mock(LevelService.class),
                new RankingScoreService()
        );

        BoardRepository.BoardRankProjection freeRow = mock(BoardRepository.BoardRankProjection.class);
        when(freeRow.getBoardId()).thenReturn(11L);
        when(freeRow.getTitle()).thenReturn("자유 인기글");
        when(freeRow.getLikeCount()).thenReturn(20);
        when(freeRow.getViewCount()).thenReturn(150);
        when(freeRow.getCreatedAt()).thenReturn(LocalDateTime.now().minusHours(1));

        BoardRepository.BoardRankProjection noticeRow = mock(BoardRepository.BoardRankProjection.class);
        when(noticeRow.getBoardId()).thenReturn(22L);
        when(noticeRow.getTitle()).thenReturn("공지");
        when(noticeRow.getLikeCount()).thenReturn(5);
        when(noticeRow.getViewCount()).thenReturn(80);
        when(noticeRow.getCreatedAt()).thenReturn(LocalDateTime.now().minusHours(2));

        when(boardRepository.findRankCandidatesByKind(eq(Board.KindOfBoard.FREE_BOARD), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(freeRow), PageRequest.of(0, 100), 1));
        when(boardRepository.findRankCandidatesByKind(eq(Board.KindOfBoard.ADMIN_NOTICE), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(noticeRow), PageRequest.of(0, 100), 1));

        List<BoardDto.RankResponse> free1 = boardService.rankBoardDtos(Board.KindOfBoard.FREE_BOARD, PageRequest.of(0, 5)).getContent();
        boardService.rankBoardDtos(Board.KindOfBoard.ADMIN_NOTICE, PageRequest.of(0, 5));
        boardService.clearRankBoardsCache(Board.KindOfBoard.FREE_BOARD);
        boardService.rankBoardDtos(Board.KindOfBoard.FREE_BOARD, PageRequest.of(0, 5));
        boardService.rankBoardDtos(Board.KindOfBoard.ADMIN_NOTICE, PageRequest.of(0, 5));

        assertThat(free1).hasSize(1);
        assertThat(free1.get(0).getBoardId()).isEqualTo(11L);
        verify(boardRepository, times(2)).findRankCandidatesByKind(eq(Board.KindOfBoard.FREE_BOARD), any(Pageable.class));
        verify(boardRepository, times(1)).findRankCandidatesByKind(eq(Board.KindOfBoard.ADMIN_NOTICE), any(Pageable.class));
    }

    @Test
    void queueAllowEntryUsesRangeWithScoresWithoutPerComparisonZScoreCalls() {
        RedisTemplate<String, Object> redisTemplate = mock(RedisTemplate.class);
        SetOperations<String, Object> setOperations = mock(SetOperations.class);
        ZSetOperations<String, Object> zSetOperations = mock(ZSetOperations.class);
        RedisOperations<String, Object> redisOperations = mock(RedisOperations.class);
        when(redisTemplate.opsForSet()).thenReturn(setOperations);
        when(redisTemplate.opsForZSet()).thenReturn(zSetOperations);
        when(redisOperations.opsForSet()).thenReturn(setOperations);
        when(redisOperations.opsForZSet()).thenReturn(zSetOperations);
        when(zSetOperations.rangeByScore(eq("queue:active:expires"), eq(0.0), anyDouble(), eq(0L), eq(200L))).thenReturn(Set.of());
        when(setOperations.size("queue:active")).thenReturn(0L);

        double now = System.currentTimeMillis();
        Set<ZSetOperations.TypedTuple<Object>> tuples = new LinkedHashSet<>();
        tuples.add(new DefaultTypedTuple<>("u1", now - 5_000));
        tuples.add(new DefaultTypedTuple<>("u2", now - 3_000));
        when(zSetOperations.rangeWithScores("queue:waiting", 0, 5)).thenReturn(tuples);
        when(redisTemplate.executePipelined(any(SessionCallback.class))).thenAnswer(inv -> {
            SessionCallback<Object> cb = inv.getArgument(0);
            cb.execute(redisOperations);
            return List.of(false, false);
        });

        QueueService queueService = new QueueService(redisTemplate, mock(AnomalyDetectionService.class), new QueueAdmissionProperties());
        queueService.allowEntry(2);

        verify(zSetOperations).rangeWithScores("queue:waiting", 0, 5);
        verify(zSetOperations, never()).score(eq("queue:waiting"), any());
    }

    @Test
    void adminAnomalyRuleResolveIsCachedAndEvictedOnUpsert() {
        AnomalyRuleRepository ruleRepository = mock(AnomalyRuleRepository.class);
        AdminAnomalyService service = new AdminAnomalyService(
                mock(AnomalyIncidentRepository.class),
                ruleRepository,
                mock(AnomalyActionLogRepository.class),
                mock(RedisTemplate.class),
                mock(AdminNotificationService.class)
        );
        AnomalyRule rule = new AnomalyRule();
        rule.setMetric("queue.status");
        rule.setHardLimitPerMinute(150L);
        rule.setZScoreThreshold(3.5);
        rule.setEnabled(true);
        when(ruleRepository.findByMetric("queue.status")).thenReturn(Optional.of(rule));
        when(ruleRepository.save(any(AnomalyRule.class))).thenAnswer(inv -> inv.getArgument(0));

        AdminAnomalyService.RuleDecision first = service.resolveRule("queue.status", 120L, 3.0);
        AdminAnomalyService.RuleDecision second = service.resolveRule("queue.status", 120L, 3.0);
        assertThat(first.getHardLimitPerMinute()).isEqualTo(150L);
        assertThat(second.getHardLimitPerMinute()).isEqualTo(150L);
        verify(ruleRepository, times(1)).findByMetric("queue.status");

        AdminAnomalyDto.RuleUpsertRequest update = new AdminAnomalyDto.RuleUpsertRequest();
        update.setMetric("queue.status");
        update.setHardLimitPerMinute(200L);
        update.setZScoreThreshold(4.0);
        update.setEnabled(true);
        service.upsertRule(update, "admin@test.com");

        service.resolveRule("queue.status", 120L, 3.0);
        verify(ruleRepository, times(3)).findByMetric("queue.status");
    }

    @Test
    void streamingHlsSegmentResolutionCachesReadyMetadata() {
        StreamingVideoRepository videoRepository = mock(StreamingVideoRepository.class);
        StreamingStorageService storageService = mock(StreamingStorageService.class);
        StreamingVideoService service = new StreamingVideoService(
                videoRepository,
                mock(MemberService.class),
                storageService,
                mock(StreamingProcessingService.class),
                mock(AmazonS3Client.class),
                mock(AmazonS3Client.class),
                new StreamingProperties()
        );
        StreamingVideo video = new StreamingVideo();
        video.markReady("hls/10/index.m3u8", "thumb/10/thumbnail.jpg", 60L);
        when(videoRepository.findById(10L)).thenReturn(Optional.of(video));
        when(storageService.resolveHlsAssetPath(10L, "seg_000.ts")).thenReturn(Path.of("hls/10/seg_000.ts"));
        when(storageService.resolveHlsAssetPath(10L, "seg_001.ts")).thenReturn(Path.of("hls/10/seg_001.ts"));

        service.resolveHlsAssetPath(10L, "seg_000.ts");
        service.resolveHlsAssetPath(10L, "seg_001.ts");

        verify(videoRepository, times(1)).findById(10L);
    }
}

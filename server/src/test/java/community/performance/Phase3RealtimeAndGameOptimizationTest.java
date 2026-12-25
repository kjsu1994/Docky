package community.performance;

import com.fasterxml.jackson.databind.ObjectMapper;
import community.admin.moderation.dto.AdminModerationDto;
import community.admin.moderation.repository.AdminModerationActionRepository;
import community.admin.moderation.service.AdminModerationService;
import community.admin.notification.service.AdminNotificationService;
import community.board.entity.Board;
import community.board.repository.BoardRepository;
import community.board.service.BoardService;
import community.chat.repository.ChatRoomMemberRepository;
import community.chat.service.ChatService;
import community.comment.repository.CommentRepository;
import community.common.lock.DistributedGameRoomLock;
import community.game.chat.service.GameRoomChatService;
import community.game.lasvegas.dto.LasVegasRoomDto;
import community.game.lasvegas.entity.LasVegasRoom;
import community.game.lasvegas.entity.LasVegasRoomMember;
import community.game.lasvegas.repository.LasVegasRoomMemberRepository;
import community.game.lasvegas.repository.LasVegasRoomRepository;
import community.game.lasvegas.service.LasVegasGameService;
import community.game.tabletop.dto.TabletopGameRoomDto;
import community.game.tabletop.entity.TabletopGameCode;
import community.game.tabletop.entity.TabletopGameRoom;
import community.game.tabletop.entity.TabletopGameRoomMember;
import community.game.tabletop.entity.TabletopGameVariant;
import community.game.tabletop.repository.TabletopGameRoomMemberRepository;
import community.game.tabletop.repository.TabletopGameRoomRepository;
import community.game.tabletop.service.BlokusRules;
import community.game.tabletop.service.CatanRules;
import community.game.tabletop.service.CitadelsRules;
import community.game.tabletop.service.DalmutiRules;
import community.game.tabletop.service.MafiaRules;
import community.game.tabletop.service.MaheRules;
import community.game.tabletop.service.PokerRules;
import community.game.tabletop.service.SplendorRules;
import community.game.tabletop.service.SixNimmtRules;
import community.game.tabletop.service.TabletopGameRoomService;
import community.game.tabletop.service.TelestrationsRules;
import community.member.entity.Member;
import community.member.repository.MemberRepository;
import community.member.service.LevelService;
import community.member.service.MemberService;
import community.realtime.RealtimeFanoutMessage;
import community.realtime.RealtimeFanoutPublisher;
import community.realtime.RealtimeOperationsDto;
import community.realtime.RealtimeOperationsService;
import community.realtime.RealtimeReplayService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.redis.core.HashOperations;
import org.springframework.data.redis.core.ListOperations;
import org.springframework.data.redis.core.RedisOperations;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.SessionCallback;
import org.springframework.messaging.simp.SimpMessageSendingOperations;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;

import java.lang.reflect.Constructor;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@SuppressWarnings({"unchecked", "rawtypes"})
class Phase3RealtimeAndGameOptimizationTest {

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void realtimeFanoutPublisherExtractsMessageIdWithoutReadTreeForMapAndPojo() throws Exception {
        RedisTemplate<String, Object> redisTemplate = mock(RedisTemplate.class);
        SimpMessageSendingOperations messagingTemplate = mock(SimpMessageSendingOperations.class);
        ObjectMapper spyMapper = spy(new ObjectMapper());
        RealtimeFanoutPublisher publisher = new RealtimeFanoutPublisher(redisTemplate, spyMapper, messagingTemplate);

        publisher.convertAndSend("/sub/game/catan/room/10", Map.of("eventId", "evt-map-1", "roomId", 10));
        publisher.convertAndSend("/sub/chat/room/3", new SampleChatPayload(555L, "hello"));

        ArgumentCaptor<RealtimeFanoutMessage> captor = ArgumentCaptor.forClass(RealtimeFanoutMessage.class);
        verify(redisTemplate, times(2)).convertAndSend(eq(RealtimeFanoutPublisher.CHANNEL), captor.capture());
        assertThat(captor.getAllValues())
                .extracting(RealtimeFanoutMessage::getMessageId)
                .containsExactly("evt-map-1", "555");
        verify(spyMapper, never()).readTree(anyString());
    }

    @Test
    void realtimeReplayRecordUsesSingleRedisPipelineWhenAvailable() {
        RedisTemplate<String, Object> redisTemplate = mock(RedisTemplate.class);
        RedisOperations pipelineOps = mock(RedisOperations.class);
        ListOperations listOps = mock(ListOperations.class);
        when(pipelineOps.opsForList()).thenReturn(listOps);
        when(redisTemplate.executePipelined(any(SessionCallback.class))).thenAnswer(invocation -> {
            SessionCallback callback = invocation.getArgument(0);
            callback.execute(pipelineOps);
            return List.of(1L, "OK", Boolean.TRUE);
        });

        RealtimeReplayService service = new RealtimeReplayService(redisTemplate, new ObjectMapper());
        RealtimeFanoutMessage msg = new RealtimeFanoutMessage("/sub/chat/room/3", "{\"text\":\"hi\"}", "m1", "2026-11-30T00:00:00Z", "node-1");

        service.record(msg);

        verify(redisTemplate, times(1)).executePipelined(any(SessionCallback.class));
        verify(listOps).rightPush(anyString(), eq(msg));
        verify(listOps).trim(anyString(), eq(-100L), eq(-1L));
        verify(pipelineOps).expire(anyString(), eq(2L), eq(TimeUnit.HOURS));
        verify(redisTemplate, never()).opsForList();
    }

    @Test
    void realtimeOperationsSummaryReadsAllBucketsInSinglePipeline() throws Exception {
        RedisTemplate<String, Object> redisTemplate = mock(RedisTemplate.class);
        RedisOperations pipelineOps = mock(RedisOperations.class);
        HashOperations hashOps = mock(HashOperations.class);
        when(pipelineOps.opsForHash()).thenReturn(hashOps);
        when(redisTemplate.executePipelined(any(SessionCallback.class))).thenAnswer(invocation -> {
            SessionCallback callback = invocation.getArgument(0);
            callback.execute(pipelineOps);
            List<Object> results = new ArrayList<>();
            results.add(Map.of("publish|success|chat.room", 5L));
            results.add(Map.of("receive|failure|game.catan.room", 2L));
            results.add(Map.of(
                    "operation", "receive",
                    "route", "game.catan.room",
                    "errorType", "IllegalStateException",
                    "occurredAt", "2026-11-30T00:00:00+09:00"
            ));
            return results;
        });

        Constructor<RealtimeOperationsService> ctor = RealtimeOperationsService.class
                .getDeclaredConstructor(RedisTemplate.class, Clock.class);
        ctor.setAccessible(true);
        RealtimeOperationsService service = ctor.newInstance(
                redisTemplate,
                Clock.fixed(Instant.parse("2026-11-29T15:00:00Z"), ZoneId.of("Asia/Seoul"))
        );

        RealtimeOperationsDto.SummaryResponse summary = service.summary(2);

        assertThat(summary.getRedisAvailable()).isTrue();
        assertThat(summary.getTotalEvents()).isEqualTo(7L);
        assertThat(summary.getNonSuccessEvents()).isEqualTo(2L);
        assertThat(summary.getLastFailure().getErrorType()).isEqualTo("IllegalStateException");
        verify(redisTemplate, times(1)).executePipelined(any(SessionCallback.class));
        verify(redisTemplate, never()).opsForHash();
    }

    @Test
    void tabletopLobbyUsesBatchRoomMemberFetchWithoutNPlusOne() {
        TabletopGameRoomRepository roomRepo = mock(TabletopGameRoomRepository.class);
        TabletopGameRoomMemberRepository memberRepo = mock(TabletopGameRoomMemberRepository.class);
        TabletopGameRoomService service = new TabletopGameRoomService(
                roomRepo,
                memberRepo,
                mock(MemberService.class),
                mock(ChatRoomMemberRepository.class),
                mock(ChatService.class),
                mock(GameRoomChatService.class),
                mock(RealtimeFanoutPublisher.class),
                mock(LevelService.class),
                new ObjectMapper(),
                mock(BlokusRules.class),
                mock(MaheRules.class),
                mock(DalmutiRules.class),
                mock(CatanRules.class),
                mock(CitadelsRules.class),
                mock(SixNimmtRules.class),
                mock(TelestrationsRules.class),
                mock(MafiaRules.class),
                mock(PokerRules.class),
                mock(SplendorRules.class)
        );

        TabletopGameRoom r1 = TabletopGameRoom.builder()
                .gameCode(TabletopGameCode.CATAN)
                .variantCode(TabletopGameVariant.CATAN_BASE)
                .roomCode("AAAA1111")
                .title("방1")
                .hostMemberId(1L)
                .chatRoomId(0L)
                .minPlayers(2)
                .maxPlayers(4)
                .turnTimeSeconds(30)
                .roomStatus(TabletopGameRoom.RoomStatus.WAITING)
                .build();
        TabletopGameRoom r2 = TabletopGameRoom.builder()
                .gameCode(TabletopGameCode.CATAN)
                .variantCode(TabletopGameVariant.CATAN_BASE)
                .roomCode("BBBB2222")
                .title("방2")
                .hostMemberId(2L)
                .chatRoomId(0L)
                .minPlayers(2)
                .maxPlayers(4)
                .turnTimeSeconds(30)
                .roomStatus(TabletopGameRoom.RoomStatus.WAITING)
                .build();
        ReflectionTestUtils.setField(r1, "tabletopGameRoomId", 101L);
        ReflectionTestUtils.setField(r2, "tabletopGameRoomId", 102L);

        Member m1 = member(1L, "호스트1");
        Member m2 = member(2L, "호스트2");
        TabletopGameRoomMember rm1 = TabletopGameRoomMember.builder().room(r1).member(m1).seatNo(1).ready(false).build();
        TabletopGameRoomMember rm2 = TabletopGameRoomMember.builder().room(r2).member(m2).seatNo(1).ready(false).build();

        when(roomRepo.findByGameCodeAndRoomStatusOrderByCreatedAtDescTabletopGameRoomIdDesc(
                TabletopGameCode.CATAN, TabletopGameRoom.RoomStatus.WAITING, PageRequest.of(0, 50)))
                .thenReturn(List.of(r1, r2));
        when(memberRepo.findWithMemberAndLevelByRoomIds(List.of(101L, 102L)))
                .thenReturn(List.of(rm1, rm2));

        List<TabletopGameRoomDto.RoomSummary> result = service.listWaitingRooms("catan");

        assertThat(result).hasSize(2);
        assertThat(result.get(0).getPlayers()).extracting(TabletopGameRoomDto.PlayerSummary::getNickname).containsExactly("호스트1");
        assertThat(result.get(1).getPlayers()).extracting(TabletopGameRoomDto.PlayerSummary::getNickname).containsExactly("호스트2");
        verify(memberRepo, times(1)).findWithMemberAndLevelByRoomIds(List.of(101L, 102L));
        verify(memberRepo, never()).findByRoomTabletopGameRoomIdOrderBySeatNoAsc(anyLong());
    }

    @Test
    void lasVegasLobbyUsesBatchRoomMemberFetchWithoutNPlusOne() {
        LasVegasRoomRepository roomRepo = mock(LasVegasRoomRepository.class);
        LasVegasRoomMemberRepository memberRepo = mock(LasVegasRoomMemberRepository.class);
        LasVegasGameService service = new LasVegasGameService(
                roomRepo,
                memberRepo,
                mock(MemberService.class),
                mock(ChatRoomMemberRepository.class),
                mock(ChatService.class),
                mock(GameRoomChatService.class),
                mock(RealtimeFanoutPublisher.class),
                mock(LevelService.class),
                new ObjectMapper(),
                mock(DistributedGameRoomLock.class)
        );
        try {
            LasVegasRoom r1 = LasVegasRoom.builder()
                    .roomCode("LV000001")
                    .title("라스베거스1")
                    .hostMemberId(1L)
                    .chatRoomId(0L)
                    .minPlayers(2)
                    .maxPlayers(6)
                    .roundCount(4)
                    .turnTimeSeconds(25)
                    .roomStatus(LasVegasRoom.RoomStatus.WAITING)
                    .build();
            LasVegasRoom r2 = LasVegasRoom.builder()
                    .roomCode("LV000002")
                    .title("라스베거스2")
                    .hostMemberId(2L)
                    .chatRoomId(0L)
                    .minPlayers(2)
                    .maxPlayers(6)
                    .roundCount(4)
                    .turnTimeSeconds(25)
                    .roomStatus(LasVegasRoom.RoomStatus.WAITING)
                    .build();
            ReflectionTestUtils.setField(r1, "lasVegasRoomId", 201L);
            ReflectionTestUtils.setField(r2, "lasVegasRoomId", 202L);
            LasVegasRoomMember rm1 = LasVegasRoomMember.builder().room(r1).member(member(1L, "A")).seatNo(1).ready(false).build();
            LasVegasRoomMember rm2 = LasVegasRoomMember.builder().room(r2).member(member(2L, "B")).seatNo(1).ready(false).build();

            when(roomRepo.findByRoomStatusOrderByCreatedAtDescLasVegasRoomIdDesc(
                    LasVegasRoom.RoomStatus.WAITING, PageRequest.of(0, 50)))
                    .thenReturn(List.of(r1, r2));
            when(memberRepo.findWithMemberAndLevelByRoomIds(List.of(201L, 202L)))
                    .thenReturn(List.of(rm1, rm2));

            List<LasVegasRoomDto.RoomSummary> result = service.listWaitingRooms();

            assertThat(result).hasSize(2);
            verify(memberRepo, times(1)).findWithMemberAndLevelByRoomIds(List.of(201L, 202L));
            verify(memberRepo, never()).findByRoomLasVegasRoomIdOrderBySeatNoAsc(anyLong());
        } finally {
            service.shutdownScheduler();
        }
    }

    @Test
    void adminModerationBatchHiddenUsesFindAllByIdAndSaveAll() {
        BoardRepository boardRepo = mock(BoardRepository.class);
        CommentRepository commentRepo = mock(CommentRepository.class);
        MemberRepository memberRepo = mock(MemberRepository.class);
        AdminModerationActionRepository actionRepo = mock(AdminModerationActionRepository.class);
        AdminNotificationService notificationService = mock(AdminNotificationService.class);
        BoardService boardService = mock(BoardService.class);

        AdminModerationService service = new AdminModerationService(
                boardRepo,
                commentRepo,
                memberRepo,
                actionRepo,
                notificationService,
                boardService
        );

        Member admin = member(99L, "관리자");
        admin.setEmail("admin@test.com");
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("admin@test.com", "pw")
        );
        when(memberRepo.findByEmail("admin@test.com")).thenReturn(Optional.of(admin));

        Board b1 = new Board();
        b1.setBoardId(1L);
        Board b2 = new Board();
        b2.setBoardId(2L);
        when(boardRepo.findAllById(List.of(1L, 2L, 3L))).thenReturn(List.of(b1, b2));

        AdminModerationDto.BatchUpdateHiddenRequest req = new AdminModerationDto.BatchUpdateHiddenRequest();
        ReflectionTestUtils.setField(req, "ids", List.of(1L, 2L, 3L));
        ReflectionTestUtils.setField(req, "hiddenYn", true);
        ReflectionTestUtils.setField(req, "reason", "스팸 일괄 숨김");

        AdminModerationDto.BatchUpdateHiddenResponse res = service.updateBoardsHidden(req);

        assertThat(res.getTotalRequested()).isEqualTo(3);
        assertThat(res.getProcessedCount()).isEqualTo(2);
        assertThat(res.getFailedIds()).containsExactly(3L);
        verify(boardRepo, times(1)).findAllById(List.of(1L, 2L, 3L));
        verify(boardRepo, times(1)).saveAll(anyCollection());
        verify(actionRepo, times(1)).saveAll(anyCollection());
        verify(boardRepo, never()).findById(anyLong());
        verify(boardRepo, never()).save(any(Board.class));
        verify(boardService, times(1)).clearBoardReadCaches();
    }

    private Member member(long id, String name) {
        Member member = new Member();
        member.setMemberId(id);
        member.setName(name);
        return member;
    }

    public static class SampleChatPayload {
        private final Long messageId;
        private final String text;

        public SampleChatPayload(Long messageId, String text) {
            this.messageId = messageId;
            this.text = text;
        }

        public Long getMessageId() {
            return messageId;
        }

        public String getText() {
            return text;
        }
    }
}

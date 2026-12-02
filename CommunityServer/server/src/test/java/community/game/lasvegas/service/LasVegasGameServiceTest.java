package community.game.lasvegas.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import community.chat.repository.ChatRoomMemberRepository;
import community.chat.service.ChatService;
import community.common.lock.DistributedGameRoomLock;
import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;
import community.game.chat.service.GameRoomChatService;
import community.game.lasvegas.dto.LasVegasGameWsDto;
import community.game.lasvegas.dto.LasVegasRoomDto;
import community.game.lasvegas.entity.LasVegasRoom;
import community.game.lasvegas.entity.LasVegasRoomMember;
import community.game.lasvegas.repository.LasVegasRoomMemberRepository;
import community.game.lasvegas.repository.LasVegasRoomRepository;
import community.member.entity.Member;
import community.member.service.LevelService;
import community.member.service.MemberService;
import community.realtime.RealtimeFanoutPublisher;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.data.domain.PageRequest;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.time.OffsetDateTime;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class LasVegasGameServiceTest {

    private final LasVegasRoomRepository roomRepository = mock(LasVegasRoomRepository.class);
    private final LasVegasRoomMemberRepository roomMemberRepository = mock(LasVegasRoomMemberRepository.class);
    private final MemberService memberService = mock(MemberService.class);
    private final ChatRoomMemberRepository chatRoomMemberRepository = mock(ChatRoomMemberRepository.class);
    private final ChatService chatService = mock(ChatService.class);
    private final GameRoomChatService gameRoomChatService = mock(GameRoomChatService.class);
    private final LasVegasGameService service = new LasVegasGameService(
            roomRepository,
            roomMemberRepository,
            memberService,
            chatRoomMemberRepository,
            chatService,
            gameRoomChatService,
            mock(RealtimeFanoutPublisher.class),
            mock(LevelService.class),
            new ObjectMapper(),
            new DistributedGameRoomLock(null)
    );

    @Test
    void listWaitingRoomsUsesBoundedRecentQuery() {
        LasVegasRoom room = LasVegasRoom.builder()
                .roomCode("ROOMCODE")
                .title("라스베가스 테스트 방")
                .hostMemberId(100L)
                .chatRoomId(1L)
                .minPlayers(2)
                .maxPlayers(6)
                .roundCount(3)
                .turnTimeSeconds(30)
                .roomStatus(LasVegasRoom.RoomStatus.WAITING)
                .build();
        setRoomIdUnchecked(room, 10L);
        PageRequest firstFifty = PageRequest.of(0, 50);
        when(roomRepository.findByRoomStatusOrderByCreatedAtDescLasVegasRoomIdDesc(LasVegasRoom.RoomStatus.WAITING, firstFifty))
                .thenReturn(List.of(room));
        when(roomMemberRepository.findByRoomLasVegasRoomIdOrderBySeatNoAsc(10L)).thenReturn(List.of());

        List<LasVegasRoomDto.RoomSummary> rooms = service.listWaitingRooms();

        assertThat(rooms).hasSize(1);
        verify(roomRepository).findByRoomStatusOrderByCreatedAtDescLasVegasRoomIdDesc(LasVegasRoom.RoomStatus.WAITING, firstFifty);
    }

    @Test
    void listMyActiveRoomsUsesBoundedRecentMembershipQuery() {
        Member member = new Member();
        member.setMemberId(100L);
        member.setName("host");
        LasVegasRoom room = LasVegasRoom.builder()
                .roomCode("ROOMCODE")
                .title("라스베가스 테스트 방")
                .hostMemberId(100L)
                .chatRoomId(1L)
                .minPlayers(2)
                .maxPlayers(6)
                .roundCount(3)
                .turnTimeSeconds(30)
                .roomStatus(LasVegasRoom.RoomStatus.FINISHED)
                .build();
        setRoomIdUnchecked(room, 10L);
        LasVegasRoomMember membership = LasVegasRoomMember.builder()
                .room(room)
                .member(member)
                .seatNo(1)
                .ready(false)
                .build();
        List<LasVegasRoom.RoomStatus> statuses = List.of(
                LasVegasRoom.RoomStatus.WAITING,
                LasVegasRoom.RoomStatus.PLAYING,
                LasVegasRoom.RoomStatus.FINISHED
        );
        PageRequest firstTwenty = PageRequest.of(0, 20);
        when(memberService.loginMemberFindByToken()).thenReturn(member);
        when(roomMemberRepository.findByMemberMemberIdAndRoomRoomStatusInOrderByModifiedAtDescLasVegasRoomMemberIdDesc(100L, statuses, firstTwenty))
                .thenReturn(List.of(membership));
        when(roomMemberRepository.findByRoomLasVegasRoomIdOrderBySeatNoAsc(10L)).thenReturn(List.of(membership));

        List<LasVegasRoomDto.RoomSummary> rooms = service.listMyActiveRooms();

        assertThat(rooms).hasSize(1);
        verify(roomMemberRepository).findByMemberMemberIdAndRoomRoomStatusInOrderByModifiedAtDescLasVegasRoomMemberIdDesc(100L, statuses, firstTwenty);
    }

    @Test
    void cleanupInactiveRoomsDeletesRoomMembersBeforeRooms() {
        LasVegasRoom room = LasVegasRoom.builder()
                .roomCode("ROOMCODE")
                .title("라스베가스 테스트 방")
                .hostMemberId(100L)
                .chatRoomId(1L)
                .minPlayers(2)
                .maxPlayers(6)
                .roundCount(3)
                .turnTimeSeconds(30)
                .roomStatus(LasVegasRoom.RoomStatus.PLAYING)
                .build();
        setRoomIdUnchecked(room, 10L);
        LocalDateTime cutoff = LocalDateTime.of(2026, 5, 31, 0, 0);
        List<LasVegasRoom.RoomStatus> statuses = List.of(
                LasVegasRoom.RoomStatus.WAITING,
                LasVegasRoom.RoomStatus.PLAYING,
                LasVegasRoom.RoomStatus.FINISHED,
                LasVegasRoom.RoomStatus.CANCELLED
        );
        PageRequest cleanupBatch = PageRequest.of(0, 100);
        when(roomRepository.findInactiveRooms(eq(cutoff), eq(statuses), eq(cleanupBatch))).thenReturn(List.of(room));

        int deletedCount = service.cleanupInactiveRooms(cutoff);

        assertThat(deletedCount).isEqualTo(1);
        InOrder inOrder = inOrder(roomMemberRepository, chatRoomMemberRepository, chatService, gameRoomChatService, roomRepository);
        inOrder.verify(roomRepository).findInactiveRooms(cutoff, statuses, cleanupBatch);
        inOrder.verify(roomMemberRepository).deleteByRoomLasVegasRoomId(10L);
        inOrder.verify(chatRoomMemberRepository).deleteByChatRoomChatRoomId(1L);
        inOrder.verify(chatService).releaseTopicIfRoomUnused(1L);
        inOrder.verify(gameRoomChatService).clearRoom("las-vegas", 10L);
        inOrder.verify(roomRepository).deleteAll(List.of(room));
    }

    @Test
    void leaveLastMemberClearsRuntimeLockBeforeDeletingRoom() {
        Member host = new Member();
        host.setMemberId(100L);
        host.setName("host");
        LasVegasRoom room = LasVegasRoom.builder()
                .roomCode("ROOMCODE")
                .title("Las Vegas")
                .hostMemberId(100L)
                .chatRoomId(1L)
                .minPlayers(2)
                .maxPlayers(6)
                .roundCount(3)
                .turnTimeSeconds(30)
                .roomStatus(LasVegasRoom.RoomStatus.WAITING)
                .build();
        setRoomIdUnchecked(room, 10L);
        LasVegasRoomMember membership = LasVegasRoomMember.builder()
                .room(room)
                .member(host)
                .seatNo(1)
                .ready(false)
                .build();
        lockByRoom().put(10L, new Object());
        when(memberService.loginMemberFindByToken()).thenReturn(host);
        when(roomRepository.findById(10L)).thenReturn(Optional.of(room));
        when(roomMemberRepository.findByRoomLasVegasRoomIdAndMemberMemberId(10L, 100L)).thenReturn(Optional.of(membership));
        when(roomMemberRepository.findByRoomLasVegasRoomIdOrderBySeatNoAsc(10L)).thenReturn(List.of());

        service.leaveRoom(10L);

        assertThat(lockByRoom()).doesNotContainKey(10L);
        verify(chatService).releaseTopicIfRoomUnused(1L);
        verify(gameRoomChatService).clearRoom("las-vegas", 10L);
        verify(roomRepository).delete(room);
    }

    @Test
    void principalEmailOverridesSpoofedActionMemberId() {
        Member member = new Member();
        member.setMemberId(7L);
        member.setEmail("player@example.com");
        LasVegasRoom room = LasVegasRoom.builder()
                .roomCode("ROOMCODE")
                .title("Las Vegas")
                .hostMemberId(7L)
                .chatRoomId(1L)
                .minPlayers(2)
                .maxPlayers(6)
                .roundCount(3)
                .turnTimeSeconds(30)
                .roomStatus(LasVegasRoom.RoomStatus.PLAYING)
                .build();
        setRoomIdUnchecked(room, 10L);
        LasVegasGameWsDto.ActionRequest action = new LasVegasGameWsDto.ActionRequest("ROLL_DICE", 999L, null);
        when(memberService.findActiveMemberByEmail("player@example.com")).thenReturn(member);
        when(roomRepository.findById(10L)).thenReturn(Optional.of(room));

        assertThatThrownBy(() -> service.handleAction(10L, action, "player@example.com"))
                .isInstanceOfSatisfying(BusinessLogicException.class, exception ->
                        assertThat(exception.getExceptionCode()).isEqualTo(ExceptionCode.INVALID_INPUT_VALUE));
        assertThat(action.getMemberId()).isEqualTo(7L);
    }

    @Test
    void playerActionFailsClosedWhenDistributedRoomLockUnavailable() {
        DistributedGameRoomLock unavailableLock = mock(DistributedGameRoomLock.class);
        when(unavailableLock.acquire(eq("las-vegas"), eq(10L), any()))
                .thenThrow(new BusinessLogicException(ExceptionCode.GAME_ROOM_BUSY));
        LasVegasGameService lockedService = serviceWithLock(unavailableLock);
        LasVegasGameWsDto.ActionRequest action = new LasVegasGameWsDto.ActionRequest("ROLL_DICE", 100L, null);

        assertThatThrownBy(() -> lockedService.handleAction(10L, action))
                .isInstanceOfSatisfying(BusinessLogicException.class, exception ->
                        assertThat(exception.getExceptionCode()).isEqualTo(ExceptionCode.GAME_ROOM_BUSY));

        verify(roomRepository, never()).findById(10L);
        verify(roomRepository, never()).save(any(LasVegasRoom.class));
    }

    @Test
    void soloHostStartFillsRuntimeAiSeat() {
        Member host = new Member();
        host.setMemberId(100L);
        host.setName("host");
        LasVegasRoom room = LasVegasRoom.builder()
                .roomCode("ROOMCODE")
                .title("Las Vegas")
                .hostMemberId(100L)
                .chatRoomId(1L)
                .minPlayers(2)
                .maxPlayers(6)
                .roundCount(3)
                .turnTimeSeconds(30)
                .roomStatus(LasVegasRoom.RoomStatus.WAITING)
                .build();
        setRoomIdUnchecked(room, 10L);
        LasVegasRoomMember membership = LasVegasRoomMember.builder()
                .room(room)
                .member(host)
                .seatNo(1)
                .ready(false)
                .build();
        when(memberService.loginMemberFindByToken()).thenReturn(host);
        when(roomRepository.findById(10L)).thenReturn(Optional.of(room));
        when(roomMemberRepository.findByRoomLasVegasRoomIdOrderBySeatNoAsc(10L)).thenReturn(List.of(membership));

        service.startGame(10L);
        LasVegasGameWsDto.StatePayload snapshot = service.getSnapshot(10L);

        assertThat(snapshot.getEventId()).isNotBlank();
        assertThat(snapshot.getServerSentAt()).isNotBlank();
        assertThat(snapshot.getRoomStatus()).isEqualTo("PLAYING");
        assertThat(snapshot.getPlayers()).hasSize(2);
        assertThat(snapshot.getPlayers()).anySatisfy(player -> {
            assertThat(player.getMemberId()).isNotEqualTo(100L);
            assertThat(player.getBot()).isTrue();
            assertThat(player.getNickname()).startsWith("AI ");
        });
    }

    @Test
    void requestedBotCountStartsWithHumansAndExtraAiSeats() {
        Member host = member(100L, "host");
        Member guest = member(101L, "guest");
        LasVegasRoom room = LasVegasRoom.builder()
                .roomCode("ROOMCODE")
                .title("Las Vegas")
                .hostMemberId(100L)
                .chatRoomId(1L)
                .minPlayers(2)
                .maxPlayers(6)
                .roundCount(3)
                .turnTimeSeconds(30)
                .roomStatus(LasVegasRoom.RoomStatus.WAITING)
                .build();
        setRoomIdUnchecked(room, 10L);
        LasVegasRoomMember hostMembership = LasVegasRoomMember.builder()
                .room(room)
                .member(host)
                .seatNo(1)
                .ready(false)
                .build();
        LasVegasRoomMember guestMembership = LasVegasRoomMember.builder()
                .room(room)
                .member(guest)
                .seatNo(2)
                .ready(true)
                .build();
        when(memberService.loginMemberFindByToken()).thenReturn(host);
        when(roomRepository.findById(10L)).thenReturn(Optional.of(room));
        when(roomMemberRepository.findByRoomLasVegasRoomIdOrderBySeatNoAsc(10L)).thenReturn(List.of(hostMembership, guestMembership));

        service.startGame(10L, new LasVegasRoomDto.StartRequest(2));
        LasVegasGameWsDto.StatePayload snapshot = service.getSnapshot(10L);

        assertThat(snapshot.getRoomStatus()).isEqualTo("PLAYING");
        assertThat(snapshot.getPlayers()).hasSize(4);
        assertThat(snapshot.getPlayers())
                .filteredOn(player -> Boolean.TRUE.equals(player.getBot()))
                .extracting(LasVegasGameWsDto.PlayerState::getNickname)
                .containsExactly("AI Rook", "AI Sia");
    }

    @Test
    void restoresRuntimeSnapshotAfterLocalRuntimeIsLost() {
        Member host = member(100L, "host");
        LasVegasRoom room = LasVegasRoom.builder()
                .roomCode("ROOMCODE")
                .title("Las Vegas")
                .hostMemberId(100L)
                .chatRoomId(1L)
                .minPlayers(2)
                .maxPlayers(6)
                .roundCount(3)
                .turnTimeSeconds(30)
                .roomStatus(LasVegasRoom.RoomStatus.WAITING)
                .build();
        setRoomIdUnchecked(room, 10L);
        LasVegasRoomMember hostMembership = LasVegasRoomMember.builder()
                .room(room)
                .member(host)
                .seatNo(1)
                .ready(false)
                .build();
        when(memberService.loginMemberFindByToken()).thenReturn(host);
        when(roomRepository.findById(10L)).thenReturn(Optional.of(room));
        when(roomMemberRepository.findByRoomLasVegasRoomIdOrderBySeatNoAsc(10L)).thenReturn(List.of(hostMembership));

        service.startGame(10L);
        assertThat(room.getGameStateJson()).isNotBlank();
        runtimeByRoom().clear();

        LasVegasGameWsDto.StatePayload restored = service.getSnapshot(10L);

        assertThat(restored.getRoomStatus()).isEqualTo("PLAYING");
        assertThat(restored.getPlayers()).hasSize(2);
        assertThat(restored.getTurnMemberId()).isEqualTo(100L);

        service.handleAction(10L, new LasVegasGameWsDto.ActionRequest("ROLL_DICE", 100L, null));

        LasVegasGameWsDto.StatePayload afterRoll = service.getSnapshot(10L);
        assertThat(afterRoll.getCurrentRoll()).isNotEmpty();
        assertThat(room.getGameStateJson()).contains("currentRoll");
    }

    @Test
    void staleTimeoutDoesNotApplyAfterPlayerActionAdvancedDeadline() {
        Member host = member(100L, "host");
        Member guest = member(101L, "guest");
        LasVegasRoom room = LasVegasRoom.builder()
                .roomCode("ROOMCODE")
                .title("Las Vegas")
                .hostMemberId(100L)
                .chatRoomId(1L)
                .minPlayers(2)
                .maxPlayers(6)
                .roundCount(3)
                .turnTimeSeconds(30)
                .roomStatus(LasVegasRoom.RoomStatus.WAITING)
                .build();
        setRoomIdUnchecked(room, 10L);
        LasVegasRoomMember hostMembership = LasVegasRoomMember.builder()
                .room(room)
                .member(host)
                .seatNo(1)
                .ready(false)
                .build();
        LasVegasRoomMember guestMembership = LasVegasRoomMember.builder()
                .room(room)
                .member(guest)
                .seatNo(2)
                .ready(true)
                .build();
        when(memberService.loginMemberFindByToken()).thenReturn(host);
        when(roomRepository.findById(10L)).thenReturn(Optional.of(room));
        when(roomMemberRepository.findByRoomLasVegasRoomIdOrderBySeatNoAsc(10L)).thenReturn(List.of(hostMembership, guestMembership));

        service.startGame(10L);
        OffsetDateTime staleDeadline = OffsetDateTime.parse(service.getSnapshot(10L).getTurnDeadlineAt());

        service.handleAction(10L, new LasVegasGameWsDto.ActionRequest("ROLL_DICE", 100L, null));
        LasVegasGameWsDto.StatePayload afterRoll = service.getSnapshot(10L);

        invokeTimeout(10L, 100L, staleDeadline);

        LasVegasGameWsDto.StatePayload afterStaleTimeout = service.getSnapshot(10L);
        assertThat(afterStaleTimeout.getTurnMemberId()).isEqualTo(afterRoll.getTurnMemberId());
        assertThat(afterStaleTimeout.getCurrentRoll()).isEqualTo(afterRoll.getCurrentRoll());
        assertThat(afterStaleTimeout.getLastPlacedMemberId()).isNull();
    }

    @Test
    void requestedBotCountCannotExceedOpenSeats() {
        Member host = member(100L, "host");
        LasVegasRoom room = LasVegasRoom.builder()
                .roomCode("ROOMCODE")
                .title("Las Vegas")
                .hostMemberId(100L)
                .chatRoomId(1L)
                .minPlayers(2)
                .maxPlayers(2)
                .roundCount(3)
                .turnTimeSeconds(30)
                .roomStatus(LasVegasRoom.RoomStatus.WAITING)
                .build();
        setRoomIdUnchecked(room, 10L);
        LasVegasRoomMember hostMembership = LasVegasRoomMember.builder()
                .room(room)
                .member(host)
                .seatNo(1)
                .ready(false)
                .build();
        when(memberService.loginMemberFindByToken()).thenReturn(host);
        when(roomRepository.findById(10L)).thenReturn(Optional.of(room));
        when(roomMemberRepository.findByRoomLasVegasRoomIdOrderBySeatNoAsc(10L)).thenReturn(List.of(hostMembership));

        assertThatThrownBy(() -> service.startGame(10L, new LasVegasRoomDto.StartRequest(2)))
                .isInstanceOfSatisfying(BusinessLogicException.class, exception ->
                        assertThat(exception.getExceptionCode()).isEqualTo(ExceptionCode.INVALID_INPUT_VALUE));
    }

    @Test
    void autoCasinoChoicePrefersHigherExpectedPayoutOverMoreDice() {
        Object runtime = runtimeState(member(100L, "host"));
        setRuntimeField(runtime, "currentRoll", List.of(1, 1, 2, 2, 2));
        setRuntimeField(runtime, "casinoMoney", moneyByCasino(
                List.of(90_000),
                List.of(70_000)
        ));

        int casinoNo = chooseAutoCasino(runtime, 100L);

        assertThat(casinoNo).isEqualTo(1);
    }

    @Test
    void autoCasinoChoiceAvoidsZeroPayoutTieWhenSoloPayoutIsAvailable() {
        Object runtime = runtimeState(member(100L, "host"));
        setRuntimeField(runtime, "currentRoll", List.of(1, 1, 2));
        setRuntimeField(runtime, "casinoMoney", moneyByCasino(
                List.of(90_000),
                List.of(80_000)
        ));
        casinoDice(runtime).put(1, new HashMap<>(Map.of(9_000_000_000_002L, 2)));

        int casinoNo = chooseAutoCasino(runtime, 100L);

        assertThat(casinoNo).isEqualTo(2);
    }

    @Test
    void autoCasinoChoiceDoesNotWasteDiceOverstackingAlreadySafeCasino() {
        Object runtime = runtimeState(member(100L, "host"));
        setRuntimeField(runtime, "currentRoll", List.of(1, 1, 2));
        setRuntimeField(runtime, "casinoMoney", moneyByCasino(
                List.of(90_000),
                List.of(80_000)
        ));
        // 1번 카지노는 이미 3개 단독 선두로 안전하게 확보 중, 2번 카지노는 비어 있음
        casinoDice(runtime).put(1, new HashMap<>(Map.of(100L, 3)));

        int casinoNo = chooseAutoCasino(runtime, 100L);

        assertThat(casinoNo).isEqualTo(2);
    }

    @Test
    void autoCasinoChoiceEscapesOwnTieForBigPayout() {
        Object runtime = runtimeState(member(100L, "host"));
        setRuntimeField(runtime, "currentRoll", List.of(1, 2));
        setRuntimeField(runtime, "casinoMoney", moneyByCasino(
                List.of(90_000),
                List.of(30_000)
        ));
        // 1번 카지노에서 2:2 동점으로 상쇄 중 → 1개 추가해 3:2로 탈출하면 90,000원 획득!
        casinoDice(runtime).put(1, new HashMap<>(Map.of(100L, 2, 9_000_000_000_002L, 2)));

        int casinoNo = chooseAutoCasino(runtime, 100L);

        assertThat(casinoNo).isEqualTo(1);
    }

    @Test
    void settleRoundRecordsPayoutsSoloSweepAndCancelledMembers() throws Exception {
        Object runtime = runtimeState(member(100L, "host"));
        setRuntimeField(runtime, "casinoMoney", moneyByCasino(
                List.of(90_000, 50_000),
                List.of(80_000, 40_000)
        ));
        // 1번 카지노: 100L 단독 독식 (90k+50k=140k)
        casinoDice(runtime).put(1, new HashMap<>(Map.of(100L, 2)));
        // 2번 카지노: 100L vs BOT 2:2 동점 상쇄
        casinoDice(runtime).put(2, new HashMap<>(Map.of(100L, 2, 9_000_000_000_002L, 2)));

        Method settleMethod = LasVegasGameService.class.getDeclaredMethod("settleRound", runtime.getClass());
        settleMethod.setAccessible(true);
        settleMethod.invoke(service, runtime);

        Field settlementField = runtime.getClass().getDeclaredField("lastRoundSettlement");
        settlementField.setAccessible(true);
        LasVegasGameWsDto.RoundSettlementSummary summary =
                (LasVegasGameWsDto.RoundSettlementSummary) settlementField.get(runtime);

        assertThat(summary).isNotNull();
        assertThat(summary.getRoundNo()).isEqualTo(1);
        assertThat(summary.getCasinos()).hasSize(2);
        LasVegasGameWsDto.CasinoSettlementItem casino1 = summary.getCasinos().get(0);
        assertThat(casino1.getCasinoNo()).isEqualTo(1);
        assertThat(casino1.getSoloSweep()).isTrue();
        assertThat(casino1.getPayouts()).hasSize(1);
        assertThat(casino1.getPayouts().get(0).getAmount()).isEqualTo(140_000);
        LasVegasGameWsDto.CasinoSettlementItem casino2 = summary.getCasinos().get(1);
        assertThat(casino2.getCasinoNo()).isEqualTo(2);
        assertThat(casino2.getPayouts()).isEmpty();
        assertThat(casino2.getCancelledMemberIds()).containsExactlyInAnyOrder(100L, 9_000_000_000_002L);
    }

    private void setRoomIdUnchecked(LasVegasRoom room, Long roomId) {
        try {
            Field field = LasVegasRoom.class.getDeclaredField("lasVegasRoomId");
            field.setAccessible(true);
            field.set(room, roomId);
        } catch (Exception exception) {
            throw new AssertionError(exception);
        }
    }

    @SuppressWarnings("unchecked")
    private Map<Long, Object> lockByRoom() {
        try {
            Field field = LasVegasGameService.class.getDeclaredField("lockByRoom");
            field.setAccessible(true);
            return (Map<Long, Object>) field.get(service);
        } catch (Exception exception) {
            throw new AssertionError(exception);
        }
    }

    @SuppressWarnings("unchecked")
    private Map<Long, Object> runtimeByRoom() {
        try {
            Field field = LasVegasGameService.class.getDeclaredField("runtimeByRoom");
            field.setAccessible(true);
            return (Map<Long, Object>) field.get(service);
        } catch (Exception exception) {
            throw new AssertionError(exception);
        }
    }

    private Member member(Long memberId, String name) {
        Member member = new Member();
        member.setMemberId(memberId);
        member.setName(name);
        return member;
    }

    private LasVegasGameService serviceWithLock(DistributedGameRoomLock lock) {
        return new LasVegasGameService(
                roomRepository,
                roomMemberRepository,
                memberService,
                chatRoomMemberRepository,
                chatService,
                gameRoomChatService,
                mock(RealtimeFanoutPublisher.class),
                mock(LevelService.class),
                new ObjectMapper(),
                lock
        );
    }

    private void invokeTimeout(Long roomId, Long expectedTurnMemberId, OffsetDateTime expectedDeadlineAt) {
        try {
            Method method = LasVegasGameService.class.getDeclaredMethod(
                    "onTimeout",
                    Long.class,
                    Long.class,
                    OffsetDateTime.class
            );
            method.setAccessible(true);
            method.invoke(service, roomId, expectedTurnMemberId, expectedDeadlineAt);
        } catch (Exception exception) {
            throw new AssertionError(exception);
        }
    }

    private Object runtimeState(Member member) {
        try {
            Class<?> runtimeStateClass = Class.forName("community.game.lasvegas.service.LasVegasGameService$RuntimeState");
            Method factory = runtimeStateClass.getDeclaredMethod("of", int.class, int.class, List.class, int.class);
            factory.setAccessible(true);
            LasVegasRoomMember membership = LasVegasRoomMember.builder()
                    .member(member)
                    .seatNo(1)
                    .ready(false)
                    .build();
            return factory.invoke(null, 4, 25, List.of(membership), 2);
        } catch (Exception exception) {
            throw new AssertionError(exception);
        }
    }

    private int chooseAutoCasino(Object runtimeState, Long memberId) {
        try {
            Method method = LasVegasGameService.class.getDeclaredMethod("chooseAutoCasino", runtimeState.getClass(), Long.class);
            method.setAccessible(true);
            return (Integer) method.invoke(service, runtimeState, memberId);
        } catch (Exception exception) {
            throw new AssertionError(exception);
        }
    }

    private void setRuntimeField(Object runtimeState, String name, Object value) {
        try {
            Field field = runtimeState.getClass().getDeclaredField(name);
            field.setAccessible(true);
            field.set(runtimeState, value);
        } catch (Exception exception) {
            throw new AssertionError(exception);
        }
    }

    @SuppressWarnings("unchecked")
    private Map<Integer, Map<Long, Integer>> casinoDice(Object runtimeState) {
        try {
            Field field = runtimeState.getClass().getDeclaredField("casinoDice");
            field.setAccessible(true);
            return (Map<Integer, Map<Long, Integer>>) field.get(runtimeState);
        } catch (Exception exception) {
            throw new AssertionError(exception);
        }
    }

    @SafeVarargs
    private Map<Integer, List<Integer>> moneyByCasino(List<Integer>... cardsByCasino) {
        Map<Integer, List<Integer>> money = new LinkedHashMap<>();
        for (int index = 0; index < cardsByCasino.length; index++) {
            money.put(index + 1, cardsByCasino[index]);
        }
        return money;
    }
}

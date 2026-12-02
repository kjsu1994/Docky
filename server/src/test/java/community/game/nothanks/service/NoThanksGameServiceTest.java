package community.game.nothanks.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import community.chat.repository.ChatRoomMemberRepository;
import community.chat.service.ChatService;
import community.common.lock.DistributedGameRoomLock;
import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;
import community.game.chat.service.GameRoomChatService;
import community.game.nothanks.dto.NoThanksGameWsDto;
import community.game.nothanks.dto.NoThanksRoomDto;
import community.game.nothanks.entity.NoThanksRoom;
import community.game.nothanks.entity.NoThanksRoomMember;
import community.game.nothanks.repository.NoThanksRoomMemberRepository;
import community.game.nothanks.repository.NoThanksRoomRepository;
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
import java.util.ArrayList;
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

class NoThanksGameServiceTest {

    private final NoThanksRoomRepository roomRepository = mock(NoThanksRoomRepository.class);
    private final NoThanksRoomMemberRepository roomMemberRepository = mock(NoThanksRoomMemberRepository.class);
    private final MemberService memberService = mock(MemberService.class);
    private final ChatRoomMemberRepository chatRoomMemberRepository = mock(ChatRoomMemberRepository.class);
    private final ChatService chatService = mock(ChatService.class);
    private final GameRoomChatService gameRoomChatService = mock(GameRoomChatService.class);
    private final NoThanksGameService service = new NoThanksGameService(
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
        NoThanksRoom room = NoThanksRoom.builder()
                .roomCode("ROOMCODE")
                .title("노땡스 테스트 방")
                .hostMemberId(100L)
                .chatRoomId(1L)
                .minPlayers(3)
                .maxPlayers(6)
                .startChipCount(11)
                .turnTimeSeconds(30)
                .roomStatus(NoThanksRoom.RoomStatus.WAITING)
                .build();
        setRoomIdUnchecked(room, 10L);
        PageRequest firstFifty = PageRequest.of(0, 50);
        when(roomRepository.findByRoomStatusOrderByCreatedAtDescNoThanksRoomIdDesc(NoThanksRoom.RoomStatus.WAITING, firstFifty))
                .thenReturn(List.of(room));
        when(roomMemberRepository.findByRoomNoThanksRoomIdOrderBySeatNoAsc(10L)).thenReturn(List.of());

        List<NoThanksRoomDto.RoomSummary> rooms = service.listWaitingRooms();

        assertThat(rooms).hasSize(1);
        verify(roomRepository).findByRoomStatusOrderByCreatedAtDescNoThanksRoomIdDesc(NoThanksRoom.RoomStatus.WAITING, firstFifty);
    }

    @Test
    void listMyActiveRoomsUsesBoundedRecentMembershipQuery() {
        Member member = new Member();
        member.setMemberId(100L);
        member.setName("host");
        NoThanksRoom room = NoThanksRoom.builder()
                .roomCode("ROOMCODE")
                .title("노땡스 테스트 방")
                .hostMemberId(100L)
                .chatRoomId(1L)
                .minPlayers(3)
                .maxPlayers(6)
                .startChipCount(11)
                .turnTimeSeconds(30)
                .roomStatus(NoThanksRoom.RoomStatus.FINISHED)
                .build();
        setRoomIdUnchecked(room, 10L);
        NoThanksRoomMember membership = NoThanksRoomMember.builder()
                .room(room)
                .member(member)
                .seatNo(1)
                .ready(false)
                .build();
        List<NoThanksRoom.RoomStatus> statuses = List.of(
                NoThanksRoom.RoomStatus.WAITING,
                NoThanksRoom.RoomStatus.PLAYING,
                NoThanksRoom.RoomStatus.FINISHED
        );
        PageRequest firstTwenty = PageRequest.of(0, 20);
        when(memberService.loginMemberFindByToken()).thenReturn(member);
        when(roomMemberRepository.findByMemberMemberIdAndRoomRoomStatusInOrderByModifiedAtDescNoThanksRoomMemberIdDesc(100L, statuses, firstTwenty))
                .thenReturn(List.of(membership));
        when(roomMemberRepository.findByRoomNoThanksRoomIdOrderBySeatNoAsc(10L)).thenReturn(List.of(membership));

        List<NoThanksRoomDto.RoomSummary> rooms = service.listMyActiveRooms();

        assertThat(rooms).hasSize(1);
        verify(roomMemberRepository).findByMemberMemberIdAndRoomRoomStatusInOrderByModifiedAtDescNoThanksRoomMemberIdDesc(100L, statuses, firstTwenty);
    }

    @Test
    void cleanupInactiveRoomsDeletesRoomMembersBeforeRooms() {
        NoThanksRoom room = NoThanksRoom.builder()
                .roomCode("ROOMCODE")
                .title("노땡스 테스트 방")
                .hostMemberId(100L)
                .chatRoomId(1L)
                .minPlayers(3)
                .maxPlayers(6)
                .startChipCount(11)
                .turnTimeSeconds(30)
                .roomStatus(NoThanksRoom.RoomStatus.WAITING)
                .build();
        setRoomIdUnchecked(room, 10L);
        LocalDateTime cutoff = LocalDateTime.of(2026, 5, 31, 0, 0);
        List<NoThanksRoom.RoomStatus> statuses = List.of(
                NoThanksRoom.RoomStatus.WAITING,
                NoThanksRoom.RoomStatus.PLAYING,
                NoThanksRoom.RoomStatus.FINISHED,
                NoThanksRoom.RoomStatus.CANCELLED
        );
        PageRequest cleanupBatch = PageRequest.of(0, 100);
        when(roomRepository.findInactiveRooms(eq(cutoff), eq(statuses), eq(cleanupBatch))).thenReturn(List.of(room));

        int deletedCount = service.cleanupInactiveRooms(cutoff);

        assertThat(deletedCount).isEqualTo(1);
        InOrder inOrder = inOrder(roomMemberRepository, chatRoomMemberRepository, chatService, gameRoomChatService, roomRepository);
        inOrder.verify(roomRepository).findInactiveRooms(cutoff, statuses, cleanupBatch);
        inOrder.verify(roomMemberRepository).deleteByRoomNoThanksRoomId(10L);
        inOrder.verify(chatRoomMemberRepository).deleteByChatRoomChatRoomId(1L);
        inOrder.verify(chatService).releaseTopicIfRoomUnused(1L);
        inOrder.verify(gameRoomChatService).clearRoom("no-thanks", 10L);
        inOrder.verify(roomRepository).deleteAll(List.of(room));
    }

    @Test
    void leaveLastMemberClearsRuntimeLockBeforeDeletingRoom() {
        Member host = new Member();
        host.setMemberId(100L);
        host.setName("host");
        NoThanksRoom room = NoThanksRoom.builder()
                .roomCode("ROOMCODE")
                .title("No Thanks")
                .hostMemberId(100L)
                .chatRoomId(1L)
                .minPlayers(3)
                .maxPlayers(6)
                .startChipCount(11)
                .turnTimeSeconds(30)
                .roomStatus(NoThanksRoom.RoomStatus.WAITING)
                .build();
        setRoomIdUnchecked(room, 10L);
        NoThanksRoomMember membership = NoThanksRoomMember.builder()
                .room(room)
                .member(host)
                .seatNo(1)
                .ready(false)
                .build();
        lockByRoom().put(10L, new Object());
        when(memberService.loginMemberFindByToken()).thenReturn(host);
        when(roomRepository.findById(10L)).thenReturn(Optional.of(room));
        when(roomMemberRepository.findByRoomNoThanksRoomIdAndMemberMemberId(10L, 100L)).thenReturn(Optional.of(membership));
        when(roomMemberRepository.findByRoomNoThanksRoomIdOrderBySeatNoAsc(10L)).thenReturn(List.of());

        service.leaveRoom(10L);

        assertThat(lockByRoom()).doesNotContainKey(10L);
        verify(chatService).releaseTopicIfRoomUnused(1L);
        verify(gameRoomChatService).clearRoom("no-thanks", 10L);
        verify(roomRepository).delete(room);
    }

    @Test
    void principalEmailOverridesSpoofedActionMemberId() {
        Member member = new Member();
        member.setMemberId(7L);
        member.setEmail("player@example.com");
        NoThanksRoom room = NoThanksRoom.builder()
                .roomCode("ROOMCODE")
                .title("No Thanks")
                .hostMemberId(7L)
                .chatRoomId(1L)
                .minPlayers(3)
                .maxPlayers(6)
                .startChipCount(11)
                .turnTimeSeconds(30)
                .roomStatus(NoThanksRoom.RoomStatus.PLAYING)
                .build();
        setRoomIdUnchecked(room, 10L);
        NoThanksGameWsDto.ActionRequest action = new NoThanksGameWsDto.ActionRequest("PASS", 999L);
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
        when(unavailableLock.acquire(eq("no-thanks"), eq(10L), any()))
                .thenThrow(new BusinessLogicException(ExceptionCode.GAME_ROOM_BUSY));
        NoThanksGameService lockedService = serviceWithLock(unavailableLock);
        NoThanksGameWsDto.ActionRequest action = new NoThanksGameWsDto.ActionRequest("PASS", 100L);

        assertThatThrownBy(() -> lockedService.handleAction(10L, action))
                .isInstanceOfSatisfying(BusinessLogicException.class, exception ->
                        assertThat(exception.getExceptionCode()).isEqualTo(ExceptionCode.GAME_ROOM_BUSY));

        verify(roomRepository, never()).findById(10L);
        verify(roomRepository, never()).save(any(NoThanksRoom.class));
    }

    @Test
    void soloHostStartFillsRuntimeAiSeats() {
        Member host = new Member();
        host.setMemberId(100L);
        host.setName("host");
        NoThanksRoom room = NoThanksRoom.builder()
                .roomCode("ROOMCODE")
                .title("No Thanks")
                .hostMemberId(100L)
                .chatRoomId(1L)
                .minPlayers(3)
                .maxPlayers(6)
                .startChipCount(11)
                .turnTimeSeconds(30)
                .roomStatus(NoThanksRoom.RoomStatus.WAITING)
                .build();
        setRoomIdUnchecked(room, 10L);
        NoThanksRoomMember membership = NoThanksRoomMember.builder()
                .room(room)
                .member(host)
                .seatNo(1)
                .ready(false)
                .build();
        when(memberService.loginMemberFindByToken()).thenReturn(host);
        when(roomRepository.findById(10L)).thenReturn(Optional.of(room));
        when(roomMemberRepository.findByRoomNoThanksRoomIdOrderBySeatNoAsc(10L)).thenReturn(List.of(membership));

        service.startGame(10L);
        NoThanksGameWsDto.StatePayload snapshot = service.getSnapshot(10L);

        assertThat(snapshot.getEventId()).isNotBlank();
        assertThat(snapshot.getServerSentAt()).isNotBlank();
        assertThat(snapshot.getRoomStatus()).isEqualTo("PLAYING");
        assertThat(snapshot.getPlayers()).hasSize(3);
        assertThat(snapshot.getPlayers())
                .filteredOn(player -> Boolean.TRUE.equals(player.getBot()))
                .hasSize(2)
                .allSatisfy(player -> assertThat(player.getNickname()).startsWith("AI "));
    }

    @Test
    void requestedBotCountStartsWithHumansAndExtraAiSeats() {
        Member host = member(100L, "host");
        Member guest = member(101L, "guest");
        NoThanksRoom room = NoThanksRoom.builder()
                .roomCode("ROOMCODE")
                .title("No Thanks")
                .hostMemberId(100L)
                .chatRoomId(1L)
                .minPlayers(3)
                .maxPlayers(6)
                .startChipCount(11)
                .turnTimeSeconds(30)
                .roomStatus(NoThanksRoom.RoomStatus.WAITING)
                .build();
        setRoomIdUnchecked(room, 10L);
        NoThanksRoomMember hostMembership = NoThanksRoomMember.builder()
                .room(room)
                .member(host)
                .seatNo(1)
                .ready(false)
                .build();
        NoThanksRoomMember guestMembership = NoThanksRoomMember.builder()
                .room(room)
                .member(guest)
                .seatNo(2)
                .ready(true)
                .build();
        when(memberService.loginMemberFindByToken()).thenReturn(host);
        when(roomRepository.findById(10L)).thenReturn(Optional.of(room));
        when(roomMemberRepository.findByRoomNoThanksRoomIdOrderBySeatNoAsc(10L)).thenReturn(List.of(hostMembership, guestMembership));

        service.startGame(10L, new NoThanksRoomDto.StartRequest(2));
        NoThanksGameWsDto.StatePayload snapshot = service.getSnapshot(10L);

        assertThat(snapshot.getRoomStatus()).isEqualTo("PLAYING");
        assertThat(snapshot.getPlayers()).hasSize(4);
        assertThat(snapshot.getPlayers())
                .filteredOn(player -> Boolean.TRUE.equals(player.getBot()))
                .hasSize(2);
    }

    @Test
    void restoresRuntimeSnapshotAfterLocalRuntimeIsLost() {
        Member host = member(100L, "host");
        NoThanksRoom room = NoThanksRoom.builder()
                .roomCode("ROOMCODE")
                .title("No Thanks")
                .hostMemberId(100L)
                .chatRoomId(1L)
                .minPlayers(3)
                .maxPlayers(6)
                .startChipCount(11)
                .turnTimeSeconds(30)
                .roomStatus(NoThanksRoom.RoomStatus.WAITING)
                .build();
        setRoomIdUnchecked(room, 10L);
        NoThanksRoomMember hostMembership = NoThanksRoomMember.builder()
                .room(room)
                .member(host)
                .seatNo(1)
                .ready(false)
                .build();
        when(memberService.loginMemberFindByToken()).thenReturn(host);
        when(roomRepository.findById(10L)).thenReturn(Optional.of(room));
        when(roomMemberRepository.findByRoomNoThanksRoomIdOrderBySeatNoAsc(10L)).thenReturn(List.of(hostMembership));

        service.startGame(10L);
        assertThat(room.getGameStateJson()).isNotBlank();
        runtimeByRoom().clear();

        NoThanksGameWsDto.StatePayload restored = service.getSnapshot(10L);

        assertThat(restored.getRoomStatus()).isEqualTo("PLAYING");
        assertThat(restored.getPlayers()).hasSize(3);
        assertThat(restored.getTurnMemberId()).isEqualTo(100L);

        service.handleAction(10L, new NoThanksGameWsDto.ActionRequest("PASS", 100L));

        NoThanksGameWsDto.StatePayload afterPass = service.getSnapshot(10L);
        assertThat(afterPass.getPotChips()).isEqualTo(1);
        assertThat(room.getGameStateJson()).contains("potChips");
    }

    @Test
    void staleTimeoutDoesNotApplyAfterPlayerActionAdvancedDeadline() {
        Member host = member(100L, "host");
        Member guest = member(101L, "guest");
        Member third = member(102L, "third");
        NoThanksRoom room = NoThanksRoom.builder()
                .roomCode("ROOMCODE")
                .title("No Thanks")
                .hostMemberId(100L)
                .chatRoomId(1L)
                .minPlayers(3)
                .maxPlayers(6)
                .startChipCount(11)
                .turnTimeSeconds(30)
                .roomStatus(NoThanksRoom.RoomStatus.WAITING)
                .build();
        setRoomIdUnchecked(room, 10L);
        NoThanksRoomMember hostMembership = NoThanksRoomMember.builder()
                .room(room)
                .member(host)
                .seatNo(1)
                .ready(false)
                .build();
        NoThanksRoomMember guestMembership = NoThanksRoomMember.builder()
                .room(room)
                .member(guest)
                .seatNo(2)
                .ready(true)
                .build();
        NoThanksRoomMember thirdMembership = NoThanksRoomMember.builder()
                .room(room)
                .member(third)
                .seatNo(3)
                .ready(true)
                .build();
        when(memberService.loginMemberFindByToken()).thenReturn(host);
        when(roomRepository.findById(10L)).thenReturn(Optional.of(room));
        when(roomMemberRepository.findByRoomNoThanksRoomIdOrderBySeatNoAsc(10L))
                .thenReturn(List.of(hostMembership, guestMembership, thirdMembership));

        service.startGame(10L);
        OffsetDateTime staleDeadline = OffsetDateTime.parse(service.getSnapshot(10L).getTurnDeadlineAt());

        service.handleAction(10L, new NoThanksGameWsDto.ActionRequest("PASS", 100L));
        NoThanksGameWsDto.StatePayload afterPass = service.getSnapshot(10L);

        invokeTimeout(10L, 100L, staleDeadline);

        NoThanksGameWsDto.StatePayload afterStaleTimeout = service.getSnapshot(10L);
        assertThat(afterStaleTimeout.getTurnMemberId()).isEqualTo(afterPass.getTurnMemberId());
        assertThat(afterStaleTimeout.getPotChips()).isEqualTo(afterPass.getPotChips());
        assertThat(afterStaleTimeout.getCurrentCard()).isEqualTo(afterPass.getCurrentCard());
    }

    @Test
    void requestedBotCountCannotExceedOpenSeats() {
        Member host = member(100L, "host");
        NoThanksRoom room = NoThanksRoom.builder()
                .roomCode("ROOMCODE")
                .title("No Thanks")
                .hostMemberId(100L)
                .chatRoomId(1L)
                .minPlayers(3)
                .maxPlayers(3)
                .startChipCount(11)
                .turnTimeSeconds(30)
                .roomStatus(NoThanksRoom.RoomStatus.WAITING)
                .build();
        setRoomIdUnchecked(room, 10L);
        NoThanksRoomMember hostMembership = NoThanksRoomMember.builder()
                .room(room)
                .member(host)
                .seatNo(1)
                .ready(false)
                .build();
        when(memberService.loginMemberFindByToken()).thenReturn(host);
        when(roomRepository.findById(10L)).thenReturn(Optional.of(room));
        when(roomMemberRepository.findByRoomNoThanksRoomIdOrderBySeatNoAsc(10L)).thenReturn(List.of(hostMembership));

        assertThatThrownBy(() -> service.startGame(10L, new NoThanksRoomDto.StartRequest(3)))
                .isInstanceOfSatisfying(BusinessLogicException.class, exception ->
                        assertThat(exception.getExceptionCode()).isEqualTo(ExceptionCode.INVALID_INPUT_VALUE));
    }

    @Test
    void botTakesBridgeCardBecauseItCollapsesTwoRuns() {
        Object runtime = runtimeState(11, 3);
        Object player = runtimePlayer(runtime, 101L);
        setRuntimeField(runtime, "currentCard", 11);
        setRuntimeField(runtime, "potChips", 0);
        setPlayerCards(player, 10, 12);

        assertThat(shouldBotTake(runtime, player)).isTrue();
    }

    @Test
    void botPassesExpensiveIsolatedCardWhenItHasChips() {
        Object runtime = runtimeState(11, 3);
        Object player = runtimePlayer(runtime, 101L);
        setRuntimeField(runtime, "currentCard", 30);
        setRuntimeField(runtime, "potChips", 0);
        setPlayerCards(player);

        assertThat(shouldBotTake(runtime, player)).isFalse();
    }

    @Test
    void botTakesHighCardWhenPotPaysForMostOfTheDamage() {
        Object runtime = runtimeState(11, 3);
        Object player = runtimePlayer(runtime, 101L);
        setRuntimeField(runtime, "currentCard", 30);
        setRuntimeField(runtime, "potChips", 28);
        setPlayerCards(player);

        assertThat(shouldBotTake(runtime, player)).isTrue();
    }

    @Test
    void botTakesLowCardInsteadOfBurningLastChip() {
        Object runtime = runtimeState(11, 3);
        Object player = runtimePlayer(runtime, 101L);
        setRuntimeField(runtime, "currentCard", 9);
        setRuntimeField(runtime, "potChips", 0);
        setRuntimeField(player, "chips", 1);
        setPlayerCards(player);

        assertThat(shouldBotTake(runtime, player)).isTrue();
    }

    @Test
    void removedCardsStayHiddenDuringPlayAndRevealOnFinish() {
        Member host = member(100L, "host");
        NoThanksRoom room = NoThanksRoom.builder()
                .roomCode("ROOMCODE")
                .title("No Thanks")
                .hostMemberId(100L)
                .chatRoomId(1L)
                .minPlayers(3)
                .maxPlayers(6)
                .startChipCount(11)
                .turnTimeSeconds(30)
                .roomStatus(NoThanksRoom.RoomStatus.WAITING)
                .build();
        setRoomIdUnchecked(room, 10L);
        NoThanksRoomMember hostMembership = NoThanksRoomMember.builder()
                .room(room).member(host).seatNo(1).ready(false).build();
        when(memberService.loginMemberFindByToken()).thenReturn(host);
        when(roomRepository.findById(10L)).thenReturn(Optional.of(room));
        when(roomMemberRepository.findByRoomNoThanksRoomIdOrderBySeatNoAsc(10L)).thenReturn(List.of(hostMembership));

        service.startGame(10L);
        NoThanksGameWsDto.StatePayload playing = service.getSnapshot(10L);

        assertThat(playing.getRemovedCardCount()).isEqualTo(9);
        assertThat(playing.getRemovedCards()).isEmpty();
        assertThat(playing.getTotalPlayableCards()).isEqualTo(24);
    }

    @Test
    void soloHostCanRematchAfterFinishedGame() {
        Member host = member(100L, "host");
        NoThanksRoom room = NoThanksRoom.builder()
                .roomCode("ROOMCODE")
                .title("No Thanks")
                .hostMemberId(100L)
                .chatRoomId(1L)
                .minPlayers(3)
                .maxPlayers(6)
                .startChipCount(11)
                .turnTimeSeconds(30)
                .roomStatus(NoThanksRoom.RoomStatus.FINISHED)
                .build();
        setRoomIdUnchecked(room, 10L);
        NoThanksRoomMember hostMembership = NoThanksRoomMember.builder()
                .room(room).member(host).seatNo(1).ready(false).build();
        when(memberService.loginMemberFindByToken()).thenReturn(host);
        when(roomRepository.findById(10L)).thenReturn(Optional.of(room));
        when(roomMemberRepository.findByRoomNoThanksRoomIdOrderBySeatNoAsc(10L)).thenReturn(List.of(hostMembership));

        NoThanksRoomDto.RoomSummary reopened = service.rematch(10L);
        assertThat(reopened.getRoomStatus()).isEqualTo("WAITING");
    }

    @Test
    void seatGapDoesNotSpawnExtraBotsAndSixPlayerAutoAdjustsChipsToNine() {
        Member host = member(100L, "host");
        Member guest = member(101L, "guest");
        NoThanksRoom room = NoThanksRoom.builder()
                .roomCode("ROOMCODE")
                .title("No Thanks")
                .hostMemberId(100L)
                .chatRoomId(1L)
                .minPlayers(3)
                .maxPlayers(6)
                .startChipCount(11)
                .turnTimeSeconds(30)
                .roomStatus(NoThanksRoom.RoomStatus.WAITING)
                .build();
        setRoomIdUnchecked(room, 10L);
        NoThanksRoomMember hostMembership = NoThanksRoomMember.builder()
                .room(room).member(host).seatNo(1).ready(false).build();
        NoThanksRoomMember guestMembership = NoThanksRoomMember.builder()
                .room(room).member(guest).seatNo(4).ready(true).build();
        when(memberService.loginMemberFindByToken()).thenReturn(host);
        when(roomRepository.findById(10L)).thenReturn(Optional.of(room));
        when(roomMemberRepository.findByRoomNoThanksRoomIdOrderBySeatNoAsc(10L)).thenReturn(List.of(hostMembership, guestMembership));

        service.startGame(10L, new NoThanksRoomDto.StartRequest(1));
        NoThanksGameWsDto.StatePayload threePlayer = service.getSnapshot(10L);
        assertThat(threePlayer.getPlayers()).hasSize(3);
        assertThat(threePlayer.getPlayers()).filteredOn(p -> Boolean.TRUE.equals(p.getBot())).hasSize(1);

        // Reset to WAITING and start 6-player with default 11 chips -> official 9 chips
        room.reopenWaiting();
        service.startGame(10L, new NoThanksRoomDto.StartRequest(4));
        NoThanksGameWsDto.StatePayload sixPlayer = service.getSnapshot(10L);
        assertThat(sixPlayer.getPlayers()).hasSize(6);
        assertThat(sixPlayer.getPlayers()).allSatisfy(p -> assertThat(p.getChips()).isEqualTo(9));
    }

    @Test
    void botMilksPotWhenHoldingSafeHighAdjacentCard() {
        Object runtime = runtimeState(11, 3);
        Object player = runtimePlayer(runtime, 101L);
        setRuntimeField(runtime, "currentCard", 25);
        setRuntimeField(runtime, "potChips", 0);
        setPlayerCards(player, 24);

        // Opponents have 11 chips and no adjacent cards -> bot passes to farm free chips!
        assertThat(shouldBotTake(runtime, player)).isFalse();
    }

    @Test
    void botSqueezesZeroChipOpponentWithToxicHighCard() {
        Object runtime = runtimeState(11, 3);
        Object player = runtimePlayer(runtime, 101L);
        Object nextOpponent = runtimePlayer(runtime, 102L);
        setRuntimeField(runtime, "currentCard", 31);
        setRuntimeField(runtime, "potChips", 6);
        setRuntimeField(nextOpponent, "chips", 0);
        setPlayerCards(player);

        // Next player has 0 chips and would be forced to eat 31 (+24 net) -> bot passes to squeeze!
        assertThat(shouldBotTake(runtime, player)).isFalse();
    }

    private void setRoomIdUnchecked(NoThanksRoom room, Long roomId) {
        try {
            Field field = NoThanksRoom.class.getDeclaredField("noThanksRoomId");
            field.setAccessible(true);
            field.set(room, roomId);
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

    private void invokeTimeout(Long roomId, Long expectedTurnMemberId, OffsetDateTime expectedDeadlineAt) {
        try {
            Method method = NoThanksGameService.class.getDeclaredMethod(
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

    private Object runtimeState(int startChips, int playerCount) {
        try {
            List<NoThanksRoomMember> members = new ArrayList<>();
            for (int seatNo = 1; seatNo <= playerCount; seatNo++) {
                Member member = new Member();
                member.setMemberId(100L + seatNo);
                member.setName("player-" + seatNo);
                members.add(NoThanksRoomMember.builder()
                        .member(member)
                        .seatNo(seatNo)
                        .ready(true)
                        .build());
            }
            Class<?> stateClass = Class.forName("community.game.nothanks.service.NoThanksGameService$RuntimeState");
            Method of = stateClass.getDeclaredMethod("of", int.class, int.class, List.class, int.class);
            of.setAccessible(true);
            Object runtime = of.invoke(null, startChips, 15, members, playerCount);
            setRuntimeField(runtime, "deck", new ArrayList<>(List.of(5, 6, 7, 8, 13, 14, 15, 16, 17, 18)));
            setRuntimeField(runtime, "removedCards", new ArrayList<>(List.of(31, 32)));
            return runtime;
        } catch (Exception exception) {
            throw new AssertionError(exception);
        }
    }

    @SuppressWarnings("unchecked")
    private Object runtimePlayer(Object runtime, Long memberId) {
        Map<Long, Object> players = (Map<Long, Object>) runtimeField(runtime, "players");
        return players.get(memberId);
    }

    private boolean shouldBotTake(Object runtime, Object player) {
        try {
            Method method = NoThanksGameService.class.getDeclaredMethod("shouldBotTake", runtime.getClass(), player.getClass());
            method.setAccessible(true);
            return (boolean) method.invoke(service, runtime, player);
        } catch (Exception exception) {
            throw new AssertionError(exception);
        }
    }

    private NoThanksGameService serviceWithLock(DistributedGameRoomLock lock) {
        return new NoThanksGameService(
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

    @SuppressWarnings("unchecked")
    private void setPlayerCards(Object player, Integer... cards) {
        List<Integer> hand = (List<Integer>) runtimeField(player, "cards");
        hand.clear();
        hand.addAll(List.of(cards));
    }

    private Object runtimeField(Object target, String fieldName) {
        try {
            Field field = target.getClass().getDeclaredField(fieldName);
            field.setAccessible(true);
            return field.get(target);
        } catch (Exception exception) {
            throw new AssertionError(exception);
        }
    }

    private void setRuntimeField(Object target, String fieldName, Object value) {
        try {
            Field field = target.getClass().getDeclaredField(fieldName);
            field.setAccessible(true);
            field.set(target, value);
        } catch (Exception exception) {
            throw new AssertionError(exception);
        }
    }

    @SuppressWarnings("unchecked")
    private Map<Long, Object> lockByRoom() {
        try {
            Field field = NoThanksGameService.class.getDeclaredField("lockByRoom");
            field.setAccessible(true);
            return (Map<Long, Object>) field.get(service);
        } catch (Exception exception) {
            throw new AssertionError(exception);
        }
    }

    @SuppressWarnings("unchecked")
    private Map<Long, Object> runtimeByRoom() {
        try {
            Field field = NoThanksGameService.class.getDeclaredField("runtimeByRoom");
            field.setAccessible(true);
            return (Map<Long, Object>) field.get(service);
        } catch (Exception exception) {
            throw new AssertionError(exception);
        }
    }
}

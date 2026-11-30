package community.game.nothanks.service;

import com.fasterxml.jackson.core.JsonProcessingException;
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
import community.game.support.BoardGameBotProfile;
import community.member.dto.LevelDto;
import community.member.entity.Level;
import community.member.entity.Member;
import community.member.service.LevelService;
import community.member.service.MemberService;
import community.member.support.ProfileUrlNormalizer;
import community.realtime.RealtimeFanoutPublisher;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionOperations;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import javax.annotation.PreDestroy;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class NoThanksGameService {
    private static final int MIN_PLAYERS = 3;
    private static final int MAX_PLAYERS = 6;
    private static final int CARD_MIN = 3;
    private static final int CARD_MAX = 35;
    private static final int REMOVE_CARD_COUNT = 9;
    private static final int DEFAULT_START_CHIPS = 11;
    private static final int DEFAULT_TURN_SECONDS = 15;
    private static final int WAITING_ROOM_LIST_LIMIT = 50;
    private static final int MY_ACTIVE_ROOM_LIST_LIMIT = 20;
    private static final int INACTIVE_ROOM_CLEANUP_BATCH_SIZE = 100;
    private static final long BOT_MEMBER_ID_BASE = 9_100_000_000_000L;
    private static final long BOT_TURN_DELAY_SECONDS = 1L;
    private static final Duration ROOM_MUTATION_LOCK_LEASE = Duration.ofSeconds(30);
    private static final ZoneId KST = ZoneId.of("Asia/Seoul");
    private static final DateTimeFormatter TIME_FORMATTER = DateTimeFormatter.ISO_OFFSET_DATE_TIME;

    private final NoThanksRoomRepository roomRepository;
    private final NoThanksRoomMemberRepository roomMemberRepository;
    private final MemberService memberService;
    private final ChatRoomMemberRepository chatRoomMemberRepository;
    private final ChatService chatService;
    private final GameRoomChatService gameRoomChatService;
    private final RealtimeFanoutPublisher realtimeFanoutPublisher;
    private final LevelService levelService;
    private final ObjectMapper objectMapper;
    private final DistributedGameRoomLock distributedGameRoomLock;

    // 스케줄러 스레드의 onTimeout 내부 호출에서도 DB 트랜잭션이 적용되도록 TransactionOperations를 주입한다.
    @Autowired(required = false)
    private TransactionOperations transactionOperations;

    private final Map<Long, RuntimeState> runtimeByRoom = new ConcurrentHashMap<>();
    private final Map<Long, ScheduledFuture<?>> timeoutByRoom = new ConcurrentHashMap<>();
    private final Map<Long, Object> lockByRoom = new ConcurrentHashMap<>();
    private final ScheduledExecutorService scheduler = Executors.newScheduledThreadPool(2);

    @PreDestroy
    public void shutdownScheduler() {
        scheduler.shutdownNow();
    }

    @Transactional
    public NoThanksRoomDto.RoomSummary createRoom(NoThanksRoomDto.CreateRequest request) {
        Member me = memberService.loginMemberFindByToken();
        if (request == null) {
            request = new NoThanksRoomDto.CreateRequest(null, null, null);
        }
        String title = (request.getTitle() == null || request.getTitle().isBlank())
                ? me.getName() + "님의 노땡스 방"
                : request.getTitle().trim();
        int startChipCount = sanitizeStartChipCount(request.getStartChipCount());
        int turnSeconds = sanitizeTurnSeconds(request.getTurnTimeSeconds());
        if (title.length() > 120) {
            title = title.substring(0, 120);
        }

        NoThanksRoom room = roomRepository.save(NoThanksRoom.builder()
                .roomCode(UUID.randomUUID().toString().substring(0, 8).toUpperCase())
                .title(title)
                .hostMemberId(me.getMemberId())
                .chatRoomId(0L)
                .minPlayers(MIN_PLAYERS)
                .maxPlayers(MAX_PLAYERS)
                .startChipCount(startChipCount)
                .turnTimeSeconds(turnSeconds)
                .roomStatus(NoThanksRoom.RoomStatus.WAITING)
                .build());

        roomMemberRepository.save(NoThanksRoomMember.builder()
                .room(room)
                .member(me)
                .seatNo(1)
                .ready(false)
                .build());
        return summary(room);
    }

    @Transactional
    public List<NoThanksRoomDto.RoomSummary> listWaitingRooms() {
        List<NoThanksRoom> rooms = roomRepository.findByRoomStatusOrderByCreatedAtDescNoThanksRoomIdDesc(
                NoThanksRoom.RoomStatus.WAITING,
                PageRequest.of(0, WAITING_ROOM_LIST_LIMIT)
        );
        return summaries(filterAndExpireInactive(rooms));
    }

    @Transactional
    public List<NoThanksRoomDto.RoomSummary> listMyActiveRooms() {
        Member me = memberService.loginMemberFindByToken();
        List<NoThanksRoom> rooms = findActiveRoomsForMember(me.getMemberId());
        return summaries(rooms);
    }

    @Transactional
    public List<NoThanksRoom> findActiveRoomsForMember(Long memberId) {
        List<NoThanksRoom.RoomStatus> statuses = List.of(
                NoThanksRoom.RoomStatus.WAITING,
                NoThanksRoom.RoomStatus.PLAYING,
                NoThanksRoom.RoomStatus.FINISHED
        );
        List<NoThanksRoom> rooms = roomMemberRepository
                .findByMemberMemberIdAndRoomRoomStatusInOrderByModifiedAtDescNoThanksRoomMemberIdDesc(
                        memberId,
                        statuses,
                        PageRequest.of(0, MY_ACTIVE_ROOM_LIST_LIMIT)
                )
                .stream()
                .map(NoThanksRoomMember::getRoom)
                .distinct()
                .collect(Collectors.toList());
        return filterAndExpireInactive(rooms);
    }

    @Transactional
    public NoThanksRoomDto.RoomSummary joinRoom(Long roomId) {
        Member me = memberService.loginMemberFindByToken();
        NoThanksRoom room = findRoom(roomId);
        verifyWaiting(room);
        List<NoThanksRoomMember> members = roomMemberRepository.findByRoomNoThanksRoomIdOrderBySeatNoAsc(roomId);
        // 이미 조회한 멤버 목록으로 참여 여부를 판별해 중복 EXISTS 쿼리 2회를 제거한다.
        boolean alreadyJoined = members.stream()
                .anyMatch(member -> member.getMember() != null && Objects.equals(member.getMember().getMemberId(), me.getMemberId()));
        if (members.size() >= room.getMaxPlayers() && !alreadyJoined) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        if (!alreadyJoined) {
            int nextSeat = members.stream().map(NoThanksRoomMember::getSeatNo).max(Integer::compareTo).orElse(0) + 1;
            roomMemberRepository.save(NoThanksRoomMember.builder()
                    .room(room)
                    .member(me)
                    .seatNo(nextSeat)
                    .ready(false)
                    .build());
        }
        room.touchActivity();
        roomRepository.save(room);
        broadcast(roomId, "room_updated", "플레이어가 방에 입장했습니다.");
        return summary(room);
    }

    @Transactional
    public NoThanksRoomDto.RoomSummary joinRoomByCode(NoThanksRoomDto.JoinByCodeRequest request) {
        String roomCode = Optional.ofNullable(request)
                .map(NoThanksRoomDto.JoinByCodeRequest::getRoomCode)
                .map(String::trim)
                .map(String::toUpperCase)
                .filter(code -> !code.isBlank())
                .orElseThrow(() -> new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE));

        NoThanksRoom room = roomRepository.findByRoomCode(roomCode)
                .orElseThrow(() -> new BusinessLogicException(ExceptionCode.BOARD_NOT_FOUND));
        return joinRoom(room.getNoThanksRoomId());
    }

    @Transactional
    public NoThanksRoomDto.RoomSummary leaveRoom(Long roomId) {
        Member me = memberService.loginMemberFindByToken();
        NoThanksRoom room = findRoom(roomId);
        verifyWaitingOrFinished(room);
        NoThanksRoomMember target = roomMemberRepository.findByRoomNoThanksRoomIdAndMemberMemberId(roomId, me.getMemberId())
                .orElseThrow(() -> new BusinessLogicException(ExceptionCode.ACCESS_DENIED));
        roomMemberRepository.delete(target);
        deleteLegacyChatMember(room.getChatRoomId(), me.getMemberId());
        List<NoThanksRoomMember> remains = roomMemberRepository.findByRoomNoThanksRoomIdOrderBySeatNoAsc(roomId);
        if (remains.isEmpty()) {
            room.markCancelled();
            cancelTimeout(roomId);
            runtimeByRoom.remove(roomId);
            lockByRoom.remove(roomId);
            releaseLegacyChatTopic(room.getChatRoomId());
            gameRoomChatService.clearRoom("no-thanks", roomId);
            roomRepository.delete(room);
            return summary(room);
        }
        if (Objects.equals(room.getHostMemberId(), me.getMemberId())) {
            room.changeHost(remains.get(0).getMember().getMemberId());
        }
        room.touchActivity();
        roomRepository.save(room);
        broadcast(roomId, "room_updated", "플레이어가 방에서 나갔습니다.");
        return summary(room);
    }

    @Transactional
    public NoThanksRoomDto.RoomSummary updateSettings(Long roomId, NoThanksRoomDto.UpdateSettingsRequest request) {
        Member me = memberService.loginMemberFindByToken();
        NoThanksRoom room = findRoom(roomId);
        verifyWaiting(room);
        verifyHost(room, me.getMemberId());
        if (request == null) {
            request = new NoThanksRoomDto.UpdateSettingsRequest(null, null);
        }
        room.updateSettings(sanitizeStartChipCount(request.getStartChipCount()), sanitizeTurnSeconds(request.getTurnTimeSeconds()));
        roomRepository.save(room);
        broadcast(roomId, "room_updated", "방 설정이 저장되었습니다.");
        return summary(room);
    }

    @Transactional
    public void toggleReady(Long roomId) {
        Member me = memberService.loginMemberFindByToken();
        NoThanksRoom room = findRoom(roomId);
        verifyWaiting(room);
        NoThanksRoomMember roomMember = roomMemberRepository.findByRoomNoThanksRoomIdAndMemberMemberId(roomId, me.getMemberId())
                .orElseThrow(() -> new BusinessLogicException(ExceptionCode.ACCESS_DENIED));
        roomMember.setReady(!roomMember.isReady());
        roomMemberRepository.save(roomMember);
        room.touchActivity();
        roomRepository.save(room);
        broadcast(roomId, "room_updated", "준비 상태가 변경되었습니다.");
    }

    @Transactional
    public void startGame(Long roomId) {
        startGame(roomId, null);
    }

    @Transactional
    public void startGame(Long roomId, NoThanksRoomDto.StartRequest request) {
        Member me = memberService.loginMemberFindByToken();
        try (DistributedGameRoomLock.LockHandle ignored =
                     distributedGameRoomLock.acquire("no-thanks", roomId, ROOM_MUTATION_LOCK_LEASE)) {
        NoThanksRoom room = findRoom(roomId);
        verifyWaiting(room);
        verifyHost(room, me.getMemberId());
        List<NoThanksRoomMember> members = roomMemberRepository.findByRoomNoThanksRoomIdOrderBySeatNoAsc(roomId);
        Integer requestedBotCount = request == null ? null : request.getBotCount();
        int botCount = resolveStartBotCount(room, members.size(), requestedBotCount);
        int playerCount = members.size() + botCount;
        if (playerCount < room.getMinPlayers() || playerCount > room.getMaxPlayers()) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }

        room.markStarted();
        RuntimeState startedRuntime;
        synchronized (roomLock(roomId)) {
            RuntimeState rt = RuntimeState.of(room.getStartChipCount(), room.getTurnTimeSeconds(), members, playerCount);
            runtimeByRoom.put(roomId, rt);
            startFreshGame(rt);
            scheduleTimeout(roomId, rt);
            persistRuntimeState(room, rt);
            roomRepository.save(room);
            startedRuntime = rt;
        }
        broadcast(room, startedRuntime, "game_started", "노땡스 게임이 시작되었습니다.");
    }

    }

    private int resolveStartBotCount(NoThanksRoom room, int humanCount, Integer requestedBotCount) {
        if (humanCount <= 0 || humanCount > room.getMaxPlayers()) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        if (requestedBotCount != null) {
            if (requestedBotCount < 0 || requestedBotCount > room.getMaxPlayers() - humanCount) {
                throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
            }
            return requestedBotCount;
        }
        if (humanCount == 1 && room.getMinPlayers() > 1) {
            return room.getMinPlayers() - humanCount;
        }
        return 0;
    }

    @Transactional
    public NoThanksGameWsDto.StatePayload getSnapshot(Long roomId) {
        NoThanksRoom room = findRoom(roomId);
        if (isInactiveExpired(room, inactivityCutoff())) {
            destroyExpiredRooms(List.of(room));
            throw new BusinessLogicException(ExceptionCode.BOARD_NOT_FOUND);
        }
        return payload(room, runtimeFor(room), "snapshot", null);
    }

    @Transactional
    public NoThanksRoomDto.RoomSummary forceFinish(Long roomId) {
        Member me = memberService.loginMemberFindByToken();
        try (DistributedGameRoomLock.LockHandle ignored =
                     distributedGameRoomLock.acquire("no-thanks", roomId, ROOM_MUTATION_LOCK_LEASE)) {
        NoThanksRoom room = findRoom(roomId);
        if (room.getRoomStatus() != NoThanksRoom.RoomStatus.PLAYING) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        verifyHost(room, me.getMemberId());

        cancelTimeout(roomId);
        runtimeByRoom.remove(roomId);
        lockByRoom.remove(roomId);
        resetReadyStates(roomId);
        room.reopenWaiting();
        room.clearGameStateJson();
        roomRepository.save(room);
        gameRoomChatService.clearRoom("no-thanks", roomId);
        broadcast(room, null, "game_forced_finished", "현재 게임이 강제 종료되어 방이 대기 상태로 돌아왔습니다.");
        return summary(room);
    }

    }

    @Transactional
    public NoThanksRoomDto.RoomSummary rematch(Long roomId) {
        Member me = memberService.loginMemberFindByToken();
        try (DistributedGameRoomLock.LockHandle ignored =
                     distributedGameRoomLock.acquire("no-thanks", roomId, ROOM_MUTATION_LOCK_LEASE)) {
        NoThanksRoom room = findRoom(roomId);
        if (room.getRoomStatus() != NoThanksRoom.RoomStatus.FINISHED) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        verifyHost(room, me.getMemberId());
        List<NoThanksRoomMember> members = roomMemberRepository.findByRoomNoThanksRoomIdOrderBySeatNoAsc(roomId);
        if (members.size() < room.getMinPlayers()) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }

        members.forEach(member -> member.setReady(false));
        roomMemberRepository.saveAll(members);
        room.reopenWaiting();
        room.clearGameStateJson();
        roomRepository.save(room);

        cancelTimeout(roomId);
        runtimeByRoom.remove(roomId);
        lockByRoom.remove(roomId);
        gameRoomChatService.clearRoom("no-thanks", roomId);
        broadcast(room, null, "room_updated", "같은 방에서 다시 준비합니다.");
        return summary(room);
    }

    }

    @Transactional
    public void handleAction(Long roomId, NoThanksGameWsDto.ActionRequest action, String senderEmail) {
        if (senderEmail == null || senderEmail.isBlank()) {
            throw new BusinessLogicException(ExceptionCode.NOT_LOGIN);
        }
        if (action == null) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        Member sender = memberService.findActiveMemberByEmail(senderEmail);
        action.setMemberId(sender.getMemberId());
        handleAction(roomId, action);
    }

    @Transactional
    public void handleAction(Long roomId, NoThanksGameWsDto.ActionRequest action) {
        if (action == null || action.getMemberId() == null) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        try (DistributedGameRoomLock.LockHandle ignored =
                     distributedGameRoomLock.acquire("no-thanks", roomId, ROOM_MUTATION_LOCK_LEASE)) {
        synchronized (roomLock(roomId)) {
            NoThanksRoom room = findRoom(roomId);
            RuntimeState rt = runtimeForPlayingMutation(room);
            if (room.getRoomStatus() != NoThanksRoom.RoomStatus.PLAYING || rt == null) {
                throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
            }
            if (!Objects.equals(rt.turnMemberId, action.getMemberId())) {
                throw new BusinessLogicException(ExceptionCode.ACCESS_DENIED);
            }
            String type = Optional.ofNullable(action.getActionType()).orElse("").trim().toUpperCase();
            if ("PASS".equals(type)) {
                doPass(rt, action.getMemberId(), false);
                scheduleTimeout(roomId, rt);
                room.touchActivity();
                persistRuntimeState(room, rt);
                roomRepository.save(room);
                broadcast(room, rt, "player_passed", "현재 카드에 칩을 1개 올렸습니다.");
                return;
            }
            if ("TAKE".equals(type)) {
                doTake(room, rt, action.getMemberId(), false);
                return;
            }
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
    }

    }

    private void doPass(RuntimeState rt, Long memberId, boolean auto) {
        RuntimePlayer player = requireRuntimePlayer(rt, memberId);
        if (player.chips <= 0) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        player.chips -= 1;
        rt.potChips += 1;
        moveNextTurn(rt);
        if (auto) {
            rt.lastMessage = player.bot ? "AI가 칩 1개를 냈습니다." : "제한 시간이 지나 칩 1개를 자동으로 냈습니다.";
        }
    }

    private void doTake(NoThanksRoom room, RuntimeState rt, Long memberId, boolean auto) {
        RuntimePlayer player = requireRuntimePlayer(rt, memberId);
        if (rt.currentCard == null) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        player.cards.add(rt.currentCard);
        player.chips += rt.potChips;
        rt.currentCard = drawNextCard(rt);
        rt.potChips = 0;
        rt.turnMemberId = memberId;
        rt.turnCursor = rt.turnOrder.indexOf(memberId);
        if (auto) {
            rt.lastMessage = player.bot ? "AI가 카드를 가져갔습니다." : "제한 시간이 지나 카드를 자동으로 가져갔습니다.";
        }
        boolean touchActivity = !auto;
        if (rt.currentCard == null) {
            finishGame(room, rt, room.getNoThanksRoomId(), touchActivity);
            return;
        }
        if (touchActivity) {
            room.touchActivity();
        }
        scheduleTimeout(room.getNoThanksRoomId(), rt);
        persistRuntimeState(room, rt, touchActivity);
        roomRepository.save(room);
        broadcast(room, rt, auto ? "turn_timeout_auto_take" : "player_took_card", auto ? rt.lastMessage : "현재 카드를 가져갔습니다.");
    }

    private void finishGame(NoThanksRoom room, RuntimeState rt, Long roomId) {
        finishGame(room, rt, roomId, true);
    }

    private void finishGame(NoThanksRoom room, RuntimeState rt, Long roomId, boolean touchActivity) {
        calculateScores(rt);
        resetReadyStates(roomId);
        room.markFinished(touchActivity);
        awardGameCompletion(rt, roomId);
        persistRuntimeState(room, rt, touchActivity);
        roomRepository.save(room);
        NoThanksGameWsDto.StatePayload finishedPayload = payload(room, rt, "game_finished", "노땡스 게임이 종료되었습니다.");
        cancelTimeout(roomId);
        // 종료된 방의 런타임·락 맵 엔트리를 즉시 해제해 24시간 청소 주기 전 메모리 누수를 방지한다.
        runtimeByRoom.remove(roomId);
        lockByRoom.remove(roomId);
        gameRoomChatService.clearRoom("no-thanks", roomId);
        publishAfterCommit(roomId, finishedPayload);
    }

    private void startFreshGame(RuntimeState rt) {
        List<Integer> cards = new ArrayList<>();
        for (int value = CARD_MIN; value <= CARD_MAX; value++) {
            cards.add(value);
        }
        Collections.shuffle(cards);
        rt.removedCards = new ArrayList<>(cards.subList(0, REMOVE_CARD_COUNT));
        rt.deck = new ArrayList<>(cards.subList(REMOVE_CARD_COUNT, cards.size()));
        Collections.shuffle(rt.deck);
        rt.currentCard = drawNextCard(rt);
        rt.potChips = 0;
        rt.turnCursor = 0;
        rt.turnMemberId = rt.turnOrder.get(0);
        rt.turnDeadlineAt = null;
        rt.lastMessage = null;
    }

    private Integer drawNextCard(RuntimeState rt) {
        if (rt.deck.isEmpty()) {
            return null;
        }
        return rt.deck.remove(0);
    }

    private void calculateScores(RuntimeState rt) {
        for (RuntimePlayer player : rt.players.values()) {
            player.score = scoreCards(player.cards) - player.chips;
        }
    }

    private void awardGameCompletion(RuntimeState rt, Long roomId) {
        RuntimePlayer winner = findWinner(rt);
        String gameKey = "NO_THANKS:" + roomId;
        for (RuntimePlayer player : rt.players.values()) {
            if (player.bot) {
                continue;
            }
            Member member = memberService.findVerifiedMemberForUpdate(player.memberId);
            if (winner != null && Objects.equals(winner.memberId, player.memberId)) {
                levelService.grantGameWinExp(member, gameKey);
            } else {
                levelService.grantGameLossExp(member, gameKey);
            }
        }
    }

    private RuntimePlayer findWinner(RuntimeState rt) {
        return rt.players.values().stream()
                .filter(player -> player.score != null)
                .min(Comparator
                        .comparingInt((RuntimePlayer player) -> player.score)
                        .thenComparing(Comparator.comparingInt((RuntimePlayer player) -> player.chips).reversed())
                        .thenComparingInt(player -> player.seatNo))
                .orElse(null);
    }

    private void moveNextTurn(RuntimeState rt) {
        int currentIndex = rt.turnOrder.indexOf(rt.turnMemberId);
        int nextIndex = (currentIndex + 1) % rt.turnOrder.size();
        rt.turnMemberId = rt.turnOrder.get(nextIndex);
        rt.turnCursor = nextIndex;
    }

    private void scheduleTimeout(Long roomId, RuntimeState rt) {
        cancelTimeout(roomId);
        if (rt.turnMemberId == null || rt.currentCard == null) {
            return;
        }
        long delaySeconds = isBotTurn(rt) ? BOT_TURN_DELAY_SECONDS : rt.turnTimeSeconds;
        rt.turnDeadlineAt = OffsetDateTime.now(KST).plusSeconds(delaySeconds);
        Long expectedTurnMemberId = rt.turnMemberId;
        OffsetDateTime expectedDeadlineAt = rt.turnDeadlineAt;
        timeoutByRoom.put(roomId, scheduler.schedule(
                () -> onTimeout(roomId, expectedTurnMemberId, expectedDeadlineAt),
                delaySeconds,
                TimeUnit.SECONDS
        ));
    }

    private boolean isBotTurn(RuntimeState rt) {
        RuntimePlayer player = rt == null ? null : rt.players.get(rt.turnMemberId);
        return player != null && player.bot;
    }

    private void onTimeout(Long roomId, Long expectedTurnMemberId, OffsetDateTime expectedDeadlineAt) {
        Optional<DistributedGameRoomLock.LockHandle> acquired =
                distributedGameRoomLock.tryAcquire("no-thanks", roomId, ROOM_MUTATION_LOCK_LEASE);
        if (acquired.isEmpty()) {
            return;
        }
        try (DistributedGameRoomLock.LockHandle ignored = acquired.get()) {
            synchronized (roomLock(roomId)) {
                txOps().executeWithoutResult(status -> {
                    NoThanksRoom room = findRoom(roomId);
                    RuntimeState rt = runtimeForPlayingMutation(room);
                    if (room.getRoomStatus() != NoThanksRoom.RoomStatus.PLAYING
                            || rt == null
                            || rt.turnMemberId == null
                            || !matchesTimeout(rt, expectedTurnMemberId, expectedDeadlineAt)) {
                        return;
                    }
                    RuntimePlayer player = rt.players.get(rt.turnMemberId);
                    if (player == null) {
                        return;
                    }
                    if (player.bot && shouldBotTake(rt, player)) {
                        doTake(room, rt, rt.turnMemberId, true);
                        return;
                    }
                    if (player.chips > 0) {
                        doPass(rt, rt.turnMemberId, true);
                        scheduleTimeout(roomId, rt);
                        // 자동 타임아웃/AI 턴은 실제 유저 조작이 아니므로 마지막 활동 시각을 갱신하지 않는다.
                        persistRuntimeState(room, rt, false);
                        roomRepository.save(room);
                        broadcast(room, rt, "turn_timeout_auto_pass", rt.lastMessage);
                        return;
                    }
                    doTake(room, rt, rt.turnMemberId, true);
                });
            }
        }
    }

    private boolean shouldBotTake(RuntimeState rt, RuntimePlayer player) {
        if (rt.currentCard == null || player.chips <= 0) {
            return true;
        }
        BoardGameBotProfile profile = BoardGameBotProfile.forSeat("NO_THANKS", player.seatNo);
        TakeEvaluation take = evaluateTake(rt, player, rt.potChips);
        double takeLine = 4.5 + profile.riskTolerance * 3.0 - profile.patience * 2.0;
        takeLine += Math.max(0, 4 - player.chips) * 1.35;
        takeLine -= Math.max(0, player.chips - 12) * 0.25;
        if (rt.deck.size() < 8) {
            takeLine += 2.0;
        }
        if (rt.deck.size() < 4) {
            takeLine += 1.0;
        }
        if (take.card <= 9) {
            takeLine += 2.5;
        }
        if (take.adjacentCount > 0) {
            takeLine += 1.5 + profile.opportunism;
        }
        if (take.bridge) {
            takeLine += 2.5;
        }
        if (take.adjacentCount == 0 && take.availableNeighborCount == 0 && take.card >= 18) {
            takeLine -= 2.0;
        }
        if (take.adjacentCount == 0 && take.availableNeighborCount >= 2) {
            takeLine += profile.opportunism * 0.8;
        }
        double opponentGift = bestOpponentTakeDeltaAfterPass(rt, player);
        if (opponentGift <= 0.0) {
            takeLine += 1.5 + profile.disruption * 2.0;
        } else if (opponentGift <= 4.0) {
            takeLine += profile.disruption;
        }
        takeLine += profile.noise("take", rt.deck.size(), take.card) * 0.9 - 0.45;
        return take.scoreDelta <= takeLine;
    }

    private TakeEvaluation evaluateTake(RuntimeState rt, RuntimePlayer player, int potChips) {
        int card = rt.currentCard;
        int beforeScore = scoreCards(player.cards);
        List<Integer> afterCards = new ArrayList<>(player.cards);
        afterCards.add(card);
        int afterScore = scoreCards(afterCards);
        boolean leftHeld = player.cards.contains(card - 1);
        boolean rightHeld = player.cards.contains(card + 1);
        int adjacentCount = (leftHeld ? 1 : 0) + (rightHeld ? 1 : 0);
        int availableNeighborCount = 0;
        if (card > CARD_MIN && !leftHeld && !rt.removedCards.contains(card - 1)) {
            availableNeighborCount += 1;
        }
        if (card < CARD_MAX && !rightHeld && !rt.removedCards.contains(card + 1)) {
            availableNeighborCount += 1;
        }
        return new TakeEvaluation(
                card,
                afterScore - beforeScore - potChips,
                adjacentCount,
                leftHeld && rightHeld,
                availableNeighborCount
        );
    }

    private int scoreCards(List<Integer> cards) {
        List<Integer> sorted = new ArrayList<>(cards);
        Collections.sort(sorted);
        int score = 0;
        Integer previous = null;
        for (Integer card : sorted) {
            if (previous == null || card != previous + 1) {
                score += card;
            }
            previous = card;
        }
        return score;
    }

    private double bestOpponentTakeDeltaAfterPass(RuntimeState rt, RuntimePlayer player) {
        double bestDelta = Double.POSITIVE_INFINITY;
        for (RuntimePlayer opponent : rt.players.values()) {
            if (Objects.equals(opponent.memberId, player.memberId)) {
                continue;
            }
            TakeEvaluation opponentTake = evaluateTake(rt, opponent, rt.potChips + 1);
            double delta = opponentTake.scoreDelta;
            if (opponent.chips <= 0) {
                delta -= 2.0;
            }
            if (opponentTake.adjacentCount > 0) {
                delta -= 1.0;
            }
            bestDelta = Math.min(bestDelta, delta);
        }
        return bestDelta == Double.POSITIVE_INFINITY ? 99.0 : bestDelta;
    }

    private static final class TakeEvaluation {
        private final int card;
        private final int scoreDelta;
        private final int adjacentCount;
        private final boolean bridge;
        private final int availableNeighborCount;

        private TakeEvaluation(int card, int scoreDelta, int adjacentCount, boolean bridge, int availableNeighborCount) {
            this.card = card;
            this.scoreDelta = scoreDelta;
            this.adjacentCount = adjacentCount;
            this.bridge = bridge;
            this.availableNeighborCount = availableNeighborCount;
        }
    }

    private NoThanksRoom findRoom(Long roomId) {
        return roomRepository.findById(roomId)
                .orElseThrow(() -> new BusinessLogicException(ExceptionCode.BOARD_NOT_FOUND));
    }

    private RuntimePlayer requireRuntimePlayer(RuntimeState rt, Long memberId) {
        RuntimePlayer player = rt.players.get(memberId);
        if (player == null) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        return player;
    }

    private void verifyHost(NoThanksRoom room, Long memberId) {
        if (!Objects.equals(room.getHostMemberId(), memberId)) {
            throw new BusinessLogicException(ExceptionCode.ACCESS_DENIED);
        }
    }

    private void verifyWaiting(NoThanksRoom room) {
        if (room.getRoomStatus() != NoThanksRoom.RoomStatus.WAITING) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
    }

    private void verifyWaitingOrFinished(NoThanksRoom room) {
        if (room.getRoomStatus() != NoThanksRoom.RoomStatus.WAITING
                && room.getRoomStatus() != NoThanksRoom.RoomStatus.FINISHED) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
    }

    private boolean hasLegacyChatRoom(Long chatRoomId) {
        return chatRoomId != null && chatRoomId > 0;
    }

    private void deleteLegacyChatMember(Long chatRoomId, Long memberId) {
        if (!hasLegacyChatRoom(chatRoomId)) {
            return;
        }
        chatRoomMemberRepository.findByChatRoomChatRoomIdAndMemberMemberId(chatRoomId, memberId)
                .ifPresent(chatRoomMemberRepository::delete);
    }

    private void releaseLegacyChatTopic(Long chatRoomId) {
        if (hasLegacyChatRoom(chatRoomId)) {
            chatService.releaseTopicIfRoomUnused(chatRoomId);
        }
    }

    private void deleteLegacyChatMembers(Long chatRoomId) {
        if (hasLegacyChatRoom(chatRoomId)) {
            chatRoomMemberRepository.deleteByChatRoomChatRoomId(chatRoomId);
            chatService.releaseTopicIfRoomUnused(chatRoomId);
        }
    }

    private int sanitizeStartChipCount(Integer startChipCount) {
        int safe = startChipCount == null ? DEFAULT_START_CHIPS : startChipCount;
        if (safe < 5 || safe > 20) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        return safe;
    }

    private int sanitizeTurnSeconds(Integer turnTimeSeconds) {
        int safe = turnTimeSeconds == null ? DEFAULT_TURN_SECONDS : turnTimeSeconds;
        if (safe < 5 || safe > 60) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        return safe;
    }

    private void cancelTimeout(Long roomId) {
        ScheduledFuture<?> future = timeoutByRoom.remove(roomId);
        if (future != null) {
            future.cancel(false);
        }
    }

    @Transactional
    public int cleanupInactiveRooms() {
        return cleanupInactiveRooms(inactivityCutoff());
    }

    @Transactional
    int cleanupInactiveRooms(LocalDateTime cutoff) {
        List<NoThanksRoom.RoomStatus> statuses = List.of(
                NoThanksRoom.RoomStatus.WAITING,
                NoThanksRoom.RoomStatus.PLAYING,
                NoThanksRoom.RoomStatus.FINISHED,
                NoThanksRoom.RoomStatus.CANCELLED
        );
        int totalDeleted = 0;
        for (int batch = 0; batch < 20; batch++) {
            List<NoThanksRoom> rooms = roomRepository.findInactiveRooms(
                    cutoff,
                    statuses,
                    PageRequest.of(0, INACTIVE_ROOM_CLEANUP_BATCH_SIZE)
            );
            if (rooms.isEmpty()) {
                break;
            }
            destroyExpiredRooms(rooms);
            totalDeleted += rooms.size();
            if (rooms.size() < INACTIVE_ROOM_CLEANUP_BATCH_SIZE) {
                break;
            }
        }
        return totalDeleted;
    }

    private LocalDateTime inactivityCutoff() {
        return LocalDateTime.now().minusDays(1);
    }

    private boolean isInactiveExpired(NoThanksRoom room, LocalDateTime cutoff) {
        if (room == null) {
            return false;
        }
        LocalDateTime reference = room.getLastActivityAt() != null ? room.getLastActivityAt() : room.getModifiedAt();
        return reference != null && reference.isBefore(cutoff);
    }

    private List<NoThanksRoom> filterAndExpireInactive(List<NoThanksRoom> rooms) {
        if (rooms == null || rooms.isEmpty()) {
            return List.of();
        }
        LocalDateTime cutoff = inactivityCutoff();
        List<NoThanksRoom> expired = new ArrayList<>();
        List<NoThanksRoom> active = new ArrayList<>();
        for (NoThanksRoom room : rooms) {
            if (isInactiveExpired(room, cutoff)) {
                expired.add(room);
            } else {
                active.add(room);
            }
        }
        if (!expired.isEmpty()) {
            destroyExpiredRooms(expired);
        }
        return active;
    }

    private void destroyExpiredRooms(List<NoThanksRoom> rooms) {
        if (rooms == null || rooms.isEmpty()) {
            return;
        }
        rooms.forEach(room -> {
            Long roomId = room.getNoThanksRoomId();
            cancelTimeout(roomId);
            runtimeByRoom.remove(roomId);
            lockByRoom.remove(roomId);
            roomMemberRepository.deleteByRoomNoThanksRoomId(roomId);
            deleteLegacyChatMembers(room.getChatRoomId());
            gameRoomChatService.clearRoom("no-thanks", roomId);
        });
        roomMemberRepository.flush();
        roomRepository.deleteAll(rooms);
        roomRepository.flush();
    }

    private void resetReadyStates(Long roomId) {
        List<NoThanksRoomMember> members = roomMemberRepository.findByRoomNoThanksRoomIdOrderBySeatNoAsc(roomId);
        if (members.isEmpty()) {
            return;
        }
        members.forEach(member -> member.setReady(false));
        roomMemberRepository.saveAll(members);
    }

    private Object roomLock(Long roomId) {
        return lockByRoom.computeIfAbsent(roomId, key -> new Object());
    }

    private TransactionOperations txOps() {
        return transactionOperations != null ? transactionOperations : TransactionOperations.withoutTransaction();
    }

    private void broadcast(Long roomId, String eventType, String message) {
        NoThanksRoom room = findRoom(roomId);
        broadcast(room, runtimeByRoom.get(roomId), eventType, message);
    }

    private void broadcast(NoThanksRoom room, RuntimeState rt, String eventType, String message) {
        if (room == null || room.getNoThanksRoomId() == null) {
            return;
        }
        NoThanksGameWsDto.StatePayload statePayload = payload(room, rt, eventType, message);
        publishAfterCommit(room.getNoThanksRoomId(), statePayload);
    }

    private void publishAfterCommit(Long roomId, NoThanksGameWsDto.StatePayload statePayload) {
        String destination = "/sub/game/no-thanks/room/" + roomId;
        // DB 트랜잭션 커밋 이후에 Redis 팬아웃을 수행해 트랜잭션·락 점유 시간을 줄인다.
        runAfterCommit(() -> realtimeFanoutPublisher.convertAndSend(destination, statePayload));
    }

    private void runAfterCommit(Runnable task) {
        community.game.support.GameRoomCommonSupport.runAfterCommit(task);
    }

    private RuntimeState runtimeForPlaying(NoThanksRoom room) {
        if (room == null || room.getRoomStatus() != NoThanksRoom.RoomStatus.PLAYING) {
            return null;
        }
        return runtimeFor(room);
    }

    private RuntimeState runtimeForPlayingMutation(NoThanksRoom room) {
        if (room == null || room.getRoomStatus() != NoThanksRoom.RoomStatus.PLAYING) {
            return null;
        }
        RuntimeState restored = restoreRuntimeState(room);
        if (restored != null) {
            runtimeByRoom.put(room.getNoThanksRoomId(), restored);
            return restored;
        }
        return runtimeFor(room);
    }

    private RuntimeState runtimeFor(NoThanksRoom room) {
        if (room == null || room.getNoThanksRoomId() == null) {
            return null;
        }
        Long roomId = room.getNoThanksRoomId();
        RuntimeState runtime = runtimeByRoom.get(roomId);
        if (room.getRoomStatus() != NoThanksRoom.RoomStatus.PLAYING) {
            if (runtime != null) {
                return runtime;
            }
            return room.getRoomStatus() == NoThanksRoom.RoomStatus.FINISHED ? restoreRuntimeState(room) : null;
        }
        RuntimeState restored = restoreRuntimeState(room);
        if (restored != null) {
            runtimeByRoom.put(roomId, restored);
            if (runtime == null) {
                scheduleRestoredTimeout(roomId, restored);
            }
            return restored;
        }
        if (runtime != null) {
            return runtime;
        }
        synchronized (roomLock(roomId)) {
            runtime = runtimeByRoom.get(roomId);
            if (runtime != null) {
                return runtime;
            }
            runtime = restoreRuntimeState(room);
            if (runtime != null) {
                runtimeByRoom.put(roomId, runtime);
                scheduleRestoredTimeout(roomId, runtime);
            }
            return runtime;
        }
    }

    private boolean matchesTimeout(RuntimeState runtime, Long expectedTurnMemberId, OffsetDateTime expectedDeadlineAt) {
        return runtime != null
                && Objects.equals(runtime.turnMemberId, expectedTurnMemberId)
                && Objects.equals(runtime.turnDeadlineAt, expectedDeadlineAt);
    }

    private void persistRuntimeState(NoThanksRoom room, RuntimeState runtime) {
        persistRuntimeState(room, runtime, true);
    }

    private void persistRuntimeState(NoThanksRoom room, RuntimeState runtime, boolean touchActivity) {
        if (room == null || runtime == null) {
            return;
        }
        try {
            room.updateGameStateJson(objectMapper.writeValueAsString(RuntimeSnapshot.from(runtime)), touchActivity);
        } catch (JsonProcessingException ex) {
            log.warn("No Thanks runtime snapshot write failed. roomId={}, errorType={}",
                    room.getNoThanksRoomId(),
                    ex.getClass().getSimpleName());
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
    }

    private RuntimeState restoreRuntimeState(NoThanksRoom room) {
        String snapshotJson = room.getGameStateJson();
        if (snapshotJson == null || snapshotJson.isBlank()) {
            return null;
        }
        try {
            return objectMapper.readValue(snapshotJson, RuntimeSnapshot.class).toRuntime();
        } catch (Exception ex) {
            log.warn("No Thanks runtime snapshot restore failed. roomId={}, errorType={}",
                    room.getNoThanksRoomId(),
                    ex.getClass().getSimpleName());
            return null;
        }
    }

    private void scheduleRestoredTimeout(Long roomId, RuntimeState runtime) {
        cancelTimeout(roomId);
        if (runtime == null || runtime.turnMemberId == null || runtime.currentCard == null) {
            return;
        }
        long delaySeconds = 1L;
        if (runtime.turnDeadlineAt != null) {
            delaySeconds = Math.max(1L, Duration.between(OffsetDateTime.now(KST), runtime.turnDeadlineAt).getSeconds());
        } else if (isBotTurn(runtime)) {
            delaySeconds = BOT_TURN_DELAY_SECONDS;
        }
        Long expectedTurnMemberId = runtime.turnMemberId;
        OffsetDateTime expectedDeadlineAt = runtime.turnDeadlineAt;
        timeoutByRoom.put(roomId, scheduler.schedule(
                () -> onTimeout(roomId, expectedTurnMemberId, expectedDeadlineAt),
                delaySeconds,
                TimeUnit.SECONDS
        ));
    }

    private List<NoThanksRoomDto.RoomSummary> summaries(List<NoThanksRoom> rooms) {
        if (rooms == null || rooms.isEmpty()) {
            return List.of();
        }
        List<Long> roomIds = rooms.stream()
                .map(NoThanksRoom::getNoThanksRoomId)
                .filter(Objects::nonNull)
                .distinct()
                .collect(Collectors.toList());
        // 방 목록의 참여자·레벨을 단일 배치 쿼리로 읽어 N+1을 제거한다.
        List<NoThanksRoomMember> batchMembers = roomIds.isEmpty()
                ? List.of()
                : roomMemberRepository.findWithMemberAndLevelByRoomIds(roomIds);
        if (batchMembers == null || batchMembers.isEmpty()) {
            return rooms.stream().map(this::summary).collect(Collectors.toList());
        }
        Map<Long, List<NoThanksRoomMember>> membersByRoomId = batchMembers.stream()
                .filter(member -> member.getRoom() != null && member.getRoom().getNoThanksRoomId() != null)
                .collect(Collectors.groupingBy(member -> member.getRoom().getNoThanksRoomId()));
        return rooms.stream()
                .map(room -> summary(room, membersByRoomId.getOrDefault(room.getNoThanksRoomId(), List.of())))
                .collect(Collectors.toList());
    }

    private NoThanksRoomDto.RoomSummary summary(NoThanksRoom room) {
        return summary(room, roomMemberRepository.findByRoomNoThanksRoomIdOrderBySeatNoAsc(room.getNoThanksRoomId()));
    }

    private NoThanksRoomDto.RoomSummary summary(NoThanksRoom room, List<NoThanksRoomMember> members) {
        List<NoThanksRoomDto.PlayerSummary> players = (members == null ? List.<NoThanksRoomMember>of() : members)
                .stream()
                .map(this::playerSummary)
                .collect(Collectors.toList());
        return NoThanksRoomDto.RoomSummary.builder()
                .roomId(room.getNoThanksRoomId())
                .roomCode(room.getRoomCode())
                .title(room.getTitle())
                .roomStatus(room.getRoomStatus().name())
                .hostMemberId(room.getHostMemberId())
                .chatRoomId(room.getChatRoomId())
                .minPlayers(room.getMinPlayers())
                .maxPlayers(room.getMaxPlayers())
                .startChipCount(room.getStartChipCount())
                .turnTimeSeconds(room.getTurnTimeSeconds())
                .players(players)
                .build();
    }

    private NoThanksRoomDto.PlayerSummary playerSummary(NoThanksRoomMember roomMember) {
        Member member = roomMember.getMember();
        LevelDto level = levelSnapshot(member);
        return NoThanksRoomDto.PlayerSummary.builder()
                .memberId(member.getMemberId())
                .nickname(member.getName())
                .profileUrl(ProfileUrlNormalizer.normalize(member.getProfileUrl()))
                .level(level == null ? null : level.getLevel())
                .rewardTier(level == null ? null : level.getRewardTier())
                .frameCode(level == null ? null : level.getFrameCode())
                .seatNo(roomMember.getSeatNo())
                .ready(roomMember.isReady())
                .build();
    }

    private NoThanksGameWsDto.PlayerState waitingPlayerState(NoThanksRoomMember roomMember, int startChipCount) {
        Member member = roomMember.getMember();
        LevelDto level = levelSnapshot(member);
        return NoThanksGameWsDto.PlayerState.builder()
                .memberId(member.getMemberId())
                .nickname(member.getName())
                .profileUrl(ProfileUrlNormalizer.normalize(member.getProfileUrl()))
                .level(level == null ? null : level.getLevel())
                .rewardTier(level == null ? null : level.getRewardTier())
                .frameCode(level == null ? null : level.getFrameCode())
                .seatNo(roomMember.getSeatNo())
                .ready(roomMember.isReady())
                .bot(false)
                .chips(startChipCount)
                .cards(List.of())
                .score(null)
                .build();
    }

    private LevelDto levelSnapshot(Member member) {
        return community.game.support.GameRoomCommonSupport.levelSnapshot(member, levelService);
    }

    private NoThanksGameWsDto.StatePayload payload(NoThanksRoom room, RuntimeState rt, String eventType, String message) {
        if (rt == null) {
            List<NoThanksGameWsDto.PlayerState> waitingPlayers = roomMemberRepository
                    .findByRoomNoThanksRoomIdOrderBySeatNoAsc(room.getNoThanksRoomId())
                    .stream()
                    .map(member -> waitingPlayerState(member, room.getStartChipCount()))
                    .collect(Collectors.toList());
            return NoThanksGameWsDto.StatePayload.builder()
                    .eventType(eventType)
                    .eventId(newEventId())
                    .serverSentAt(serverSentAt())
                    .roomId(room.getNoThanksRoomId())
                    .roomCode(room.getRoomCode())
                    .roomStatus(room.getRoomStatus().name())
                    .phase(room.getRoomStatus().name())
                    .turnMemberId(null)
                    .turnDeadlineAt(null)
                    .chatRoomId(room.getChatRoomId())
                    .currentCard(null)
                    .potChips(0)
                    .deckRemainingCount(0)
                    .removedCards(List.of())
                    .winnerMemberId(null)
                    .message(message)
                    .players(waitingPlayers)
                    .build();
        }

        List<NoThanksGameWsDto.PlayerState> players = rt.turnOrder.stream()
                .map(rt.players::get)
                .filter(Objects::nonNull)
                .map(player -> NoThanksGameWsDto.PlayerState.builder()
                        .memberId(player.memberId)
                        .nickname(player.nickname)
                        .profileUrl(player.profileUrl)
                        .level(player.level)
                        .rewardTier(null)
                        .frameCode(null)
                        .seatNo(player.seatNo)
                        .ready(false)
                        .bot(player.bot)
                        .chips(player.chips)
                        .cards(new ArrayList<>(player.cards))
                        .score(player.score)
                        .build())
                .collect(Collectors.toList());

        RuntimePlayer winner = null;
        if (room.getRoomStatus() == NoThanksRoom.RoomStatus.FINISHED) {
            winner = rt.players.values().stream()
                    .min(Comparator
                            .comparingInt((RuntimePlayer player) -> player.score)
                            .thenComparing(Comparator.comparingInt((RuntimePlayer player) -> player.chips).reversed())
                            .thenComparingInt(player -> player.seatNo))
                    .orElse(null);
        }

        return NoThanksGameWsDto.StatePayload.builder()
                .eventType(eventType)
                .eventId(newEventId())
                .serverSentAt(serverSentAt())
                .roomId(room.getNoThanksRoomId())
                .roomCode(room.getRoomCode())
                .roomStatus(room.getRoomStatus().name())
                .phase(room.getRoomStatus().name())
                .turnMemberId(rt.turnMemberId)
                .turnDeadlineAt(rt.turnDeadlineAt == null ? null : rt.turnDeadlineAt.format(TIME_FORMATTER))
                .chatRoomId(room.getChatRoomId())
                .currentCard(rt.currentCard)
                .potChips(rt.potChips)
                .deckRemainingCount(rt.deck.size())
                .removedCards(new ArrayList<>(rt.removedCards))
                .winnerMemberId(winner == null ? null : winner.memberId)
                .message(message)
                .players(players)
                .build();
    }

    private String newEventId() {
        return UUID.randomUUID().toString();
    }

    private String serverSentAt() {
        return OffsetDateTime.now(KST).format(TIME_FORMATTER);
    }

    private static final class RuntimeSnapshot {
        public int turnTimeSeconds;
        public List<Long> turnOrder = new ArrayList<>();
        public Map<Long, RuntimePlayerSnapshot> players = new LinkedHashMap<>();
        public List<Integer> deck = new ArrayList<>();
        public List<Integer> removedCards = new ArrayList<>();
        public int turnCursor;
        public Long turnMemberId;
        public String turnDeadlineAt;
        public Integer currentCard;
        public int potChips;
        public String lastMessage;

        static RuntimeSnapshot from(RuntimeState runtime) {
            RuntimeSnapshot snapshot = new RuntimeSnapshot();
            snapshot.turnTimeSeconds = runtime.turnTimeSeconds;
            snapshot.turnOrder = new ArrayList<>(runtime.turnOrder);
            runtime.players.forEach((memberId, player) -> snapshot.players.put(memberId, RuntimePlayerSnapshot.from(player)));
            snapshot.deck = new ArrayList<>(runtime.deck);
            snapshot.removedCards = new ArrayList<>(runtime.removedCards);
            snapshot.turnCursor = runtime.turnCursor;
            snapshot.turnMemberId = runtime.turnMemberId;
            snapshot.turnDeadlineAt = runtime.turnDeadlineAt == null ? null : runtime.turnDeadlineAt.format(TIME_FORMATTER);
            snapshot.currentCard = runtime.currentCard;
            snapshot.potChips = runtime.potChips;
            snapshot.lastMessage = runtime.lastMessage;
            return snapshot;
        }

        RuntimeState toRuntime() {
            Map<Long, RuntimePlayer> restoredPlayers = new LinkedHashMap<>();
            players.forEach((memberId, player) -> restoredPlayers.put(memberId, player.toRuntimePlayer()));
            RuntimeState runtime = new RuntimeState(
                    turnTimeSeconds,
                    new ArrayList<>(turnOrder),
                    restoredPlayers
            );
            runtime.deck = new ArrayList<>(deck);
            runtime.removedCards = new ArrayList<>(removedCards);
            runtime.turnCursor = turnCursor;
            runtime.turnMemberId = turnMemberId;
            runtime.turnDeadlineAt = turnDeadlineAt == null ? null : OffsetDateTime.parse(turnDeadlineAt, TIME_FORMATTER);
            runtime.currentCard = currentCard;
            runtime.potChips = potChips;
            runtime.lastMessage = lastMessage;
            return runtime;
        }
    }

    private static final class RuntimePlayerSnapshot {
        public Long memberId;
        public String nickname;
        public String profileUrl;
        public Integer level;
        public int seatNo;
        public boolean bot;
        public int chips;
        public List<Integer> cards = new ArrayList<>();
        public Integer score;

        static RuntimePlayerSnapshot from(RuntimePlayer player) {
            RuntimePlayerSnapshot snapshot = new RuntimePlayerSnapshot();
            snapshot.memberId = player.memberId;
            snapshot.nickname = player.nickname;
            snapshot.profileUrl = player.profileUrl;
            snapshot.level = player.level;
            snapshot.seatNo = player.seatNo;
            snapshot.bot = player.bot;
            snapshot.chips = player.chips;
            snapshot.cards = new ArrayList<>(player.cards);
            snapshot.score = player.score;
            return snapshot;
        }

        RuntimePlayer toRuntimePlayer() {
            RuntimePlayer player = new RuntimePlayer(memberId, nickname, profileUrl, level, seatNo, chips, bot);
            player.cards.addAll(cards);
            player.score = score;
            return player;
        }
    }

    private static final class RuntimeState {
        private final int turnTimeSeconds;
        private final List<Long> turnOrder;
        private final Map<Long, RuntimePlayer> players;
        private List<Integer> deck;
        private List<Integer> removedCards;
        private int turnCursor;
        private Long turnMemberId;
        private OffsetDateTime turnDeadlineAt;
        private Integer currentCard;
        private int potChips;
        private String lastMessage;

        private RuntimeState(int turnTimeSeconds, List<Long> turnOrder, Map<Long, RuntimePlayer> players) {
            this.turnTimeSeconds = turnTimeSeconds;
            this.turnOrder = turnOrder;
            this.players = players;
            this.deck = new ArrayList<>();
            this.removedCards = new ArrayList<>();
            this.turnCursor = 0;
        }

        static RuntimeState of(int startChipCount, int turnTimeSeconds, List<NoThanksRoomMember> members, int playerCount) {
            List<Long> order = new ArrayList<>();
            Map<Long, RuntimePlayer> players = new LinkedHashMap<>();
            Map<Integer, RuntimePlayer> playersBySeat = new LinkedHashMap<>();
            for (NoThanksRoomMember member : members) {
                Member loginMember = member.getMember();
                RuntimePlayer player = new RuntimePlayer(
                        loginMember.getMemberId(),
                        loginMember.getName(),
                        ProfileUrlNormalizer.normalize(loginMember.getProfileUrl()),
                        loginMember.getLevel() == null ? null : loginMember.getLevel().getLevel(),
                        member.getSeatNo(),
                        startChipCount,
                        false
                );
                playersBySeat.put(member.getSeatNo(), player);
            }
            if (playerCount > members.size()) {
                for (int seatNo = 1; seatNo <= playerCount; seatNo++) {
                    playersBySeat.putIfAbsent(seatNo, new RuntimePlayer(
                            BOT_MEMBER_ID_BASE + seatNo,
                            BoardGameBotProfile.forSeat("NO_THANKS", seatNo).name,
                            "",
                            null,
                            seatNo,
                            startChipCount,
                            true
                    ));
                }
            }
            playersBySeat.values().stream()
                    .sorted(Comparator.comparingInt(player -> player.seatNo))
                    .forEach(player -> {
                        order.add(player.memberId);
                        players.put(player.memberId, player);
                    });
            return new RuntimeState(turnTimeSeconds, order, players);
        }
    }

    private static final class RuntimePlayer {
        private final Long memberId;
        private final String nickname;
        private final String profileUrl;
        private final Integer level;
        private final int seatNo;
        private final boolean bot;
        private int chips;
        private final List<Integer> cards;
        private Integer score;

        private RuntimePlayer(Long memberId, String nickname, String profileUrl, Integer level, int seatNo, int chips, boolean bot) {
            this.memberId = memberId;
            this.nickname = nickname;
            this.profileUrl = profileUrl;
            this.level = level;
            this.seatNo = seatNo;
            this.bot = bot;
            this.chips = chips;
            this.cards = new ArrayList<>();
            this.score = null;
        }
    }
}

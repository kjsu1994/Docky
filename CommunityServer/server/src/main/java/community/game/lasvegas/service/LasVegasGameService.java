package community.game.lasvegas.service;

import com.fasterxml.jackson.core.JsonProcessingException;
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
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class LasVegasGameService {
    private static final int DICE_PER_PLAYER = 8;
    private static final int CASINO_COUNT = 6;
    private static final int CASINO_MIN_TOTAL = 7;
    private static final int WAITING_ROOM_LIST_LIMIT = 50;
    private static final int MY_ACTIVE_ROOM_LIST_LIMIT = 20;
    private static final int INACTIVE_ROOM_CLEANUP_BATCH_SIZE = 100;
    private static final long BOT_MEMBER_ID_BASE = 9_000_000_000_000L;
    private static final long BOT_TURN_DELAY_SECONDS = 1L;
    private static final Duration ROOM_MUTATION_LOCK_LEASE = Duration.ofSeconds(30);
    private static final ZoneId KST = ZoneId.of("Asia/Seoul");
    private static final DateTimeFormatter TIME_FORMATTER = DateTimeFormatter.ISO_OFFSET_DATE_TIME;
    // Las Vegas(기본판) money card distribution in 10k units.
    // 기본판 금액 카드 분포(만원 단위): 10~50 각 6장, 60 4장, 70 3장, 80 2장, 90 1장.
    private static final List<Integer> BASE_MONEY_DECK = List.of(
            1, 1, 1, 1, 1, 1,
            2, 2, 2, 2, 2, 2,
            3, 3, 3, 3, 3, 3,
            4, 4, 4, 4, 4, 4,
            5, 5, 5, 5, 5, 5,
            6, 6, 6, 6,
            7, 7, 7,
            8, 8,
            9
    );

    private final LasVegasRoomRepository roomRepository;
    private final LasVegasRoomMemberRepository roomMemberRepository;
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
    public LasVegasRoomDto.RoomSummary createRoom(LasVegasRoomDto.CreateRequest request) {
        Member me = memberService.loginMemberFindByToken();
        if (request == null) {
            request = new LasVegasRoomDto.CreateRequest(null, null, null);
        }
        String title = (request.getTitle() == null || request.getTitle().isBlank()) ? me.getName() + "의 라스베거스 방" : request.getTitle().trim();
        int roundCount = sanitizeRoundCount(request.getRoundCount());
        int turnSeconds = sanitizeTurnSeconds(request.getTurnTimeSeconds());
        if (title.length() > 120) {
            title = title.substring(0, 120);
        }

        LasVegasRoom room = roomRepository.save(LasVegasRoom.builder()
                .roomCode(UUID.randomUUID().toString().substring(0, 8).toUpperCase())
                .title(title)
                .hostMemberId(me.getMemberId())
                .chatRoomId(0L)
                .minPlayers(2)
                .maxPlayers(6)
                .roundCount(roundCount)
                .turnTimeSeconds(turnSeconds)
                .roomStatus(LasVegasRoom.RoomStatus.WAITING)
                .build());

        roomMemberRepository.save(LasVegasRoomMember.builder().room(room).member(me).seatNo(1).ready(false).build());
        return summary(room);
    }

    @Transactional
    public List<LasVegasRoomDto.RoomSummary> listWaitingRooms() {
        List<LasVegasRoom> rooms = roomRepository.findByRoomStatusOrderByCreatedAtDescLasVegasRoomIdDesc(
                LasVegasRoom.RoomStatus.WAITING,
                PageRequest.of(0, WAITING_ROOM_LIST_LIMIT)
        );
        return summaries(filterAndExpireInactive(rooms));
    }

    @Transactional
    public List<LasVegasRoomDto.RoomSummary> listMyActiveRooms() {
        Member me = memberService.loginMemberFindByToken();
        List<LasVegasRoom> rooms = findActiveRoomsForMember(me.getMemberId());
        return summaries(rooms);
    }

    @Transactional
    public List<LasVegasRoom> findActiveRoomsForMember(Long memberId) {
        List<LasVegasRoom.RoomStatus> statuses = List.of(
                LasVegasRoom.RoomStatus.WAITING,
                LasVegasRoom.RoomStatus.PLAYING,
                LasVegasRoom.RoomStatus.FINISHED
        );
        List<LasVegasRoom> rooms = roomMemberRepository
                .findByMemberMemberIdAndRoomRoomStatusInOrderByModifiedAtDescLasVegasRoomMemberIdDesc(
                        memberId,
                        statuses,
                        PageRequest.of(0, MY_ACTIVE_ROOM_LIST_LIMIT)
                )
                .stream()
                .map(LasVegasRoomMember::getRoom)
                .distinct()
                .collect(Collectors.toList());
        return filterAndExpireInactive(rooms);
    }

    @Transactional
    public LasVegasRoomDto.RoomSummary joinRoom(Long roomId) {
        Member me = memberService.loginMemberFindByToken();
        LasVegasRoom room = findRoom(roomId);
        verifyWaiting(room);
        List<LasVegasRoomMember> members = roomMemberRepository.findByRoomLasVegasRoomIdOrderBySeatNoAsc(roomId);
        // 이미 조회한 멤버 목록으로 참여 여부를 판별해 중복 EXISTS 쿼리 2회를 제거한다.
        boolean alreadyJoined = members.stream()
                .anyMatch(member -> member.getMember() != null && Objects.equals(member.getMember().getMemberId(), me.getMemberId()));
        if (members.size() >= room.getMaxPlayers() && !alreadyJoined) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        if (!alreadyJoined) {
            int nextSeat = members.stream().map(LasVegasRoomMember::getSeatNo).max(Integer::compareTo).orElse(0) + 1;
            roomMemberRepository.save(LasVegasRoomMember.builder().room(room).member(me).seatNo(nextSeat).ready(false).build());
        }
        room.touchActivity();
        roomRepository.save(room);
        broadcast(roomId, "room_updated", "플레이어가 입장했습니다.");
        return summary(room);
    }

    @Transactional
    public LasVegasRoomDto.RoomSummary joinRoomByCode(LasVegasRoomDto.JoinByCodeRequest request) {
        String roomCode = Optional.ofNullable(request)
                .map(LasVegasRoomDto.JoinByCodeRequest::getRoomCode)
                .map(String::trim)
                .map(String::toUpperCase)
                .filter(code -> !code.isBlank())
                .orElseThrow(() -> new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE));

        LasVegasRoom room = roomRepository.findByRoomCode(roomCode)
                .orElseThrow(() -> new BusinessLogicException(ExceptionCode.BOARD_NOT_FOUND));
        return joinRoom(room.getLasVegasRoomId());
    }

    @Transactional
    public LasVegasRoomDto.RoomSummary leaveRoom(Long roomId) {
        Member me = memberService.loginMemberFindByToken();
        LasVegasRoom room = findRoom(roomId);
        verifyWaitingOrFinished(room);
        LasVegasRoomMember target = roomMemberRepository.findByRoomLasVegasRoomIdAndMemberMemberId(roomId, me.getMemberId())
                .orElseThrow(() -> new BusinessLogicException(ExceptionCode.ACCESS_DENIED));
        roomMemberRepository.delete(target);
        deleteLegacyChatMember(room.getChatRoomId(), me.getMemberId());
        List<LasVegasRoomMember> remains = roomMemberRepository.findByRoomLasVegasRoomIdOrderBySeatNoAsc(roomId);
        if (remains.isEmpty()) {
            room.markCancelled();
            cancelTimeout(roomId);
            runtimeByRoom.remove(roomId);
            lockByRoom.remove(roomId);
            releaseLegacyChatTopic(room.getChatRoomId());
            gameRoomChatService.clearRoom("las-vegas", roomId);
            roomRepository.delete(room);
            return summary(room);
        }
        if (Objects.equals(room.getHostMemberId(), me.getMemberId())) {
            room.changeHost(remains.get(0).getMember().getMemberId());
        }
        room.touchActivity();
        roomRepository.save(room);
        broadcast(roomId, "room_updated", "플레이어가 퇴장했습니다.");
        return summary(room);
    }

    @Transactional
    public LasVegasRoomDto.RoomSummary updateSettings(Long roomId, LasVegasRoomDto.UpdateSettingsRequest request) {
        Member me = memberService.loginMemberFindByToken();
        LasVegasRoom room = findRoom(roomId);
        verifyWaiting(room);
        verifyHost(room, me.getMemberId());
        if (request == null) {
            request = new LasVegasRoomDto.UpdateSettingsRequest(null, null);
        }
        room.updateSettings(sanitizeRoundCount(request.getRoundCount()), sanitizeTurnSeconds(request.getTurnTimeSeconds()));
        roomRepository.save(room);
        broadcast(roomId, "room_updated", "방 설정이 변경되었습니다.");
        return summary(room);
    }

    @Transactional
    public void toggleReady(Long roomId) {
        Member me = memberService.loginMemberFindByToken();
        LasVegasRoom room = findRoom(roomId);
        verifyWaiting(room);
        LasVegasRoomMember roomMember = roomMemberRepository.findByRoomLasVegasRoomIdAndMemberMemberId(roomId, me.getMemberId())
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
    public void startGame(Long roomId, LasVegasRoomDto.StartRequest request) {
        Member me = memberService.loginMemberFindByToken();
        try (DistributedGameRoomLock.LockHandle ignored =
                     distributedGameRoomLock.acquire("las-vegas", roomId, ROOM_MUTATION_LOCK_LEASE)) {
        LasVegasRoom room = findRoom(roomId);
        verifyWaiting(room);
        verifyHost(room, me.getMemberId());
        List<LasVegasRoomMember> members = roomMemberRepository.findByRoomLasVegasRoomIdOrderBySeatNoAsc(roomId);
        Integer requestedBotCount = request == null ? null : request.getBotCount();
        int botCount = resolveStartBotCount(room, members.size(), requestedBotCount);
        int playerCount = members.size() + botCount;
        if (playerCount < room.getMinPlayers() || playerCount > room.getMaxPlayers()) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }

        room.markStarted();
        RuntimeState startedRuntime;
        synchronized (roomLock(roomId)) {
            RuntimeState rt = RuntimeState.of(room.getRoundCount(), room.getTurnTimeSeconds(), members, playerCount);
            runtimeByRoom.put(roomId, rt);
            resetRound(rt);
            scheduleTimeout(roomId, rt);
            persistRuntimeState(room, rt);
            roomRepository.save(room);
            startedRuntime = rt;
        }
        broadcast(room, startedRuntime, "game_started", "게임이 시작되었습니다.");
    }

    }

    private int resolveStartBotCount(LasVegasRoom room, int humanCount, Integer requestedBotCount) {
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
    public LasVegasGameWsDto.StatePayload getSnapshot(Long roomId) {
        LasVegasRoom room = findRoom(roomId);
        if (isInactiveExpired(room, inactivityCutoff())) {
            destroyExpiredRooms(List.of(room));
            throw new BusinessLogicException(ExceptionCode.BOARD_NOT_FOUND);
        }
        return payload(room, runtimeFor(room), "snapshot", null);
    }

    @Transactional
    public LasVegasRoomDto.RoomSummary forceFinish(Long roomId) {
        Member me = memberService.loginMemberFindByToken();
        try (DistributedGameRoomLock.LockHandle ignored =
                     distributedGameRoomLock.acquire("las-vegas", roomId, ROOM_MUTATION_LOCK_LEASE)) {
        LasVegasRoom room = findRoom(roomId);
        if (room.getRoomStatus() != LasVegasRoom.RoomStatus.PLAYING) {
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
        gameRoomChatService.clearRoom("las-vegas", roomId);
        broadcast(room, null, "game_forced_finished", "게임이 강제 종료되어 같은 방의 대기 상태로 돌아갔습니다.");
        return summary(room);
    }

    }

    @Transactional
    public LasVegasRoomDto.RoomSummary rematch(Long roomId) {
        Member me = memberService.loginMemberFindByToken();
        try (DistributedGameRoomLock.LockHandle ignored =
                     distributedGameRoomLock.acquire("las-vegas", roomId, ROOM_MUTATION_LOCK_LEASE)) {
        LasVegasRoom room = findRoom(roomId);
        if (room.getRoomStatus() != LasVegasRoom.RoomStatus.FINISHED) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        verifyHost(room, me.getMemberId());

        List<LasVegasRoomMember> members = roomMemberRepository.findByRoomLasVegasRoomIdOrderBySeatNoAsc(roomId);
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
        gameRoomChatService.clearRoom("las-vegas", roomId);
        broadcast(room, null, "room_updated", "한 판 더 하기를 위해 방이 다시 대기 상태가 되었습니다.");
        return summary(room);
    }

    }

    @Transactional
    public void handleAction(Long roomId, LasVegasGameWsDto.ActionRequest action, String senderEmail) {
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
    public void handleAction(Long roomId, LasVegasGameWsDto.ActionRequest action) {
        if (action == null || action.getMemberId() == null) throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        try (DistributedGameRoomLock.LockHandle ignored =
                     distributedGameRoomLock.acquire("las-vegas", roomId, ROOM_MUTATION_LOCK_LEASE)) {
        synchronized (roomLock(roomId)) {
            LasVegasRoom room = findRoom(roomId);
            RuntimeState rt = runtimeForPlayingMutation(room);
            if (room.getRoomStatus() != LasVegasRoom.RoomStatus.PLAYING || rt == null) {
                throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
            }
            if (!Objects.equals(rt.turnMemberId, action.getMemberId())) throw new BusinessLogicException(ExceptionCode.ACCESS_DENIED);
            String type = Optional.ofNullable(action.getActionType()).orElse("").trim().toUpperCase();
            if ("ROLL_DICE".equals(type)) {
                doRoll(rt, action.getMemberId(), false);
                scheduleTimeout(roomId, rt);
                room.touchActivity();
                persistRuntimeState(room, rt);
                roomRepository.save(room);
                broadcast(room, rt, "dice_rolled", null);
                return;
            }
            if ("PLACE_DICE".equals(type)) {
                if (action.getCasinoNo() == null) throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
                doPlace(rt, action.getMemberId(), action.getCasinoNo(), false);
                room.touchActivity();
                // 최종 상태(턴 이동·라운드 정산·종료)를 확정한 뒤 afterPlace에서 1회만 JSON 직렬화 및 DB 저장한다.
                afterPlace(room, rt, roomId);
                return;
            }
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
    }

    }

    private void afterPlace(LasVegasRoom room, RuntimeState rt, Long roomId) {
        afterPlace(room, rt, roomId, true);
    }

    private void afterPlace(LasVegasRoom room, RuntimeState rt, Long roomId, boolean touchActivity) {
        if (rt.players.values().stream().allMatch(p -> p.remainingDice <= 0)) {
            settleRound(rt);
            // 다음 라운드 초기화 전에 정산 스냅샷을 미리 생성해 두고 커밋 후 브로드캐스트한다.
            LasVegasGameWsDto.StatePayload settledPayload = payload(room, rt, "round_settled", "라운드 정산이 완료되었습니다.");
            if (rt.roundNo >= rt.roundCount) {
                resetReadyStates(roomId);
                room.markFinished(touchActivity);
                awardGameCompletion(rt, roomId);
                persistRuntimeState(room, rt, touchActivity);
                roomRepository.save(room);
                LasVegasGameWsDto.StatePayload finishedPayload = payload(room, rt, "game_finished", "게임이 종료되었습니다.");
                cancelTimeout(roomId);
                // 종료된 방의 런타임·락 맵 엔트리를 즉시 해제해 24시간 청소 주기 전 메모리 누수를 방지한다.
                runtimeByRoom.remove(roomId);
                lockByRoom.remove(roomId);
                gameRoomChatService.clearRoom("las-vegas", roomId);
                publishAfterCommit(roomId, settledPayload);
                publishAfterCommit(roomId, finishedPayload);
            } else {
                rt.roundNo += 1;
                room.setCurrentRoundNo(rt.roundNo, touchActivity);
                resetRound(rt);
                scheduleTimeout(roomId, rt);
                persistRuntimeState(room, rt, touchActivity);
                roomRepository.save(room);
                publishAfterCommit(roomId, settledPayload);
                broadcast(room, rt, "round_started", "다음 라운드가 시작되었습니다.");
            }
            return;
        }
        moveNextTurn(rt);
        scheduleTimeout(roomId, rt);
        persistRuntimeState(room, rt, touchActivity);
        roomRepository.save(room);
        broadcast(room, rt, "dice_placed", null);
    }

    private void doRoll(RuntimeState rt, Long memberId, boolean auto) {
        RuntimePlayer player = rt.players.get(memberId);
        if (player == null || player.remainingDice <= 0 || rt.currentRoll != null) throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        List<Integer> roll = new ArrayList<>();
        for (int i = 0; i < player.remainingDice; i++) roll.add(ThreadLocalRandom.current().nextInt(1, 7));
        rt.currentRoll = roll;
        if (auto) rt.lastMessage = player.bot
                ? String.format("%s님이 주사위 %d개를 굴렸습니다.", player.nickname, roll.size())
                : "시간 초과로 자동 주사위 굴림이 실행되었습니다.";
    }

    private void doPlace(RuntimeState rt, Long memberId, int casinoNo, boolean auto) {
        if (casinoNo < 1 || casinoNo > CASINO_COUNT || rt.currentRoll == null) throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        int count = (int) rt.currentRoll.stream().filter(v -> v == casinoNo).count();
        if (count <= 0) throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        rt.casinoDice.computeIfAbsent(casinoNo, k -> new HashMap<>()).merge(memberId, count, Integer::sum);
        RuntimePlayer p = rt.players.get(memberId);
        p.remainingDice -= count;
        rt.lastPlacedMemberId = memberId;
        rt.lastPlacedCasinoNo = casinoNo;
        rt.lastPlacedDiceCount = count;
        rt.lastPlacedAt = OffsetDateTime.now(KST);
        rt.currentRoll = null;
        if (auto) rt.lastMessage = p != null && p.bot
                ? String.format("%s님이 %d번 카지노에 주사위 %d개를 배팅했습니다.", p.nickname, casinoNo, count)
                : "시간 초과로 자동 배팅이 실행되었습니다.";
    }

    private void settleRound(RuntimeState rt) {
        List<LasVegasGameWsDto.CasinoSettlementItem> settlementItems = new ArrayList<>();
        for (int casinoNo = 1; casinoNo <= CASINO_COUNT; casinoNo++) {
            Map<Long, Integer> dice = rt.casinoDice.getOrDefault(casinoNo, Map.of());
            if (dice.isEmpty()) continue;
            Map<Integer, Long> freq = new HashMap<>();
            dice.values().forEach(v -> freq.merge(v, 1L, Long::sum));
            List<Long> cancelledMemberIds = dice.entrySet().stream()
                    .filter(e -> freq.getOrDefault(e.getValue(), 0L) > 1L)
                    .map(Map.Entry::getKey)
                    .collect(Collectors.toList());
            List<Map.Entry<Long, Integer>> ranking = dice.entrySet().stream()
                    .filter(e -> freq.getOrDefault(e.getValue(), 0L) == 1L)
                    .sorted((a, b) -> Integer.compare(b.getValue(), a.getValue()))
                    .collect(Collectors.toList());
            List<Integer> money = new ArrayList<>(rt.casinoMoney.getOrDefault(casinoNo, List.of()));
            money.sort(Comparator.reverseOrder());
            List<LasVegasGameWsDto.PayoutItem> payouts = new ArrayList<>();
            boolean soloSweep = false;
            if (dice.size() == 1 && !ranking.isEmpty()) {
                soloSweep = true;
                RuntimePlayer soloBettor = rt.players.get(ranking.get(0).getKey());
                if (soloBettor != null) {
                    int totalWon = 0;
                    for (Integer amount : money) {
                        soloBettor.totalMoney += amount;
                        totalWon += amount;
                    }
                    payouts.add(LasVegasGameWsDto.PayoutItem.builder()
                            .memberId(soloBettor.memberId)
                            .nickname(soloBettor.nickname)
                            .seatNo(soloBettor.seatNo)
                            .diceCount(ranking.get(0).getValue())
                            .amount(totalWon)
                            .rank(1)
                            .build());
                }
            } else {
                for (int i = 0; i < ranking.size() && i < money.size(); i++) {
                    RuntimePlayer winner = rt.players.get(ranking.get(i).getKey());
                    if (winner != null) {
                        int won = money.get(i);
                        winner.totalMoney += won;
                        payouts.add(LasVegasGameWsDto.PayoutItem.builder()
                                .memberId(winner.memberId)
                                .nickname(winner.nickname)
                                .seatNo(winner.seatNo)
                                .diceCount(ranking.get(i).getValue())
                                .amount(won)
                                .rank(i + 1)
                                .build());
                    }
                }
            }
            if (!payouts.isEmpty() || !cancelledMemberIds.isEmpty()) {
                settlementItems.add(LasVegasGameWsDto.CasinoSettlementItem.builder()
                        .casinoNo(casinoNo)
                        .soloSweep(soloSweep)
                        .cancelledMemberIds(cancelledMemberIds)
                        .payouts(payouts)
                        .build());
            }
        }
        rt.lastRoundSettlement = LasVegasGameWsDto.RoundSettlementSummary.builder()
                .roundNo(rt.roundNo)
                .casinos(settlementItems)
                .build();
    }

    private void awardGameCompletion(RuntimeState rt, Long roomId) {
        int bestMoney = rt.players.values().stream()
                .mapToInt(player -> player.totalMoney)
                .max()
                .orElse(0);
        List<Long> winnerIds = rt.players.values().stream()
                .filter(player -> player.totalMoney == bestMoney)
                .map(player -> player.memberId)
                .collect(Collectors.toList());
        String gameKey = "LAS_VEGAS:" + roomId;
        boolean draw = winnerIds.size() > 1;
        for (RuntimePlayer player : rt.players.values()) {
            if (player.bot) {
                continue;
            }
            Member member = memberService.findVerifiedMemberForUpdate(player.memberId);
            if (winnerIds.contains(player.memberId)) {
                if (draw) {
                    levelService.grantGameDrawExp(member, gameKey);
                } else {
                    levelService.grantGameWinExp(member, gameKey);
                }
            } else {
                levelService.grantGameLossExp(member, gameKey);
            }
        }
    }

    private void resetRound(RuntimeState rt) {
        rt.currentRoll = null;
        rt.lastMessage = null;
        rt.turnCursor = 0;
        rt.casinoDice.clear();
        rt.casinoMoney = casinoMoneyCards();
        rt.lastPlacedMemberId = null;
        rt.lastPlacedCasinoNo = null;
        rt.lastPlacedDiceCount = null;
        rt.lastPlacedAt = null;
        rt.players.values().forEach(p -> p.remainingDice = DICE_PER_PLAYER);
        moveNextTurn(rt);
    }

    private Map<Integer, List<Integer>> casinoMoneyCards() {
        List<Integer> deck = new ArrayList<>(BASE_MONEY_DECK);
        Collections.shuffle(deck);
        Map<Integer, List<Integer>> casinos = new LinkedHashMap<>();
        for (int casinoNo = 1; casinoNo <= CASINO_COUNT; casinoNo++) {
            List<Integer> cards = new ArrayList<>();
            int total = 0;
            // Guarantee each casino reaches at least 70k total, then leave leftover cards unused.
            // 각 카지노 총합이 최소 7만원이 될 때까지 한 장씩 추가하고, 남는 카드는 이번 라운드에 사용하지 않는다.
            while (total < CASINO_MIN_TOTAL && !deck.isEmpty()) {
                int unit = deck.remove(deck.size() - 1);
                cards.add(unit * 10_000);
                total += unit;
            }
            cards.sort(Comparator.reverseOrder());
            casinos.put(casinoNo, cards);
        }
        return casinos;
    }

    private void moveNextTurn(RuntimeState rt) {
        int size = rt.turnOrder.size();
        for (int i = 0; i < size; i++) {
            int idx = (rt.turnCursor + i) % size;
            Long candidate = rt.turnOrder.get(idx);
            RuntimePlayer player = rt.players.get(candidate);
            if (player != null && player.remainingDice > 0) {
                rt.turnMemberId = candidate;
                rt.turnCursor = (idx + 1) % size;
                return;
            }
        }
        rt.turnMemberId = null;
    }

    private void scheduleTimeout(Long roomId, RuntimeState rt) {
        cancelTimeout(roomId);
        if (rt.turnMemberId == null) return;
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
                distributedGameRoomLock.tryAcquire("las-vegas", roomId, ROOM_MUTATION_LOCK_LEASE);
        if (acquired.isEmpty()) {
            return;
        }
        try (DistributedGameRoomLock.LockHandle ignored = acquired.get()) {
            synchronized (roomLock(roomId)) {
                txOps().executeWithoutResult(status -> {
                    LasVegasRoom room = findRoom(roomId);
                    RuntimeState rt = runtimeForPlayingMutation(room);
                    if (room.getRoomStatus() != LasVegasRoom.RoomStatus.PLAYING
                            || rt == null
                            || rt.turnMemberId == null
                            || !matchesTimeout(rt, expectedTurnMemberId, expectedDeadlineAt)) {
                        return;
                    }
                    if (rt.currentRoll == null || rt.currentRoll.isEmpty()) {
                        doRoll(rt, rt.turnMemberId, true);
                        scheduleTimeout(roomId, rt);
                        // 자동 타임아웃/AI 턴은 실제 유저 조작이 아니므로 마지막 활동 시각을 갱신하지 않는다.
                        persistRuntimeState(room, rt, false);
                        roomRepository.save(room);
                        broadcast(room, rt, "auto_roll", rt.lastMessage);
                        return;
                    }
                    int autoCasino = chooseAutoCasino(rt, rt.turnMemberId);
                    doPlace(rt, rt.turnMemberId, autoCasino, true);
                    afterPlace(room, rt, roomId, false);
                });
            }
        }
    }

    private int chooseAutoCasino(RuntimeState rt, Long memberId) {
        if (rt == null || memberId == null || rt.currentRoll == null || rt.currentRoll.isEmpty()) {
            return 1;
        }
        Map<Integer, Long> counts = rt.currentRoll.stream()
                .filter(value -> value != null && value >= 1 && value <= CASINO_COUNT)
                .collect(Collectors.groupingBy(value -> value, Collectors.counting()));
        return counts.entrySet().stream()
                .map(entry -> new CasinoChoice(
                        entry.getKey(),
                        entry.getValue().intValue(),
                        autoCasinoScore(rt, memberId, entry.getKey(), entry.getValue().intValue())
                ))
                .sorted((left, right) -> {
                    int scoreCompare = Double.compare(right.score, left.score);
                    if (scoreCompare != 0) {
                        return scoreCompare;
                    }
                    int countCompare = Integer.compare(right.diceCount, left.diceCount);
                    if (countCompare != 0) {
                        return countCompare;
                    }
                    return Integer.compare(right.casinoNo, left.casinoNo);
                })
                .map(choice -> choice.casinoNo)
                .findFirst()
                .orElse(1);
    }

    private double autoCasinoScore(RuntimeState rt, Long memberId, int casinoNo, int diceCount) {
        RuntimePlayer player = rt.players.get(memberId);
        BoardGameBotProfile profile = player == null
                ? BoardGameBotProfile.forSeat("LAS_VEGAS", 1)
                : BoardGameBotProfile.forSeat("LAS_VEGAS", player.seatNo);
        Map<Long, Integer> beforeDice = new HashMap<>(rt.casinoDice.getOrDefault(casinoNo, Map.of()));
        Map<Long, Integer> afterDice = new HashMap<>(beforeDice);
        afterDice.merge(memberId, diceCount, Integer::sum);
        List<Integer> money = new ArrayList<>(rt.casinoMoney.getOrDefault(casinoNo, List.of()));
        money.sort(Comparator.reverseOrder());

        int beforeOwnPayout = projectedPayout(beforeDice, money, memberId);
        int afterOwnPayout = projectedPayout(afterDice, money, memberId);
        int marginalOwnGain = afterOwnPayout - beforeOwnPayout;

        int beforeOwnDice = beforeDice.getOrDefault(memberId, 0);
        int afterOwnDice = afterDice.getOrDefault(memberId, 0);
        boolean wasTiedOut = beforeOwnDice > 0 && countFrequency(beforeDice, beforeOwnDice) > 1;
        boolean createsTie = countFrequency(afterDice, afterOwnDice) > 1;
        boolean escapesTie = wasTiedOut && !createsTie && afterOwnPayout > 0;
        boolean soloClaim = afterDice.size() == 1;
        int topMoney = money.stream().findFirst().orElse(0);
        int totalMoney = money.stream().reduce(0, Integer::sum);

        // 전체 누적 보유금 1위(선두 상대)를 파악해 선두 견제 가중치를 적용한다.
        int maxOpponentMoney = rt.players.values().stream()
                .filter(p -> !Objects.equals(p.memberId, memberId))
                .mapToInt(p -> p.totalMoney)
                .max()
                .orElse(0);
        double opponentSwing = 0.0;
        for (RuntimePlayer other : rt.players.values()) {
            if (Objects.equals(other.memberId, memberId)) continue;
            int beforeOther = projectedPayout(beforeDice, money, other.memberId);
            int afterOther = projectedPayout(afterDice, money, other.memberId);
            double weight = (maxOpponentMoney > 0 && other.totalMoney >= maxOpponentMoney) ? 1.35 : 1.0;
            opponentSwing += (beforeOther - afterOther) * weight;
        }

        int totalOpponentRemaining = rt.players.values().stream()
                .filter(p -> !Objects.equals(p.memberId, memberId))
                .mapToInt(p -> Math.max(0, p.remainingDice))
                .sum();
        int opponentCount = Math.max(1, rt.players.size() - 1);
        double avgOpponentRemaining = (double) totalOpponentRemaining / opponentCount;
        int ownRemainingAfter = player == null ? 0 : Math.max(0, player.remainingDice - diceCount);
        boolean isFinalRound = rt.roundNo >= rt.roundCount;

        // 1) 순수 추가 기대 수익(marginalOwnGain)이 최우선 지표 (이미 이기고 있는 카지노에 과잉 투자 방지)
        double score = marginalOwnGain * (1.05 + profile.patience * 0.16 + profile.opportunism * 0.12);
        // 이미 확보 중인 수익을 굳히는 방어 가치는 상대가 바짝 추격 중일 때만 인정
        int highestOpponentDice = beforeDice.entrySet().stream()
                .filter(e -> !Objects.equals(e.getKey(), memberId))
                .mapToInt(Map.Entry::getValue)
                .max()
                .orElse(0);
        if (beforeOwnPayout > 0 && afterOwnPayout >= beforeOwnPayout) {
            int leadMargin = beforeOwnDice - highestOpponentDice;
            if (leadMargin <= 1 && totalOpponentRemaining > 0) {
                score += beforeOwnPayout * (0.24 + profile.patience * 0.14);
            } else if (marginalOwnGain <= 0) {
                // 이미 안전하게 이기고 있는데 주사위를 또 낭비하면 페널티
                score -= diceCount * 7_500.0;
            }
        }

        // 2) 상대 수익 견제(선두 상대 가중) 및 어부지리(제3자에게 더 큰 돈을 넘겨주는 실수) 방지
        double disruptionWeight = (isFinalRound ? 0.48 : 0.34) + profile.disruption * 0.28;
        score += opponentSwing * disruptionWeight;

        // 3) 주사위 효율(주사위 1개당 기대값) & 후반부 마지막 턴 유리(Stalling) 전략
        double perDieEfficiency = (double) Math.max(0, marginalOwnGain) / Math.max(1, diceCount);
        score += perDieEfficiency * (0.18 + profile.patience * 0.10);
        if (diceCount == 1 && avgOpponentRemaining >= 2.5 && ownRemainingAfter >= 2) {
            // 초반/중반에는 주사위 1개만 소모해 턴을 길게 끌고 가는 전술 보너스
            score += 4_800.0 + profile.patience * 3_200.0;
        }
        if (diceCount >= 3 && marginalOwnGain < 50_000 && opponentSwing < 50_000) {
            // 저액 카지노에 주사위 3개 이상 몰아쓰는 낭비 방지
            score -= (diceCount - 2) * 5_500.0;
        }

        // 4) 단독 독식 / 1위 확보 / 동점 탈출 보너스
        if (soloClaim) {
            score += Math.min(18_000.0, totalMoney * (0.09 + profile.opportunism * 0.08));
        }
        if (afterOwnPayout >= topMoney && topMoney > 0 && marginalOwnGain > 0) {
            score += 4_500.0 + profile.opportunism * 4_500.0;
        }
        if (escapesTie) {
            score += 14_000.0 + profile.opportunism * 5_000.0;
        }

        // 5) 동점 상쇄 판단: 무의미한 자폭은 강하게 피하되, 1~2개 주사위로 고액 1위를 폭파하는 외과적 저격은 허용
        if (createsTie && afterOwnPayout == 0) {
            boolean surgicalTieBomb = diceCount <= 2 && opponentSwing >= 60_000;
            if (surgicalTieBomb) {
                score += opponentSwing * 0.16 - 4_000.0;
            } else {
                score -= 16_000.0 + profile.patience * 10_000.0;
            }
        }

        // 6) 파이널 라운드 역전 압박 보정
        if (isFinalRound && player != null && maxOpponentMoney > player.totalMoney) {
            int deficit = maxOpponentMoney - player.totalMoney;
            if (afterOwnPayout >= deficit && marginalOwnGain > 0) {
                score += 9_000.0;
            }
        }

        score += profile.noise("casino", rt.roundNo, casinoNo) * 500.0 - 250.0;
        return score;
    }

    private int projectedPayout(Map<Long, Integer> dice, List<Integer> money, Long memberId) {
        if (dice.isEmpty() || memberId == null || !dice.containsKey(memberId)) {
            return 0;
        }
        if (dice.size() == 1) {
            return money.stream().reduce(0, Integer::sum);
        }
        List<Map.Entry<Long, Integer>> ranking = uniqueDiceRanking(dice);
        for (int index = 0; index < ranking.size() && index < money.size(); index++) {
            if (Objects.equals(ranking.get(index).getKey(), memberId)) {
                return money.get(index);
            }
        }
        return 0;
    }

    private int bestOpponentPayout(Map<Long, Integer> dice, List<Integer> money, Long memberId) {
        return dice.keySet().stream()
                .filter(id -> !Objects.equals(id, memberId))
                .mapToInt(id -> projectedPayout(dice, money, id))
                .max()
                .orElse(0);
    }

    private List<Map.Entry<Long, Integer>> uniqueDiceRanking(Map<Long, Integer> dice) {
        Map<Integer, Long> frequency = new HashMap<>();
        dice.values().forEach(count -> frequency.merge(count, 1L, Long::sum));
        return dice.entrySet().stream()
                .filter(entry -> frequency.getOrDefault(entry.getValue(), 0L) == 1L)
                .sorted((left, right) -> Integer.compare(right.getValue(), left.getValue()))
                .collect(Collectors.toList());
    }

    private long countFrequency(Map<Long, Integer> dice, int count) {
        return dice.values().stream().filter(value -> value == count).count();
    }

    private static final class CasinoChoice {
        private final int casinoNo;
        private final int diceCount;
        private final double score;

        private CasinoChoice(int casinoNo, int diceCount, double score) {
            this.casinoNo = casinoNo;
            this.diceCount = diceCount;
            this.score = score;
        }
    }

    private LasVegasRoom findRoom(Long roomId) {
        return roomRepository.findById(roomId).orElseThrow(() -> new BusinessLogicException(ExceptionCode.BOARD_NOT_FOUND));
    }

    private void verifyHost(LasVegasRoom room, Long memberId) {
        if (!Objects.equals(room.getHostMemberId(), memberId)) throw new BusinessLogicException(ExceptionCode.ACCESS_DENIED);
    }

    private void verifyWaiting(LasVegasRoom room) {
        if (room.getRoomStatus() != LasVegasRoom.RoomStatus.WAITING) throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
    }

    private void verifyWaitingOrFinished(LasVegasRoom room) {
        if (room.getRoomStatus() != LasVegasRoom.RoomStatus.WAITING
                && room.getRoomStatus() != LasVegasRoom.RoomStatus.FINISHED) {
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

    private int sanitizeRoundCount(Integer roundCount) {
        int safe = roundCount == null ? 4 : roundCount;
        if (safe < 1 || safe > 10) throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        return safe;
    }

    private int sanitizeTurnSeconds(Integer turnTimeSeconds) {
        int safe = turnTimeSeconds == null ? 25 : turnTimeSeconds;
        if (safe < 5 || safe > 180) throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        return safe;
    }

    private void cancelTimeout(Long roomId) {
        ScheduledFuture<?> future = timeoutByRoom.remove(roomId);
        if (future != null) future.cancel(false);
    }

    @Transactional
    public int cleanupInactiveRooms() {
        return cleanupInactiveRooms(inactivityCutoff());
    }

    @Transactional
    int cleanupInactiveRooms(LocalDateTime cutoff) {
        List<LasVegasRoom.RoomStatus> statuses = List.of(
                LasVegasRoom.RoomStatus.WAITING,
                LasVegasRoom.RoomStatus.PLAYING,
                LasVegasRoom.RoomStatus.FINISHED,
                LasVegasRoom.RoomStatus.CANCELLED
        );
        int totalDeleted = 0;
        for (int batch = 0; batch < 20; batch++) {
            List<LasVegasRoom> rooms = roomRepository.findInactiveRooms(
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

    private boolean isInactiveExpired(LasVegasRoom room, LocalDateTime cutoff) {
        if (room == null) {
            return false;
        }
        LocalDateTime reference = room.getLastActivityAt() != null ? room.getLastActivityAt() : room.getModifiedAt();
        return reference != null && reference.isBefore(cutoff);
    }

    private List<LasVegasRoom> filterAndExpireInactive(List<LasVegasRoom> rooms) {
        if (rooms == null || rooms.isEmpty()) {
            return List.of();
        }
        LocalDateTime cutoff = inactivityCutoff();
        List<LasVegasRoom> expired = new ArrayList<>();
        List<LasVegasRoom> active = new ArrayList<>();
        for (LasVegasRoom room : rooms) {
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

    private void destroyExpiredRooms(List<LasVegasRoom> rooms) {
        if (rooms == null || rooms.isEmpty()) {
            return;
        }
        rooms.forEach(room -> {
            Long roomId = room.getLasVegasRoomId();
            cancelTimeout(roomId);
            runtimeByRoom.remove(roomId);
            lockByRoom.remove(roomId);
            roomMemberRepository.deleteByRoomLasVegasRoomId(roomId);
            deleteLegacyChatMembers(room.getChatRoomId());
            gameRoomChatService.clearRoom("las-vegas", roomId);
        });
        roomMemberRepository.flush();
        roomRepository.deleteAll(rooms);
        roomRepository.flush();
    }

    private void resetReadyStates(Long roomId) {
        List<LasVegasRoomMember> members = roomMemberRepository.findByRoomLasVegasRoomIdOrderBySeatNoAsc(roomId);
        if (members.isEmpty()) return;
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
        LasVegasRoom room = findRoom(roomId);
        broadcast(room, runtimeByRoom.get(roomId), eventType, message);
    }

    private void broadcast(LasVegasRoom room, RuntimeState rt, String eventType, String message) {
        if (room == null || room.getLasVegasRoomId() == null) {
            return;
        }
        LasVegasGameWsDto.StatePayload statePayload = payload(room, rt, eventType, message);
        publishAfterCommit(room.getLasVegasRoomId(), statePayload);
    }

    private void publishAfterCommit(Long roomId, LasVegasGameWsDto.StatePayload statePayload) {
        String destination = "/sub/game/las-vegas/room/" + roomId;
        // DB 트랜잭션 커밋 이후에 Redis 팬아웃을 수행해 트랜잭션·락 점유 시간을 줄인다.
        runAfterCommit(() -> realtimeFanoutPublisher.convertAndSend(destination, statePayload));
    }

    private void runAfterCommit(Runnable task) {
        community.game.support.GameRoomCommonSupport.runAfterCommit(task);
    }

    private RuntimeState runtimeForPlaying(LasVegasRoom room) {
        if (room == null || room.getRoomStatus() != LasVegasRoom.RoomStatus.PLAYING) {
            return null;
        }
        return runtimeFor(room);
    }

    private RuntimeState runtimeForPlayingMutation(LasVegasRoom room) {
        if (room == null || room.getRoomStatus() != LasVegasRoom.RoomStatus.PLAYING) {
            return null;
        }
        RuntimeState restored = restoreRuntimeState(room);
        if (restored != null) {
            runtimeByRoom.put(room.getLasVegasRoomId(), restored);
            return restored;
        }
        return runtimeFor(room);
    }

    private RuntimeState runtimeFor(LasVegasRoom room) {
        if (room == null || room.getLasVegasRoomId() == null) {
            return null;
        }
        Long roomId = room.getLasVegasRoomId();
        RuntimeState runtime = runtimeByRoom.get(roomId);
        if (room.getRoomStatus() != LasVegasRoom.RoomStatus.PLAYING) {
            if (runtime != null) {
                return runtime;
            }
            return room.getRoomStatus() == LasVegasRoom.RoomStatus.FINISHED ? restoreRuntimeState(room) : null;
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

    private void persistRuntimeState(LasVegasRoom room, RuntimeState runtime) {
        persistRuntimeState(room, runtime, true);
    }

    private void persistRuntimeState(LasVegasRoom room, RuntimeState runtime, boolean touchActivity) {
        if (room == null || runtime == null) {
            return;
        }
        try {
            room.updateGameStateJson(objectMapper.writeValueAsString(RuntimeSnapshot.from(runtime)), touchActivity);
        } catch (JsonProcessingException ex) {
            log.warn("Las Vegas runtime snapshot write failed. roomId={}, errorType={}",
                    room.getLasVegasRoomId(),
                    ex.getClass().getSimpleName());
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
    }

    private RuntimeState restoreRuntimeState(LasVegasRoom room) {
        String snapshotJson = room.getGameStateJson();
        if (snapshotJson == null || snapshotJson.isBlank()) {
            return null;
        }
        try {
            return objectMapper.readValue(snapshotJson, RuntimeSnapshot.class).toRuntime();
        } catch (Exception ex) {
            log.warn("Las Vegas runtime snapshot restore failed. roomId={}, errorType={}",
                    room.getLasVegasRoomId(),
                    ex.getClass().getSimpleName());
            return null;
        }
    }

    private void scheduleRestoredTimeout(Long roomId, RuntimeState runtime) {
        cancelTimeout(roomId);
        if (runtime == null || runtime.turnMemberId == null) {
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

    private List<LasVegasRoomDto.RoomSummary> summaries(List<LasVegasRoom> rooms) {
        if (rooms == null || rooms.isEmpty()) {
            return List.of();
        }
        List<Long> roomIds = rooms.stream()
                .map(LasVegasRoom::getLasVegasRoomId)
                .filter(Objects::nonNull)
                .distinct()
                .collect(Collectors.toList());
        // 방 목록의 참여자·레벨을 단일 배치 쿼리로 읽어 N+1을 제거한다.
        List<LasVegasRoomMember> batchMembers = roomIds.isEmpty()
                ? List.of()
                : roomMemberRepository.findWithMemberAndLevelByRoomIds(roomIds);
        if (batchMembers == null || batchMembers.isEmpty()) {
            return rooms.stream().map(this::summary).collect(Collectors.toList());
        }
        Map<Long, List<LasVegasRoomMember>> membersByRoomId = batchMembers.stream()
                .filter(member -> member.getRoom() != null && member.getRoom().getLasVegasRoomId() != null)
                .collect(Collectors.groupingBy(member -> member.getRoom().getLasVegasRoomId()));
        return rooms.stream()
                .map(room -> summary(room, membersByRoomId.getOrDefault(room.getLasVegasRoomId(), List.of())))
                .collect(Collectors.toList());
    }

    private LasVegasRoomDto.RoomSummary summary(LasVegasRoom room) {
        return summary(room, roomMemberRepository.findByRoomLasVegasRoomIdOrderBySeatNoAsc(room.getLasVegasRoomId()));
    }

    private LasVegasRoomDto.RoomSummary summary(LasVegasRoom room, List<LasVegasRoomMember> members) {
        List<LasVegasRoomDto.PlayerSummary> players = (members == null ? List.<LasVegasRoomMember>of() : members)
                .stream()
                .map(this::playerSummary)
                .collect(Collectors.toList());
        return LasVegasRoomDto.RoomSummary.builder()
                .roomId(room.getLasVegasRoomId())
                .roomCode(room.getRoomCode())
                .title(room.getTitle())
                .roomStatus(room.getRoomStatus().name())
                .hostMemberId(room.getHostMemberId())
                .chatRoomId(room.getChatRoomId())
                .minPlayers(room.getMinPlayers())
                .maxPlayers(room.getMaxPlayers())
                .roundCount(room.getRoundCount())
                .turnTimeSeconds(room.getTurnTimeSeconds())
                .currentRoundNo(room.getCurrentRoundNo())
                .players(players)
                .build();
    }

    private LasVegasRoomDto.PlayerSummary playerSummary(LasVegasRoomMember roomMember) {
        Member member = roomMember.getMember();
        LevelDto level = levelSnapshot(member);
        return LasVegasRoomDto.PlayerSummary.builder()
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

    private LasVegasGameWsDto.PlayerState waitingPlayerState(LasVegasRoomMember roomMember) {
        Member member = roomMember.getMember();
        LevelDto level = levelSnapshot(member);
        return LasVegasGameWsDto.PlayerState.builder()
                .memberId(member.getMemberId())
                .nickname(member.getName())
                .profileUrl(ProfileUrlNormalizer.normalize(member.getProfileUrl()))
                .level(level == null ? null : level.getLevel())
                .rewardTier(level == null ? null : level.getRewardTier())
                .frameCode(level == null ? null : level.getFrameCode())
                .seatNo(roomMember.getSeatNo())
                .ready(roomMember.isReady())
                .bot(false)
                .totalMoney(0)
                .remainingDice(DICE_PER_PLAYER)
                .build();
    }

    private LevelDto levelSnapshot(Member member) {
        return community.game.support.GameRoomCommonSupport.levelSnapshot(member, levelService);
    }

    private LasVegasGameWsDto.StatePayload payload(LasVegasRoom room, RuntimeState rt, String eventType, String message) {
        if (rt == null) {
            // 게임 시작 전에도 입장자 목록이 즉시 보이도록 대기방 멤버 상태를 payload에 포함한다.
            List<LasVegasGameWsDto.PlayerState> waitingPlayers = roomMemberRepository
                    .findByRoomLasVegasRoomIdOrderBySeatNoAsc(room.getLasVegasRoomId())
                    .stream()
                    .map(this::waitingPlayerState)
                    .collect(Collectors.toList());
            return LasVegasGameWsDto.StatePayload.builder()
                    .eventType(eventType)
                    .eventId(newEventId())
                    .serverSentAt(serverSentAt())
                    .roomId(room.getLasVegasRoomId())
                    .roomCode(room.getRoomCode())
                    .roomStatus(room.getRoomStatus().name())
                    .phase(room.getRoomStatus().name())
                    .roundNo(room.getCurrentRoundNo())
                    .roundCount(room.getRoundCount())
                    .turnMemberId(null)
                    .turnDeadlineAt(null)
                    .chatRoomId(room.getChatRoomId())
                    .winnerMemberId(null)
                    .message(message)
                    .currentRoll(List.of())
                    .lastPlacedMemberId(null)
                    .lastPlacedCasinoNo(null)
                    .lastPlacedDiceCount(null)
                    .lastPlacedAt(null)
                    .players(waitingPlayers)
                    .casinos(List.of())
                    .build();
        }
        List<LasVegasGameWsDto.PlayerState> players = rt.turnOrder.stream()
                .map(rt.players::get)
                .filter(Objects::nonNull)
                .map(p -> LasVegasGameWsDto.PlayerState.builder()
                        .memberId(p.memberId)
                        .nickname(p.nickname)
                        .profileUrl(p.profileUrl)
                        .level(p.level)
                        .rewardTier(null)
                        .frameCode(null)
                        .seatNo(p.seatNo)
                        .ready(false)
                        .bot(p.bot)
                        .totalMoney(p.totalMoney)
                        .remainingDice(p.remainingDice)
                        .build())
                .collect(Collectors.toList());
        List<LasVegasGameWsDto.CasinoState> casinos = new ArrayList<>();
        for (int i = 1; i <= CASINO_COUNT; i++) {
            List<Integer> moneyCards = rt.casinoMoney.getOrDefault(i, List.of());
            casinos.add(LasVegasGameWsDto.CasinoState.builder()
                    .casinoNo(i)
                    .moneyCards(moneyCards)
                    .totalMoney(moneyCards.stream().reduce(0, Integer::sum))
                    .diceByPlayer(new LinkedHashMap<>(rt.casinoDice.getOrDefault(i, Map.of())))
                    .build());
        }
        Long winner = null;
        if (room.getRoomStatus() == LasVegasRoom.RoomStatus.FINISHED) {
            winner = rt.players.values().stream().max(Comparator.comparingInt(p -> p.totalMoney)).map(p -> p.memberId).orElse(null);
        }
        return LasVegasGameWsDto.StatePayload.builder()
                .eventType(eventType)
                .eventId(newEventId())
                .serverSentAt(serverSentAt())
                .roomId(room.getLasVegasRoomId())
                .roomCode(room.getRoomCode())
                .roomStatus(room.getRoomStatus().name())
                .phase(room.getRoomStatus().name())
                .roundNo(rt.roundNo)
                .roundCount(rt.roundCount)
                .turnMemberId(rt.turnMemberId)
                .turnDeadlineAt(rt.turnDeadlineAt == null ? null : rt.turnDeadlineAt.format(TIME_FORMATTER))
                .chatRoomId(room.getChatRoomId())
                .winnerMemberId(winner)
                .message(message)
                .currentRoll(rt.currentRoll == null ? List.of() : rt.currentRoll)
                .lastPlacedMemberId(rt.lastPlacedMemberId)
                .lastPlacedCasinoNo(rt.lastPlacedCasinoNo)
                .lastPlacedDiceCount(rt.lastPlacedDiceCount)
                .lastPlacedAt(rt.lastPlacedAt == null ? null : rt.lastPlacedAt.format(TIME_FORMATTER))
                .players(players)
                .casinos(casinos)
                .lastRoundSettlement(rt.lastRoundSettlement)
                .build();
    }

    private String newEventId() {
        return UUID.randomUUID().toString();
    }

    private String serverSentAt() {
        return OffsetDateTime.now(KST).format(TIME_FORMATTER);
    }

    private static final class RuntimeSnapshot {
        public int roundCount;
        public int turnTimeSeconds;
        public List<Long> turnOrder = new ArrayList<>();
        public Map<Long, RuntimePlayerSnapshot> players = new LinkedHashMap<>();
        public Map<Integer, Map<Long, Integer>> casinoDice = new LinkedHashMap<>();
        public int roundNo;
        public int turnCursor;
        public Long turnMemberId;
        public String turnDeadlineAt;
        public List<Integer> currentRoll;
        public Map<Integer, List<Integer>> casinoMoney = new LinkedHashMap<>();
        public String lastMessage;
        public Long lastPlacedMemberId;
        public Integer lastPlacedCasinoNo;
        public Integer lastPlacedDiceCount;
        public String lastPlacedAt;
        public LasVegasGameWsDto.RoundSettlementSummary lastRoundSettlement;

        static RuntimeSnapshot from(RuntimeState runtime) {
            RuntimeSnapshot snapshot = new RuntimeSnapshot();
            snapshot.roundCount = runtime.roundCount;
            snapshot.turnTimeSeconds = runtime.turnTimeSeconds;
            snapshot.turnOrder = new ArrayList<>(runtime.turnOrder);
            runtime.players.forEach((memberId, player) -> snapshot.players.put(memberId, RuntimePlayerSnapshot.from(player)));
            runtime.casinoDice.forEach((casinoNo, dice) -> snapshot.casinoDice.put(casinoNo, new LinkedHashMap<>(dice)));
            snapshot.roundNo = runtime.roundNo;
            snapshot.turnCursor = runtime.turnCursor;
            snapshot.turnMemberId = runtime.turnMemberId;
            snapshot.turnDeadlineAt = runtime.turnDeadlineAt == null ? null : runtime.turnDeadlineAt.format(TIME_FORMATTER);
            snapshot.currentRoll = runtime.currentRoll == null ? null : new ArrayList<>(runtime.currentRoll);
            runtime.casinoMoney.forEach((casinoNo, cards) -> snapshot.casinoMoney.put(casinoNo, new ArrayList<>(cards)));
            snapshot.lastMessage = runtime.lastMessage;
            snapshot.lastPlacedMemberId = runtime.lastPlacedMemberId;
            snapshot.lastPlacedCasinoNo = runtime.lastPlacedCasinoNo;
            snapshot.lastPlacedDiceCount = runtime.lastPlacedDiceCount;
            snapshot.lastPlacedAt = runtime.lastPlacedAt == null ? null : runtime.lastPlacedAt.format(TIME_FORMATTER);
            snapshot.lastRoundSettlement = runtime.lastRoundSettlement;
            return snapshot;
        }

        RuntimeState toRuntime() {
            Map<Long, RuntimePlayer> restoredPlayers = new LinkedHashMap<>();
            players.forEach((memberId, player) -> restoredPlayers.put(memberId, player.toRuntimePlayer()));
            RuntimeState runtime = new RuntimeState(
                    roundCount,
                    turnTimeSeconds,
                    new ArrayList<>(turnOrder),
                    restoredPlayers
            );
            casinoDice.forEach((casinoNo, dice) -> runtime.casinoDice.put(casinoNo, new LinkedHashMap<>(dice)));
            runtime.roundNo = roundNo;
            runtime.turnCursor = turnCursor;
            runtime.turnMemberId = turnMemberId;
            runtime.turnDeadlineAt = turnDeadlineAt == null ? null : OffsetDateTime.parse(turnDeadlineAt, TIME_FORMATTER);
            runtime.currentRoll = currentRoll == null ? null : new ArrayList<>(currentRoll);
            runtime.casinoMoney = new LinkedHashMap<>();
            casinoMoney.forEach((casinoNo, cards) -> runtime.casinoMoney.put(casinoNo, new ArrayList<>(cards)));
            runtime.lastMessage = lastMessage;
            runtime.lastPlacedMemberId = lastPlacedMemberId;
            runtime.lastPlacedCasinoNo = lastPlacedCasinoNo;
            runtime.lastPlacedDiceCount = lastPlacedDiceCount;
            runtime.lastPlacedAt = lastPlacedAt == null ? null : OffsetDateTime.parse(lastPlacedAt, TIME_FORMATTER);
            runtime.lastRoundSettlement = lastRoundSettlement;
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
        public int totalMoney;
        public int remainingDice;

        static RuntimePlayerSnapshot from(RuntimePlayer player) {
            RuntimePlayerSnapshot snapshot = new RuntimePlayerSnapshot();
            snapshot.memberId = player.memberId;
            snapshot.nickname = player.nickname;
            snapshot.profileUrl = player.profileUrl;
            snapshot.level = player.level;
            snapshot.seatNo = player.seatNo;
            snapshot.bot = player.bot;
            snapshot.totalMoney = player.totalMoney;
            snapshot.remainingDice = player.remainingDice;
            return snapshot;
        }

        RuntimePlayer toRuntimePlayer() {
            RuntimePlayer player = new RuntimePlayer(memberId, nickname, profileUrl, level, seatNo, bot);
            player.totalMoney = totalMoney;
            player.remainingDice = remainingDice;
            return player;
        }
    }

    private static final class RuntimeState {
        private final int roundCount;
        private final int turnTimeSeconds;
        private final List<Long> turnOrder;
        private final Map<Long, RuntimePlayer> players;
        private final Map<Integer, Map<Long, Integer>> casinoDice;
        private int roundNo;
        private int turnCursor;
        private Long turnMemberId;
        private OffsetDateTime turnDeadlineAt;
        private List<Integer> currentRoll;
        private Map<Integer, List<Integer>> casinoMoney;
        private String lastMessage;
        private Long lastPlacedMemberId;
        private Integer lastPlacedCasinoNo;
        private Integer lastPlacedDiceCount;
        private OffsetDateTime lastPlacedAt;
        private LasVegasGameWsDto.RoundSettlementSummary lastRoundSettlement;

        private RuntimeState(int roundCount, int turnTimeSeconds, List<Long> turnOrder, Map<Long, RuntimePlayer> players) {
            this.roundCount = roundCount;
            this.turnTimeSeconds = turnTimeSeconds;
            this.turnOrder = turnOrder;
            this.players = players;
            this.casinoDice = new HashMap<>();
            this.roundNo = 1;
            this.turnCursor = 0;
        }

        static RuntimeState of(int roundCount, int turnTimeSeconds, List<LasVegasRoomMember> members, int playerCount) {
            List<Long> order = new ArrayList<>();
            Map<Long, RuntimePlayer> players = new LinkedHashMap<>();
            Map<Integer, RuntimePlayer> playersBySeat = new LinkedHashMap<>();
            for (LasVegasRoomMember m : members) {
                Member member = m.getMember();
                RuntimePlayer p = new RuntimePlayer(
                        member.getMemberId(),
                        member.getName(),
                        ProfileUrlNormalizer.normalize(member.getProfileUrl()),
                        member.getLevel() == null ? null : member.getLevel().getLevel(),
                        m.getSeatNo(),
                        false
                );
                playersBySeat.put(m.getSeatNo(), p);
            }
            if (playerCount > members.size()) {
                for (int seatNo = 1; seatNo <= playerCount; seatNo++) {
                    playersBySeat.putIfAbsent(seatNo, new RuntimePlayer(
                            BOT_MEMBER_ID_BASE + seatNo,
                            BoardGameBotProfile.forSeat("LAS_VEGAS", seatNo).name,
                            "",
                            null,
                            seatNo,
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
            return new RuntimeState(roundCount, turnTimeSeconds, order, players);
        }
    }

    private static final class RuntimePlayer {
        private final Long memberId;
        private final String nickname;
        private final String profileUrl;
        private final Integer level;
        private final int seatNo;
        private final boolean bot;
        private int totalMoney;
        private int remainingDice;

        private RuntimePlayer(Long memberId, String nickname, String profileUrl, Integer level, int seatNo, boolean bot) {
            this.memberId = memberId;
            this.nickname = nickname;
            this.profileUrl = profileUrl;
            this.level = level;
            this.seatNo = seatNo;
            this.bot = bot;
            this.totalMoney = 0;
            this.remainingDice = DICE_PER_PLAYER;
        }
    }
}

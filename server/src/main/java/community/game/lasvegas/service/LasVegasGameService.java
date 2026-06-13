package community.game.lasvegas.service;

import community.chat.repository.ChatRoomMemberRepository;
import community.chat.service.ChatService;
import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;
import community.game.chat.service.GameRoomChatService;
import community.game.lasvegas.dto.LasVegasGameWsDto;
import community.game.lasvegas.dto.LasVegasRoomDto;
import community.game.lasvegas.entity.LasVegasRoom;
import community.game.lasvegas.entity.LasVegasRoomMember;
import community.game.lasvegas.repository.LasVegasRoomMemberRepository;
import community.game.lasvegas.repository.LasVegasRoomRepository;
import community.member.dto.LevelDto;
import community.member.entity.Level;
import community.member.entity.Member;
import community.member.service.LevelService;
import community.member.service.MemberService;
import community.member.support.ProfileUrlNormalizer;
import community.realtime.RealtimeFanoutPublisher;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.annotation.PreDestroy;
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
public class LasVegasGameService {
    private static final int DICE_PER_PLAYER = 8;
    private static final int CASINO_COUNT = 6;
    private static final int CASINO_MIN_TOTAL = 7;
    private static final int WAITING_ROOM_LIST_LIMIT = 50;
    private static final int MY_ACTIVE_ROOM_LIST_LIMIT = 20;
    private static final int INACTIVE_ROOM_CLEANUP_BATCH_SIZE = 100;
    private static final long BOT_MEMBER_ID_BASE = 9_000_000_000_000L;
    private static final long BOT_TURN_DELAY_SECONDS = 1L;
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

    @Transactional(readOnly = true)
    public List<LasVegasRoomDto.RoomSummary> listWaitingRooms() {
        return roomRepository.findByRoomStatusOrderByCreatedAtDescLasVegasRoomIdDesc(
                        LasVegasRoom.RoomStatus.WAITING,
                        PageRequest.of(0, WAITING_ROOM_LIST_LIMIT)
                )
                .stream().map(this::summary).collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public List<LasVegasRoomDto.RoomSummary> listMyActiveRooms() {
        Member me = memberService.loginMemberFindByToken();
        List<LasVegasRoom.RoomStatus> statuses = List.of(
                LasVegasRoom.RoomStatus.WAITING,
                LasVegasRoom.RoomStatus.PLAYING,
                LasVegasRoom.RoomStatus.FINISHED
        );
        return roomMemberRepository
                .findByMemberMemberIdAndRoomRoomStatusInOrderByModifiedAtDescLasVegasRoomMemberIdDesc(
                        me.getMemberId(),
                        statuses,
                        PageRequest.of(0, MY_ACTIVE_ROOM_LIST_LIMIT)
                )
                .stream()
                .map(LasVegasRoomMember::getRoom)
                .distinct()
                .map(this::summary)
                .collect(Collectors.toList());
    }

    @Transactional
    public LasVegasRoomDto.RoomSummary joinRoom(Long roomId) {
        Member me = memberService.loginMemberFindByToken();
        LasVegasRoom room = findRoom(roomId);
        verifyWaiting(room);
        List<LasVegasRoomMember> members = roomMemberRepository.findByRoomLasVegasRoomIdOrderBySeatNoAsc(roomId);
        if (members.size() >= room.getMaxPlayers() && !roomMemberRepository.existsByRoomLasVegasRoomIdAndMemberMemberId(roomId, me.getMemberId())) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        if (!roomMemberRepository.existsByRoomLasVegasRoomIdAndMemberMemberId(roomId, me.getMemberId())) {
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
        Member me = memberService.loginMemberFindByToken();
        LasVegasRoom room = findRoom(roomId);
        verifyWaiting(room);
        verifyHost(room, me.getMemberId());
        List<LasVegasRoomMember> members = roomMemberRepository.findByRoomLasVegasRoomIdOrderBySeatNoAsc(roomId);
        boolean soloAiStart = members.size() == 1 && room.getMinPlayers() > 1;
        if ((members.size() < room.getMinPlayers() && !soloAiStart) || members.size() > room.getMaxPlayers()) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        int playerCount = soloAiStart ? room.getMinPlayers() : members.size();

        room.markStarted();
        roomRepository.save(room);
        synchronized (roomLock(roomId)) {
            RuntimeState rt = RuntimeState.of(room.getRoundCount(), room.getTurnTimeSeconds(), members, playerCount);
            runtimeByRoom.put(roomId, rt);
            resetRound(rt);
            scheduleTimeout(roomId, rt);
        }
        broadcast(roomId, "game_started", "게임이 시작되었습니다.");
    }

    @Transactional(readOnly = true)
    public LasVegasGameWsDto.StatePayload getSnapshot(Long roomId) {
        LasVegasRoom room = findRoom(roomId);
        return payload(room, runtimeByRoom.get(roomId), "snapshot", null);
    }

    @Transactional
    public LasVegasRoomDto.RoomSummary forceFinish(Long roomId) {
        Member me = memberService.loginMemberFindByToken();
        LasVegasRoom room = findRoom(roomId);
        if (room.getRoomStatus() != LasVegasRoom.RoomStatus.PLAYING) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        verifyHost(room, me.getMemberId());

        cancelTimeout(roomId);
        runtimeByRoom.remove(roomId);
        resetReadyStates(roomId);
        room.reopenWaiting();
        roomRepository.save(room);
        gameRoomChatService.clearRoom("las-vegas", roomId);
        broadcast(roomId, "game_forced_finished", "게임이 강제 종료되어 같은 방의 대기 상태로 돌아갔습니다.");
        return summary(room);
    }

    @Transactional
    public LasVegasRoomDto.RoomSummary rematch(Long roomId) {
        Member me = memberService.loginMemberFindByToken();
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
        roomRepository.save(room);

        cancelTimeout(roomId);
        runtimeByRoom.remove(roomId);
        gameRoomChatService.clearRoom("las-vegas", roomId);
        broadcast(roomId, "room_updated", "한 판 더 하기를 위해 방이 다시 대기 상태가 되었습니다.");
        return summary(room);
    }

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

    public void handleAction(Long roomId, LasVegasGameWsDto.ActionRequest action) {
        if (action == null || action.getMemberId() == null) throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        synchronized (roomLock(roomId)) {
            LasVegasRoom room = findRoom(roomId);
            RuntimeState rt = runtimeByRoom.get(roomId);
            if (room.getRoomStatus() != LasVegasRoom.RoomStatus.PLAYING || rt == null) {
                throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
            }
            if (!Objects.equals(rt.turnMemberId, action.getMemberId())) throw new BusinessLogicException(ExceptionCode.ACCESS_DENIED);
            String type = Optional.ofNullable(action.getActionType()).orElse("").trim().toUpperCase();
            if ("ROLL_DICE".equals(type)) {
                doRoll(rt, action.getMemberId(), false);
                scheduleTimeout(roomId, rt);
                room.touchActivity();
                roomRepository.save(room);
                broadcast(roomId, "dice_rolled", null);
                return;
            }
            if ("PLACE_DICE".equals(type)) {
                if (action.getCasinoNo() == null) throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
                doPlace(rt, action.getMemberId(), action.getCasinoNo(), false);
                room.touchActivity();
                roomRepository.save(room);
                afterPlace(room, rt, roomId);
                return;
            }
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
    }

    private void afterPlace(LasVegasRoom room, RuntimeState rt, Long roomId) {
        if (rt.players.values().stream().allMatch(p -> p.remainingDice <= 0)) {
            settleRound(rt);
            broadcast(roomId, "round_settled", "라운드 정산이 완료되었습니다.");
            if (rt.roundNo >= rt.roundCount) {
                resetReadyStates(roomId);
                room.markFinished();
                awardGameCompletion(rt, roomId);
                roomRepository.save(room);
                cancelTimeout(roomId);
                gameRoomChatService.clearRoom("las-vegas", roomId);
                broadcast(roomId, "game_finished", "게임이 종료되었습니다.");
            } else {
                rt.roundNo += 1;
                room.setCurrentRoundNo(rt.roundNo);
                roomRepository.save(room);
                resetRound(rt);
                scheduleTimeout(roomId, rt);
                broadcast(roomId, "round_started", "다음 라운드가 시작되었습니다.");
            }
            return;
        }
        moveNextTurn(rt);
        scheduleTimeout(roomId, rt);
        broadcast(roomId, "dice_placed", null);
    }

    private void doRoll(RuntimeState rt, Long memberId, boolean auto) {
        RuntimePlayer player = rt.players.get(memberId);
        if (player == null || player.remainingDice <= 0 || rt.currentRoll != null) throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        List<Integer> roll = new ArrayList<>();
        for (int i = 0; i < player.remainingDice; i++) roll.add(ThreadLocalRandom.current().nextInt(1, 7));
        rt.currentRoll = roll;
        if (auto) rt.lastMessage = player.bot ? "AI가 주사위를 굴렸습니다." : "시간 초과로 자동 주사위 굴림이 실행되었습니다.";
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
        if (auto) rt.lastMessage = p != null && p.bot ? "AI가 카지노를 선택했습니다." : "시간 초과로 자동 배팅이 실행되었습니다.";
    }

    private void settleRound(RuntimeState rt) {
        for (int casinoNo = 1; casinoNo <= CASINO_COUNT; casinoNo++) {
            Map<Long, Integer> dice = rt.casinoDice.getOrDefault(casinoNo, Map.of());
            if (dice.isEmpty()) continue;
            Map<Integer, Long> freq = new HashMap<>();
            dice.values().forEach(v -> freq.merge(v, 1L, Long::sum));
            List<Map.Entry<Long, Integer>> ranking = dice.entrySet().stream()
                    .filter(e -> freq.getOrDefault(e.getValue(), 0L) == 1L)
                    .sorted((a, b) -> Integer.compare(b.getValue(), a.getValue()))
                    .collect(Collectors.toList());
            List<Integer> money = new ArrayList<>(rt.casinoMoney.getOrDefault(casinoNo, List.of()));
            money.sort(Comparator.reverseOrder());
            if (dice.size() == 1 && !ranking.isEmpty()) {
                RuntimePlayer soloBettor = rt.players.get(ranking.get(0).getKey());
                if (soloBettor != null) {
                    for (Integer amount : money) {
                        soloBettor.totalMoney += amount;
                    }
                }
                continue;
            }
            for (int i = 0; i < ranking.size() && i < money.size(); i++) {
                RuntimePlayer winner = rt.players.get(ranking.get(i).getKey());
                if (winner != null) winner.totalMoney += money.get(i);
            }
        }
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
        timeoutByRoom.put(roomId, scheduler.schedule(() -> onTimeout(roomId), delaySeconds, TimeUnit.SECONDS));
    }

    private boolean isBotTurn(RuntimeState rt) {
        RuntimePlayer player = rt == null ? null : rt.players.get(rt.turnMemberId);
        return player != null && player.bot;
    }

    private void onTimeout(Long roomId) {
        synchronized (roomLock(roomId)) {
            LasVegasRoom room = findRoom(roomId);
            RuntimeState rt = runtimeByRoom.get(roomId);
            if (room.getRoomStatus() != LasVegasRoom.RoomStatus.PLAYING || rt == null || rt.turnMemberId == null) return;
            if (rt.currentRoll == null || rt.currentRoll.isEmpty()) {
                doRoll(rt, rt.turnMemberId, true);
                scheduleTimeout(roomId, rt);
                room.touchActivity();
                roomRepository.save(room);
                broadcast(roomId, "auto_roll", rt.lastMessage);
                return;
            }
            int autoCasino = chooseAutoCasino(rt.currentRoll, rt.casinoMoney);
            doPlace(rt, rt.turnMemberId, autoCasino, true);
            room.touchActivity();
            roomRepository.save(room);
            afterPlace(room, rt, roomId);
        }
    }

    private int chooseAutoCasino(List<Integer> roll, Map<Integer, List<Integer>> moneyByCasino) {
        Map<Integer, Long> cnt = roll.stream().collect(Collectors.groupingBy(v -> v, Collectors.counting()));
        return cnt.entrySet().stream().sorted((a, b) -> {
            int c = Long.compare(b.getValue(), a.getValue());
            if (c != 0) return c;
            int aTop = moneyByCasino.getOrDefault(a.getKey(), List.of()).stream().findFirst().orElse(0);
            int bTop = moneyByCasino.getOrDefault(b.getKey(), List.of()).stream().findFirst().orElse(0);
            return Integer.compare(bTop, aTop);
        }).map(Map.Entry::getKey).findFirst().orElse(1);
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
        return cleanupInactiveRooms(LocalDateTime.now().minusDays(1));
    }

    @Transactional
    int cleanupInactiveRooms(LocalDateTime cutoff) {
        List<LasVegasRoom> rooms = roomRepository.findInactiveRooms(
                cutoff,
                List.of(
                        LasVegasRoom.RoomStatus.WAITING,
                        LasVegasRoom.RoomStatus.PLAYING,
                        LasVegasRoom.RoomStatus.FINISHED
                ),
                PageRequest.of(0, INACTIVE_ROOM_CLEANUP_BATCH_SIZE)
        );
        rooms.forEach(room -> {
            Long roomId = room.getLasVegasRoomId();
            cancelTimeout(roomId);
            runtimeByRoom.remove(roomId);
            lockByRoom.remove(roomId);
            roomMemberRepository.deleteByRoomLasVegasRoomId(roomId);
            deleteLegacyChatMembers(room.getChatRoomId());
            gameRoomChatService.clearRoom("las-vegas", roomId);
        });
        roomRepository.deleteAll(rooms);
        return rooms.size();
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

    private void broadcast(Long roomId, String eventType, String message) {
        LasVegasRoom room = findRoom(roomId);
        realtimeFanoutPublisher.convertAndSend("/sub/game/las-vegas/room/" + roomId, payload(room, runtimeByRoom.get(roomId), eventType, message));
    }

    private LasVegasRoomDto.RoomSummary summary(LasVegasRoom room) {
        List<LasVegasRoomMember> members = roomMemberRepository.findByRoomLasVegasRoomIdOrderBySeatNoAsc(room.getLasVegasRoomId());
        List<LasVegasRoomDto.PlayerSummary> players = members.stream()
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
        Level level = member == null ? null : member.getLevel();
        return level == null ? null : levelService.toLevelDto(level);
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
                .build();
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
                            "AI 플레이어 " + seatNo,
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

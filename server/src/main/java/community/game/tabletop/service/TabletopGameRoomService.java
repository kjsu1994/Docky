package community.game.tabletop.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import community.chat.repository.ChatRoomMemberRepository;
import community.chat.service.ChatService;
import community.common.lock.DistributedGameRoomLock;
import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;
import community.game.chat.service.GameRoomChatService;
import community.game.tabletop.dto.TabletopGameRoomDto;
import community.game.tabletop.entity.TabletopGameCode;
import community.game.tabletop.entity.TabletopGameRoom;
import community.game.tabletop.entity.TabletopGameRoomMember;
import community.game.tabletop.entity.TabletopGameVariant;
import community.game.tabletop.repository.TabletopGameRoomMemberRepository;
import community.game.tabletop.repository.TabletopGameRoomRepository;
import community.member.dto.LevelDto;
import community.member.entity.Level;
import community.member.entity.Member;
import community.member.service.LevelService;
import community.member.service.MemberService;
import community.member.support.ProfileUrlNormalizer;
import community.realtime.RealtimeFanoutPublisher;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class TabletopGameRoomService {
    private static final int DEFAULT_TURN_SECONDS = 30;
    private static final int WAITING_ROOM_LIST_LIMIT = 50;
    private static final int MY_ACTIVE_ROOM_LIST_LIMIT = 20;
    private static final int INACTIVE_ROOM_CLEANUP_BATCH_SIZE = 100;
    private static final Duration ROOM_MUTATION_LOCK_LEASE = Duration.ofSeconds(30);
    private static final ZoneId KST = ZoneId.of("Asia/Seoul");
    private static final DateTimeFormatter TIME_FORMATTER = DateTimeFormatter.ISO_OFFSET_DATE_TIME;
    private static final Set<String> CATAN_PRIVATE_EVENT_RESOURCE_TYPES = Set.of(
            "MOVE_ROBBER",
            "MOVE_PIRATE",
            "SPEND_FISH_STEAL_RESOURCE",
            "PROGRESS_SPY"
    );

    private final TabletopGameRoomRepository roomRepository;
    private final TabletopGameRoomMemberRepository roomMemberRepository;
    private final MemberService memberService;
    private final ChatRoomMemberRepository chatRoomMemberRepository;
    private final ChatService chatService;
    private final GameRoomChatService gameRoomChatService;
    private final RealtimeFanoutPublisher realtimeFanoutPublisher;
    private final LevelService levelService;
    private final ObjectMapper objectMapper;
    private final BlokusRules blokusRules;
    private final MaheRules maheRules;
    private final DalmutiRules dalmutiRules;
    private final CatanRules catanRules;
    private final CitadelsRules citadelsRules;
    private final SixNimmtRules sixNimmtRules;
    private final TelestrationsRules telestrationsRules;
    private final MafiaRules mafiaRules;
    private final PokerRules pokerRules;

    // 기존 생성자 시그니처(단위 테스트 포함)를 유지하면서 멀티 노드 동시 액션 갱신 손실을 막는다.
    @Autowired(required = false)
    private DistributedGameRoomLock distributedGameRoomLock;

    @Transactional(readOnly = true)
    public List<TabletopGameRoomDto.VariantSummary> listVariants(String gamePath) {
        TabletopGameCode gameCode = TabletopGameCode.fromPath(gamePath);
        return TabletopGameVariant.findAllByGame(gameCode).stream()
                .map(this::variantSummary)
                .collect(Collectors.toList());
    }

    @Transactional
    public TabletopGameRoomDto.RoomSummary createRoom(String gamePath, TabletopGameRoomDto.CreateRequest request) {
        TabletopGameCode gameCode = TabletopGameCode.fromPath(gamePath);
        TabletopGameVariant variant = TabletopGameVariant.from(gameCode, request == null ? null : request.getVariantCode());
        Member me = memberService.loginMemberFindByToken();
        String title = sanitizeTitle(request == null ? null : request.getTitle(), me, gameCode);
        int turnSeconds = sanitizeTurnSeconds(request == null ? null : request.getTurnTimeSeconds());

        TabletopGameRoom room = roomRepository.save(TabletopGameRoom.builder()
                .gameCode(gameCode)
                .variantCode(variant)
                .roomCode(newRoomCode())
                .title(title)
                .hostMemberId(me.getMemberId())
                .chatRoomId(0L)
                .minPlayers(variant.getMinPlayers())
                .maxPlayers(variant.getMaxPlayers())
                .turnTimeSeconds(turnSeconds)
                .roomStatus(TabletopGameRoom.RoomStatus.WAITING)
                .build());
        roomMemberRepository.save(TabletopGameRoomMember.builder().room(room).member(me).seatNo(1).ready(false).build());
        return summary(room);
    }

    @Transactional(readOnly = true)
    public List<TabletopGameRoomDto.RoomSummary> listWaitingRooms(String gamePath) {
        TabletopGameCode gameCode = TabletopGameCode.fromPath(gamePath);
        List<TabletopGameRoom> rooms = roomRepository
                .findByGameCodeAndRoomStatusOrderByCreatedAtDescTabletopGameRoomIdDesc(
                        gameCode,
                        TabletopGameRoom.RoomStatus.WAITING,
                        PageRequest.of(0, WAITING_ROOM_LIST_LIMIT)
                );
        return summaries(rooms);
    }

    @Transactional(readOnly = true)
    public List<TabletopGameRoomDto.RoomSummary> listMyActiveRooms(String gamePath) {
        TabletopGameCode gameCode = TabletopGameCode.fromPath(gamePath);
        Member me = memberService.loginMemberFindByToken();
        List<TabletopGameRoom.RoomStatus> statuses = List.of(
                TabletopGameRoom.RoomStatus.WAITING,
                TabletopGameRoom.RoomStatus.PLAYING,
                TabletopGameRoom.RoomStatus.FINISHED
        );
        List<TabletopGameRoom> rooms = roomMemberRepository
                .findByMemberMemberIdAndRoomGameCodeAndRoomRoomStatusInOrderByModifiedAtDescTabletopGameRoomMemberIdDesc(
                        me.getMemberId(),
                        gameCode,
                        statuses,
                        PageRequest.of(0, MY_ACTIVE_ROOM_LIST_LIMIT)
                )
                .stream()
                .map(TabletopGameRoomMember::getRoom)
                .distinct()
                .collect(Collectors.toList());
        return summaries(rooms);
    }

    @Transactional
    public TabletopGameRoomDto.RoomSummary joinRoom(String gamePath, Long roomId) {
        TabletopGameCode gameCode = TabletopGameCode.fromPath(gamePath);
        Member me = memberService.loginMemberFindByToken();
        TabletopGameRoom room = findRoom(gameCode, roomId);
        verifyWaiting(room);
        List<TabletopGameRoomMember> members = roomMemberRepository.findByRoomTabletopGameRoomIdOrderBySeatNoAsc(roomId);
        // 이미 조회한 멤버 목록으로 참여 여부를 판별해 중복 EXISTS 쿼리 2회를 제거한다.
        boolean alreadyJoined = members.stream()
                .anyMatch(member -> member.getMember() != null && Objects.equals(member.getMember().getMemberId(), me.getMemberId()));
        if (members.size() >= room.getMaxPlayers() && !alreadyJoined) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        if (!alreadyJoined) {
            int nextSeat = nextAvailableSeatNo(members, room.getMaxPlayers());
            roomMemberRepository.save(TabletopGameRoomMember.builder().room(room).member(me).seatNo(nextSeat).ready(false).build());
        }
        room.touchActivity();
        roomRepository.save(room);
        broadcast(room, "room_updated", "플레이어가 입장했습니다.");
        return summary(room);
    }

    @Transactional
    public TabletopGameRoomDto.RoomSummary joinRoomByCode(String gamePath, TabletopGameRoomDto.JoinByCodeRequest request) {
        TabletopGameCode gameCode = TabletopGameCode.fromPath(gamePath);
        String roomCode = Optional.ofNullable(request)
                .map(TabletopGameRoomDto.JoinByCodeRequest::getRoomCode)
                .map(String::trim)
                .map(String::toUpperCase)
                .filter(code -> !code.isBlank())
                .orElseThrow(() -> new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE));
        TabletopGameRoom room = roomRepository.findByGameCodeAndRoomCode(gameCode, roomCode)
                .orElseThrow(() -> new BusinessLogicException(ExceptionCode.BOARD_NOT_FOUND));
        return joinRoom(gamePath, room.getTabletopGameRoomId());
    }

    @Transactional
    public TabletopGameRoomDto.RoomSummary leaveRoom(String gamePath, Long roomId) {
        TabletopGameCode gameCode = TabletopGameCode.fromPath(gamePath);
        Member me = memberService.loginMemberFindByToken();
        TabletopGameRoom room = findRoom(gameCode, roomId);
        verifyWaitingOrFinished(room);
        TabletopGameRoomMember target = roomMemberRepository
                .findByRoomTabletopGameRoomIdAndMemberMemberId(roomId, me.getMemberId())
                .orElseThrow(() -> new BusinessLogicException(ExceptionCode.ACCESS_DENIED));
        roomMemberRepository.delete(target);
        deleteLegacyChatMember(room.getChatRoomId(), me.getMemberId());

        List<TabletopGameRoomMember> remains = roomMemberRepository.findByRoomTabletopGameRoomIdOrderBySeatNoAsc(roomId);
        if (remains.isEmpty()) {
            room.markCancelled();
            releaseLegacyChatTopic(room.getChatRoomId());
            gameRoomChatService.clearRoom(gameCode.getPath(), roomId);
            roomRepository.delete(room);
            return summary(room);
        }
        if (Objects.equals(room.getHostMemberId(), me.getMemberId())) {
            room.changeHost(remains.get(0).getMember().getMemberId());
        }
        normalizeSeatNos(remains);
        room.touchActivity();
        roomRepository.save(room);
        broadcast(room, "room_updated", "플레이어가 퇴장했습니다.");
        return summary(room);
    }

    @Transactional
    public TabletopGameRoomDto.RoomSummary updateSettings(String gamePath, Long roomId, TabletopGameRoomDto.UpdateSettingsRequest request) {
        TabletopGameCode gameCode = TabletopGameCode.fromPath(gamePath);
        Member me = memberService.loginMemberFindByToken();
        TabletopGameRoom room = findRoom(gameCode, roomId);
        verifyWaiting(room);
        verifyHost(room, me.getMemberId());
        TabletopGameVariant variant = TabletopGameVariant.from(gameCode, request == null ? null : request.getVariantCode());
        int turnSeconds = sanitizeTurnSeconds(request == null ? null : request.getTurnTimeSeconds());
        int currentPlayers = roomMemberRepository.findByRoomTabletopGameRoomIdOrderBySeatNoAsc(roomId).size();
        if (currentPlayers > variant.getMaxPlayers()) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        room.updateSettings(variant, turnSeconds);
        roomRepository.save(room);
        broadcast(room, "room_updated", "방 설정이 저장되었습니다.");
        return summary(room);
    }

    @Transactional
    public void toggleReady(String gamePath, Long roomId) {
        TabletopGameCode gameCode = TabletopGameCode.fromPath(gamePath);
        Member me = memberService.loginMemberFindByToken();
        TabletopGameRoom room = findRoom(gameCode, roomId);
        verifyWaiting(room);
        TabletopGameRoomMember roomMember = requireRoomMember(roomId, me.getMemberId());
        roomMember.setReady(!roomMember.isReady());
        roomMemberRepository.save(roomMember);
        room.touchActivity();
        roomRepository.save(room);
        broadcast(room, "room_updated", "준비 상태가 변경되었습니다.");
    }

    @Transactional
    public void startGame(String gamePath, Long roomId) {
        startGame(gamePath, roomId, null);
    }

    @Transactional
    public void startGame(String gamePath, Long roomId, TabletopGameRoomDto.StartRequest request) {
        TabletopGameCode gameCode = TabletopGameCode.fromPath(gamePath);
        Member me = memberService.loginMemberFindByToken();
        try (DistributedGameRoomLock.LockHandle ignored = acquireRoomLock(gameCode.getPath(), roomId)) {
            TabletopGameRoom room = findRoom(gameCode, roomId);
            verifyWaiting(room);
            verifyHost(room, me.getMemberId());
            List<TabletopGameRoomMember> members = roomMemberRepository.findByRoomTabletopGameRoomIdOrderBySeatNoAsc(roomId);
            Integer requestedBotCount = request == null ? null : request.getBotCount();
            int botCount = resolveStartBotCount(gameCode, room, members.size(), requestedBotCount);
            int playerCount = members.size() + botCount;
            if (playerCount < room.getMinPlayers() || playerCount > room.getMaxPlayers()) {
                throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
            }
            List<Integer> botSeatNos = botCount > 0 && gameCode != TabletopGameCode.POKER
                    ? botSeatNos(members, playerCount)
                    : List.of();
            boolean everyGuestReady = members.stream()
                    .filter(member -> !Objects.equals(member.getMember().getMemberId(), room.getHostMemberId()))
                    .allMatch(TabletopGameRoomMember::isReady);
            if (!everyGuestReady) {
                throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
            }
            Object startedState = null;
            if (gameCode == TabletopGameCode.CATAN) {
                CatanRules.State state = catanRules.newGame(room.getVariantCode(), playerCount, botSeatNos);
                startedState = state;
                room.updateGameStateJson(writeCatanState(state));
            } else if (gameCode == TabletopGameCode.BLOKUS) {
                BlokusRules.State state = blokusRules.newGame(room.getVariantCode(), playerCount, botSeatNos);
                startedState = state;
                room.updateGameStateJson(writeBlokusState(state));
            } else if (gameCode == TabletopGameCode.MAHE) {
                MaheRules.State state = maheRules.newGame(room.getVariantCode(), playerCount, botSeatNos);
                startedState = state;
                room.updateGameStateJson(writeMaheState(state));
            } else if (gameCode == TabletopGameCode.DALMUTI) {
                DalmutiRules.State state = dalmutiRules.nextRound(readDalmutiStateOrNull(room), playerCount, room.getVariantCode(), botSeatNos);
                startedState = state;
                room.updateGameStateJson(writeDalmutiState(state));
            } else if (gameCode == TabletopGameCode.CITADELS) {
                CitadelsRules.State state = citadelsRules.newGame(room.getVariantCode(), playerCount, botSeatNos);
                startedState = state;
                room.updateGameStateJson(writeCitadelsState(state));
            } else if (gameCode == TabletopGameCode.SIX_NIMMT) {
                SixNimmtRules.State state = sixNimmtRules.newGame(room.getVariantCode(), playerCount, botSeatNos);
                startedState = state;
                room.updateGameStateJson(writeSixNimmtState(state));
            } else if (gameCode == TabletopGameCode.TELESTRATIONS) {
                TelestrationsRules.State state = telestrationsRules.newGame(room.getVariantCode(), playerCount, botSeatNos);
                startedState = state;
                room.updateGameStateJson(writeTelestrationsState(state));
            } else if (gameCode == TabletopGameCode.MAFIA) {
                MafiaRules.State state = mafiaRules.newGame(room.getVariantCode(), playerCount, room.getTurnTimeSeconds(), botSeatNos);
                startedState = state;
                room.updateGameStateJson(writeMafiaState(state));
            } else if (gameCode == TabletopGameCode.POKER) {
                PokerRules.State state = requestedBotCount == null
                        ? pokerRules.newGame(room.getVariantCode(), members.size())
                        : pokerRules.newGame(room.getVariantCode(), members.size(), botCount);
                startedState = state;
                room.updateGameStateJson(writePokerState(state));
            } else {
                room.updateGameStateJson(null);
            }
            room.markStarted();
            roomRepository.save(room);
            TabletopGameRoomDto.RoomSummary roomSummary = summary(room, members);
            broadcast(room, "game_started", "게임이 시작되었습니다.", roomSummary, startedState);
        }
    }

    private int resolveStartBotCount(TabletopGameCode gameCode,
                                     TabletopGameRoom room,
                                     int humanCount,
                                     Integer requestedBotCount) {
        if (humanCount <= 0 || humanCount > room.getMaxPlayers()) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        if (requestedBotCount != null) {
            if (requestedBotCount < 0
                    || requestedBotCount > room.getMaxPlayers() - humanCount
                    || !supportsAiStart(gameCode)
                    || (gameCode == TabletopGameCode.POKER && humanCount == 1 && requestedBotCount < 1)) {
                throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
            }
            return requestedBotCount;
        }
        if (humanCount == 1 && room.getMinPlayers() > 1 && supportsAiStart(gameCode)) {
            return room.getMinPlayers() - humanCount;
        }
        return 0;
    }

    private boolean supportsAiStart(TabletopGameCode gameCode) {
        return gameCode == TabletopGameCode.CATAN
                || gameCode == TabletopGameCode.BLOKUS
                || gameCode == TabletopGameCode.MAHE
                || gameCode == TabletopGameCode.DALMUTI
                || gameCode == TabletopGameCode.CITADELS
                || gameCode == TabletopGameCode.SIX_NIMMT
                || gameCode == TabletopGameCode.TELESTRATIONS
                || gameCode == TabletopGameCode.MAFIA
                || gameCode == TabletopGameCode.POKER;
    }

    private List<Integer> botSeatNos(List<TabletopGameRoomMember> members, int playerCount) {
        Set<Integer> humanSeatNos = members.stream()
                .map(TabletopGameRoomMember::getSeatNo)
                .collect(Collectors.toSet());
        List<Integer> botSeatNos = new ArrayList<>();
        for (int seatNo = 1; seatNo <= playerCount; seatNo++) {
            if (!humanSeatNos.contains(seatNo)) {
                botSeatNos.add(seatNo);
            }
        }
        return botSeatNos;
    }

    @Transactional
    public TabletopGameRoomDto.RoomSummary forceFinish(String gamePath, Long roomId) {
        TabletopGameCode gameCode = TabletopGameCode.fromPath(gamePath);
        Member me = memberService.loginMemberFindByToken();
        TabletopGameRoom room = findRoom(gameCode, roomId);
        verifyHost(room, me.getMemberId());
        if (room.getRoomStatus() != TabletopGameRoom.RoomStatus.PLAYING) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        resetReadyStates(roomId);
        room.reopenWaiting();
        roomRepository.save(room);
        gameRoomChatService.clearRoom(gameCode.getPath(), roomId);
        broadcast(room, "game_forced_finished", "게임을 종료하고 대기방으로 돌아왔습니다.");
        return summary(room);
    }

    @Transactional
    public TabletopGameRoomDto.RoomSummary rematch(String gamePath, Long roomId) {
        TabletopGameCode gameCode = TabletopGameCode.fromPath(gamePath);
        Member me = memberService.loginMemberFindByToken();
        TabletopGameRoom room = findRoom(gameCode, roomId);
        verifyHost(room, me.getMemberId());
        if (room.getRoomStatus() != TabletopGameRoom.RoomStatus.FINISHED) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        resetReadyStates(roomId);
        room.reopenWaiting();
        roomRepository.save(room);
        gameRoomChatService.clearRoom(gameCode.getPath(), roomId);
        broadcast(room, "room_updated", "같은 방에서 다시 준비합니다.");
        return summary(room);
    }

    @Transactional
    public TabletopGameRoomDto.StatePayload handleAction(String gamePath, Long roomId, TabletopGameRoomDto.ActionRequest request) {
        TabletopGameCode gameCode = TabletopGameCode.fromPath(gamePath);
        if (gameCode != TabletopGameCode.CATAN
                && gameCode != TabletopGameCode.BLOKUS
                && gameCode != TabletopGameCode.MAHE
                && gameCode != TabletopGameCode.DALMUTI
                && gameCode != TabletopGameCode.CITADELS
                && gameCode != TabletopGameCode.SIX_NIMMT
                && gameCode != TabletopGameCode.TELESTRATIONS
                && gameCode != TabletopGameCode.MAFIA
                && gameCode != TabletopGameCode.POKER) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        Member me = memberService.loginMemberFindByToken();
        try (DistributedGameRoomLock.LockHandle ignored = acquireRoomLock(gameCode.getPath(), roomId)) {
            TabletopGameRoom room = findRoom(gameCode, roomId);
            if (room.getRoomStatus() != TabletopGameRoom.RoomStatus.PLAYING) {
                throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
            }
            TabletopGameRoomMember roomMember = roomMemberRepository
                    .findByRoomTabletopGameRoomIdAndMemberMemberId(roomId, me.getMemberId())
                    .orElseThrow(() -> new BusinessLogicException(ExceptionCode.ACCESS_DENIED));

            String message;
            Object currentState;
            Object finishedState = null;
            List<SixNimmtRules.State> sixNimmtResolutionSteps = new ArrayList<>();
            if (gameCode == TabletopGameCode.CATAN) {
                CatanRules.State catanState = readCatanState(room);
                catanRules.applyAction(catanState, roomMember.getSeatNo(), request);
                room.updateGameStateJson(writeCatanState(catanState));
                currentState = catanState;
                message = "FINISHED".equals(catanState.phase) ? "카탄 게임이 종료되었습니다." : "카탄 액션이 적용되었습니다.";
                if ("FINISHED".equals(catanState.phase)) {
                    finishedState = catanState;
                    room.markFinished();
                    resetReadyStates(roomId);
                }
            } else if (gameCode == TabletopGameCode.BLOKUS) {
                BlokusRules.State blokusState = readBlokusState(room);
                blokusRules.applyAction(blokusState, roomMember.getSeatNo(), request);
                room.updateGameStateJson(writeBlokusState(blokusState));
                currentState = blokusState;
                message = "FINISHED".equals(blokusState.phase) ? "블로커스 게임이 종료되었습니다." : "블로커스 수가 적용되었습니다.";
                if ("FINISHED".equals(blokusState.phase)) {
                    finishedState = blokusState;
                    room.markFinished();
                    resetReadyStates(roomId);
                }
            } else if (gameCode == TabletopGameCode.CITADELS) {
                CitadelsRules.State citadelsState = readCitadelsState(room);
                citadelsRules.applyAction(citadelsState, roomMember.getSeatNo(), request);
                room.updateGameStateJson(writeCitadelsState(citadelsState));
                currentState = citadelsState;
                message = "FINISHED".equals(citadelsState.phase) ? "Citadels game finished." : "Citadels action applied.";
                if ("FINISHED".equals(citadelsState.phase)) {
                    finishedState = citadelsState;
                    room.markFinished();
                    resetReadyStates(roomId);
                }
            } else if (gameCode == TabletopGameCode.SIX_NIMMT) {
                SixNimmtRules.State sixNimmtState = readSixNimmtState(room);
                sixNimmtRules.applyAction(sixNimmtState, roomMember.getSeatNo(), request, step -> {
                    SixNimmtRules.State visibleStep = sixNimmtRules.sanitize(step, null);
                    visibleStep.phase = "RESOLVING";
                    sixNimmtResolutionSteps.add(visibleStep);
                });
                room.updateGameStateJson(writeSixNimmtState(sixNimmtState));
                currentState = sixNimmtState;
                message = "FINISHED".equals(sixNimmtState.phase) ? "6 nimmt! game finished." : "6 nimmt! action applied.";
                if ("FINISHED".equals(sixNimmtState.phase)) {
                    finishedState = sixNimmtState;
                    room.markFinished();
                    resetReadyStates(roomId);
                }
            } else if (gameCode == TabletopGameCode.TELESTRATIONS) {
                TelestrationsRules.State telestrationsState = readTelestrationsState(room);
                telestrationsRules.applyAction(telestrationsState, roomMember.getSeatNo(), request);
                message = "FINISHED".equals(telestrationsState.phase) ? "텔레스트레이션 데이터가 삭제되었습니다." : "텔레스트레이션 입력이 반영되었습니다.";
                if ("FINISHED".equals(telestrationsState.phase)) {
                    finishedState = telestrationsState;
                    currentState = null;
                    room.updateGameStateJson(null);
                    room.markFinished();
                    resetReadyStates(roomId);
                } else {
                    currentState = telestrationsState;
                    room.updateGameStateJson(writeTelestrationsState(telestrationsState));
                }
            } else if (gameCode == TabletopGameCode.POKER) {
                PokerRules.State pokerState = readPokerState(room);
                pokerRules.applyAction(pokerState, roomMember.getSeatNo(), request);
                room.updateGameStateJson(writePokerState(pokerState));
                currentState = pokerState;
                message = "FINISHED".equals(pokerState.phase) ? "Poker game finished." : "Poker action applied.";
                if ("FINISHED".equals(pokerState.phase)) {
                    finishedState = pokerState;
                    room.markFinished();
                    resetReadyStates(roomId);
                }
            } else if (gameCode == TabletopGameCode.MAFIA) {
                MafiaRules.State mafiaState = readMafiaState(room);
                mafiaRules.applyAction(
                        mafiaState,
                        roomMember.getSeatNo(),
                        request,
                        Objects.equals(room.getHostMemberId(), me.getMemberId()),
                        room.getTurnTimeSeconds()
                );
                room.updateGameStateJson(writeMafiaState(mafiaState));
                currentState = mafiaState;
                message = "FINISHED".equals(mafiaState.phase) ? "마피아 게임이 종료되었습니다." : "마피아 진행이 반영되었습니다.";
                if ("FINISHED".equals(mafiaState.phase)) {
                    finishedState = mafiaState;
                    room.markFinished();
                    resetReadyStates(roomId);
                }
            } else {
                if (gameCode == TabletopGameCode.MAHE) {
                    MaheRules.State maheState = readMaheState(room);
                    maheRules.applyAction(maheState, roomMember.getSeatNo(), request);
                    room.updateGameStateJson(writeMaheState(maheState));
                    currentState = maheState;
                    message = "FINISHED".equals(maheState.phase) ? "마헤 게임이 종료되었습니다." : "마헤 액션이 적용되었습니다.";
                    if ("FINISHED".equals(maheState.phase)) {
                        finishedState = maheState;
                        room.markFinished();
                        resetReadyStates(roomId);
                    }
                } else {
                    DalmutiRules.State dalmutiState = readDalmutiState(room);
                    dalmutiRules.applyAction(dalmutiState, roomMember.getSeatNo(), request);
                    room.updateGameStateJson(writeDalmutiState(dalmutiState));
                    currentState = dalmutiState;
                    message = "FINISHED".equals(dalmutiState.phase) ? "달무티 한 판이 종료되었습니다." : "달무티 액션이 적용되었습니다.";
                    if ("FINISHED".equals(dalmutiState.phase)) {
                        finishedState = dalmutiState;
                        room.markFinished();
                        resetReadyStates(roomId);
                    }
                }
            }
            if (room.getRoomStatus() == TabletopGameRoom.RoomStatus.FINISHED) {
                awardTabletopGameCompletion(room, finishedState);
                gameRoomChatService.clearRoom(gameCode.getPath(), roomId);
            }
            roomRepository.save(room);
            // 방 요약과 이미 갱신된 상태 객체를 재사용해 브로드캐스트·응답 생성 시 중복 JSON 파싱 2회를 제거한다.
            TabletopGameRoomDto.RoomSummary roomSummary = summary(room);
            sixNimmtResolutionSteps.forEach(step -> broadcastSixNimmtResolutionStep(room, step, roomSummary));
            broadcast(room, "game_action", message, roomSummary, currentState);
            return state(room, "game_action", message, me.getMemberId(), roomSummary, currentState);
        }
    }

    private void awardTabletopGameCompletion(TabletopGameRoom room, Object finishedState) {
        List<TabletopGameRoomMember> members = roomMemberRepository
                .findByRoomTabletopGameRoomIdOrderBySeatNoAsc(room.getTabletopGameRoomId());
        if (members.isEmpty()) {
            return;
        }

        Set<Integer> winnerSeatNos = tabletopWinnerSeatNos(room.getGameCode(), finishedState);
        String gameKey = "TABLETOP:" + room.getGameCode().getPath() + ":" + room.getTabletopGameRoomId();
        boolean noExplicitWinner = winnerSeatNos.isEmpty();
        boolean allWinners = !noExplicitWinner && members.stream().allMatch(member -> winnerSeatNos.contains(member.getSeatNo()));

        for (TabletopGameRoomMember roomMember : members) {
            Member member = memberService.findVerifiedMemberForUpdate(roomMember.getMember().getMemberId());
            if (noExplicitWinner) {
                levelService.grantGameCompleteExp(member, gameKey);
            } else if (winnerSeatNos.contains(roomMember.getSeatNo())) {
                if (allWinners) {
                    levelService.grantGameDrawExp(member, gameKey);
                } else {
                    levelService.grantGameWinExp(member, gameKey);
                }
            } else {
                levelService.grantGameLossExp(member, gameKey);
            }
        }
    }

    private Set<Integer> tabletopWinnerSeatNos(TabletopGameCode gameCode, Object state) {
        Set<Integer> winnerSeatNos = new HashSet<>();
        if (gameCode == TabletopGameCode.CATAN && state instanceof CatanRules.State) {
            addSeatIfPresent(winnerSeatNos, ((CatanRules.State) state).winnerSeatNo);
        } else if (gameCode == TabletopGameCode.CITADELS && state instanceof CitadelsRules.State) {
            addSeatIfPresent(winnerSeatNos, ((CitadelsRules.State) state).winnerSeatNo);
        } else if (gameCode == TabletopGameCode.POKER && state instanceof PokerRules.State) {
            PokerRules.State pokerState = (PokerRules.State) state;
            pokerState.winners.forEach(seatNo -> addSeatIfPresent(winnerSeatNos, seatNo));
            addSeatIfPresent(winnerSeatNos, pokerState.winnerSeatNo);
        } else if (gameCode == TabletopGameCode.MAFIA && state instanceof MafiaRules.State) {
            ((MafiaRules.State) state).players.stream()
                    .filter(player -> player.winner)
                    .forEach(player -> addSeatIfPresent(winnerSeatNos, player.seatNo));
        } else if (gameCode == TabletopGameCode.SIX_NIMMT && state instanceof SixNimmtRules.State) {
            ((SixNimmtRules.State) state).players.stream()
                    .filter(player -> player.winner)
                    .forEach(player -> addSeatIfPresent(winnerSeatNos, player.seatNo));
        } else if (gameCode == TabletopGameCode.MAHE && state instanceof MaheRules.State) {
            ((MaheRules.State) state).scores.stream()
                    .filter(score -> score.winner)
                    .forEach(score -> addSeatIfPresent(winnerSeatNos, score.seatNo));
        } else if (gameCode == TabletopGameCode.BLOKUS && state instanceof BlokusRules.State) {
            addBlokusWinnerSeats(winnerSeatNos, (BlokusRules.State) state);
        } else if (gameCode == TabletopGameCode.DALMUTI && state instanceof DalmutiRules.State) {
            addDalmutiWinnerSeats(winnerSeatNos, (DalmutiRules.State) state);
        }
        return winnerSeatNos;
    }

    private void addBlokusWinnerSeats(Set<Integer> winnerSeatNos, BlokusRules.State state) {
        for (BlokusRules.ScoreSummary score : state.scores) {
            if (!score.winner) {
                continue;
            }
            if (score.scoreKey != null && score.scoreKey.startsWith("SEAT_")) {
                addSeatIfPresent(winnerSeatNos, parseSeatNo(score.scoreKey.substring("SEAT_".length())));
            }
            for (String color : score.colors) {
                state.colors.stream()
                        .filter(colorState -> Objects.equals(colorState.color, color))
                        .findFirst()
                        .ifPresent(colorState -> {
                            addSeatIfPresent(winnerSeatNos, colorState.ownerSeatNo);
                            colorState.controllerSeatNos.forEach(seatNo -> addSeatIfPresent(winnerSeatNos, seatNo));
                        });
            }
        }
    }

    private void addDalmutiWinnerSeats(Set<Integer> winnerSeatNos, DalmutiRules.State state) {
        state.players.stream()
                .filter(player -> player.outOrder != null && player.outOrder == 1)
                .forEach(player -> addSeatIfPresent(winnerSeatNos, player.seatNo));
        if (!winnerSeatNos.isEmpty()) {
            return;
        }
        int bestScore = state.players.stream().mapToInt(player -> player.score).max().orElse(0);
        state.players.stream()
                .filter(player -> player.score == bestScore)
                .forEach(player -> addSeatIfPresent(winnerSeatNos, player.seatNo));
    }

    private int parseSeatNo(String value) {
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException ex) {
            return 0;
        }
    }

    private void addSeatIfPresent(Set<Integer> winnerSeatNos, Integer seatNo) {
        if (seatNo != null && seatNo > 0) {
            winnerSeatNos.add(seatNo);
        }
    }

    @Transactional(readOnly = true)
    public TabletopGameRoomDto.StatePayload getState(String gamePath, Long roomId) {
        TabletopGameCode gameCode = TabletopGameCode.fromPath(gamePath);
        Member me = memberService.loginMemberFindByToken();
        TabletopGameRoom room = findRoom(gameCode, roomId);
        requireRoomMember(roomId, me.getMemberId());
        return state(room, "snapshot", null, me.getMemberId());
    }

    @Transactional
    public int cleanupInactiveRooms() {
        return cleanupInactiveRooms(LocalDateTime.now().minusDays(1));
    }

    @Transactional
    int cleanupInactiveRooms(LocalDateTime cutoff) {
        List<TabletopGameRoom> rooms = roomRepository.findInactiveRooms(
                cutoff,
                List.of(
                        TabletopGameRoom.RoomStatus.WAITING,
                        TabletopGameRoom.RoomStatus.PLAYING,
                        TabletopGameRoom.RoomStatus.FINISHED
                ),
                PageRequest.of(0, INACTIVE_ROOM_CLEANUP_BATCH_SIZE)
        );
        rooms.forEach(room -> {
            roomMemberRepository.deleteByRoomTabletopGameRoomId(room.getTabletopGameRoomId());
            deleteLegacyChatMembers(room.getChatRoomId());
            gameRoomChatService.clearRoom(room.getGameCode().getPath(), room.getTabletopGameRoomId());
        });
        roomRepository.deleteAll(rooms);
        return rooms.size();
    }

    private String sanitizeTitle(String requestedTitle, Member member, TabletopGameCode gameCode) {
        if (requestedTitle == null || requestedTitle.isBlank()) {
            return member.getName() + "님의 " + gameCode.getDisplayName() + " 방";
        }
        String trimmed = requestedTitle.trim();
        if (trimmed.length() > 120) {
            return trimmed.substring(0, 120);
        }
        return trimmed;
    }

    private int sanitizeTurnSeconds(Integer turnTimeSeconds) {
        int safe = turnTimeSeconds == null ? DEFAULT_TURN_SECONDS : turnTimeSeconds;
        if (safe < 5 || safe > 180) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        return safe;
    }

    private String newRoomCode() {
        return UUID.randomUUID().toString().substring(0, 8).toUpperCase();
    }

    private TabletopGameRoom findRoom(TabletopGameCode gameCode, Long roomId) {
        TabletopGameRoom room = roomRepository.findById(roomId)
                .orElseThrow(() -> new BusinessLogicException(ExceptionCode.BOARD_NOT_FOUND));
        if (room.getGameCode() != gameCode) {
            throw new BusinessLogicException(ExceptionCode.BOARD_NOT_FOUND);
        }
        return room;
    }

    private void verifyHost(TabletopGameRoom room, Long memberId) {
        if (!Objects.equals(room.getHostMemberId(), memberId)) {
            throw new BusinessLogicException(ExceptionCode.ACCESS_DENIED);
        }
    }

    private void verifyWaiting(TabletopGameRoom room) {
        if (room.getRoomStatus() != TabletopGameRoom.RoomStatus.WAITING) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
    }

    private void verifyWaitingOrFinished(TabletopGameRoom room) {
        if (room.getRoomStatus() != TabletopGameRoom.RoomStatus.WAITING
                && room.getRoomStatus() != TabletopGameRoom.RoomStatus.FINISHED) {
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

    TabletopGameRoomMember requireRoomMember(Long roomId, Long memberId) {
        return roomMemberRepository
                .findByRoomTabletopGameRoomIdAndMemberMemberId(roomId, memberId)
                .orElseThrow(() -> new BusinessLogicException(ExceptionCode.ACCESS_DENIED));
    }

    private void resetReadyStates(Long roomId) {
        List<TabletopGameRoomMember> members = roomMemberRepository.findByRoomTabletopGameRoomIdOrderBySeatNoAsc(roomId);
        members.forEach(member -> member.setReady(false));
        roomMemberRepository.saveAll(members);
    }

    int nextAvailableSeatNo(List<TabletopGameRoomMember> members, int maxPlayers) {
        for (int seatNo = 1; seatNo <= maxPlayers; seatNo++) {
            int candidate = seatNo;
            boolean occupied = members.stream().anyMatch(member -> member.getSeatNo() == candidate);
            if (!occupied) {
                return seatNo;
            }
        }
        throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
    }

    void normalizeSeatNos(List<TabletopGameRoomMember> members) {
        for (int index = 0; index < members.size(); index++) {
            int expectedSeatNo = index + 1;
            TabletopGameRoomMember member = members.get(index);
            if (member.getSeatNo() != expectedSeatNo) {
                member.changeSeatNo(expectedSeatNo);
            }
        }
        roomMemberRepository.saveAll(members);
    }

    private DistributedGameRoomLock.LockHandle acquireRoomLock(String gamePath, Long roomId) {
        if (distributedGameRoomLock == null || roomId == null) {
            return null;
        }
        return distributedGameRoomLock.acquire(gamePath, roomId, ROOM_MUTATION_LOCK_LEASE);
    }

    private void broadcast(TabletopGameRoom room, String eventType, String message) {
        String destination = "/sub/game/" + room.getGameCode().getPath() + "/room/" + room.getTabletopGameRoomId();
        TabletopGameRoomDto.StatePayload payload = state(room, eventType, message);
        runAfterCommit(() -> realtimeFanoutPublisher.convertAndSend(destination, payload));
    }

    private void broadcast(TabletopGameRoom room,
                           String eventType,
                           String message,
                           TabletopGameRoomDto.RoomSummary roomSummary,
                           Object preloadedState) {
        String destination = "/sub/game/" + room.getGameCode().getPath() + "/room/" + room.getTabletopGameRoomId();
        TabletopGameRoomDto.StatePayload payload = state(room, eventType, message, null, roomSummary, preloadedState);
        runAfterCommit(() -> realtimeFanoutPublisher.convertAndSend(destination, payload));
    }

    private void broadcastSixNimmtResolutionStep(TabletopGameRoom room,
                                                 SixNimmtRules.State visibleStep,
                                                 TabletopGameRoomDto.RoomSummary roomSummary) {
        String destination = "/sub/game/" + room.getGameCode().getPath() + "/room/" + room.getTabletopGameRoomId();
        TabletopGameRoomDto.StatePayload payload = TabletopGameRoomDto.StatePayload.builder()
                .eventType("six_nimmt_resolution_step")
                .eventId(newEventId())
                .serverSentAt(serverSentAt())
                .message(null)
                .room(roomSummary)
                .variants(TabletopGameVariant.findAllByGame(room.getGameCode()).stream()
                        .map(this::variantSummary)
                        .collect(Collectors.toList()))
                .gameState(visibleStep)
                .build();
        runAfterCommit(() -> realtimeFanoutPublisher.convertAndSend(destination, payload));
    }

    private void runAfterCommit(Runnable task) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            task.run();
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                task.run();
            }
        });
    }

    private TabletopGameRoomDto.StatePayload state(TabletopGameRoom room, String eventType, String message) {
        return state(room, eventType, message, null);
    }

    private TabletopGameRoomDto.StatePayload state(TabletopGameRoom room, String eventType, String message, Long viewerMemberId) {
        return TabletopGameRoomDto.StatePayload.builder()
                .eventType(eventType)
                .eventId(newEventId())
                .serverSentAt(serverSentAt())
                .message(message)
                .room(summary(room))
                .variants(TabletopGameVariant.findAllByGame(room.getGameCode()).stream()
                        .map(this::variantSummary)
                        .collect(Collectors.toList()))
                .gameState(gameState(room, viewerMemberId))
                .build();
    }

    private TabletopGameRoomDto.StatePayload state(TabletopGameRoom room,
                                                   String eventType,
                                                   String message,
                                                   Long viewerMemberId,
                                                   TabletopGameRoomDto.RoomSummary roomSummary,
                                                   Object preloadedState) {
        return TabletopGameRoomDto.StatePayload.builder()
                .eventType(eventType)
                .eventId(newEventId())
                .serverSentAt(serverSentAt())
                .message(message)
                .room(roomSummary)
                .variants(TabletopGameVariant.findAllByGame(room.getGameCode()).stream()
                        .map(this::variantSummary)
                        .collect(Collectors.toList()))
                .gameState(gameStateFromObject(room, preloadedState, viewerMemberId))
                .build();
    }

    private Object gameStateFromObject(TabletopGameRoom room, Object preloadedState, Long viewerMemberId) {
        if (preloadedState == null) {
            return null;
        }
        if (room.getGameCode() == TabletopGameCode.BLOKUS && preloadedState instanceof BlokusRules.State) {
            return preloadedState;
        }
        if (room.getGameCode() == TabletopGameCode.CATAN && preloadedState instanceof CatanRules.State) {
            return sanitizeCatanState(room, (CatanRules.State) preloadedState, viewerMemberId);
        }
        if (room.getGameCode() == TabletopGameCode.MAHE && preloadedState instanceof MaheRules.State) {
            return preloadedState;
        }
        if (room.getGameCode() == TabletopGameCode.DALMUTI && preloadedState instanceof DalmutiRules.State) {
            return sanitizeDalmutiState(room, (DalmutiRules.State) preloadedState, viewerMemberId);
        }
        if (room.getGameCode() == TabletopGameCode.CITADELS && preloadedState instanceof CitadelsRules.State) {
            return sanitizeCitadelsState(room, (CitadelsRules.State) preloadedState, viewerMemberId);
        }
        if (room.getGameCode() == TabletopGameCode.SIX_NIMMT && preloadedState instanceof SixNimmtRules.State) {
            return sanitizeSixNimmtState(room, (SixNimmtRules.State) preloadedState, viewerMemberId);
        }
        if (room.getGameCode() == TabletopGameCode.TELESTRATIONS && preloadedState instanceof TelestrationsRules.State) {
            return sanitizeTelestrationsState(room, (TelestrationsRules.State) preloadedState, viewerMemberId);
        }
        if (room.getGameCode() == TabletopGameCode.MAFIA && preloadedState instanceof MafiaRules.State) {
            return sanitizeMafiaState(room, (MafiaRules.State) preloadedState, viewerMemberId);
        }
        if (room.getGameCode() == TabletopGameCode.POKER && preloadedState instanceof PokerRules.State) {
            return sanitizePokerState(room, (PokerRules.State) preloadedState, viewerMemberId);
        }
        return gameState(room, viewerMemberId);
    }

    private String newEventId() {
        return UUID.randomUUID().toString();
    }

    private String serverSentAt() {
        return OffsetDateTime.now(KST).format(TIME_FORMATTER);
    }

    private Object gameState(TabletopGameRoom room, Long viewerMemberId) {
        if (room.getGameCode() == TabletopGameCode.BLOKUS && room.getGameStateJson() != null && !room.getGameStateJson().isBlank()) {
            return readBlokusState(room);
        }
        if (room.getGameCode() == TabletopGameCode.CATAN && room.getGameStateJson() != null && !room.getGameStateJson().isBlank()) {
            return sanitizeCatanState(room, readCatanState(room), viewerMemberId);
        }
        if (room.getGameCode() == TabletopGameCode.MAHE && room.getGameStateJson() != null && !room.getGameStateJson().isBlank()) {
            return readMaheState(room);
        }
        if (room.getGameCode() == TabletopGameCode.DALMUTI && room.getGameStateJson() != null && !room.getGameStateJson().isBlank()) {
            return sanitizeDalmutiState(room, readDalmutiState(room), viewerMemberId);
        }
        if (room.getGameCode() == TabletopGameCode.CITADELS && room.getGameStateJson() != null && !room.getGameStateJson().isBlank()) {
            return sanitizeCitadelsState(room, readCitadelsState(room), viewerMemberId);
        }
        if (room.getGameCode() == TabletopGameCode.SIX_NIMMT && room.getGameStateJson() != null && !room.getGameStateJson().isBlank()) {
            return sanitizeSixNimmtState(room, readSixNimmtState(room), viewerMemberId);
        }
        if (room.getGameCode() == TabletopGameCode.TELESTRATIONS && room.getGameStateJson() != null && !room.getGameStateJson().isBlank()) {
            return sanitizeTelestrationsState(room, readTelestrationsState(room), viewerMemberId);
        }
        if (room.getGameCode() == TabletopGameCode.MAFIA && room.getGameStateJson() != null && !room.getGameStateJson().isBlank()) {
            return sanitizeMafiaState(room, readMafiaState(room), viewerMemberId);
        }
        if (room.getGameCode() == TabletopGameCode.POKER && room.getGameStateJson() != null && !room.getGameStateJson().isBlank()) {
            return sanitizePokerState(room, readPokerState(room), viewerMemberId);
        }
        return null;
    }

    private CatanRules.State sanitizeCatanState(TabletopGameRoom room,
                                               CatanRules.State source,
                                               Long viewerMemberId) {
        Integer viewerSeatNo = viewerMemberId == null
                ? null
                : roomMemberRepository
                .findByRoomTabletopGameRoomIdAndMemberMemberId(room.getTabletopGameRoomId(), viewerMemberId)
                .map(TabletopGameRoomMember::getSeatNo)
                .orElse(null);
        CatanRules.State target = new CatanRules.State();
        target.game = source.game;
        target.variantCode = source.variantCode;
        target.variantName = source.variantName;
        target.playerCount = source.playerCount;
        target.botSeatNos = new ArrayList<>(source.botSeatNos == null ? List.of() : source.botSeatNos);
        target.botProfiles = TabletopBotProfile.copySnapshots(source.botProfiles, "CATAN", target.botSeatNos);
        target.phase = source.phase;
        target.activeSeatNo = source.activeSeatNo;
        target.turnNo = source.turnNo;
        target.pairedTurnRule = source.pairedTurnRule;
        target.seafarersRule = source.seafarersRule;
        target.citiesKnightsRule = source.citiesKnightsRule;
        target.tradersBarbariansRule = source.tradersBarbariansRule;
        target.fishermenRule = source.fishermenRule;
        target.riversRule = source.riversRule;
        target.caravansRule = source.caravansRule;
        target.barbarianAttackRule = source.barbarianAttackRule;
        target.explorersPiratesRule = source.explorersPiratesRule;
        target.friendlyRobberRule = source.friendlyRobberRule;
        target.seafarersScenarioCode = source.seafarersScenarioCode;
        target.postGoldChoicePhase = source.postGoldChoicePhase;
        target.postDiscardPhase = source.postDiscardPhase;
        target.postProgressDiscardPhase = source.postProgressDiscardPhase;
        target.pendingProgressDiscardOriginSeatNo = source.pendingProgressDiscardOriginSeatNo;
        target.catanianOneSeatNo = source.catanianOneSeatNo;
        target.catanianTwoSeatNo = source.catanianTwoSeatNo;
        target.winningPoints = source.winningPoints;
        target.winnerSeatNo = source.winnerSeatNo;
        target.robberHexId = source.robberHexId;
        target.pirateHexId = source.pirateHexId;
        target.pirateOwnerSeatNo = source.pirateOwnerSeatNo;
        target.mainIslandId = source.mainIslandId;
        target.foreignIslandCount = source.foreignIslandCount;
        target.fishHaulRolledTurnNo = source.fishHaulRolledTurnNo;
        target.fishHaulDie = source.fishHaulDie;
        target.fishHaulsInSupply = source.fishHaulsInSupply;
        target.clothVillageGeneralSupply = source.clothVillageGeneralSupply;
        target.barbarianPosition = source.barbarianPosition;
        target.barbarianTrackLength = source.barbarianTrackLength;
        target.barbarianAttacks = source.barbarianAttacks;
        target.merchantSeatNo = source.merchantSeatNo;
        target.merchantHexId = source.merchantHexId;
        target.merchantResourceType = source.merchantResourceType;
        target.merchantFleetSeatNo = source.merchantFleetSeatNo;
        target.merchantFleetCardType = source.merchantFleetCardType;
        target.merchantFleetTurnNo = source.merchantFleetTurnNo;
        target.pendingDeserterAttackerSeatNo = source.pendingDeserterAttackerSeatNo;
        target.pendingDeserterTargetSeatNo = source.pendingDeserterTargetSeatNo;
        target.pendingDeserterKnightLevel = source.pendingDeserterKnightLevel;
        target.pendingDeserterKnightActive = source.pendingDeserterKnightActive;
        target.pendingIntrigueAttackerSeatNo = source.pendingIntrigueAttackerSeatNo;
        target.pendingIntrigueTargetSeatNo = source.pendingIntrigueTargetSeatNo;
        target.pendingIntrigueSourceVertexId = source.pendingIntrigueSourceVertexId;
        target.pendingIntrigueKnightLevel = source.pendingIntrigueKnightLevel;
        target.pendingIntrigueKnightActive = source.pendingIntrigueKnightActive;
        target.pendingCommercialHarborSeatNo = source.pendingCommercialHarborSeatNo;
        target.pendingCommercialHarborResourceType = source.pendingCommercialHarborResourceType;
        target.pendingMasterMerchantAttackerSeatNo = source.pendingMasterMerchantAttackerSeatNo;
        target.pendingMasterMerchantTargetSeatNo = source.pendingMasterMerchantTargetSeatNo;
        target.pendingMasterMerchantCount = source.pendingMasterMerchantCount;
        target.pendingSpyAttackerSeatNo = source.pendingSpyAttackerSeatNo;
        target.pendingSpyTargetSeatNo = source.pendingSpyTargetSeatNo;
        target.pendingWeddingAttackerSeatNo = source.pendingWeddingAttackerSeatNo;
        target.pendingCommercialHarborSeatNos = source.pendingCommercialHarborSeatNos;
        target.pendingWeddingSeatNos = source.pendingWeddingSeatNos;
        target.pendingDomesticTrade = source.pendingDomesticTrade;
        target.lastRoll = source.lastRoll;
        target.redDie = source.redDie;
        target.eventDie = source.eventDie;
        target.setupStepIndex = source.setupStepIndex;
        target.currentLongestRoadSeatNo = source.currentLongestRoadSeatNo;
        target.currentLargestArmySeatNo = source.currentLargestArmySeatNo;
        target.currentStrongestPortsSeatNo = source.currentStrongestPortsSeatNo;
        target.currentRichestSettlerSeatNo = source.currentRichestSettlerSeatNo;
        target.oasisHexId = source.oasisHexId;
        target.camelSupply = source.camelSupply;
        target.pendingCamelPlacements = source.pendingCamelPlacements;
        target.camelPlacementTurnSeatNo = source.camelPlacementTurnSeatNo;
        target.camelBidStarterSeatNo = source.camelBidStarterSeatNo;
        target.camelBidCurrentSeatNo = source.camelBidCurrentSeatNo;
        target.camelPlacerSeatNo = source.camelPlacerSeatNo;
        target.barbarianAttackSupply = source.barbarianAttackSupply;
        target.setupOrder = source.setupOrder;
        target.pendingDiscardSeatNos = source.pendingDiscardSeatNos;
        target.pendingProgressDiscardSeatNos = source.pendingProgressDiscardSeatNos;
        target.pendingGoldChoices = source.pendingGoldChoices;
        target.pendingAqueductChoices = source.pendingAqueductChoices;
        target.councilDockEdgeIds = source.councilDockEdgeIds;
        target.camelStartEdgeIds = source.camelStartEdgeIds;
        target.dice = source.dice;
        target.fishermenTokenSupply = List.of();
        target.fishermenTokenDiscard = List.of();
        target.resourceLabels = source.resourceLabels;
        target.commodityLabels = source.commodityLabels;
        target.cityImprovementLabels = source.cityImprovementLabels;
        target.developmentCardLabels = source.developmentCardLabels;
        target.progressCardLabels = source.progressCardLabels;
        target.resourceBank = catanResourceBank(source);
        target.metropolisSeatNosByType = source.metropolisSeatNosByType;
        target.hexes = sanitizeCatanHexes(source);
        target.vertices = source.vertices;
        target.edges = source.edges;
        target.ports = source.ports;
        target.fishingGrounds = source.fishingGrounds;
        target.clothVillages = source.clothVillages;
        target.camelBids = source.camelBids;
        target.events = source.events.stream()
                .map(event -> sanitizeCatanEvent(event, viewerSeatNo))
                .collect(Collectors.toList());
        for (CatanRules.PlayerState player : source.players) {
            CatanRules.PlayerState nextPlayer = new CatanRules.PlayerState();
            nextPlayer.seatNo = player.seatNo;
            nextPlayer.color = player.color;
            nextPlayer.publicVictoryPoints = player.publicVictoryPoints;
            nextPlayer.developmentVictoryPoints = viewerSeatNo != null && viewerSeatNo == player.seatNo ? player.developmentVictoryPoints : 0;
            nextPlayer.victoryPoints = viewerSeatNo != null && viewerSeatNo == player.seatNo ? player.victoryPoints : player.publicVictoryPoints;
            nextPlayer.resourceCount = player.resources.values().stream().mapToInt(Integer::intValue).sum();
            nextPlayer.commodityCount = player.commodities.values().stream().mapToInt(Integer::intValue).sum();
            nextPlayer.developmentCardCount = player.developmentCards.size();
            nextPlayer.progressCardCount = player.progressCards.size();
            nextPlayer.setupSettlements = player.setupSettlements;
            nextPlayer.remainingRoads = player.remainingRoads;
            nextPlayer.remainingSettlements = player.remainingSettlements;
            nextPlayer.remainingCities = player.remainingCities;
            nextPlayer.remainingShips = player.remainingShips;
            nextPlayer.remainingHarborSettlements = player.remainingHarborSettlements;
            nextPlayer.remainingKnights = player.remainingKnights;
            nextPlayer.remainingBridges = player.remainingBridges;
            nextPlayer.remainingBarbarianKnights = player.remainingBarbarianKnights;
            nextPlayer.remainingSettlers = player.remainingSettlers;
            nextPlayer.remainingCrews = player.remainingCrews;
            nextPlayer.gold = player.gold;
            nextPlayer.missionVictoryPoints = player.missionVictoryPoints;
            nextPlayer.fishDelivered = player.fishDelivered;
            nextPlayer.spiceDelivered = player.spiceDelivered;
            nextPlayer.pirateLairsCaptured = player.pirateLairsCaptured;
            nextPlayer.fishMissionVictoryPoints = player.fishMissionVictoryPoints;
            nextPlayer.spiceMissionVictoryPoints = player.spiceMissionVictoryPoints;
            nextPlayer.pirateMissionVictoryPoints = player.pirateMissionVictoryPoints;
            nextPlayer.specialVictoryPoints = player.specialVictoryPoints;
            nextPlayer.forgottenTribeVictoryPoints = player.forgottenTribeVictoryPoints;
            nextPlayer.forgottenTribeGiftsClaimed = player.forgottenTribeGiftsClaimed;
            nextPlayer.clothBolts = player.clothBolts;
            nextPlayer.clothVictoryPoints = player.clothVictoryPoints;
            nextPlayer.clothVillagesConnected = player.clothVillagesConnected;
            nextPlayer.playedKnightCount = player.playedKnightCount;
            nextPlayer.longestRoadLength = player.longestRoadLength;
            nextPlayer.devCardPlayedTurnNo = player.devCardPlayedTurnNo;
            nextPlayer.shipMovedTurnNo = player.shipMovedTurnNo;
            nextPlayer.knightPromotedTurnNo = player.knightPromotedTurnNo;
            nextPlayer.fastGoldSalesTurnNo = player.fastGoldSalesTurnNo;
            nextPlayer.fastGoldSalesThisTurn = player.fastGoldSalesThisTurn;
            nextPlayer.riverGoldTradeTurnNo = player.riverGoldTradeTurnNo;
            nextPlayer.riverGoldTradesThisTurn = player.riverGoldTradesThisTurn;
            nextPlayer.cityWallCount = player.cityWallCount;
            nextPlayer.defenderPoints = player.defenderPoints;
            nextPlayer.harborPoints = player.harborPoints;
            nextPlayer.caravanVictoryPoints = player.caravanVictoryPoints;
            nextPlayer.capturedBarbarians = player.capturedBarbarians;
            nextPlayer.barbarianAttackVictoryPoints = player.barbarianAttackVictoryPoints;
            nextPlayer.fishermenFishTokenCount = player.fishermenTokens.size();
            nextPlayer.fishermenFishTotal = player.fishermenTokens.stream().mapToInt(Integer::intValue).sum();
            nextPlayer.hasLargestArmy = player.hasLargestArmy;
            nextPlayer.hasLongestRoad = player.hasLongestRoad;
            nextPlayer.hasStrongestPorts = player.hasStrongestPorts;
            nextPlayer.richestSettler = player.richestSettler;
            nextPlayer.poorSettler = player.poorSettler;
            nextPlayer.hasOldBoot = player.hasOldBoot;
            nextPlayer.bestFisher = player.bestFisher;
            nextPlayer.greatestSpiceMerchant = player.greatestSpiceMerchant;
            nextPlayer.greatestPirateScourge = player.greatestPirateScourge;
            nextPlayer.cityImprovements = player.cityImprovements;
            nextPlayer.metropolisTypes = player.metropolisTypes;
            nextPlayer.homeIslandIds = player.homeIslandIds;
            nextPlayer.settledForeignIslandIds = player.settledForeignIslandIds;
            nextPlayer.pendingForgottenTribePortTypes = player.pendingForgottenTribePortTypes;
            nextPlayer.connectedClothVillageIds = player.connectedClothVillageIds;
            if (viewerSeatNo != null && viewerSeatNo == player.seatNo) {
                nextPlayer.resources = player.resources;
                nextPlayer.commodities = player.commodities;
                nextPlayer.fishermenTokens = player.fishermenTokens;
                nextPlayer.developmentCards = player.developmentCards;
                nextPlayer.progressCards = player.progressCards;
            } else if (viewerSeatNo != null
                    && viewerSeatNo == source.pendingMasterMerchantAttackerSeatNo
                    && player.seatNo == source.pendingMasterMerchantTargetSeatNo
                    && "MASTER_MERCHANT_CHOOSE".equals(source.phase)) {
                nextPlayer.resources = player.resources;
                nextPlayer.commodities = player.commodities;
            } else if (viewerSeatNo != null
                    && viewerSeatNo == source.pendingSpyAttackerSeatNo
                    && player.seatNo == source.pendingSpyTargetSeatNo
                    && "SPY_CHOOSE".equals(source.phase)) {
                nextPlayer.progressCards = player.progressCards.stream()
                        .filter(card -> !isCatanProgressVictoryPoint(card))
                        .collect(Collectors.toList());
            }
            target.players.add(nextPlayer);
        }
        return target;
    }

    private Map<String, Integer> catanResourceBank(CatanRules.State source) {
        Map<String, Integer> bank = new LinkedHashMap<>();
        List<String> resources = List.of("BRICK", "LUMBER", "WOOL", "GRAIN", "ORE");
        for (String resource : resources) {
            int inHands = source.players.stream()
                    .mapToInt(player -> player.resources.getOrDefault(resource, 0))
                    .sum();
            bank.put(resource, Math.max(0, CatanRules.RESOURCE_CARD_SUPPLY - inHands));
        }
        return bank;
    }

    private List<CatanRules.Hex> sanitizeCatanHexes(CatanRules.State source) {
        return source.hexes.stream()
                .map(hex -> sanitizeCatanHex(source, hex))
                .collect(Collectors.toList());
    }

    private CatanRules.Hex sanitizeCatanHex(CatanRules.State source, CatanRules.Hex hex) {
        CatanRules.Hex nextHex = new CatanRules.Hex();
        nextHex.id = hex.id;
        nextHex.q = hex.q;
        nextHex.r = hex.r;
        nextHex.x = hex.x;
        nextHex.y = hex.y;
        nextHex.vertexIds = hex.vertexIds;
        nextHex.edgeIds = hex.edgeIds;
        nextHex.discovered = hex.discovered;
        if ((source.explorersPiratesRule || "FOG_ISLANDS".equals(source.seafarersScenarioCode)) && !hex.discovered) {
            nextHex.terrain = "UNEXPLORED";
            nextHex.islandId = 0;
            nextHex.foreignIsland = false;
            nextHex.forgottenTribeIsland = false;
            nextHex.riverTile = false;
            nextHex.oasis = false;
            nextHex.barbarianCoastal = false;
            nextHex.barbarianCount = 0;
            nextHex.barbarianConquered = false;
            return nextHex;
        }
        nextHex.terrain = hex.terrain;
        nextHex.numberToken = hex.numberToken;
        nextHex.islandId = hex.islandId;
        nextHex.foreignIsland = hex.foreignIsland;
        nextHex.forgottenTribeIsland = hex.forgottenTribeIsland;
        nextHex.riverTile = hex.riverTile;
        nextHex.oasis = hex.oasis;
        nextHex.barbarianCoastal = hex.barbarianCoastal;
        nextHex.barbarianCount = hex.barbarianCount;
        nextHex.barbarianConquered = hex.barbarianConquered;
        nextHex.missionType = hex.missionType;
        nextHex.cargoType = hex.cargoType;
        nextHex.spiceAdvantageType = hex.spiceAdvantageType;
        nextHex.pirateLairCaptured = hex.pirateLairCaptured;
        nextHex.crewSeatNos = hex.crewSeatNos;
        return nextHex;
    }

    private boolean isCatanProgressVictoryPoint(CatanRules.ProgressCard card) {
        return card != null && ("PRINTER".equals(card.type) || "CONSTITUTION".equals(card.type));
    }

    private CatanRules.Event sanitizeCatanEvent(CatanRules.Event source, Integer viewerSeatNo) {
        CatanRules.Event target = new CatanRules.Event();
        target.eventNo = source.eventNo;
        target.eventType = source.eventType;
        target.seatNo = source.seatNo;
        target.vertexId = source.vertexId;
        target.edgeId = source.edgeId;
        target.hexId = source.hexId;
        target.targetSeatNo = source.targetSeatNo;
        target.value = source.value;
        if (!isPrivateCatanEventResource(source, viewerSeatNo)) {
            target.resourceType = source.resourceType;
        }
        return target;
    }

    private boolean isPrivateCatanEventResource(CatanRules.Event event, Integer viewerSeatNo) {
        if (event == null
                || event.resourceType == null
                || !CATAN_PRIVATE_EVENT_RESOURCE_TYPES.contains(event.eventType)) {
            return false;
        }
        return viewerSeatNo == null
                || (viewerSeatNo != event.seatNo && !Objects.equals(viewerSeatNo, event.targetSeatNo));
    }

    private DalmutiRules.State sanitizeDalmutiState(TabletopGameRoom room,
                                                   DalmutiRules.State source,
                                                   Long viewerMemberId) {
        Integer viewerSeatNo = viewerMemberId == null
                ? null
                : roomMemberRepository
                .findByRoomTabletopGameRoomIdAndMemberMemberId(room.getTabletopGameRoomId(), viewerMemberId)
                .map(TabletopGameRoomMember::getSeatNo)
                .orElse(null);
        DalmutiRules.State target = new DalmutiRules.State();
        target.game = source.game;
        target.variantCode = source.variantCode;
        target.variantName = source.variantName;
        target.strippedDeckRule = source.strippedDeckRule;
        target.firstDealRevolutionRule = source.firstDealRevolutionRule;
        target.removedRanks = source.removedRanks;
        target.playerCount = source.playerCount;
        target.botSeatNos = new ArrayList<>(source.botSeatNos == null ? List.of() : source.botSeatNos);
        target.botProfiles = TabletopBotProfile.copySnapshots(source.botProfiles, "DALMUTI", target.botSeatNos);
        target.roundNo = source.roundNo;
        target.phase = source.phase;
        target.activeSeatNo = source.activeSeatNo;
        target.leadSeatNo = source.leadSeatNo;
        target.currentTrick = source.currentTrick;
        target.revolutionDeclared = source.revolutionDeclared;
        target.greaterRevolution = source.greaterRevolution;
        target.revolutionSeatNo = source.revolutionSeatNo;
        target.revolutionEligibleSeatNos = source.revolutionEligibleSeatNos;
        target.revolutionDeclinedSeatNos = source.revolutionDeclinedSeatNos;
        target.consecutivePassSeatNos = source.consecutivePassSeatNos;
        target.outSeatNos = source.outSeatNos;
        target.turnOrderSeatNos = source.turnOrderSeatNos;
        target.nextTurnOrderSeatNos = source.nextTurnOrderSeatNos;
        target.playPile = source.playPile;
        target.events = source.events.stream()
                .map(event -> sanitizeDalmutiEvent(event, viewerSeatNo))
                .collect(Collectors.toList());
        for (DalmutiRules.PlayerState player : source.players) {
            DalmutiRules.PlayerState nextPlayer = new DalmutiRules.PlayerState();
            nextPlayer.seatNo = player.seatNo;
            nextPlayer.role = player.role;
            nextPlayer.nextRole = player.nextRole;
            nextPlayer.outOrder = player.outOrder;
            nextPlayer.score = player.score;
            nextPlayer.roundScore = player.roundScore;
            nextPlayer.handCount = player.hand.size();
            if (viewerSeatNo != null && viewerSeatNo == player.seatNo) {
                nextPlayer.hand = player.hand;
            }
            target.players.add(nextPlayer);
        }
        for (DalmutiRules.TaxExchange exchange : source.taxExchanges) {
            DalmutiRules.TaxExchange nextExchange = new DalmutiRules.TaxExchange();
            nextExchange.dalmutiSeatNo = exchange.dalmutiSeatNo;
            nextExchange.peonSeatNo = exchange.peonSeatNo;
            nextExchange.count = exchange.count;
            nextExchange.completed = exchange.completed;
            if (viewerSeatNo != null && viewerSeatNo == exchange.dalmutiSeatNo) {
                nextExchange.dalmutiReturnCardIds = exchange.dalmutiReturnCardIds;
            }
            target.taxExchanges.add(nextExchange);
        }
        return target;
    }

    private CitadelsRules.State sanitizeCitadelsState(TabletopGameRoom room,
                                                      CitadelsRules.State source,
                                                      Long viewerMemberId) {
        Integer viewerSeatNo = viewerMemberId == null
                ? null
                : roomMemberRepository
                .findByRoomTabletopGameRoomIdAndMemberMemberId(room.getTabletopGameRoomId(), viewerMemberId)
                .map(TabletopGameRoomMember::getSeatNo)
                .orElse(null);
        return citadelsRules.sanitize(source, viewerSeatNo);
    }

    private SixNimmtRules.State sanitizeSixNimmtState(TabletopGameRoom room,
                                                      SixNimmtRules.State source,
                                                      Long viewerMemberId) {
        Integer viewerSeatNo = viewerMemberId == null
                ? null
                : roomMemberRepository
                .findByRoomTabletopGameRoomIdAndMemberMemberId(room.getTabletopGameRoomId(), viewerMemberId)
                .map(TabletopGameRoomMember::getSeatNo)
                .orElse(null);
        return sixNimmtRules.sanitize(source, viewerSeatNo);
    }

    private TelestrationsRules.State sanitizeTelestrationsState(TabletopGameRoom room,
                                                               TelestrationsRules.State source,
                                                               Long viewerMemberId) {
        Integer viewerSeatNo = viewerMemberId == null
                ? null
                : roomMemberRepository
                .findByRoomTabletopGameRoomIdAndMemberMemberId(room.getTabletopGameRoomId(), viewerMemberId)
                .map(TabletopGameRoomMember::getSeatNo)
                .orElse(null);
        return telestrationsRules.sanitize(source, viewerSeatNo);
    }

    private PokerRules.State sanitizePokerState(TabletopGameRoom room,
                                                PokerRules.State source,
                                                Long viewerMemberId) {
        Integer viewerSeatNo = viewerMemberId == null
                ? null
                : roomMemberRepository
                .findByRoomTabletopGameRoomIdAndMemberMemberId(room.getTabletopGameRoomId(), viewerMemberId)
                .map(TabletopGameRoomMember::getSeatNo)
                .orElse(null);
        return pokerRules.sanitize(source, viewerSeatNo);
    }

    private MafiaRules.State sanitizeMafiaState(TabletopGameRoom room,
                                                MafiaRules.State source,
                                                Long viewerMemberId) {
        Integer viewerSeatNo = viewerMemberId == null
                ? null
                : roomMemberRepository
                .findByRoomTabletopGameRoomIdAndMemberMemberId(room.getTabletopGameRoomId(), viewerMemberId)
                .map(TabletopGameRoomMember::getSeatNo)
                .orElse(null);
        return mafiaRules.sanitize(source, viewerSeatNo);
    }

    private DalmutiRules.Event sanitizeDalmutiEvent(DalmutiRules.Event source, Integer viewerSeatNo) {
        DalmutiRules.Event target = new DalmutiRules.Event();
        target.eventNo = source.eventNo;
        target.eventType = source.eventType;
        target.seatNo = source.seatNo;
        target.count = source.count;
        target.rank = source.rank;
        if (!"RETURN_TAX".equals(source.eventType) || (viewerSeatNo != null && viewerSeatNo == source.seatNo)) {
            target.cardIds = source.cardIds;
        }
        return target;
    }

    private BlokusRules.State readBlokusState(TabletopGameRoom room) {
        if (room.getGameStateJson() == null || room.getGameStateJson().isBlank()) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        try {
            return objectMapper.readValue(room.getGameStateJson(), BlokusRules.State.class);
        } catch (JsonProcessingException ex) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
    }

    private CatanRules.State readCatanState(TabletopGameRoom room) {
        if (room.getGameStateJson() == null || room.getGameStateJson().isBlank()) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        try {
            return objectMapper.readValue(room.getGameStateJson(), CatanRules.State.class);
        } catch (JsonProcessingException ex) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
    }

    private String writeCatanState(CatanRules.State catanState) {
        try {
            return objectMapper.writeValueAsString(catanState);
        } catch (JsonProcessingException ex) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
    }

    private String writeBlokusState(BlokusRules.State blokusState) {
        try {
            return objectMapper.writeValueAsString(blokusState);
        } catch (JsonProcessingException ex) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
    }

    private MaheRules.State readMaheState(TabletopGameRoom room) {
        if (room.getGameStateJson() == null || room.getGameStateJson().isBlank()) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        try {
            return objectMapper.readValue(room.getGameStateJson(), MaheRules.State.class);
        } catch (JsonProcessingException ex) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
    }

    private String writeMaheState(MaheRules.State maheState) {
        try {
            return objectMapper.writeValueAsString(maheState);
        } catch (JsonProcessingException ex) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
    }

    private DalmutiRules.State readDalmutiState(TabletopGameRoom room) {
        if (room.getGameStateJson() == null || room.getGameStateJson().isBlank()) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        try {
            return objectMapper.readValue(room.getGameStateJson(), DalmutiRules.State.class);
        } catch (JsonProcessingException ex) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
    }

    private DalmutiRules.State readDalmutiStateOrNull(TabletopGameRoom room) {
        if (room.getGameStateJson() == null || room.getGameStateJson().isBlank()) {
            return null;
        }
        try {
            return objectMapper.readValue(room.getGameStateJson(), DalmutiRules.State.class);
        } catch (JsonProcessingException ex) {
            return null;
        }
    }

    private String writeDalmutiState(DalmutiRules.State dalmutiState) {
        try {
            return objectMapper.writeValueAsString(dalmutiState);
        } catch (JsonProcessingException ex) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
    }

    private CitadelsRules.State readCitadelsState(TabletopGameRoom room) {
        if (room.getGameStateJson() == null || room.getGameStateJson().isBlank()) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        try {
            return objectMapper.readValue(room.getGameStateJson(), CitadelsRules.State.class);
        } catch (JsonProcessingException ex) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
    }

    private String writeCitadelsState(CitadelsRules.State citadelsState) {
        try {
            return objectMapper.writeValueAsString(citadelsState);
        } catch (JsonProcessingException ex) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
    }

    private SixNimmtRules.State readSixNimmtState(TabletopGameRoom room) {
        if (room.getGameStateJson() == null || room.getGameStateJson().isBlank()) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        try {
            return objectMapper.readValue(room.getGameStateJson(), SixNimmtRules.State.class);
        } catch (JsonProcessingException ex) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
    }

    private String writeSixNimmtState(SixNimmtRules.State sixNimmtState) {
        try {
            return objectMapper.writeValueAsString(sixNimmtState);
        } catch (JsonProcessingException ex) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
    }

    private TelestrationsRules.State readTelestrationsState(TabletopGameRoom room) {
        if (room.getGameStateJson() == null || room.getGameStateJson().isBlank()) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        try {
            return objectMapper.readValue(room.getGameStateJson(), TelestrationsRules.State.class);
        } catch (JsonProcessingException ex) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
    }

    private String writeTelestrationsState(TelestrationsRules.State telestrationsState) {
        try {
            return objectMapper.writeValueAsString(telestrationsState);
        } catch (JsonProcessingException ex) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
    }

    private MafiaRules.State readMafiaState(TabletopGameRoom room) {
        if (room.getGameStateJson() == null || room.getGameStateJson().isBlank()) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        try {
            return objectMapper.readValue(room.getGameStateJson(), MafiaRules.State.class);
        } catch (JsonProcessingException ex) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
    }

    private String writeMafiaState(MafiaRules.State mafiaState) {
        try {
            return objectMapper.writeValueAsString(mafiaState);
        } catch (JsonProcessingException ex) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
    }

    private PokerRules.State readPokerState(TabletopGameRoom room) {
        if (room.getGameStateJson() == null || room.getGameStateJson().isBlank()) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        try {
            return objectMapper.readValue(room.getGameStateJson(), PokerRules.State.class);
        } catch (JsonProcessingException ex) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
    }

    private String writePokerState(PokerRules.State pokerState) {
        try {
            return objectMapper.writeValueAsString(pokerState);
        } catch (JsonProcessingException ex) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
    }

    private List<TabletopGameRoomDto.RoomSummary> summaries(List<TabletopGameRoom> rooms) {
        if (rooms == null || rooms.isEmpty()) {
            return List.of();
        }
        List<Long> roomIds = rooms.stream()
                .map(TabletopGameRoom::getTabletopGameRoomId)
                .filter(Objects::nonNull)
                .distinct()
                .collect(Collectors.toList());
        // 방 목록의 참여자·레벨을 단일 배치 쿼리로 읽어 N+1을 제거한다.
        List<TabletopGameRoomMember> batchMembers = roomIds.isEmpty()
                ? List.of()
                : roomMemberRepository.findWithMemberAndLevelByRoomIds(roomIds);
        if (batchMembers == null || batchMembers.isEmpty()) {
            return rooms.stream().map(this::summary).collect(Collectors.toList());
        }
        Map<Long, List<TabletopGameRoomMember>> membersByRoomId = batchMembers.stream()
                .filter(member -> member.getRoom() != null && member.getRoom().getTabletopGameRoomId() != null)
                .collect(Collectors.groupingBy(member -> member.getRoom().getTabletopGameRoomId()));
        return rooms.stream()
                .map(room -> summary(room, membersByRoomId.getOrDefault(room.getTabletopGameRoomId(), List.of())))
                .collect(Collectors.toList());
    }

    private TabletopGameRoomDto.RoomSummary summary(TabletopGameRoom room) {
        return summary(room, roomMemberRepository.findByRoomTabletopGameRoomIdOrderBySeatNoAsc(room.getTabletopGameRoomId()));
    }

    private TabletopGameRoomDto.RoomSummary summary(TabletopGameRoom room, List<TabletopGameRoomMember> members) {
        List<TabletopGameRoomDto.PlayerSummary> players = (members == null ? List.<TabletopGameRoomMember>of() : members)
                .stream()
                .map(this::playerSummary)
                .collect(Collectors.toList());
        return TabletopGameRoomDto.RoomSummary.builder()
                .roomId(room.getTabletopGameRoomId())
                .gameCode(room.getGameCode().getPath())
                .gameName(room.getGameCode().getDisplayName())
                .variantCode(room.getVariantCode().getCode())
                .variantName(room.getVariantCode().getDisplayName())
                .variantSummary(room.getVariantCode().getSummary())
                .variantFeatureTags(room.getVariantCode().getFeatureTags())
                .roomCode(room.getRoomCode())
                .title(room.getTitle())
                .roomStatus(room.getRoomStatus().name())
                .hostMemberId(room.getHostMemberId())
                .chatRoomId(room.getChatRoomId())
                .minPlayers(room.getMinPlayers())
                .maxPlayers(room.getMaxPlayers())
                .turnTimeSeconds(room.getTurnTimeSeconds())
                .players(players)
                .build();
    }

    private TabletopGameRoomDto.PlayerSummary playerSummary(TabletopGameRoomMember roomMember) {
        Member member = roomMember.getMember();
        LevelDto level = levelSnapshot(member);
        return TabletopGameRoomDto.PlayerSummary.builder()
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

    private LevelDto levelSnapshot(Member member) {
        Level level = member == null ? null : member.getLevel();
        return level == null ? null : levelService.toLevelDto(level);
    }

    private TabletopGameRoomDto.VariantSummary variantSummary(TabletopGameVariant variant) {
        return TabletopGameRoomDto.VariantSummary.builder()
                .code(variant.getCode())
                .displayName(variant.getDisplayName())
                .expansion(variant.isExpansion())
                .minPlayers(variant.getMinPlayers())
                .maxPlayers(variant.getMaxPlayers())
                .summary(variant.getSummary())
                .featureTags(variant.getFeatureTags())
                .build();
    }
}

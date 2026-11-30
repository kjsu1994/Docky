package community.game.video.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import community.chat.repository.ChatRoomMemberRepository;
import community.chat.service.ChatService;
import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;
import community.game.chat.service.GameRoomChatService;
import community.game.video.dto.VideoGameRoomDto;
import community.game.video.entity.VideoGameCode;
import community.game.video.entity.VideoGameRoom;
import community.game.video.entity.VideoGameRoomMember;
import community.game.video.repository.VideoGameRoomMemberRepository;
import community.game.video.repository.VideoGameRoomRepository;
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

import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class VideoGameRoomService {
    private static final int DEFAULT_TURN_SECONDS = 30;
    private static final int WAITING_ROOM_LIST_LIMIT = 50;
    private static final int MY_ACTIVE_ROOM_LIST_LIMIT = 20;
    private static final int INACTIVE_ROOM_CLEANUP_BATCH_SIZE = 100;
    private static final ZoneId KST = ZoneId.of("Asia/Seoul");
    private static final DateTimeFormatter TIME_FORMATTER = DateTimeFormatter.ISO_OFFSET_DATE_TIME;

    private final VideoGameRoomRepository roomRepository;
    private final VideoGameRoomMemberRepository roomMemberRepository;
    private final MemberService memberService;
    private final ChatRoomMemberRepository chatRoomMemberRepository;
    private final ChatService chatService;
    private final GameRoomChatService gameRoomChatService;
    private final RealtimeFanoutPublisher realtimeFanoutPublisher;
    private final LevelService levelService;
    private final ObjectMapper objectMapper;

    @Transactional(readOnly = true)
    public List<VideoGameRoomDto.GameSummary> listGames() {
        return List.of(VideoGameCode.values()).stream()
                .map(this::gameSummary)
                .collect(Collectors.toList());
    }

    @Transactional
    public VideoGameRoomDto.RoomSummary createRoom(String gamePath, VideoGameRoomDto.CreateRequest request) {
        VideoGameCode gameCode = VideoGameCode.fromPath(gamePath);
        Member me = memberService.loginMemberFindByToken();
        String title = sanitizeTitle(request == null ? null : request.getTitle(), me, gameCode);
        int maxPlayers = sanitizeMaxPlayers(gameCode, request == null ? null : request.getMaxPlayers());
        int turnSeconds = sanitizeTurnSeconds(request == null ? null : request.getTurnTimeSeconds());

        VideoGameRoom room = roomRepository.save(VideoGameRoom.builder()
                .gameCode(gameCode)
                .roomCode(newRoomCode())
                .title(title)
                .hostMemberId(me.getMemberId())
                .chatRoomId(0L)
                .minPlayers(gameCode.getMinPlayers())
                .maxPlayers(maxPlayers)
                .turnTimeSeconds(turnSeconds)
                .roomStatus(VideoGameRoom.RoomStatus.WAITING)
                .build());
        roomMemberRepository.save(VideoGameRoomMember.builder().room(room).member(me).seatNo(1).ready(false).build());
        return summary(room);
    }

    @Transactional
    public List<VideoGameRoomDto.RoomSummary> listWaitingRooms(String gamePath) {
        VideoGameCode gameCode = VideoGameCode.fromPath(gamePath);
        List<VideoGameRoom> rooms = roomRepository
                .findByGameCodeAndRoomStatusOrderByCreatedAtDescVideoGameRoomIdDesc(
                        gameCode,
                        VideoGameRoom.RoomStatus.WAITING,
                        PageRequest.of(0, WAITING_ROOM_LIST_LIMIT)
                );
        return summaries(filterAndExpireInactive(rooms));
    }

    @Transactional
    public List<VideoGameRoomDto.RoomSummary> listMyActiveRooms(String gamePath) {
        VideoGameCode gameCode = VideoGameCode.fromPath(gamePath);
        Member me = memberService.loginMemberFindByToken();
        List<VideoGameRoom.RoomStatus> statuses = List.of(
                VideoGameRoom.RoomStatus.WAITING,
                VideoGameRoom.RoomStatus.PLAYING,
                VideoGameRoom.RoomStatus.FINISHED
        );
        List<VideoGameRoom> rooms = roomMemberRepository
                .findByMemberMemberIdAndRoomGameCodeAndRoomRoomStatusInOrderByModifiedAtDescVideoGameRoomMemberIdDesc(
                        me.getMemberId(),
                        gameCode,
                        statuses,
                        PageRequest.of(0, MY_ACTIVE_ROOM_LIST_LIMIT)
                )
                .stream()
                .map(VideoGameRoomMember::getRoom)
                .distinct()
                .collect(Collectors.toList());
        return summaries(filterAndExpireInactive(rooms));
    }

    @Transactional
    public List<VideoGameRoom> findActiveRoomsForMember(Long memberId) {
        List<VideoGameRoom.RoomStatus> statuses = List.of(
                VideoGameRoom.RoomStatus.WAITING,
                VideoGameRoom.RoomStatus.PLAYING,
                VideoGameRoom.RoomStatus.FINISHED
        );
        List<VideoGameRoom> rooms = roomMemberRepository
                .findByMemberMemberIdAndRoomRoomStatusInOrderByModifiedAtDescVideoGameRoomMemberIdDesc(
                        memberId,
                        statuses,
                        PageRequest.of(0, MY_ACTIVE_ROOM_LIST_LIMIT * 3)
                )
                .stream()
                .map(VideoGameRoomMember::getRoom)
                .distinct()
                .collect(Collectors.toList());
        return filterAndExpireInactive(rooms);
    }

    @Transactional
    public VideoGameRoomDto.RoomSummary joinRoom(String gamePath, Long roomId) {
        VideoGameCode gameCode = VideoGameCode.fromPath(gamePath);
        Member me = memberService.loginMemberFindByToken();
        VideoGameRoom room = findRoom(gameCode, roomId);
        verifyWaiting(room);
        List<VideoGameRoomMember> members = roomMemberRepository.findByRoomVideoGameRoomIdOrderBySeatNoAsc(roomId);
        // 이미 조회한 멤버 목록으로 참여 여부를 판별해 중복 EXISTS 쿼리 2회를 제거한다.
        boolean alreadyJoined = members.stream()
                .anyMatch(member -> member.getMember() != null && Objects.equals(member.getMember().getMemberId(), me.getMemberId()));
        if (members.size() >= room.getMaxPlayers() && !alreadyJoined) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        if (!alreadyJoined) {
            int nextSeat = nextAvailableSeatNo(members, room.getMaxPlayers());
            roomMemberRepository.save(VideoGameRoomMember.builder().room(room).member(me).seatNo(nextSeat).ready(false).build());
        }
        room.touchActivity();
        roomRepository.save(room);
        broadcast(room, "room_updated", "Player joined.");
        return summary(room);
    }

    @Transactional
    public VideoGameRoomDto.RoomSummary joinRoomByCode(String gamePath, VideoGameRoomDto.JoinByCodeRequest request) {
        VideoGameCode gameCode = VideoGameCode.fromPath(gamePath);
        String roomCode = Optional.ofNullable(request)
                .map(VideoGameRoomDto.JoinByCodeRequest::getRoomCode)
                .map(String::trim)
                .map(String::toUpperCase)
                .filter(code -> !code.isBlank())
                .orElseThrow(() -> new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE));
        VideoGameRoom room = roomRepository.findByGameCodeAndRoomCode(gameCode, roomCode)
                .orElseThrow(() -> new BusinessLogicException(ExceptionCode.BOARD_NOT_FOUND));
        return joinRoom(gamePath, room.getVideoGameRoomId());
    }

    @Transactional
    public VideoGameRoomDto.RoomSummary leaveRoom(String gamePath, Long roomId) {
        VideoGameCode gameCode = VideoGameCode.fromPath(gamePath);
        Member me = memberService.loginMemberFindByToken();
        VideoGameRoom room = findRoom(gameCode, roomId);
        verifyWaitingOrFinished(room);
        VideoGameRoomMember target = roomMemberRepository
                .findByRoomVideoGameRoomIdAndMemberMemberId(roomId, me.getMemberId())
                .orElseThrow(() -> new BusinessLogicException(ExceptionCode.ACCESS_DENIED));
        roomMemberRepository.delete(target);
        deleteLegacyChatMember(room.getChatRoomId(), me.getMemberId());

        List<VideoGameRoomMember> remains = roomMemberRepository.findByRoomVideoGameRoomIdOrderBySeatNoAsc(roomId);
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
        broadcast(room, "room_updated", "Player left.");
        return summary(room);
    }

    @Transactional
    public VideoGameRoomDto.RoomSummary updateSettings(String gamePath, Long roomId, VideoGameRoomDto.UpdateSettingsRequest request) {
        VideoGameCode gameCode = VideoGameCode.fromPath(gamePath);
        Member me = memberService.loginMemberFindByToken();
        VideoGameRoom room = findRoom(gameCode, roomId);
        verifyWaiting(room);
        verifyHost(room, me.getMemberId());
        int maxPlayers = sanitizeMaxPlayers(gameCode, request == null ? null : request.getMaxPlayers());
        int turnSeconds = sanitizeTurnSeconds(request == null ? null : request.getTurnTimeSeconds());
        int currentPlayers = roomMemberRepository.findByRoomVideoGameRoomIdOrderBySeatNoAsc(roomId).size();
        if (currentPlayers > maxPlayers) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        room.updateSettings(maxPlayers, turnSeconds);
        roomRepository.save(room);
        broadcast(room, "room_updated", "Room settings updated.");
        return summary(room);
    }

    @Transactional
    public void toggleReady(String gamePath, Long roomId) {
        VideoGameCode gameCode = VideoGameCode.fromPath(gamePath);
        Member me = memberService.loginMemberFindByToken();
        VideoGameRoom room = findRoom(gameCode, roomId);
        verifyWaiting(room);
        VideoGameRoomMember roomMember = requireRoomMember(roomId, me.getMemberId());
        roomMember.setReady(!roomMember.isReady());
        roomMemberRepository.save(roomMember);
        room.touchActivity();
        roomRepository.save(room);
        broadcast(room, "room_updated", "Ready state changed.");
    }

    @Transactional
    public void startGame(String gamePath, Long roomId) {
        VideoGameCode gameCode = VideoGameCode.fromPath(gamePath);
        Member me = memberService.loginMemberFindByToken();
        VideoGameRoom room = findRoom(gameCode, roomId);
        verifyWaiting(room);
        verifyHost(room, me.getMemberId());
        List<VideoGameRoomMember> members = roomMemberRepository.findByRoomVideoGameRoomIdOrderBySeatNoAsc(roomId);
        if (members.size() < room.getMinPlayers() || members.size() > room.getMaxPlayers()) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        boolean everyGuestReady = members.stream()
                .filter(member -> !Objects.equals(member.getMember().getMemberId(), room.getHostMemberId()))
                .allMatch(VideoGameRoomMember::isReady);
        if (!everyGuestReady) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        room.markStarted(writeGameState(room, members));
        roomRepository.save(room);
        broadcast(room, "game_started", "Game started.");
    }

    @Transactional
    public VideoGameRoomDto.RoomSummary forceFinish(String gamePath, Long roomId) {
        VideoGameCode gameCode = VideoGameCode.fromPath(gamePath);
        Member me = memberService.loginMemberFindByToken();
        VideoGameRoom room = findRoom(gameCode, roomId);
        verifyHost(room, me.getMemberId());
        if (room.getRoomStatus() != VideoGameRoom.RoomStatus.PLAYING) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        awardVideoGameCompletion(room);
        resetReadyStates(roomId);
        room.reopenWaiting();
        roomRepository.save(room);
        broadcast(room, "game_forced_finished", "Game returned to the lobby.");
        return summary(room);
    }

    @Transactional
    public VideoGameRoomDto.StatePayload getState(String gamePath, Long roomId) {
        VideoGameCode gameCode = VideoGameCode.fromPath(gamePath);
        Member me = memberService.loginMemberFindByToken();
        VideoGameRoom room = findRoom(gameCode, roomId);
        if (isInactiveExpired(room, inactivityCutoff())) {
            destroyExpiredRooms(List.of(room));
            throw new BusinessLogicException(ExceptionCode.BOARD_NOT_FOUND);
        }
        requireRoomMember(roomId, me.getMemberId());
        return state(room, "snapshot", null);
    }

    @Transactional
    public int cleanupInactiveRooms() {
        return cleanupInactiveRooms(inactivityCutoff());
    }

    @Transactional
    int cleanupInactiveRooms(LocalDateTime cutoff) {
        List<VideoGameRoom.RoomStatus> statuses = List.of(
                VideoGameRoom.RoomStatus.WAITING,
                VideoGameRoom.RoomStatus.PLAYING,
                VideoGameRoom.RoomStatus.FINISHED,
                VideoGameRoom.RoomStatus.CANCELLED
        );
        int totalDeleted = 0;
        for (int batch = 0; batch < 20; batch++) {
            List<VideoGameRoom> rooms = roomRepository.findInactiveRooms(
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

    private boolean isInactiveExpired(VideoGameRoom room, LocalDateTime cutoff) {
        if (room == null) {
            return false;
        }
        LocalDateTime reference = room.getLastActivityAt() != null ? room.getLastActivityAt() : room.getModifiedAt();
        return reference != null && reference.isBefore(cutoff);
    }

    private List<VideoGameRoom> filterAndExpireInactive(List<VideoGameRoom> rooms) {
        if (rooms == null || rooms.isEmpty()) {
            return List.of();
        }
        LocalDateTime cutoff = inactivityCutoff();
        List<VideoGameRoom> expired = new ArrayList<>();
        List<VideoGameRoom> active = new ArrayList<>();
        for (VideoGameRoom room : rooms) {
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

    private void destroyExpiredRooms(List<VideoGameRoom> rooms) {
        if (rooms == null || rooms.isEmpty()) {
            return;
        }
        rooms.forEach(room -> {
            roomMemberRepository.deleteByRoomVideoGameRoomId(room.getVideoGameRoomId());
            deleteLegacyChatMembers(room.getChatRoomId());
            gameRoomChatService.clearRoom(room.getGameCode().getPath(), room.getVideoGameRoomId());
        });
        roomMemberRepository.flush();
        roomRepository.deleteAll(rooms);
        roomRepository.flush();
    }

    private String sanitizeTitle(String requestedTitle, Member member, VideoGameCode gameCode) {
        if (requestedTitle == null || requestedTitle.isBlank()) {
            return member.getName() + "'s " + gameCode.getDisplayName() + " room";
        }
        String trimmed = requestedTitle.trim();
        if (trimmed.length() > 120) {
            return trimmed.substring(0, 120);
        }
        return trimmed;
    }

    private int sanitizeMaxPlayers(VideoGameCode gameCode, Integer requestedMaxPlayers) {
        int safe = requestedMaxPlayers == null ? gameCode.getMaxPlayers() : requestedMaxPlayers;
        if (safe < gameCode.getMinPlayers() || safe > gameCode.getMaxPlayers()) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        return safe;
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

    private VideoGameRoom findRoom(VideoGameCode gameCode, Long roomId) {
        VideoGameRoom room = roomRepository.findById(roomId)
                .orElseThrow(() -> new BusinessLogicException(ExceptionCode.BOARD_NOT_FOUND));
        if (room.getGameCode() != gameCode) {
            throw new BusinessLogicException(ExceptionCode.BOARD_NOT_FOUND);
        }
        return room;
    }

    private void verifyHost(VideoGameRoom room, Long memberId) {
        if (!Objects.equals(room.getHostMemberId(), memberId)) {
            throw new BusinessLogicException(ExceptionCode.ACCESS_DENIED);
        }
    }

    private void verifyWaiting(VideoGameRoom room) {
        if (room.getRoomStatus() != VideoGameRoom.RoomStatus.WAITING) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
    }

    private void verifyWaitingOrFinished(VideoGameRoom room) {
        if (room.getRoomStatus() != VideoGameRoom.RoomStatus.WAITING
                && room.getRoomStatus() != VideoGameRoom.RoomStatus.FINISHED) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
    }

    VideoGameRoomMember requireRoomMember(Long roomId, Long memberId) {
        return roomMemberRepository
                .findByRoomVideoGameRoomIdAndMemberMemberId(roomId, memberId)
                .orElseThrow(() -> new BusinessLogicException(ExceptionCode.ACCESS_DENIED));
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

    private void resetReadyStates(Long roomId) {
        List<VideoGameRoomMember> members = roomMemberRepository.findByRoomVideoGameRoomIdOrderBySeatNoAsc(roomId);
        members.forEach(member -> member.setReady(false));
        roomMemberRepository.saveAll(members);
    }

    private void awardVideoGameCompletion(VideoGameRoom room) {
        String gameKey = "VIDEO:" + room.getGameCode().getPath() + ":" + room.getVideoGameRoomId();
        roomMemberRepository.findByRoomVideoGameRoomIdOrderBySeatNoAsc(room.getVideoGameRoomId())
                .forEach(roomMember -> {
                    Member member = memberService.findVerifiedMemberForUpdate(roomMember.getMember().getMemberId());
                    levelService.grantGameCompleteExp(member, gameKey);
                });
    }

    int nextAvailableSeatNo(List<VideoGameRoomMember> members, int maxPlayers) {
        for (int seatNo = 1; seatNo <= maxPlayers; seatNo++) {
            int candidate = seatNo;
            boolean occupied = members.stream().anyMatch(member -> member.getSeatNo() == candidate);
            if (!occupied) {
                return seatNo;
            }
        }
        throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
    }

    void normalizeSeatNos(List<VideoGameRoomMember> members) {
        for (int index = 0; index < members.size(); index++) {
            int expectedSeatNo = index + 1;
            VideoGameRoomMember member = members.get(index);
            if (member.getSeatNo() != expectedSeatNo) {
                member.changeSeatNo(expectedSeatNo);
            }
        }
        roomMemberRepository.saveAll(members);
    }

    private String writeGameState(VideoGameRoom room, List<VideoGameRoomMember> members) {
        Map<String, Object> state = new LinkedHashMap<>();
        state.put("source", "good_etc");
        state.put("gameCode", room.getGameCode().getPath());
        state.put("roomId", room.getVideoGameRoomId());
        state.put("roomCode", room.getRoomCode());
        state.put("mode", room.getGameCode().isSoloOnly() ? "local" : "room");
        state.put("transport", "stomp");
        state.put("storagePolicy", storagePolicy(room.getGameCode()));
        state.put("playerCount", members.size());
        state.put("startedAt", LocalDateTime.now().toString());
        try {
            return objectMapper.writeValueAsString(state);
        } catch (JsonProcessingException ex) {
            throw new BusinessLogicException(ExceptionCode.INTERNAL_SERVER_ERROR);
        }
    }

    private Object readGameState(VideoGameRoom room) {
        if (room.getGameStateJson() == null || room.getGameStateJson().isBlank()) {
            return null;
        }
        try {
            return objectMapper.readValue(room.getGameStateJson(), Map.class);
        } catch (JsonProcessingException ex) {
            throw new BusinessLogicException(ExceptionCode.INTERNAL_SERVER_ERROR);
        }
    }

    private void broadcast(VideoGameRoom room, String eventType, String message) {
        realtimeFanoutPublisher.convertAndSend(
                "/sub/game/video/" + room.getGameCode().getPath() + "/room/" + room.getVideoGameRoomId(),
                state(room, eventType, message)
        );
    }

    private VideoGameRoomDto.StatePayload state(VideoGameRoom room, String eventType, String message) {
        return VideoGameRoomDto.StatePayload.builder()
                .eventType(eventType)
                .eventId(newEventId())
                .serverSentAt(serverSentAt())
                .message(message)
                .room(summary(room))
                .game(gameSummary(room.getGameCode()))
                .gameState(readGameState(room))
                .build();
    }

    private String newEventId() {
        return community.game.support.GameRoomCommonSupport.newEventId();
    }

    private String serverSentAt() {
        return community.game.support.GameRoomCommonSupport.serverSentAt();
    }

    private VideoGameRoomDto.GameSummary gameSummary(VideoGameCode gameCode) {
        return VideoGameRoomDto.GameSummary.builder()
                .code(gameCode.getPath())
                .displayName(gameCode.getDisplayName())
                .minPlayers(gameCode.getMinPlayers())
                .maxPlayers(gameCode.getMaxPlayers())
                .summary(gameCode.getSummary())
                .soloOnly(gameCode.isSoloOnly())
                .storagePolicy(storagePolicy(gameCode))
                .build();
    }

    private String storagePolicy(VideoGameCode gameCode) {
        return gameCode.isSoloOnly()
                ? "localStorage primary, DB room metadata"
                : "DB room metadata, STOMP realtime state, Redis-ready transient state";
    }

    private List<VideoGameRoomDto.RoomSummary> summaries(List<VideoGameRoom> rooms) {
        if (rooms == null || rooms.isEmpty()) {
            return List.of();
        }
        List<Long> roomIds = rooms.stream()
                .map(VideoGameRoom::getVideoGameRoomId)
                .filter(Objects::nonNull)
                .distinct()
                .collect(Collectors.toList());
        // 방 목록의 참여자·레벨을 단일 배치 쿼리로 읽어 N+1을 제거한다.
        List<VideoGameRoomMember> batchMembers = roomIds.isEmpty()
                ? List.of()
                : roomMemberRepository.findWithMemberAndLevelByRoomIds(roomIds);
        if (batchMembers == null || batchMembers.isEmpty()) {
            return rooms.stream().map(this::summary).collect(Collectors.toList());
        }
        Map<Long, List<VideoGameRoomMember>> membersByRoomId = batchMembers.stream()
                .filter(member -> member.getRoom() != null && member.getRoom().getVideoGameRoomId() != null)
                .collect(Collectors.groupingBy(member -> member.getRoom().getVideoGameRoomId()));
        return rooms.stream()
                .map(room -> summary(room, membersByRoomId.getOrDefault(room.getVideoGameRoomId(), List.of())))
                .collect(Collectors.toList());
    }

    private VideoGameRoomDto.RoomSummary summary(VideoGameRoom room) {
        return summary(room, roomMemberRepository.findByRoomVideoGameRoomIdOrderBySeatNoAsc(room.getVideoGameRoomId()));
    }

    private VideoGameRoomDto.RoomSummary summary(VideoGameRoom room, List<VideoGameRoomMember> members) {
        List<VideoGameRoomDto.PlayerSummary> players = (members == null ? List.<VideoGameRoomMember>of() : members)
                .stream()
                .map(this::playerSummary)
                .collect(Collectors.toList());

        return VideoGameRoomDto.RoomSummary.builder()
                .roomId(room.getVideoGameRoomId())
                .gameCode(room.getGameCode().getPath())
                .gameName(room.getGameCode().getDisplayName())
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

    private VideoGameRoomDto.PlayerSummary playerSummary(VideoGameRoomMember roomMember) {
        Member member = roomMember.getMember();
        String profileUrl = ProfileUrlNormalizer.normalize(member.getProfileUrl());
        LevelDto level = levelSnapshot(member);
        return VideoGameRoomDto.PlayerSummary.builder()
                .memberId(member.getMemberId())
                .nickname(member.getName())
                .profileUrl(profileUrl)
                .level(level == null ? null : level.getLevel())
                .rewardTier(level == null ? null : level.getRewardTier())
                .frameCode(level == null ? null : level.getFrameCode())
                .seatNo(roomMember.getSeatNo())
                .ready(roomMember.isReady())
                .build();
    }

    private LevelDto levelSnapshot(Member member) {
        return community.game.support.GameRoomCommonSupport.levelSnapshot(member, levelService);
    }
}

package community.game.video.service;

import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;
import community.game.video.dto.VideoGameSignalDto;
import community.game.video.entity.VideoGameCode;
import community.game.video.entity.VideoGameRoom;
import community.game.video.entity.VideoGameRoomMember;
import community.game.video.repository.VideoGameRoomMemberRepository;
import community.game.video.repository.VideoGameRoomRepository;
import community.member.entity.Member;
import community.member.service.MemberService;
import lombok.RequiredArgsConstructor;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

@Service
@RequiredArgsConstructor
public class VideoGameSignalService {
    private static final int SIGNAL_TYPE_MAX_LENGTH = 40;
    private static final int SIGNAL_PAYLOAD_MAX_KEYS = 80;

    private final VideoGameRoomRepository roomRepository;
    private final VideoGameRoomMemberRepository roomMemberRepository;
    private final MemberService memberService;
    private final SimpMessagingTemplate messagingTemplate;

    @Transactional(readOnly = true)
    public void relay(String gamePath, Long roomId, VideoGameSignalDto.Request request) {
        VideoGameCode gameCode = VideoGameCode.fromPath(gamePath);
        Member me = memberService.loginMemberFindByToken();
        VideoGameRoom room = roomRepository.findById(roomId)
                .orElseThrow(() -> new BusinessLogicException(ExceptionCode.BOARD_NOT_FOUND));
        if (room.getGameCode() != gameCode) {
            throw new BusinessLogicException(ExceptionCode.BOARD_NOT_FOUND);
        }
        if (room.getRoomStatus() != VideoGameRoom.RoomStatus.PLAYING) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        VideoGameRoomMember roomMember = roomMemberRepository
                .findByRoomVideoGameRoomIdAndMemberMemberId(roomId, me.getMemberId())
                .orElseThrow(() -> new BusinessLogicException(ExceptionCode.ACCESS_DENIED));

        VideoGameSignalDto.Payload payload = VideoGameSignalDto.Payload.builder()
                .signalType(normalizeSignalType(request == null ? null : request.getSignalType()))
                .clientSeq(request == null ? null : request.getClientSeq())
                .gameCode(gameCode.getPath())
                .roomId(room.getVideoGameRoomId())
                .roomCode(room.getRoomCode())
                .senderMemberId(me.getMemberId())
                .senderSeatNo(roomMember.getSeatNo())
                .senderNickname(me.getName())
                .host(Objects.equals(room.getHostMemberId(), me.getMemberId()))
                .payload(sanitizePayload(request == null ? null : request.getPayload()))
                .sentAt(LocalDateTime.now())
                .build();

        messagingTemplate.convertAndSend(signalDestination(gameCode, roomId), payload);
    }

    private String signalDestination(VideoGameCode gameCode, Long roomId) {
        return "/sub/game/video/" + gameCode.getPath() + "/room/" + roomId + "/signal";
    }

    private String normalizeSignalType(String signalType) {
        String normalized = StringUtils.hasText(signalType) ? signalType.trim() : "message";
        if (normalized.length() > SIGNAL_TYPE_MAX_LENGTH) {
            return normalized.substring(0, SIGNAL_TYPE_MAX_LENGTH);
        }
        return normalized;
    }

    private Map<String, Object> sanitizePayload(Map<String, Object> payload) {
        if (payload == null || payload.isEmpty()) {
            return Map.of();
        }
        Map<String, Object> sanitized = new LinkedHashMap<>();
        payload.entrySet().stream()
                .limit(SIGNAL_PAYLOAD_MAX_KEYS)
                .forEach(entry -> sanitized.put(entry.getKey(), entry.getValue()));
        return sanitized;
    }
}

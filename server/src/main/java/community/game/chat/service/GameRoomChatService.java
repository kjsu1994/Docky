package community.game.chat.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;
import community.game.chat.dto.GameChatMessageDto;
import community.member.entity.Member;
import community.member.service.MemberService;
import community.member.support.ProfileUrlNormalizer;
import community.realtime.RealtimeDestinationAccessService;
import community.realtime.RealtimeFanoutPublisher;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.security.Principal;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

@Service
@RequiredArgsConstructor
public class GameRoomChatService {
    private static final ZoneId KST = ZoneId.of("Asia/Seoul");
    private static final DateTimeFormatter TIME_FORMATTER = DateTimeFormatter.ISO_OFFSET_DATE_TIME;
    private static final int TALK_MESSAGE_MAX_LENGTH = 500;
    private static final int MAX_MESSAGES_PER_ROOM = 80;
    private static final long MESSAGE_TTL_HOURS = 12L;
    private static final String MESSAGE_TYPE_TALK = "TALK";

    private final RedisTemplate<String, Object> redisTemplate;
    private final ObjectMapper objectMapper;
    private final MemberService memberService;
    private final RealtimeDestinationAccessService destinationAccessService;
    private final RealtimeFanoutPublisher realtimeFanoutPublisher;

    public List<GameChatMessageDto> getMessages(String gameCode, Long roomId) {
        Member sender = memberService.loginMemberFindByToken();
        String normalizedGameCode = destinationAccessService.requireGameRoomAccess(gameCode, roomId, sender.getMemberId());
        List<Object> values = redisTemplate.opsForList().range(messageKey(normalizedGameCode, roomId), 0, -1);
        if (values == null || values.isEmpty()) {
            return List.of();
        }
        return values.stream()
                .map(this::toMessageDto)
                .toList();
    }

    public void sendMessage(String gameCode, Long roomId, GameChatMessageDto request, Principal principal) {
        if (principal == null || !StringUtils.hasText(principal.getName())) {
            throw new BusinessLogicException(ExceptionCode.NOT_LOGIN);
        }

        Member sender = memberService.findActiveMemberByEmail(principal.getName());
        String normalizedGameCode = destinationAccessService.requireGameRoomAccess(gameCode, roomId, sender.getMemberId());
        String message = normalizeMessage(request == null ? null : request.getMessage());

        GameChatMessageDto payload = GameChatMessageDto.builder()
                .messageId(UUID.randomUUID().toString())
                .gameCode(normalizedGameCode)
                .roomId(roomId)
                .senderId(sender.getMemberId())
                .senderName(sender.getName())
                .senderProfileUrl(ProfileUrlNormalizer.normalize(sender.getProfileUrl()))
                .senderLevel(resolveMemberLevel(sender))
                .message(message)
                .type(MESSAGE_TYPE_TALK)
                .createdAt(OffsetDateTime.now(KST).format(TIME_FORMATTER))
                .build();

        String key = messageKey(normalizedGameCode, roomId);
        redisTemplate.opsForList().rightPush(key, payload);
        redisTemplate.opsForList().trim(key, -MAX_MESSAGES_PER_ROOM, -1);
        redisTemplate.expire(key, MESSAGE_TTL_HOURS, TimeUnit.HOURS);
        realtimeFanoutPublisher.convertAndSend(subscriptionDestination(normalizedGameCode, roomId), payload);
    }

    public void clearRoom(String gameCode, Long roomId) {
        if (roomId == null || roomId <= 0) {
            return;
        }
        redisTemplate.delete(messageKey(destinationAccessService.normalizeGameCode(gameCode), roomId));
    }

    private String normalizeMessage(String message) {
        String normalized = message == null ? "" : message.trim();
        if (!StringUtils.hasText(normalized) || normalized.length() > TALK_MESSAGE_MAX_LENGTH) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        return normalized;
    }

    private String messageKey(String gameCode, Long roomId) {
        if (roomId == null || roomId <= 0) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        return "game-chat:%s:%d:messages".formatted(gameCode, roomId);
    }

    private String subscriptionDestination(String gameCode, Long roomId) {
        return "/sub/game/%s/room/%d/chat".formatted(gameCode, roomId);
    }

    private GameChatMessageDto toMessageDto(Object value) {
        return objectMapper.convertValue(value, GameChatMessageDto.class);
    }

    private Integer resolveMemberLevel(Member member) {
        if (member == null || member.getLevel() == null) {
            return null;
        }
        return member.getLevel().getLevel();
    }
}

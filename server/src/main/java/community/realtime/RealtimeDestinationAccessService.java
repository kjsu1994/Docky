package community.realtime;

import community.chat.repository.ChatRoomMemberRepository;
import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;
import community.game.lasvegas.repository.LasVegasRoomMemberRepository;
import community.game.nothanks.repository.NoThanksRoomMemberRepository;
import community.game.tabletop.entity.TabletopGameCode;
import community.game.tabletop.repository.TabletopGameRoomMemberRepository;
import community.game.video.entity.VideoGameCode;
import community.game.video.repository.VideoGameRoomMemberRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
public class RealtimeDestinationAccessService {
    private static final Pattern CHAT_ROOM_SUBSCRIPTION = Pattern.compile("^/sub/chat/room/(\\d+)$");
    private static final Pattern LAS_VEGAS_ROOM_SUBSCRIPTION = Pattern.compile("^/sub/game/las-vegas/room/(\\d+)(?:/chat)?$");
    private static final Pattern NO_THANKS_ROOM_SUBSCRIPTION = Pattern.compile("^/sub/game/no-thanks/room/(\\d+)(?:/chat)?$");
    private static final Pattern VIDEO_GAME_ROOM_SUBSCRIPTION = Pattern.compile("^/sub/game/video/([a-z0-9-]+)/room/(\\d+)(?:/signal)?$");
    private static final Pattern VIDEO_GAME_CHAT_SUBSCRIPTION = Pattern.compile("^/sub/game/([a-z0-9-]+)/room/(\\d+)/chat$");
    private static final Pattern TABLETOP_ROOM_SUBSCRIPTION = Pattern.compile("^/sub/game/([a-z0-9-]+)/room/(\\d+)(?:/chat)?$");
    private static final Pattern LAS_VEGAS_ACTION_SEND = Pattern.compile("^/pub/game/las-vegas/(\\d+)/action$");
    private static final Pattern NO_THANKS_ACTION_SEND = Pattern.compile("^/pub/game/no-thanks/(\\d+)/action$");
    private static final Pattern VIDEO_GAME_SIGNAL_SEND = Pattern.compile("^/pub/game/video/([a-z0-9-]+)/room/(\\d+)/signal$");
    private static final Pattern GAME_CHAT_SEND = Pattern.compile("^/pub/game/([a-z0-9-]+)/room/(\\d+)/chat$");

    private final ChatRoomMemberRepository chatRoomMemberRepository;
    private final LasVegasRoomMemberRepository lasVegasRoomMemberRepository;
    private final NoThanksRoomMemberRepository noThanksRoomMemberRepository;
    private final TabletopGameRoomMemberRepository tabletopGameRoomMemberRepository;
    private final VideoGameRoomMemberRepository videoGameRoomMemberRepository;

    public boolean isSubscriptionAllowed(String destination, Long memberId) {
        if (!validMember(memberId) || !StringUtils.hasText(destination)) {
            return false;
        }
        String normalizedDestination = RealtimeDestinationPatterns.normalizeSupportedSubscription(destination);
        if (!destination.equals(normalizedDestination)) {
            return false;
        }

        Long chatRoomId = matchRoomId(CHAT_ROOM_SUBSCRIPTION, destination);
        if (chatRoomId != null) {
            return chatRoomMemberRepository.existsByChatRoomChatRoomIdAndMemberMemberId(chatRoomId, memberId);
        }

        Long lasVegasRoomId = matchRoomId(LAS_VEGAS_ROOM_SUBSCRIPTION, destination);
        if (lasVegasRoomId != null) {
            return hasLasVegasRoomAccess(lasVegasRoomId, memberId);
        }

        Long noThanksRoomId = matchRoomId(NO_THANKS_ROOM_SUBSCRIPTION, destination);
        if (noThanksRoomId != null) {
            return hasNoThanksRoomAccess(noThanksRoomId, memberId);
        }

        VideoGameTarget videoGameTarget = matchVideoGameTarget(VIDEO_GAME_ROOM_SUBSCRIPTION, destination);
        if (videoGameTarget != null) {
            return hasVideoGameRoomAccess(videoGameTarget.gameCode.getPath(), videoGameTarget.roomId, memberId);
        }

        videoGameTarget = matchVideoGameTarget(VIDEO_GAME_CHAT_SUBSCRIPTION, destination);
        if (videoGameTarget != null) {
            return hasVideoGameRoomAccess(videoGameTarget.gameCode.getPath(), videoGameTarget.roomId, memberId);
        }

        TabletopGameTarget tabletopGameTarget = matchTabletopGameTarget(TABLETOP_ROOM_SUBSCRIPTION, destination);
        return tabletopGameTarget != null
                && hasTabletopRoomAccess(tabletopGameTarget.gameCode.getPath(), tabletopGameTarget.roomId, memberId);
    }

    public boolean isSendAllowed(String destination, Long memberId) {
        if (!validMember(memberId) || !StringUtils.hasText(destination)) {
            return false;
        }

        Long lasVegasActionRoomId = matchRoomId(LAS_VEGAS_ACTION_SEND, destination);
        if (lasVegasActionRoomId != null) {
            return hasLasVegasRoomAccess(lasVegasActionRoomId, memberId);
        }

        Long noThanksActionRoomId = matchRoomId(NO_THANKS_ACTION_SEND, destination);
        if (noThanksActionRoomId != null) {
            return hasNoThanksRoomAccess(noThanksActionRoomId, memberId);
        }

        VideoGameTarget videoSignalTarget = matchVideoGameTarget(VIDEO_GAME_SIGNAL_SEND, destination);
        if (videoSignalTarget != null) {
            return hasVideoGameRoomAccess(videoSignalTarget.gameCode.getPath(), videoSignalTarget.roomId, memberId);
        }

        GameChatTarget chatTarget = matchGameChatTarget(destination);
        return chatTarget != null && hasGameRoomAccess(chatTarget.gameCode, chatTarget.roomId, memberId);
    }

    public void requireChatRoomAccess(Long roomId, Long memberId) {
        if (!validRoom(roomId) || !validMember(memberId)
                || !chatRoomMemberRepository.existsByChatRoomChatRoomIdAndMemberMemberId(roomId, memberId)) {
            throw new BusinessLogicException(ExceptionCode.ACCESS_DENIED);
        }
    }

    public String requireGameRoomAccess(String gameCode, Long roomId, Long memberId) {
        String normalizedGameCode = normalizeGameCode(gameCode);
        if (!hasGameRoomAccess(normalizedGameCode, roomId, memberId)) {
            throw new BusinessLogicException(ExceptionCode.ACCESS_DENIED);
        }
        return normalizedGameCode;
    }

    public String requireGameRoomStateAccess(String gameCode, Long roomId, Long memberId) {
        String normalizedGameCode = normalizeGameRoomStateCode(gameCode);
        if (!hasGameRoomStateAccess(normalizedGameCode, roomId, memberId)) {
            throw new BusinessLogicException(ExceptionCode.ACCESS_DENIED);
        }
        return normalizedGameCode;
    }

    public String requireVideoGameRoomAccess(String gameCode, Long roomId, Long memberId) {
        String normalizedGameCode = normalizeGameCode(gameCode);
        if (resolveVideoGamePath(normalizedGameCode) == null
                || !hasVideoGameRoomAccess(normalizedGameCode, roomId, memberId)) {
            throw new BusinessLogicException(ExceptionCode.ACCESS_DENIED);
        }
        return normalizedGameCode;
    }

    public String normalizeGameCode(String gameCode) {
        String normalized = gameCode == null ? "" : gameCode.trim().toLowerCase(Locale.ROOT);
        if (!StringUtils.hasText(normalized)) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        if ("las-vegas".equals(normalized) || "no-thanks".equals(normalized) || resolveVideoGamePath(normalized) != null) {
            return normalized;
        }
        if (resolveTabletopGamePath(normalized) != null) {
            return normalized;
        }
        throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
    }

    public String normalizeGameRoomStateCode(String gameCode) {
        String normalized = gameCode == null ? "" : gameCode.trim().toLowerCase(Locale.ROOT);
        if (!StringUtils.hasText(normalized)) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        if ("las-vegas".equals(normalized) || "no-thanks".equals(normalized) || resolveTabletopGamePath(normalized) != null) {
            return normalized;
        }
        throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
    }

    public boolean hasGameRoomAccess(String gameCode, Long roomId, Long memberId) {
        if (!validRoom(roomId) || !validMember(memberId) || !StringUtils.hasText(gameCode)) {
            return false;
        }
        String normalized = gameCode.trim().toLowerCase(Locale.ROOT);
        if ("las-vegas".equals(normalized)) {
            return hasLasVegasRoomAccess(roomId, memberId);
        }
        if ("no-thanks".equals(normalized)) {
            return hasNoThanksRoomAccess(roomId, memberId);
        }
        if (resolveVideoGamePath(normalized) != null) {
            return hasVideoGameRoomAccess(normalized, roomId, memberId);
        }
        return resolveTabletopGamePath(normalized) != null && hasTabletopRoomAccess(normalized, roomId, memberId);
    }

    public boolean hasGameRoomStateAccess(String gameCode, Long roomId, Long memberId) {
        if (!validRoom(roomId) || !validMember(memberId) || !StringUtils.hasText(gameCode)) {
            return false;
        }
        String normalized = gameCode.trim().toLowerCase(Locale.ROOT);
        if ("las-vegas".equals(normalized)) {
            return hasLasVegasRoomAccess(roomId, memberId);
        }
        if ("no-thanks".equals(normalized)) {
            return hasNoThanksRoomAccess(roomId, memberId);
        }
        return resolveTabletopGamePath(normalized) != null && hasTabletopRoomAccess(normalized, roomId, memberId);
    }

    private boolean hasLasVegasRoomAccess(Long roomId, Long memberId) {
        return validRoom(roomId)
                && validMember(memberId)
                && lasVegasRoomMemberRepository.existsByRoomLasVegasRoomIdAndMemberMemberId(roomId, memberId);
    }

    private boolean hasNoThanksRoomAccess(Long roomId, Long memberId) {
        return validRoom(roomId)
                && validMember(memberId)
                && noThanksRoomMemberRepository.existsByRoomNoThanksRoomIdAndMemberMemberId(roomId, memberId);
    }

    private boolean hasTabletopRoomAccess(String gameCode, Long roomId, Long memberId) {
        TabletopGameCode tabletopGameCode = resolveTabletopGamePath(gameCode);
        return tabletopGameCode != null
                && validRoom(roomId)
                && validMember(memberId)
                && tabletopGameRoomMemberRepository.existsByRoomTabletopGameRoomIdAndRoomGameCodeAndMemberMemberId(
                roomId,
                tabletopGameCode,
                memberId
        );
    }

    private boolean hasVideoGameRoomAccess(String gameCode, Long roomId, Long memberId) {
        VideoGameCode videoGameCode = resolveVideoGamePath(gameCode);
        return videoGameCode != null
                && validRoom(roomId)
                && validMember(memberId)
                && videoGameRoomMemberRepository.existsByRoomVideoGameRoomIdAndRoomGameCodeAndMemberMemberId(
                roomId,
                videoGameCode,
                memberId
        );
    }

    private GameChatTarget matchGameChatTarget(String destination) {
        Matcher matcher = GAME_CHAT_SEND.matcher(destination);
        if (!matcher.matches()) {
            return null;
        }
        String gamePath = matcher.group(1);
        Long roomId = parseRoomId(matcher.group(2));
        if (roomId == null) {
            return null;
        }
        String normalizedGameCode;
        try {
            normalizedGameCode = normalizeGameCode(gamePath);
        } catch (BusinessLogicException ex) {
            return null;
        }
        return new GameChatTarget(normalizedGameCode, roomId);
    }

    private TabletopGameTarget matchTabletopGameTarget(Pattern pattern, String destination) {
        Matcher matcher = pattern.matcher(destination);
        if (!matcher.matches()) {
            return null;
        }
        TabletopGameCode gameCode = resolveTabletopGamePath(matcher.group(1));
        Long roomId = parseRoomId(matcher.group(2));
        return gameCode == null || roomId == null ? null : new TabletopGameTarget(gameCode, roomId);
    }

    private VideoGameTarget matchVideoGameTarget(Pattern pattern, String destination) {
        Matcher matcher = pattern.matcher(destination);
        if (!matcher.matches()) {
            return null;
        }
        VideoGameCode gameCode = resolveVideoGamePath(matcher.group(1));
        Long roomId = parseRoomId(matcher.group(2));
        return gameCode == null || roomId == null ? null : new VideoGameTarget(gameCode, roomId);
    }

    private Long matchRoomId(Pattern pattern, String destination) {
        Matcher matcher = pattern.matcher(destination);
        return matcher.matches() ? parseRoomId(matcher.group(1)) : null;
    }

    private Long parseRoomId(String rawRoomId) {
        try {
            long roomId = Long.parseLong(rawRoomId);
            return roomId > 0 ? roomId : null;
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private TabletopGameCode resolveTabletopGamePath(String gamePath) {
        for (TabletopGameCode code : TabletopGameCode.values()) {
            if (code.getPath().equals(gamePath)) {
                return code;
            }
        }
        return null;
    }

    private VideoGameCode resolveVideoGamePath(String gamePath) {
        for (VideoGameCode code : VideoGameCode.values()) {
            if (code.getPath().equals(gamePath)) {
                return code;
            }
        }
        return null;
    }

    private boolean validMember(Long memberId) {
        return memberId != null && memberId > 0;
    }

    private boolean validRoom(Long roomId) {
        return roomId != null && roomId > 0;
    }

    private static class GameChatTarget {
        private final String gameCode;
        private final Long roomId;

        private GameChatTarget(String gameCode, Long roomId) {
            this.gameCode = gameCode;
            this.roomId = roomId;
        }
    }

    private static class TabletopGameTarget {
        private final TabletopGameCode gameCode;
        private final Long roomId;

        private TabletopGameTarget(TabletopGameCode gameCode, Long roomId) {
            this.gameCode = gameCode;
            this.roomId = roomId;
        }
    }

    private static class VideoGameTarget {
        private final VideoGameCode gameCode;
        private final Long roomId;

        private VideoGameTarget(VideoGameCode gameCode, Long roomId) {
            this.gameCode = gameCode;
            this.roomId = roomId;
        }
    }
}

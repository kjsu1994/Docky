package community.realtime;

import community.game.tabletop.entity.TabletopGameCode;
import community.game.video.entity.VideoGameCode;
import org.springframework.util.StringUtils;

import java.util.Arrays;
import java.util.regex.Pattern;
import java.util.regex.Matcher;

final class RealtimeDestinationPatterns {
    private static final String ROOM_ID = "[1-9]\\d*";
    private static final String GAME_CODE = "[a-z0-9-]+";
    private static final Pattern CHAT_ROOM = Pattern.compile("^/sub/chat/room/" + ROOM_ID + "$");
    private static final Pattern GAME_ROOM = Pattern.compile("^/sub/game/(" + GAME_CODE + ")/room/" + ROOM_ID + "(/chat)?$");
    private static final Pattern VIDEO_GAME_ROOM = Pattern.compile("^/sub/game/video/(" + GAME_CODE + ")/room/" + ROOM_ID + "(/signal)?$");

    private RealtimeDestinationPatterns() {
    }

    static String normalizeSupportedSubscription(String destination) {
        if (!StringUtils.hasText(destination)) {
            return null;
        }
        String normalized = destination.trim();
        return CHAT_ROOM.matcher(normalized).matches()
                || supportedGameRoom(normalized)
                || supportedVideoGameRoom(normalized)
                ? normalized
                : null;
    }

    private static boolean supportedGameRoom(String destination) {
        Matcher matcher = GAME_ROOM.matcher(destination);
        if (!matcher.matches()) {
            return false;
        }
        String gameCode = matcher.group(1);
        boolean chatDestination = matcher.group(2) != null;
        return isBuiltInGameCode(gameCode)
                || isTabletopGameCode(gameCode)
                || (chatDestination && isVideoGameCode(gameCode));
    }

    private static boolean supportedVideoGameRoom(String destination) {
        Matcher matcher = VIDEO_GAME_ROOM.matcher(destination);
        return matcher.matches() && isVideoGameCode(matcher.group(1));
    }

    private static boolean isBuiltInGameCode(String gameCode) {
        return "las-vegas".equals(gameCode) || "no-thanks".equals(gameCode);
    }

    private static boolean isTabletopGameCode(String gameCode) {
        return Arrays.stream(TabletopGameCode.values())
                .anyMatch(code -> code.getPath().equals(gameCode));
    }

    private static boolean isVideoGameCode(String gameCode) {
        return Arrays.stream(VideoGameCode.values())
                .anyMatch(code -> code.getPath().equals(gameCode));
    }
}

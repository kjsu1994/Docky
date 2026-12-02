package community.game.video.entity;

import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;

import java.util.Arrays;

public enum VideoGameCode {
    ARENA("arena", "LAN Arena", 1, 8, "Realtime top-down arena shooter."),
    FORTRESS("fortress", "Fortress", 1, 2, "Turn based artillery duel."),
    DEFENSE("defense", "Defense", 1, 4, "Co-op tower defense."),
    KART("kart", "Kart Dash", 1, 8, "Party kart race."),
    BOMB("bomb", "Bomb Battle", 1, 8, "Party bomb survival."),
    SNAKE("snake", "Snake Rush", 1, 8, "Party snake arena."),
    COIN("coin", "Coin Collector", 1, 8, "Party coin collection."),
    RPG("rpg", "RPG", 1, 1, "Solo RPG with local save support.");

    private final String path;
    private final String displayName;
    private final int minPlayers;
    private final int maxPlayers;
    private final String summary;

    VideoGameCode(String path, String displayName, int minPlayers, int maxPlayers, String summary) {
        this.path = path;
        this.displayName = displayName;
        this.minPlayers = minPlayers;
        this.maxPlayers = maxPlayers;
        this.summary = summary;
    }

    public String getPath() {
        return path;
    }

    public String getDisplayName() {
        return displayName;
    }

    public int getMinPlayers() {
        return minPlayers;
    }

    public int getMaxPlayers() {
        return maxPlayers;
    }

    public String getSummary() {
        return summary;
    }

    public boolean isSoloOnly() {
        return maxPlayers == 1;
    }

    public static VideoGameCode fromPath(String path) {
        return Arrays.stream(values())
                .filter(code -> code.path.equals(path))
                .findFirst()
                .orElseThrow(() -> new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE));
    }
}

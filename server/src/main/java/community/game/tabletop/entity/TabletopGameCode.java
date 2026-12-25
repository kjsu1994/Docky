package community.game.tabletop.entity;

import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;

import java.util.Arrays;

public enum TabletopGameCode {
    CATAN("catan", "카탄"),
    BLOKUS("blokus", "블로커스"),
    MAHE("mahe", "마헤"),
    DALMUTI("dalmuti", "달무티"),
    CITADELS("citadels", "Citadels"),
    SIX_NIMMT("six-nimmt", "6 nimmt!"),
    TELESTRATIONS("telestrations", "텔레스트레이션"),
    MAFIA("mafia", "마피아"),
    POKER("poker", "포커"),
    SPLENDOR("splendor", "스플렌더");

    private final String path;
    private final String displayName;

    TabletopGameCode(String path, String displayName) {
        this.path = path;
        this.displayName = displayName;
    }

    public String getPath() {
        return path;
    }

    public String getDisplayName() {
        return displayName;
    }

    public static TabletopGameCode fromPath(String path) {
        String normalized = path == null ? "" : path.trim().toLowerCase();
        return Arrays.stream(values())
                .filter(code -> code.path.equals(normalized))
                .findFirst()
                .orElseThrow(() -> new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE));
    }
}

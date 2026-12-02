package community.board.search;

import org.springframework.util.StringUtils;

import java.util.Locale;

public enum SearchType {
    ALL,
    TITLE,
    CONTENTS,
    NAME;

    public static SearchType from(String raw) {
        if (!StringUtils.hasText(raw)) {
            return ALL;
        }
        String normalized = raw.trim().toUpperCase(Locale.ROOT);
        try {
            return SearchType.valueOf(normalized);
        } catch (IllegalArgumentException e) {
            // Invalid query param should not break board listing; fallback to ALL.
            return ALL;
        }
    }
}

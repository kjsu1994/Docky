package community.game.tabletop.entity;

import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;

import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

public enum TabletopGameVariant {
    CATAN_BASE(TabletopGameCode.CATAN, "BASE", "본게임", false, 3, 4, "기본섬, 목표 10점"),
    CATAN_FIVE_SIX(TabletopGameCode.CATAN, "FIVE_SIX", "5-6인 확장", true, 5, 6, "추가 인원 공식 확장"),
    CATAN_SEAFARERS(TabletopGameCode.CATAN, "SEAFARERS", "항해사: 새 해안", true, 3, 4, "배와 해적, 목표 14점"),
    CATAN_SEAFARERS_FOUR_ISLANDS(TabletopGameCode.CATAN, "SEAFARERS_FOUR_ISLANDS", "항해사: 네 개의 섬", true, 3, 4, "섬과 항로 보너스, 목표 13점"),
    CATAN_SEAFARERS_FOG_ISLANDS(TabletopGameCode.CATAN, "SEAFARERS_FOG_ISLANDS", "항해사: 안개 섬", true, 3, 4, "미탐사 해역 발견, 목표 12점"),
    CATAN_SEAFARERS_THROUGH_DESERT(TabletopGameCode.CATAN, "SEAFARERS_THROUGH_DESERT", "항해사: 사막을 지나서", true, 3, 4, "사막 너머 항로와 보너스, 목표 14점"),
    CATAN_SEAFARERS_FORGOTTEN_TRIBE(TabletopGameCode.CATAN, "SEAFARERS_FORGOTTEN_TRIBE", "항해사: 잊힌 부족", true, 3, 4, "작은 섬 선물과 목표 13점"),
    CATAN_SEAFARERS_CLOTH(TabletopGameCode.CATAN, "SEAFARERS_CLOTH", "항해사: 카탄의 천", true, 3, 4, "부족 마을 천 교역과 목표 14점"),
    CATAN_CITIES_KNIGHTS(TabletopGameCode.CATAN, "CITIES_KNIGHTS", "도시와 기사", true, 3, 4, "기사, 도시 발전, 야만인"),
    CATAN_TRADERS_BARBARIANS(TabletopGameCode.CATAN, "TRADERS_BARBARIANS", "상인과 야만인: 항구장", true, 3, 4, "항구 점수와 2점 보너스"),
    CATAN_TRADERS_BARBARIANS_FIVE_SIX(TabletopGameCode.CATAN, "TRADERS_BARBARIANS_FIVE_SIX", "상인과 야만인: 항구장 5-6인", true, 5, 6, "항구장과 5-6인 진행"),
    CATAN_TRADERS_BARBARIANS_FRIENDLY_ROBBER(TabletopGameCode.CATAN, "TRADERS_BARBARIANS_FRIENDLY_ROBBER", "상인과 야만인: 친절한 도둑", true, 3, 4, "초반 보호 도둑 규칙"),
    CATAN_TRADERS_BARBARIANS_FISHERMEN(TabletopGameCode.CATAN, "TRADERS_BARBARIANS_FISHERMEN", "상인과 야만인: 어부", true, 3, 4, "물고기 토큰 보너스"),
    CATAN_TRADERS_BARBARIANS_RIVERS(TabletopGameCode.CATAN, "TRADERS_BARBARIANS_RIVERS", "상인과 야만인: 강", true, 3, 4, "강 건설, 골드, 부의 차이"),
    CATAN_TRADERS_BARBARIANS_CARAVANS(TabletopGameCode.CATAN, "TRADERS_BARBARIANS_CARAVANS", "상인과 야만인: 대상단", true, 3, 4, "오아시스 투표와 낙타 배치"),
    CATAN_TRADERS_BARBARIANS_BARBARIAN_ATTACK(TabletopGameCode.CATAN, "TRADERS_BARBARIANS_BARBARIAN_ATTACK", "상인과 야만인: 야만인 공격", true, 3, 4, "해안 침공과 방어 기사"),
    CATAN_EXPLORERS_PIRATES(TabletopGameCode.CATAN, "EXPLORERS_PIRATES", "탐험가와 해적", true, 3, 4, "탐험, 임무, 해적"),

    BLOKUS_BASE(TabletopGameCode.BLOKUS, "BASE", "본게임", false, 2, 4, "20x20 보드, 색상별 21개 조각"),
    BLOKUS_DUO(TabletopGameCode.BLOKUS, "DUO", "듀오", true, 2, 2, "14x14 보드와 중앙 시작점"),
    BLOKUS_TWO_PLAYER(TabletopGameCode.BLOKUS, "TWO_PLAYER", "2인 변형", false, 2, 2, "각자 두 색을 조종"),
    BLOKUS_THREE_PLAYER(TabletopGameCode.BLOKUS, "THREE_PLAYER", "3인 변형", false, 3, 3, "남는 색을 순환 배치"),
    BLOKUS_TEAM(TabletopGameCode.BLOKUS, "TEAM", "2대2 팀전", false, 4, 4, "마주 보는 색의 점수 합산"),

    MAHE_BASE(TabletopGameCode.MAHE, "BASE", "본게임", false, 2, 7, "거북이 경주와 알 카드"),

    DALMUTI_BASE(TabletopGameCode.DALMUTI, "BASE", "본게임", false, 4, 8, "계급이 바뀌는 클라이밍 카드게임"),
    DALMUTI_STRIPPED_DECK(TabletopGameCode.DALMUTI, "STRIPPED_DECK", "줄인 덱", true, 4, 5, "4-5인 공식 선택 규칙"),
    DALMUTI_FIRST_DEAL_REVOLUTION(TabletopGameCode.DALMUTI, "FIRST_DEAL_REVOLUTION", "첫 판 자동 혁명", true, 4, 8, "첫 판을 세금 없이 시작"),

    CITADELS_BASE(TabletopGameCode.CITADELS, "BASE", "본게임", false, 2, 7, "기본 8개 캐릭터와 8구역 종료 조건"),

    SIX_NIMMT_BASE(TabletopGameCode.SIX_NIMMT, "BASE", "본게임", false, 2, 10, "104장, 4줄, 66벌점 종료"),

    TELESTRATIONS_BASE(TabletopGameCode.TELESTRATIONS, "BASE", "본게임", false, 3, 8, "문장과 그림을 번갈아 넘기는 파티 게임"),

    MAFIA_BASE(TabletopGameCode.MAFIA, "BASE", "경찰+의사", false, 5, 12, "마피아, 경찰, 의사가 모두 들어가는 사회자 진행형 마피아"),
    MAFIA_POLICE_ONLY(TabletopGameCode.MAFIA, "POLICE_ONLY", "경찰만", false, 5, 12, "경찰은 있고 의사는 없는 빠른 추리 규칙"),
    MAFIA_DOCTOR_ONLY(TabletopGameCode.MAFIA, "DOCTOR_ONLY", "의사만", false, 5, 12, "의사는 있고 경찰은 없는 심리전 규칙"),
    MAFIA_NO_SPECIALS(TabletopGameCode.MAFIA, "NO_SPECIALS", "특수직 없음", false, 5, 12, "마피아와 시민만으로 진행하는 단순 규칙"),

    POKER_SHORT(TabletopGameCode.POKER, "SHORT", "빠른판 100칩", false, 1, 8, "리밋 텍사스 홀덤, 100칩, 블라인드 1/2"),
    POKER_BASE(TabletopGameCode.POKER, "BASE", "표준 200칩", false, 1, 8, "리밋 텍사스 홀덤, 200칩, 블라인드 2/4"),
    POKER_FIVE_CARD_DRAW(TabletopGameCode.POKER, "FIVE_CARD_DRAW", "5장 드로우 포커", false, 1, 6, "5장 손패, 1회 교체, 공식 드로우 포커"),
    POKER_DEEP(TabletopGameCode.POKER, "DEEP", "딥스택 500칩", false, 1, 8, "리밋 텍사스 홀덤, 500칩, 블라인드 5/10"),

    SPLENDOR_BASE(TabletopGameCode.SPLENDOR, "BASE", "본게임", false, 2, 4, "공식 90장 덱·귀족 타일·승점 15점 달성"),
    SPLENDOR_QUICK(TabletopGameCode.SPLENDOR, "QUICK_12", "스피드 12점", false, 2, 4, "빠른 엔진 템포, 승점 12점 달성"),
    SPLENDOR_ROYAL(TabletopGameCode.SPLENDOR, "ROYAL_18", "로열 18점", true, 2, 4, "고티어·귀족 중심 장기전, 승점 18점 달성");

    private final TabletopGameCode gameCode;
    private final String code;
    private final String displayName;
    private final boolean expansion;
    private final int minPlayers;
    private final int maxPlayers;
    private final String summary;

    TabletopGameVariant(TabletopGameCode gameCode,
                        String code,
                        String displayName,
                        boolean expansion,
                        int minPlayers,
                        int maxPlayers,
                        String summary) {
        this.gameCode = gameCode;
        this.code = code;
        this.displayName = displayName;
        this.expansion = expansion;
        this.minPlayers = minPlayers;
        this.maxPlayers = maxPlayers;
        this.summary = summary;
    }

    public TabletopGameCode getGameCode() {
        return gameCode;
    }

    public String getCode() {
        return code;
    }

    public String getDisplayName() {
        return displayName;
    }

    public boolean isExpansion() {
        return expansion;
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

    public List<String> getFeatureTags() {
        if (gameCode == TabletopGameCode.CATAN) {
            if ("BASE".equals(code)) return List.of("3~4인", "승점 10점", "기본 섬");
            if ("FIVE_SIX".equals(code)) return List.of("5~6인", "카타니안 1/2", "확장 보드");
            if ("CITIES_KNIGHTS".equals(code)) return List.of("기사", "도시 발전", "야만인");
            if ("EXPLORERS_PIRATES".equals(code)) return List.of("탐험", "화물", "임무");
            if (code.contains("TRADERS_BARBARIANS")) return List.of("상인과 야만인", code.contains("FIVE_SIX") ? "5~6인" : "3~4인", "선택 규칙");
            if (code.contains("SEAFARERS")) return List.of("배", "해상로", "해적");
            return List.of("확장", "공식 규칙");
        }
        if (gameCode == TabletopGameCode.BLOKUS) {
            if ("DUO".equals(code)) return List.of("14x14", "2인 전용", "중앙 시작점");
            if ("TWO_PLAYER".equals(code)) return List.of("2인", "두 색 조종", "점수 합산");
            if ("THREE_PLAYER".equals(code)) return List.of("3인", "공유 색", "순환 조종");
            if ("TEAM".equals(code)) return List.of("2대2", "마주 보는 색", "팀 점수");
            return List.of("20x20", "21개 조각", "코너 접촉");
        }
        if (gameCode == TabletopGameCode.MAHE) {
            return List.of("2~7인", "거북이 업기", "알 카드");
        }
        if (gameCode == TabletopGameCode.DALMUTI) {
            if ("STRIPPED_DECK".equals(code)) return List.of("4~5인", "낮은 계급 제외", "빠른 손패");
            if ("FIRST_DEAL_REVOLUTION".equals(code)) return List.of("첫 손 세금 없음", "혁명 선택", "공식 선택 규칙");
            return List.of("4~8인", "계급", "세금");
        }
        if (gameCode == TabletopGameCode.CITADELS) {
            return List.of("2~7인", "비밀 캐릭터", "8구역 종료");
        }
        if (gameCode == TabletopGameCode.SIX_NIMMT) {
            return List.of("2~10명", "동시 카드 선택", "66벌점 종료");
        }
        if (gameCode == TabletopGameCode.TELESTRATIONS) {
            return List.of("3~8명", "그림 릴레이", "마지막 공개 리플레이");
        }
        if (gameCode == TabletopGameCode.MAFIA) {
            if ("POLICE_ONLY".equals(code)) return List.of("5~12명", "경찰 포함", "의사 제외");
            if ("DOCTOR_ONLY".equals(code)) return List.of("5~12명", "의사 포함", "경찰 제외");
            if ("NO_SPECIALS".equals(code)) return List.of("5~12명", "마피아", "시민");
            return List.of("5~12명", "경찰", "의사");
        }
        if (gameCode == TabletopGameCode.POKER) {
            if ("SHORT".equals(code)) return List.of("1~8명", "100칩", "빠른 종료");
            if ("FIVE_CARD_DRAW".equals(code)) return List.of("1~6명", "5장 손패", "1회 교체");
            if ("DEEP".equals(code)) return List.of("1~8명", "500칩", "긴 승부");
            return List.of("1~8명", "200칩", "AI 봇 지원");
        }
        if (gameCode == TabletopGameCode.SPLENDOR) {
            if ("QUICK_12".equals(code)) return List.of("2~4인", "승점 12점", "빠른 엔진");
            if ("ROYAL_18".equals(code)) return List.of("2~4인", "승점 18점", "귀족 장기전");
            return List.of("2~4인", "승점 15점", "AI 봇 지원");
        }
        return List.of();
    }

    public static List<TabletopGameVariant> findAllByGame(TabletopGameCode gameCode) {
        return Arrays.stream(values())
                .filter(variant -> variant.gameCode == gameCode)
                .collect(Collectors.toList());
    }

    public static TabletopGameVariant defaultFor(TabletopGameCode gameCode) {
        return findAllByGame(gameCode).stream()
                .filter(variant -> "BASE".equals(variant.code))
                .findFirst()
                .orElseThrow(() -> new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE));
    }

    public static TabletopGameVariant from(TabletopGameCode gameCode, String code) {
        String normalized = code == null || code.isBlank() ? "BASE" : code.trim().toUpperCase();
        return findAllByGame(gameCode).stream()
                .filter(variant -> variant.code.equals(normalized))
                .findFirst()
                .orElseThrow(() -> new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE));
    }
}

package community.game.tabletop.entity;

import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;

import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

public enum TabletopGameVariant {
    CATAN_BASE(TabletopGameCode.CATAN, "BASE", "본게임", false, 3, 4, "기본 섬, 승점 10점"),
    CATAN_FIVE_SIX(TabletopGameCode.CATAN, "FIVE_SIX", "5-6인 확장", true, 5, 6, "추가 인원용 공식 확장"),
    CATAN_SEAFARERS(TabletopGameCode.CATAN, "SEAFARERS", "항해사: 새 해안", true, 3, 4, "본섬과 외딴 섬, 14점"),
    CATAN_SEAFARERS_FOUR_ISLANDS(TabletopGameCode.CATAN, "SEAFARERS_FOUR_ISLANDS", "항해사: 네 개의 섬", true, 3, 4, "홈 섬과 외국 섬 보너스, 13점"),
    CATAN_SEAFARERS_FOG_ISLANDS(TabletopGameCode.CATAN, "SEAFARERS_FOG_ISLANDS", "항해사: 안개 섬", true, 3, 4, "미탐험 안개 타일 발견, 12점"),
    CATAN_SEAFARERS_THROUGH_DESERT(TabletopGameCode.CATAN, "SEAFARERS_THROUGH_DESERT", "항해사: 사막을 지나서", true, 3, 4, "사막 너머 외국 지역 보너스, 14점"),
    CATAN_SEAFARERS_FORGOTTEN_TRIBE(TabletopGameCode.CATAN, "SEAFARERS_FORGOTTEN_TRIBE", "항해사: 잊힌 부족", true, 3, 4, "작은 섬 선물과 13점"),
    CATAN_SEAFARERS_CLOTH(TabletopGameCode.CATAN, "SEAFARERS_CLOTH", "항해사: 카탄에 천을", true, 3, 4, "부족 마을 천 교역과 14점"),
    CATAN_CITIES_KNIGHTS(TabletopGameCode.CATAN, "CITIES_KNIGHTS", "도시와 기사 확장", true, 3, 4, "기사, 도시 발전, 야만인"),
    CATAN_TRADERS_BARBARIANS(TabletopGameCode.CATAN, "TRADERS_BARBARIANS", "상인과 야만인: 항만장", true, 3, 4, "항구 점수와 항만장 2점 보너스"),
    CATAN_TRADERS_BARBARIANS_FIVE_SIX(TabletopGameCode.CATAN, "TRADERS_BARBARIANS_FIVE_SIX", "상인과 야만인: 항만장 5-6인", true, 5, 6, "항만장과 5-6인 짝 플레이어 턴"),
    CATAN_TRADERS_BARBARIANS_FRIENDLY_ROBBER(TabletopGameCode.CATAN, "TRADERS_BARBARIANS_FRIENDLY_ROBBER", "상인과 야만인: 친절한 도둑", true, 3, 4, "2점 이하 플레이어의 생산지를 도둑으로 보호"),
    CATAN_TRADERS_BARBARIANS_FISHERMEN(TabletopGameCode.CATAN, "TRADERS_BARBARIANS_FISHERMEN", "상인과 야만인: 카탄의 낚시꾼", true, 3, 4, "낚시터 생산과 물고기 토큰 보너스"),
    CATAN_TRADERS_BARBARIANS_RIVERS(TabletopGameCode.CATAN, "TRADERS_BARBARIANS_RIVERS", "상인과 야만인 카탄의 강", true, 3, 4, "강가 건설 골드와 부유/빈곤 정착민"),
    CATAN_TRADERS_BARBARIANS_CARAVANS(TabletopGameCode.CATAN, "TRADERS_BARBARIANS_CARAVANS", "상인과 야만인: 대상단", true, 3, 4, "오아시스 낙타 행렬, 입찰, 12점"),
    CATAN_TRADERS_BARBARIANS_BARBARIAN_ATTACK(TabletopGameCode.CATAN, "TRADERS_BARBARIANS_BARBARIAN_ATTACK", "상인과 야만인: 야만인 침공", true, 3, 4, "해안 야만인 점령과 기사 격퇴, 12점"),
    CATAN_EXPLORERS_PIRATES(TabletopGameCode.CATAN, "EXPLORERS_PIRATES", "탐험가와 해적 확장", true, 3, 4, "탐험, 임무, 해적"),

    BLOKUS_BASE(TabletopGameCode.BLOKUS, "BASE", "본게임", false, 2, 4, "20x20 보드, 색상별 21개 조각"),
    BLOKUS_DUO(TabletopGameCode.BLOKUS, "DUO", "듀오", true, 2, 2, "14x14 보드와 중앙 시작점 2개"),
    BLOKUS_TWO_PLAYER(TabletopGameCode.BLOKUS, "TWO_PLAYER", "2인 변형", false, 2, 2, "한 명이 두 색을 조종"),
    BLOKUS_THREE_PLAYER(TabletopGameCode.BLOKUS, "THREE_PLAYER", "3인 변형", false, 3, 3, "남는 색을 번갈아 배치"),
    BLOKUS_TEAM(TabletopGameCode.BLOKUS, "TEAM", "2대2 팀전", false, 4, 4, "마주 보는 색의 점수 합산"),

    MAHE_BASE(TabletopGameCode.MAHE, "BASE", "본게임", false, 2, 7, "거북이 경주와 알 카드"),

    DALMUTI_BASE(TabletopGameCode.DALMUTI, "BASE", "본게임", false, 4, 8, "계급이 바뀌는 클라이밍 카드게임"),
    DALMUTI_STRIPPED_DECK(TabletopGameCode.DALMUTI, "STRIPPED_DECK", "줄인 덱", true, 4, 5, "4-5인 공식 선택 규칙: 낮은 계급 일부 제외"),
    DALMUTI_FIRST_DEAL_REVOLUTION(TabletopGameCode.DALMUTI, "FIRST_DEAL_REVOLUTION", "첫 판 자동 혁명", true, 4, 8, "첫 손은 세금 없이 시작하는 공식 선택 규칙");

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
            if (code.contains("FRIENDLY_ROBBER")) return List.of("친절한 도둑", "초반 보호", "도둑 제한");
            if (code.contains("FISHERMEN")) return List.of("물고기 토큰", "낚시터", "보너스 액션");
            if (code.contains("RIVERS")) return List.of("강", "골드", "부유/빈곤");
            if (code.contains("CARAVANS")) return List.of("낙타", "입찰", "경로 보너스");
            if (code.contains("BARBARIAN_ATTACK")) return List.of("해안 침공", "방어 기사", "격퇴");
            if (code.contains("TRADERS_BARBARIANS")) {
                return List.of("항만장", "항구 점수", code.contains("FIVE_SIX") ? "5~6인" : "3~4인");
            }
            if (code.contains("CLOTH")) return List.of("천 교역", "부족 마을", "14점");
            if (code.contains("FOG")) return List.of("안개 섬", "미탐험 타일", "발견");
            if (code.contains("FOUR_ISLANDS")) return List.of("네 섬", "외국 섬", "13점");
            if (code.contains("THROUGH_DESERT")) return List.of("사막 너머", "외국 지역", "14점");
            if (code.contains("FORGOTTEN_TRIBE")) return List.of("잊힌 부족", "선물 토큰", "13점");
            if (code.contains("SEAFARERS")) return List.of("배", "해상로", "해적");
        }
        if (gameCode == TabletopGameCode.BLOKUS) {
            if ("DUO".equals(code)) return List.of("14x14", "2인 전용", "중앙 시작점");
            if ("TWO_PLAYER".equals(code)) return List.of("2인", "각자 두 색", "점수 합산");
            if ("THREE_PLAYER".equals(code)) return List.of("3인", "공유 초록", "순환 조종");
            if ("TEAM".equals(code)) return List.of("2대2", "마주 보는 색", "팀 점수");
            return List.of("20x20", "21개 조각", "코너 접촉");
        }
        if (gameCode == TabletopGameCode.MAHE) {
            return List.of("2~7인", "거북이 업기", "알 카드");
        }
        if (gameCode == TabletopGameCode.DALMUTI) {
            if ("STRIPPED_DECK".equals(code)) return List.of("4~5인", "낮은 계급 제외", "빠른 손패");
            if ("FIRST_DEAL_REVOLUTION".equals(code)) return List.of("첫 손 세금 없음", "혁명 선택", "공식 선택 규칙");
            return List.of("4~8인", "세금", "혁명");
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

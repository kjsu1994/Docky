package community.game.tabletop.service;

import community.ai.dto.AiChatDto;
import community.ai.service.OllamaChatService;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * 텔레스트레이션 한국어 AI 브레인.
 * - 64종 한국어 제시어 뱅크 (좌석 간 중복 방지)
 * - 실제 제출 이미지의 잉크 밀도·색상군 분석 기반 추측
 * - 봇 성향별 자연스러운 변형(정확파/상상파/유머파) + 선택적 Ollama 1.5초 논블로킹 윤문 보강
 */
final class TelestrationsBotMind {
    private static final long OLLAMA_TIMEOUT_MS = 3_500L;
    private static final long VISION_TIMEOUT_MS = 7_000L;
    private static final ExecutorService OLLAMA_EXECUTOR = Executors.newFixedThreadPool(4, runnable -> {
        Thread thread = new Thread(runnable, "telestrations-ollama");
        thread.setDaemon(true);
        return thread;
    });

    static final List<String> KOREAN_PROMPTS = List.of(
            "달 위에서 라면을 먹는 고양이",
            "비 오는 날 우산 쓴 공룡",
            "커피를 마시는 중세 기사",
            "로켓을 타고 출근하는 펭귄",
            "화산 앞에서 캠핑하는 로봇",
            "무지개 다리를 건너는 강아지",
            "해적선에서 피자를 굽는 문어",
            "눈사람과 눈싸움하는 마법사",
            "잠수함을 운전하는 고양이 선장",
            "숲속 텐트에서 기타 치는 공룡",
            "밤하늘 별을 찍는 우주인",
            "바다 위에서 커피 마시는 로봇",
            "풍선을 타고 날아가는 강아지",
            "빵집에서 케이크를 고르는 마법사",
            "비 오는 도시에서 자전거 타는 펭귄",
            "달나라에서 피크닉하는 탐험가",
            "책을 읽으며 라면 끓이는 기사",
            "무지개 아래에서 사진 찍는 고양이",
            "화산 옆 바다를 항해하는 해적선",
            "눈 오는 밤 카페에서 쉬는 눈사람",
            "우주선을 수리하는 꼬마 로봇",
            "피자를 들고 달리는 배고픈 공룡",
            "우산을 쓰고 바다를 보는 강아지",
            "밤하늘 로켓에 매달린 문어",
            "산 정상에서 기타를 연주하는 마법사",
            "자동차 지붕 위에서 낮잠 자는 고양이",
            "카메라를 든 여행자 펭귄",
            "성 앞에서 칼과 방패를 든 로봇",
            "비 오는 시장에서 빵 사는 탐험가",
            "바닷속 잠수함에서 라면 먹는 우주인",
            "무지개 위에서 풍선 날리는 강아지",
            "겨울 숲속에서 커피 마시는 공룡",
            "달빛 아래 다리를 건너는 마법사",
            "해변에서 피자 파티하는 펭귄",
            "도서관에서 마법 책을 읽는 고양이",
            "로켓 옆에서 텐트 치고 자는 로봇",
            "눈사람에게 우산을 씌워주는 기사",
            "별이 빛나는 밤에 캠핑하는 강아지",
            "바다 위 배에서 기타 치는 문어",
            "화산 앞에서 라면을 후루룩 먹는 탐험가",
            "무지개 다리 위를 달리는 빨간 자동차",
            "카페 창가에서 비를 보는 고양이",
            "우주에서 케이크를 굽는 요리사 로봇",
            "눈 내리는 산에서 스키 타는 펭귄",
            "해적선 돛대에 올라탄 강아지",
            "달 위 빵집에서 크루아상 굽는 마법사",
            "숲속에서 카메라로 공룡을 찍는 탐험가",
            "잠수함 창밖으로 인사하는 문어",
            "비 오는 날 텐트 안에서 커피 마시는 기사",
            "풍선 다발을 든 신난 눈사람",
            "밤 도시 옥상에서 기타 치는 고양이",
            "피자 배달하는 초고속 로켓 로봇",
            "바다 건너 무지개를 쫓는 배",
            "우산 들고 화산을 구경하는 펭귄",
            "책을 쌓아두고 낮잠 자는 마법사",
            "캠핑장 모닥불 옆에서 라면 먹는 강아지",
            "달빛 바다에서 낚시하는 우주인",
            "성 앞 다리를 지키는 꼬마 공룡",
            "자전거를 타고 빵집에 가는 기사",
            "별빛 아래에서 하트 풍선 날리는 로봇",
            "겨울 해변에서 눈사람 만드는 고양이",
            "폭우 속 시장에서 우산 파는 문어",
            "무지개 숲속에서 피크닉하는 펭귄",
            "로켓 발사대 앞에서 사진 찍는 강아지"
    );

    private static final List<String> MINIMAL_INK_GUESSES = List.of(
            "여백의 미가 돋보이는 미니멀 추상화",
            "선 몇 개로 표현한 비밀 암호 낙서",
            "안개 속에 숨어버린 정체불명의 실루엣",
            "초고속 3초 크로키 예술 작품"
    );

    private TelestrationsBotMind() {
    }

    static String pickPrompt(int seatNo, int salt, Set<String> alreadyUsed, TabletopBotProfile profile, OllamaChatService ollamaChatService) {
        int start = Math.floorMod(Objects.hash(seatNo, salt, profile == null ? 0 : profile.archetype), KOREAN_PROMPTS.size());
        String fallback = KOREAN_PROMPTS.get(start);
        for (int offset = 0; offset < KOREAN_PROMPTS.size(); offset++) {
            String candidate = KOREAN_PROMPTS.get((start + offset) % KOREAN_PROMPTS.size());
            if (alreadyUsed == null || !alreadyUsed.contains(candidate)) {
                fallback = candidate;
                break;
            }
        }
        String polished = tryOllamaLine(
                ollamaChatService,
                "한국어 텔레스트레이션(그림 이어그리기) 게임의 재미있고 그림으로 그리기 좋은 짧은 시작 문장 1개만 18자 이내로 출력해. 따옴표나 설명 없이 문장만 출력해. 참고 테마: " + fallback,
                fallback
        );
        if (alreadyUsed != null && alreadyUsed.contains(polished)) {
            return fallback;
        }
        return polished;
    }

    static String generateGuess(String previousTextHint,
                                String previousImageData,
                                int seatNo,
                                int stepNo,
                                TabletopBotProfile profile,
                                OllamaChatService ollamaChatService) {
        ImageFeatures features = analyzeImage(previousImageData);
        int style = Math.floorMod(seatNo + stepNo + (profile == null ? 0 : (int) Math.round(profile.opportunism * 10)), 3);
        // style 0: 정확파, 1: 상상/변형파, 2: 유머/분위기파

        String hint = normalizeCleanText(previousTextHint);

        // 실제 그림이 거의 비어 있는 극단적 미니멀 낙서일 때는 재치 있게 반응
        if (features.valid && features.inkRatio < 0.008) {
            int idx = Math.floorMod(Objects.hash(seatNo, stepNo, hint), MINIMAL_INK_GUESSES.size());
            return MINIMAL_INK_GUESSES.get(idx);
        }

        if (hint.isBlank()) {
            String visionOnly = tryVisionGuess(ollamaChatService, previousImageData, style);
            return visionOnly.isBlank() ? guessFromVisualOnly(features, seatNo, stepNo) : visionOnly;
        }

        // 1순위: 실제 그려진 이미지를 AI 비전(gemini-3.5-flash-lite 등)에 직접 보여주고 텍스트 컨닝 없이 추측
        String visionGuess = tryVisionGuess(ollamaChatService, previousImageData, style);
        if (!visionGuess.isBlank()) {
            return visionGuess;
        }

        // 2순위: 비전 미지원/무응답 시 기존 텍스트 맥락 윤문 또는 결정론적 폴백
        String deterministic = craftDeterministicGuess(hint, features, style, seatNo, stepNo);
        String toneHint = style == 0 ? "핵심을 살려 자연스럽게" : style == 1 ? "살짝 엉뚱하고 귀엽게 비틀어서" : "재치 있고 생생하게";
        String colorContext = features.moodPhrase.isBlank() ? "" : (" 그림 분위기: " + features.moodPhrase + ".");
        return tryOllamaLine(
                ollamaChatService,
                "한국어 그림 이어그리기 게임에서 참가자가 그림을 보고 추측한 짧은 문장 1개를 24자 이내로 써줘. "
                        + toneHint + " 표현하고 따옴표나 설명 없이 문장만 출력해. 원래 단서 맥락: " + hint + colorContext,
                deterministic
        );
    }

    private static String craftDeterministicGuess(String hint, ImageFeatures features, int style, int seatNo, int stepNo) {
        // 영문 테스트/입력인 경우 핵심 의미를 보존하면서 자연스럽게 추측
        if (!containsHangul(hint)) {
            return concise(hint, 72);
        }

        String prefix = "";
        if (!features.moodPhrase.isBlank() && style == 2 && !hint.contains(features.moodKeyword)) {
            prefix = features.moodPhrase + " ";
        }

        if (style == 0) {
            // 정확파: 핵심 주어를 유지하되 자연스러운 관찰 어조
            String[] endings = {" 장면", " 모습", ""};
            String ending = endings[Math.floorMod(seatNo + stepNo, endings.length)];
            return concise(hint + ending, 64);
        }
        if (style == 1) {
            // 상상파: 텔레스트레이션 특유의 귀여운 어휘 변주(Telephone Drift)
            String drifted = applyPlayfulDrift(hint);
            return concise(prefix + drifted, 64);
        }
        // 유머파: 생동감 있는 수식어 결합
        String[] prefixes = {"신나게 ", "열심히 ", "수상하게 ", "진지하게 "};
        String flavor = prefix.isBlank() ? prefixes[Math.floorMod(seatNo + stepNo, prefixes.length)] : prefix;
        if (hint.startsWith(flavor.trim())) {
            return concise(hint, 64);
        }
        return concise(flavor + hint, 64);
    }

    private static String applyPlayfulDrift(String text) {
        String[][] swaps = {
                {"고양이", "아기 호랑이"},
                {"강아지", "신난 멍멍이"},
                {"라면", "뜨끈한 컵라면"},
                {"커피", "아이스 아메리카노"},
                {"우산", "알록달록 우산"},
                {"로켓", "초고속 우주선"},
                {"공룡", "배고픈 티라노"},
                {"펭귄", "뒤뚱거리는 펭귄"},
                {"마법사", "별빛 마법사"},
                {"로봇", "꼬마 로봇"},
                {"피자", "치즈 듬뿍 피자"},
                {"문어", "요리왕 문어"},
                {"눈사람", "미소 짓는 눈사람"},
                {"달 위에서", "우주 달나라에서"},
                {"비 오는 날", "소나기 내리는 날"}
        };
        for (String[] pair : swaps) {
            if (text.contains(pair[0])) {
                return text.replaceFirst(pair[0], pair[1]);
            }
        }
        return "어쩐지 수상한 " + text;
    }

    private static String guessFromVisualOnly(ImageFeatures features, int seatNo, int stepNo) {
        if ("DARK_NIGHT".equals(features.dominantMood)) {
            return "밤하늘 아래에서 펼쳐지는 비밀 모험";
        }
        if ("BLUE_COOL".equals(features.dominantMood)) {
            return "푸른 바다 위를 항해하는 신비한 여행";
        }
        if ("GREEN_NATURE".equals(features.dominantMood)) {
            return "초록 숲속에서 여유롭게 쉬는 친구";
        }
        if ("WARM_ORANGE".equals(features.dominantMood)) {
            return "따뜻한 노을 아래 맛있는 간식 시간";
        }
        int idx = Math.floorMod(Objects.hash(seatNo, stepNo), KOREAN_PROMPTS.size());
        return KOREAN_PROMPTS.get(idx);
    }

    static ImageFeatures analyzeImage(String imageData) {
        if (imageData == null || imageData.isBlank()) {
            return ImageFeatures.EMPTY;
        }
        int comma = imageData.indexOf(',');
        if (comma < 0) {
            return ImageFeatures.EMPTY;
        }
        try {
            byte[] decoded = Base64.getDecoder().decode(imageData.substring(comma + 1).replaceAll("\\s+", ""));
            BufferedImage img = ImageIO.read(new ByteArrayInputStream(decoded));
            if (img == null || img.getWidth() <= 0 || img.getHeight() <= 0) {
                return ImageFeatures.EMPTY;
            }
            int w = img.getWidth();
            int h = img.getHeight();
            int stepX = Math.max(1, w / 40);
            int stepY = Math.max(1, h / 30);
            int total = 0;
            int ink = 0;
            int blue = 0;
            int warm = 0;
            int green = 0;
            int dark = 0;
            for (int y = 0; y < h; y += stepY) {
                for (int x = 0; x < w; x += stepX) {
                    int rgb = img.getRGB(x, y);
                    int r = (rgb >> 16) & 0xff;
                    int g = (rgb >> 8) & 0xff;
                    int b = rgb & 0xff;
                    total++;
                    boolean isPaper = r > 236 && g > 234 && b > 224;
                    if (!isPaper) {
                        ink++;
                        if (r < 70 && g < 75 && b < 110) {
                            dark++;
                        } else if (b > r + 25 && b > g) {
                            blue++;
                        } else if (g > r + 15 && g > b + 15) {
                            green++;
                        } else if (r > b + 35 && r > 150) {
                            warm++;
                        }
                    }
                }
            }
            double ratio = total == 0 ? 0.0 : (double) ink / total;
            String mood = "BALANCED";
            String moodPhrase = "";
            String moodKeyword = "";
            if (dark > ink * 0.42 && ink > 15) {
                mood = "DARK_NIGHT";
                moodPhrase = "밤하늘 아래";
                moodKeyword = "밤";
            } else if (blue >= warm && blue >= green && blue > 12) {
                mood = "BLUE_COOL";
                moodPhrase = "시원한 푸른빛의";
                moodKeyword = "푸른";
            } else if (green >= warm && green > 12) {
                mood = "GREEN_NATURE";
                moodPhrase = "싱그러운 초록빛";
                moodKeyword = "초록";
            } else if (warm > 12) {
                mood = "WARM_ORANGE";
                moodPhrase = "따뜻한 색감의";
                moodKeyword = "따뜻";
            }
            return new ImageFeatures(true, ratio, mood, moodPhrase, moodKeyword);
        } catch (Exception exception) {
            return ImageFeatures.EMPTY;
        }
    }

    private static String tryVisionGuess(OllamaChatService ollamaChatService, String imageData, int style) {
        if (ollamaChatService == null || !ollamaChatService.isEnabled()) {
            return "";
        }
        if (imageData == null || !imageData.startsWith("data:image/")) {
            return "";
        }
        String toneHint = style == 0
                ? "그림에 보이는 대상과 행동을 가장 정확하고 자연스럽게"
                : style == 1
                ? "그림을 보고 살짝 엉뚱하고 귀엽게 상상해서"
                : "그림의 분위기를 살려 재치 있고 생생하게";
        String prompt = "한국어 텔레스트레이션(그림 이어그리기) 게임이야. 첨부된 스케치북 그림만 보고 무엇을 그린 것인지 추측해줘. "
                + toneHint + " 24자 이내의 짧은 한국어 문장 1개만 출력해. 따옴표·설명·부연 없이 문장만 출력해.";
        try {
            CompletableFuture<String> future = CompletableFuture.supplyAsync(() -> {
                AiChatDto.ChatRequest req = new AiChatDto.ChatRequest();
                req.setMessages(List.of(new AiChatDto.Message("user", prompt, List.of(imageData))));
                req.setTemperature(0.65);
                AiChatDto.ChatResponse res = ollamaChatService.chat(req);
                return res == null ? "" : res.getReply();
            }, OLLAMA_EXECUTOR);
            String raw = future.get(VISION_TIMEOUT_MS, TimeUnit.MILLISECONDS);
            return sanitizeOllamaOutput(raw);
        } catch (Exception ignored) {
            return "";
        }
    }

    private static String tryOllamaLine(OllamaChatService ollamaChatService, String prompt, String fallback) {
        if (ollamaChatService == null || !ollamaChatService.isEnabled()) {
            return fallback;
        }
        try {
            CompletableFuture<String> future = CompletableFuture.supplyAsync(() -> {
                AiChatDto.ChatRequest req = new AiChatDto.ChatRequest();
                req.setMessages(List.of(new AiChatDto.Message("user", prompt, null)));
                req.setTemperature(0.75);
                AiChatDto.ChatResponse res = ollamaChatService.chat(req);
                return res == null ? "" : res.getReply();
            }, OLLAMA_EXECUTOR);
            String raw = future.get(OLLAMA_TIMEOUT_MS, TimeUnit.MILLISECONDS);
            String cleaned = sanitizeOllamaOutput(raw);
            return cleaned.isBlank() ? fallback : cleaned;
        } catch (Exception ignored) {
            return fallback;
        }
    }

    private static String sanitizeOllamaOutput(String raw) {
        if (raw == null || raw.isBlank()) {
            return "";
        }
        // Strip <think>...</think> and Gemma 4 <thought>...</thought> blocks
        String stripped = raw.replaceAll("(?is)<(?:think|thought)>.*?</(?:think|thought)>", " ").trim();
        String firstLine = stripped.split("\\r?\\n")[0]
                .replaceAll("^[\"'`\\-•\\d.\\s]+", "")
                .replaceAll("[\"'`]+$", "")
                .replaceAll("\\s+", " ")
                .trim();
        if (firstLine.length() < 3 || firstLine.length() > 48 || !containsHangul(firstLine)) {
            return "";
        }
        return firstLine;
    }

    private static boolean containsHangul(String text) {
        if (text == null) {
            return false;
        }
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c >= 0xAC00 && c <= 0xD7A3) {
                return true;
            }
        }
        return false;
    }

    private static String normalizeCleanText(String text) {
        return text == null ? "" : text.replaceAll("\\s+", " ").trim();
    }

    private static String concise(String text, int maxLen) {
        String normalized = normalizeCleanText(text);
        if (normalized.length() <= maxLen) {
            return normalized;
        }
        return normalized.substring(0, maxLen).trim();
    }

    static final class ImageFeatures {
        static final ImageFeatures EMPTY = new ImageFeatures(false, 0.0, "NONE", "", "");

        final boolean valid;
        final double inkRatio;
        final String dominantMood;
        final String moodPhrase;
        final String moodKeyword;

        ImageFeatures(boolean valid, double inkRatio, String dominantMood, String moodPhrase, String moodKeyword) {
            this.valid = valid;
            this.inkRatio = inkRatio;
            this.dominantMood = dominantMood;
            this.moodPhrase = moodPhrase;
            this.moodKeyword = moodKeyword;
        }
    }
}

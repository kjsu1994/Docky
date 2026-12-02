package community.game.tabletop.service;

import community.ai.dto.AiChatDto;
import community.ai.service.OllamaChatService;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.MemoryCacheImageOutputStream;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.Base64;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * 무치팅(Zero-Text) 스케치북 페인터.
 * 1순위: 로컬 GPU 이미지 생성 서버(SDXL-Turbo) 또는 원격 이미지 모델로 크레파스·그림판 화풍 직접 생성
 *       (한국어 제시어는 LLM으로 짧은 영문 장면 묘사로 번역 후 전달)
 * 2순위: AI API 미연동·무응답 시 기존 3레이어 한국어 시맨틱 씬 페인터로 자동 폴백
 */
final class TelestrationsBotPainter {
    private static final int CANVAS_WIDTH = 480;
    private static final int CANVAS_HEIGHT = 315;
    private static final int MAX_ENCODED_DATA_URL_LENGTH = 145_000;
    private static final long AI_IMAGE_TIMEOUT_MS = 14_000L;
    private static final long TRANSLATE_TIMEOUT_MS = 3_000L;
    private static final Color PAPER_IVORY = new Color(255, 253, 247);
    private static final Color PAPER_DOT = new Color(226, 220, 206);
    private static final Color INK_DARK = new Color(30, 41, 59);
    private static final String FALLBACK_PNG = "data:image/png;base64,"
            + "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+/p9sAAAAASUVORK5CYII=";
    private static final ExecutorService PAINTER_EXECUTOR = Executors.newFixedThreadPool(4, runnable -> {
        Thread thread = new Thread(runnable, "telestrations-painter-ai");
        thread.setDaemon(true);
        return thread;
    });

    private TelestrationsBotPainter() {
    }

    static String renderSketch(String subject, int seatNo, int stepNo, TabletopBotProfile profile) {
        return renderSketch(subject, seatNo, stepNo, profile, null);
    }

    static String renderSketch(
            String subject,
            int seatNo,
            int stepNo,
            TabletopBotProfile profile,
            OllamaChatService ollamaChatService
    ) {
        int style = Math.floorMod(seatNo + (profile == null ? 0 : (int) Math.round(profile.riskTolerance * 10)), 3);

        // 1순위: 로컬 GPU(SDXL-Turbo) 또는 원격 이미지 생성 모델로 크레파스·그림판 화풍 직접 생성
        String aiRaster = tryAiGeneratedSketchbookImage(subject, style, ollamaChatService);
        if (aiRaster != null) {
            return aiRaster;
        }

        // 2순위 (안전 폴백): AI 서버 미실행·미연동·무응답 시 기존 3레이어 Java 2D 시맨틱 페인터
        return renderDeterministicSketch(subject, seatNo, stepNo, profile);
    }

    private static String tryAiGeneratedSketchbookImage(String subject, int style, OllamaChatService ollamaChatService) {
        if (ollamaChatService == null || !ollamaChatService.isImageGenerationEnabled()) {
            return null;
        }
        String cleanSubject = subject == null ? "" : subject.trim();
        if (cleanSubject.isBlank()) {
            return null;
        }
        String englishScene = translateSubjectToEnglishScene(cleanSubject, ollamaChatService);
        String stylePrompt = style == 0
                ? "cute hand-drawn wax crayon doodle on white sketchbook paper, thick colorful crayon strokes, playful amateur party game drawing"
                : style == 1
                ? "charming MS Paint style digital marker doodle on white canvas, bold colorful brush lines, funny simple hand-drawn sketch"
                : "playful colored pencil and oil pastel doodle on warm ivory sketchbook paper, cute simple hand-drawn illustration";
        String prompt = stylePrompt + ", " + englishScene
                + ", centered clear subject, clean white paper background, no text, no letters, no words, no numbers, no watermark";
        try {
            CompletableFuture<byte[]> future = CompletableFuture.supplyAsync(
                    () -> ollamaChatService.generateImageBytes(prompt),
                    PAINTER_EXECUTOR
            );
            byte[] rawBytes = future.get(AI_IMAGE_TIMEOUT_MS, TimeUnit.MILLISECONDS);
            if (rawBytes == null || rawBytes.length < 100) {
                return null;
            }
            BufferedImage source = ImageIO.read(new ByteArrayInputStream(rawBytes));
            if (source == null || source.getWidth() <= 0 || source.getHeight() <= 0) {
                return null;
            }
            BufferedImage fitted = fitToSketchbookCanvas(source);
            return encodeBoundedJpegDataUrl(fitted);
        } catch (Exception ignored) {
            return null;
        }
    }

    private static String translateSubjectToEnglishScene(String koreanSubject, OllamaChatService ollamaChatService) {
        if (ollamaChatService == null || !ollamaChatService.isEnabled()) {
            return koreanSubject;
        }
        // 이미 영문/ASCII 위주면 번역 생략
        boolean hasHangul = false;
        for (int i = 0; i < koreanSubject.length(); i++) {
            char c = koreanSubject.charAt(i);
            if (c >= 0xAC00 && c <= 0xD7A3) {
                hasHangul = true;
                break;
            }
        }
        if (!hasHangul) {
            return koreanSubject;
        }
        try {
            CompletableFuture<String> future = CompletableFuture.supplyAsync(() -> {
                AiChatDto.ChatRequest req = new AiChatDto.ChatRequest();
                req.setMessages(List.of(new AiChatDto.Message(
                        "user",
                        "Translate this Korean drawing game prompt into one concise, vivid English visual scene phrase (under 18 words, no quotes, no explanation): " + koreanSubject,
                        null
                )));
                req.setTemperature(0.3);
                AiChatDto.ChatResponse res = ollamaChatService.chat(req);
                return res == null ? "" : res.getReply();
            }, PAINTER_EXECUTOR);
            String translated = future.get(TRANSLATE_TIMEOUT_MS, TimeUnit.MILLISECONDS);
            if (translated != null) {
                String cleaned = translated.split("\\r?\\n")[0]
                        .replaceAll("^[\"'`\\s]+|[\"'`\\s]+$", "")
                        .trim();
                if (cleaned.length() >= 3 && cleaned.length() <= 160) {
                    return cleaned;
                }
            }
        } catch (Exception ignored) {
            // 번역 실패 시 원문으로 진행
        }
        return koreanSubject;
    }

    private static BufferedImage fitToSketchbookCanvas(BufferedImage source) {
        BufferedImage canvas = new BufferedImage(CANVAS_WIDTH, CANVAS_HEIGHT, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = canvas.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setColor(PAPER_IVORY);
            g.fillRect(0, 0, CANVAS_WIDTH, CANVAS_HEIGHT);

            double srcRatio = (double) source.getWidth() / source.getHeight();
            double dstRatio = (double) CANVAS_WIDTH / CANVAS_HEIGHT;
            int sx = 0, sy = 0, sw = source.getWidth(), sh = source.getHeight();
            if (srcRatio > dstRatio) {
                sw = (int) Math.round(source.getHeight() * dstRatio);
                sx = (source.getWidth() - sw) / 2;
            } else if (srcRatio < dstRatio) {
                sh = (int) Math.round(source.getWidth() / dstRatio);
                sy = (source.getHeight() - sh) / 2;
            }
            g.drawImage(source, 0, 0, CANVAS_WIDTH, CANVAS_HEIGHT, sx, sy, sx + sw, sy + sh, null);
        } finally {
            g.dispose();
        }
        return canvas;
    }

    private static String encodeBoundedJpegDataUrl(BufferedImage image) {
        float[] qualities = {0.82f, 0.68f, 0.52f};
        for (float q : qualities) {
            try {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                Iterator<ImageWriter> writers = ImageIO.getImageWritersByFormatName("jpeg");
                if (writers.hasNext()) {
                    ImageWriter writer = writers.next();
                    try (MemoryCacheImageOutputStream ios = new MemoryCacheImageOutputStream(out)) {
                        writer.setOutput(ios);
                        ImageWriteParam param = writer.getDefaultWriteParam();
                        if (param.canWriteCompressed()) {
                            param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
                            param.setCompressionQuality(q);
                        }
                        writer.write(null, new IIOImage(image, null, null), param);
                    } finally {
                        writer.dispose();
                    }
                } else {
                    ImageIO.write(image, "jpg", out);
                }
                String dataUrl = "data:image/jpeg;base64," + Base64.getEncoder().encodeToString(out.toByteArray());
                if (dataUrl.length() <= MAX_ENCODED_DATA_URL_LENGTH) {
                    return dataUrl;
                }
            } catch (Exception ignored) {
                return null;
            }
        }
        return null;
    }

    private static String renderDeterministicSketch(String subject, int seatNo, int stepNo, TabletopBotProfile profile) {
        try {
            BufferedImage image = new BufferedImage(CANVAS_WIDTH, CANVAS_HEIGHT, BufferedImage.TYPE_INT_RGB);
            Graphics2D g = image.createGraphics();
            try {
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);

                int seed = Math.abs(Objects.hash(subject, seatNo, stepNo));
                int style = Math.floorMod(seatNo + (profile == null ? 0 : (int) Math.round(profile.riskTolerance * 10)), 3);
                // style 0: 세밀파, 1: 추상/파스텔파, 2: 속필/마커파

                Color primary = palettePrimary(seed, style);
                Color accent = paletteAccent(seed, style);
                Color secondary = paletteSecondary(seed, style);

                String lower = subject == null ? "" : subject.toLowerCase(Locale.ROOT);

                // Layer 0: Archival paper canvas & subtle sketchbook texture
                drawPaperBase(g, seed);

                // Layer 1: Sky & Environment Setting
                boolean drewBackdrop = drawEnvironmentLayer(g, lower, seed, primary, accent, secondary);

                // Ground horizon line (organic hand-drawn curve)
                drawHorizon(g, lower, seed);

                // Layer 2: Hero Character / Main Subject
                boolean drewSubject = drawSubjectLayer(g, lower, seed, style, primary, accent, secondary);

                // Layer 3: Action / Prop Overlay
                boolean drewProp = drawPropLayer(g, lower, seed, primary, accent, secondary);

                // If prompt had novel/unmapped words, compose a rich whimsical multi-motif doodle (NO text!)
                if (!drewSubject && !drewProp) {
                    drawWhimsicalFallbackScene(g, seed, style, primary, accent, secondary, !drewBackdrop);
                }

                // Expressive sketchy frame accent for style 2
                if (style == 2) {
                    g.setColor(new Color(148, 163, 184, 90));
                    g.setStroke(new BasicStroke(2.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                    g.drawRoundRect(16, 16, CANVAS_WIDTH - 32, CANVAS_HEIGHT - 32, 22, 22);
                }
            } finally {
                g.dispose();
            }
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            ImageIO.write(image, "png", output);
            return "data:image/png;base64," + Base64.getEncoder().encodeToString(output.toByteArray());
        } catch (Exception exception) {
            return FALLBACK_PNG;
        }
    }

    private static void drawPaperBase(Graphics2D g, int seed) {
        g.setPaint(new GradientPaint(0, 0, PAPER_IVORY, 0, CANVAS_HEIGHT, new Color(246, 239, 225)));
        g.fillRect(0, 0, CANVAS_WIDTH, CANVAS_HEIGHT);
        g.setColor(PAPER_DOT);
        for (int y = 26; y < CANVAS_HEIGHT - 18; y += 26) {
            for (int x = 26; x < CANVAS_WIDTH - 18; x += 26) {
                g.fillOval(x, y, 2, 2);
            }
        }
        // Soft pastel studio wash accents
        g.setColor(new Color(254, 243, 199, 75));
        g.fillOval(18, 22, 180, 110);
        g.setColor(new Color(224, 242, 254, 70));
        g.fillOval(280, 170, 175, 115);
        // Soft paper vignette
        g.setColor(new Color(235, 224, 204, 130));
        g.setStroke(new BasicStroke(6f));
        g.drawRoundRect(8, 8, CANVAS_WIDTH - 16, CANVAS_HEIGHT - 16, 18, 18);
    }

    private static boolean drawEnvironmentLayer(Graphics2D g, String s, int seed, Color primary, Color accent, Color secondary) {
        boolean matched = false;
        boolean night = containsAny(s, "달", "우주", "별", "밤", "야경", "moon", "space", "night", "star");
        boolean rain = containsAny(s, "비", "장마", "소나기", "우산", "rain", "umbrella");
        boolean snow = containsAny(s, "눈", "겨울", "눈사람", "썰매", "snow", "winter");
        boolean sea = containsAny(s, "바다", "해변", "물", "파도", "잠수함", "해적", "배", "문어", "물고기", "sea", "ocean", "beach", "submarine", "ship");
        boolean mountain = containsAny(s, "산", "숲", "캠핑", "등산", "텐트", "나무", "forest", "mountain", "camp");
        boolean rainbow = containsAny(s, "무지개", "rainbow");
        boolean volcano = containsAny(s, "화산", "용암", "불", "volcano", "fire");
        boolean bridge = containsAny(s, "다리", "교량", "bridge");
        boolean sun = containsAny(s, "해", "태양", "아침", "피크닉", "소풍", "낮", "sun", "picnic");
        boolean city = containsAny(s, "도시", "출근", "지하철", "빌딩", "시장", "카페", "city", "market");

        if (night) {
            matched = true;
            g.setPaint(new GradientPaint(0, 0, new Color(30, 41, 82), 0, 215, new Color(67, 56, 130)));
            g.fillRoundRect(16, 16, CANVAS_WIDTH - 32, 200, 18, 18);
            drawCrescentMoon(g, 386, 62, new Color(253, 224, 71), new Color(36, 46, 94));
            drawStar(g, 64, 58, 12, new Color(254, 240, 138));
            drawStar(g, 134, 42, 9, new Color(254, 249, 195));
            drawStar(g, 294, 50, 11, new Color(253, 224, 71));
            drawStar(g, 430, 122, 8, new Color(254, 240, 138));
        } else if (sun || rainbow) {
            matched = true;
            g.setPaint(new GradientPaint(0, 16, new Color(224, 242, 254), 0, 210, PAPER_IVORY));
            g.fillRoundRect(16, 16, CANVAS_WIDTH - 32, 195, 18, 18);
            if (sun) {
                drawSun(g, 405, 68);
            }
        }

        if (rainbow) {
            matched = true;
            Color[] arcColors = {
                    new Color(248, 113, 113, 180),
                    new Color(251, 146, 60, 180),
                    new Color(250, 204, 21, 180),
                    new Color(74, 222, 128, 180),
                    new Color(96, 165, 250, 180),
                    new Color(167, 139, 250, 180)
            };
            for (int i = 0; i < arcColors.length; i++) {
                g.setColor(arcColors[i]);
                g.setStroke(new BasicStroke(7f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g.drawArc(54 + i * 8, 54 + i * 8, 372 - i * 16, 260 - i * 16, 0, 180);
            }
        }

        if (mountain) {
            matched = true;
            g.setColor(new Color(134, 239, 172, 160));
            g.fillPolygon(new int[] {24, 126, 228}, new int[] {230, 96, 230}, 3);
            g.setColor(new Color(74, 222, 128, 175));
            g.fillPolygon(new int[] {254, 368, 458}, new int[] {230, 88, 230}, 3);
            drawPineTree(g, 74, 210, 0.9f);
            drawPineTree(g, 406, 214, 1.0f);
        }

        if (volcano) {
            matched = true;
            g.setColor(new Color(120, 86, 70));
            g.fillPolygon(new int[] {270, 344, 392, 460}, new int[] {235, 102, 102, 235}, 4);
            g.setColor(new Color(249, 115, 22));
            g.fillPolygon(new int[] {340, 368, 396, 376, 362, 350}, new int[] {104, 62, 104, 134, 118, 138}, 6);
            g.setColor(new Color(250, 204, 21));
            g.fillOval(352, 74, 30, 24);
            // Smoke puffs
            g.setColor(new Color(148, 163, 184, 150));
            g.fillOval(334, 34, 42, 26);
            g.fillOval(364, 24, 48, 28);
        }

        if (city) {
            matched = true;
            int[] xs = {32, 86, 340, 392};
            int[] hs = {104, 134, 124, 96};
            for (int i = 0; i < xs.length; i++) {
                g.setColor(night ? new Color(51, 65, 105) : new Color(203, 213, 225));
                g.fillRoundRect(xs[i], 228 - hs[i], 46, hs[i], 6, 6);
                g.setColor(INK_DARK);
                g.setStroke(new BasicStroke(2.2f));
                g.drawRoundRect(xs[i], 228 - hs[i], 46, hs[i], 6, 6);
                g.setColor(night ? new Color(253, 224, 71) : new Color(255, 255, 255));
                for (int wy = 236 - hs[i]; wy < 214; wy += 22) {
                    g.fillRect(xs[i] + 9, wy, 10, 12);
                    g.fillRect(xs[i] + 27, wy, 10, 12);
                }
            }
        }

        if (sea) {
            matched = true;
            g.setPaint(new GradientPaint(0, 198, new Color(56, 189, 248, 190), 0, 298, new Color(14, 116, 144, 210)));
            g.fillRoundRect(18, 198, CANVAS_WIDTH - 36, 98, 16, 16);
            g.setColor(new Color(255, 255, 255, 190));
            g.setStroke(new BasicStroke(3f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            for (int x = 36; x < 410; x += 62) {
                g.drawArc(x, 210, 48, 16, 0, 180);
                g.drawArc(x + 22, 244, 44, 14, 0, 180);
            }
        }

        if (bridge) {
            matched = true;
            g.setColor(accent);
            g.setStroke(new BasicStroke(8f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.drawArc(56, 134, 368, 138, 0, 180);
            g.drawLine(40, 210, 440, 210);
            g.setStroke(new BasicStroke(3.5f));
            for (int x = 96; x <= 384; x += 48) {
                g.drawLine(x, 152, x, 210);
            }
        }

        if (rain) {
            matched = true;
            drawCloud(g, 82, 54, new Color(148, 163, 184));
            drawCloud(g, 290, 48, new Color(148, 163, 184));
            g.setColor(new Color(56, 189, 248, 210));
            g.setStroke(new BasicStroke(3.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            for (int x = 58; x <= 428; x += 34) {
                int dy = (x % 68 == 0) ? 14 : 0;
                g.drawLine(x, 86 + dy, x - 11, 112 + dy);
            }
        }

        if (snow) {
            matched = true;
            g.setColor(new Color(224, 242, 254, 185));
            g.fillRoundRect(18, 218, CANVAS_WIDTH - 36, 78, 22, 22);
            g.setColor(Color.WHITE);
            for (int i = 0; i < 16; i++) {
                int sx = 38 + (i * 29 + seed) % 404;
                int sy = 36 + (i * 47 + seed) % 165;
                g.fillOval(sx, sy, 7, 7);
            }
        }

        return matched;
    }

    private static void drawHorizon(Graphics2D g, String s, int seed) {
        if (containsAny(s, "바다", "잠수함", "해적", "sea", "ocean", "submarine")) {
            return;
        }
        g.setColor(new Color(203, 213, 225, 190));
        g.setStroke(new BasicStroke(3f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        Path2D wave = new Path2D.Double();
        wave.moveTo(28, 238);
        wave.quadTo(150, 232 + (seed % 7), 240, 238);
        wave.quadTo(340, 244 - (seed % 6), 452, 236);
        g.draw(wave);
    }

    private static boolean drawSubjectLayer(Graphics2D g, String s, int seed, int style, Color primary, Color accent, Color secondary) {
        int cx = 210;
        int cy = 178;
        boolean drew = false;

        if (containsAny(s, "고양이", "cat", "야옹")) {
            drawCat(g, cx, cy, primary, accent);
            drew = true;
        } else if (containsAny(s, "강아지", "개", "멍멍", "dog", "puppy")) {
            drawDog(g, cx, cy, new Color(217, 152, 95), accent);
            drew = true;
        } else if (containsAny(s, "공룡", "티라노", "dino", "dinosaur")) {
            drawDino(g, cx, cy, new Color(74, 184, 114), new Color(250, 204, 21));
            drew = true;
        } else if (containsAny(s, "펭귄", "penguin")) {
            drawPenguin(g, cx, cy, new Color(30, 41, 59), new Color(249, 115, 22));
            drew = true;
        } else if (containsAny(s, "문어", "오징어", "물고기", "상어", "고래", "octopus", "fish")) {
            drawOctopus(g, cx, cy, new Color(236, 72, 153), accent);
            drew = true;
        } else if (containsAny(s, "로봇", "robot", "안드로이드")) {
            drawRobot(g, cx, cy, primary, accent);
            drew = true;
        } else if (containsAny(s, "마법사", "마녀", "wizard", "witch")) {
            drawWizard(g, cx, cy, new Color(109, 40, 217), new Color(250, 204, 21));
            drew = true;
        } else if (containsAny(s, "기사", "왕", "공주", "knight", "king")) {
            drawKnight(g, cx, cy, new Color(148, 163, 184), new Color(239, 68, 68));
            drew = true;
        } else if (containsAny(s, "눈사람", "snowman")) {
            drawSnowman(g, cx, cy, accent);
            drew = true;
        } else if (containsAny(s, "로켓", "우주선", "rocket", "spaceship")) {
            drawRocket(g, cx, cy - 10, primary, accent);
            drew = true;
        } else if (containsAny(s, "잠수함", "submarine")) {
            drawSubmarine(g, cx + 20, cy + 12, new Color(239, 68, 68), new Color(250, 204, 21));
            drew = true;
        } else if (containsAny(s, "해적선", "배", "요트", "ship", "boat", "pirate")) {
            drawShip(g, cx + 10, cy + 6, new Color(146, 64, 14), accent);
            drew = true;
        } else if (containsAny(s, "자동차", "버스", "트럭", "자전거", "car", "bus", "bike")) {
            drawCar(g, cx + 12, cy + 16, primary, accent);
            drew = true;
        } else if (containsAny(s, "빵집", "집", "카페", "성", "시장", "bakery", "house", "castle", "market")) {
            drawHouseShop(g, cx + 12, cy, primary, accent);
            drew = true;
        } else if (containsAny(s, "탐험가", "우주인", "요리사", "사람", "아이", "학생", "선생님", "할아버지", "할머니", "astronaut", "chef", "person")) {
            drawExplorerPerson(g, cx, cy, primary, accent, containsAny(s, "우주", "달", "astronaut"));
            drew = true;
        }

        // Secondary vehicle combo (e.g., "로켓을 타고 출근하는 펭귄")
        if (drew && containsAny(s, "로켓", "우주선", "rocket") && !containsAny(s, "잠수함") && !isOnlyRocket(s)) {
            drawRocket(g, 360, 140, secondary, accent);
        }
        return drew;
    }

    private static boolean drawPropLayer(Graphics2D g, String s, int seed, Color primary, Color accent, Color secondary) {
        boolean drew = false;
        int px = 330;
        int py = 200;

        if (containsAny(s, "라면", "국수", "우동", "스프", "ramen", "noodle")) {
            drawRamenBowl(g, px, py);
            drew = true;
        }
        if (containsAny(s, "피자", "빵", "케이크", "도넛", "햄버거", "pizza", "cake", "bread", "bakery")) {
            drawPizzaOrCake(g, px - (drew ? 210 : 0), py + 6);
            drew = true;
        }
        if (containsAny(s, "커피", "라떼", "차", "카페", "coffee", "tea")) {
            drawCoffeeMug(g, px, py + 4);
            drew = true;
        }
        if (containsAny(s, "우산", "umbrella")) {
            drawUmbrella(g, 210, 96, new Color(244, 63, 94));
            drew = true;
        }
        if (containsAny(s, "기타", "음악", "노래", "피아노", "드럼", "guitar", "music")) {
            drawMusicNotes(g, 324, 128, accent);
            drew = true;
        }
        if (containsAny(s, "책", "공부", "도서관", "book")) {
            drawOpenBook(g, px, py + 8);
            drew = true;
        }
        if (containsAny(s, "칼", "검", "방패", "sword", "shield")) {
            drawSwordAndShield(g, 108, 190);
            drew = true;
        }
        if (containsAny(s, "풍선", "하트", "사랑", "선물", "balloon", "heart")) {
            drawBalloons(g, 354, 114);
            drew = true;
        }
        if (containsAny(s, "카메라", "사진", "camera")) {
            drawCamera(g, px, py);
            drew = true;
        }
        if (containsAny(s, "텐트", "캠핑", "피크닉", "소풍", "tent", "picnic", "camp")) {
            drawTent(g, 112, 206, accent);
            drew = true;
        }
        return drew;
    }

    private static void drawWhimsicalFallbackScene(Graphics2D g, int seed, int style, Color primary, Color accent, Color secondary, boolean addSky) {
        if (addSky) {
            drawSun(g, 396, 66);
            drawCloud(g, 88, 62, new Color(226, 232, 240));
        }
        int kind = seed % 4;
        if (kind == 0) {
            drawCat(g, 190, 178, primary, accent);
            drawBalloons(g, 336, 118);
        } else if (kind == 1) {
            drawExplorerPerson(g, 195, 176, primary, accent, false);
            drawCoffeeMug(g, 332, 204);
        } else if (kind == 2) {
            drawRobot(g, 195, 176, primary, accent);
            drawMusicNotes(g, 330, 128, secondary);
        } else {
            drawHouseShop(g, 210, 178, primary, accent);
            drawPineTree(g, 378, 212, 0.95f);
        }
    }

    // ---- Hand-Drawn Motif Primitives (Zero Text!) ----

    private static void drawCat(Graphics2D g, int cx, int cy, Color coat, Color accent) {
        // Tail
        g.setColor(coat);
        g.setStroke(new BasicStroke(10f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.drawArc(cx + 26, cy - 10, 56, 56, -40, 175);
        // Body
        fillOutlinedOval(g, cx - 38, cy - 8, 76, 66, coat);
        // Head
        fillOutlinedOval(g, cx - 36, cy - 64, 72, 62, coat);
        // Ears
        g.setColor(coat);
        g.fillPolygon(new int[] {cx - 32, cx - 26, cx - 8}, new int[] {cy - 52, cy - 86, cy - 60}, 3);
        g.fillPolygon(new int[] {cx + 8, cx + 26, cx + 32}, new int[] {cy - 60, cy - 86, cy - 52}, 3);
        g.setColor(INK_DARK);
        g.setStroke(new BasicStroke(3f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.drawPolygon(new int[] {cx - 32, cx - 26, cx - 8}, new int[] {cy - 52, cy - 86, cy - 60}, 3);
        g.drawPolygon(new int[] {cx + 8, cx + 26, cx + 32}, new int[] {cy - 60, cy - 86, cy - 52}, 3);
        // Eyes & whiskers
        g.setColor(INK_DARK);
        g.fillOval(cx - 18, cy - 42, 9, 11);
        g.fillOval(cx + 9, cy - 42, 9, 11);
        g.setColor(Color.WHITE);
        g.fillOval(cx - 16, cy - 40, 3, 3);
        g.fillOval(cx + 11, cy - 40, 3, 3);
        g.setColor(accent);
        g.fillPolygon(new int[] {cx - 5, cx + 5, cx}, new int[] {cy - 28, cy - 28, cy - 22}, 3);
        g.setColor(INK_DARK);
        g.setStroke(new BasicStroke(2.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.drawLine(cx - 42, cy - 30, cx - 20, cy - 27);
        g.drawLine(cx - 42, cy - 22, cx - 20, cy - 23);
        g.drawLine(cx + 20, cy - 27, cx + 42, cy - 30);
        g.drawLine(cx + 20, cy - 23, cx + 42, cy - 22);
    }

    private static void drawDog(Graphics2D g, int cx, int cy, Color coat, Color collar) {
        fillOutlinedOval(g, cx - 42, cy - 6, 84, 62, coat);
        // Floppy ears
        fillOutlinedOval(g, cx - 48, cy - 54, 24, 46, coat.darker());
        fillOutlinedOval(g, cx + 24, cy - 54, 24, 46, coat.darker());
        // Head
        fillOutlinedOval(g, cx - 34, cy - 64, 68, 60, coat);
        // Collar
        g.setColor(collar);
        g.fillRoundRect(cx - 26, cy - 8, 52, 12, 8, 8);
        // Eyes & Snout
        g.setColor(INK_DARK);
        g.fillOval(cx - 16, cy - 44, 8, 9);
        g.fillOval(cx + 8, cy - 44, 8, 9);
        fillOutlinedOval(g, cx - 14, cy - 32, 28, 18, new Color(254, 243, 199));
        g.setColor(INK_DARK);
        g.fillOval(cx - 6, cy - 30, 12, 8);
    }

    private static void drawDino(Graphics2D g, int cx, int cy, Color body, Color belly) {
        // Tail
        g.setColor(body);
        g.fillPolygon(new int[] {cx - 90, cx - 20, cx - 20}, new int[] {cy + 34, cy + 10, cy + 48}, 3);
        // Body & Neck & Head
        fillOutlinedOval(g, cx - 36, cy - 10, 78, 66, body);
        fillOutlinedRoundRect(g, cx + 6, cy - 72, 34, 68, 16, body);
        fillOutlinedRoundRect(g, cx + 10, cy - 84, 58, 36, 16, body);
        // Belly
        g.setColor(belly);
        g.fillOval(cx - 12, cy + 4, 38, 44);
        // Spikes
        g.setColor(belly);
        for (int i = 0; i < 4; i++) {
            int sy = cy - 68 + i * 18;
            g.fillPolygon(new int[] {cx - 4, cx + 8, cx + 8}, new int[] {sy + 6, sy, sy + 12}, 3);
        }
        g.setColor(INK_DARK);
        g.fillOval(cx + 42, cy - 74, 8, 8);
        g.drawLine(cx + 38, cy - 58, cx + 62, cy - 58);
    }

    private static void drawPenguin(Graphics2D g, int cx, int cy, Color dark, Color beak) {
        fillOutlinedOval(g, cx - 38, cy - 58, 76, 114, dark);
        g.setColor(Color.WHITE);
        g.fillOval(cx - 24, cy - 28, 48, 76);
        g.fillOval(cx - 18, cy - 46, 15, 16);
        g.fillOval(cx + 3, cy - 46, 15, 16);
        g.setColor(INK_DARK);
        g.fillOval(cx - 13, cy - 42, 6, 7);
        g.fillOval(cx + 7, cy - 42, 6, 7);
        g.setColor(beak);
        g.fillPolygon(new int[] {cx - 9, cx + 9, cx}, new int[] {cy - 28, cy - 28, cy - 16}, 3);
        g.fillOval(cx - 28, cy + 46, 22, 12);
        g.fillOval(cx + 6, cy + 46, 22, 12);
    }

    private static void drawOctopus(Graphics2D g, int cx, int cy, Color body, Color spots) {
        g.setColor(body);
        g.setStroke(new BasicStroke(11f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        for (int i = -2; i <= 2; i++) {
            g.drawArc(cx + i * 24 - 16, cy + 8, 32, 48, 180, 170);
        }
        fillOutlinedOval(g, cx - 44, cy - 52, 88, 78, body);
        g.setColor(Color.WHITE);
        g.fillOval(cx - 22, cy - 24, 18, 20);
        g.fillOval(cx + 4, cy - 24, 18, 20);
        g.setColor(INK_DARK);
        g.fillOval(cx - 16, cy - 18, 8, 9);
        g.fillOval(cx + 10, cy - 18, 8, 9);
        g.setColor(spots);
        g.fillOval(cx - 30, cy - 40, 12, 10);
        g.fillOval(cx + 18, cy - 42, 10, 9);
    }

    private static void drawRobot(Graphics2D g, int cx, int cy, Color metal, Color glow) {
        g.setColor(INK_DARK);
        g.setStroke(new BasicStroke(4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.drawLine(cx, cy - 66, cx, cy - 88);
        fillOutlinedOval(g, cx - 10, cy - 102, 20, 18, glow);
        fillOutlinedRoundRect(g, cx - 44, cy - 66, 88, 62, 16, metal);
        fillOutlinedRoundRect(g, cx - 34, cy, 68, 56, 14, metal.darker());
        g.setColor(Color.WHITE);
        g.fillOval(cx - 26, cy - 46, 18, 18);
        g.fillOval(cx + 8, cy - 46, 18, 18);
        g.setColor(glow);
        g.fillOval(cx - 21, cy - 41, 8, 8);
        g.fillOval(cx + 13, cy - 41, 8, 8);
        g.setColor(INK_DARK);
        g.drawRoundRect(cx - 20, cy - 20, 40, 8, 4, 4);
    }

    private static void drawWizard(Graphics2D g, int cx, int cy, Color robe, Color stars) {
        fillOutlinedRoundRect(g, cx - 38, cy - 4, 76, 66, 24, robe);
        fillOutlinedOval(g, cx - 26, cy - 52, 52, 50, new Color(254, 215, 170));
        // Beard
        g.setColor(new Color(241, 245, 249));
        g.fillPolygon(new int[] {cx - 22, cx + 22, cx}, new int[] {cy - 14, cy - 14, cy + 28}, 3);
        // Pointy hat
        g.setColor(robe);
        g.fillPolygon(new int[] {cx - 42, cx, cx + 42}, new int[] {cy - 44, cy - 108, cy - 44}, 3);
        g.setColor(INK_DARK);
        g.setStroke(new BasicStroke(3f));
        g.drawPolygon(new int[] {cx - 42, cx, cx + 42}, new int[] {cy - 44, cy - 108, cy - 44}, 3);
        drawStar(g, cx, cy - 68, 9, stars);
        // Wand
        g.setColor(new Color(146, 64, 14));
        g.setStroke(new BasicStroke(5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.drawLine(cx + 36, cy + 16, cx + 72, cy - 28);
        drawStar(g, cx + 76, cy - 34, 11, stars);
    }

    private static void drawKnight(Graphics2D g, int cx, int cy, Color armor, Color plume) {
        fillOutlinedRoundRect(g, cx - 34, cy - 4, 68, 64, 16, armor);
        fillOutlinedRoundRect(g, cx - 28, cy - 62, 56, 56, 18, armor.brighter());
        // Plume
        g.setColor(plume);
        g.fillArc(cx - 22, cy - 88, 44, 34, 0, 180);
        // Visor slit
        g.setColor(INK_DARK);
        g.fillRoundRect(cx - 18, cy - 40, 36, 10, 4, 4);
        // Crown accent
        g.setColor(new Color(250, 204, 21));
        g.fillPolygon(new int[] {cx - 20, cx - 12, cx, cx + 12, cx + 20, cx + 20, cx - 20},
                new int[] {cy - 60, cy - 76, cy - 64, cy - 76, cy - 60, cy - 54, cy - 54}, 7);
    }

    private static void drawSnowman(Graphics2D g, int cx, int cy, Color scarf) {
        fillOutlinedOval(g, cx - 40, cy - 2, 80, 66, Color.WHITE);
        fillOutlinedOval(g, cx - 28, cy - 54, 56, 54, Color.WHITE);
        g.setColor(scarf);
        g.fillRoundRect(cx - 26, cy - 6, 52, 12, 6, 6);
        g.fillRoundRect(cx + 12, cy + 2, 12, 28, 6, 6);
        g.setColor(new Color(249, 115, 22));
        g.fillPolygon(new int[] {cx, cx + 24, cx}, new int[] {cy - 30, cy - 24, cy - 20}, 3);
        g.setColor(INK_DARK);
        g.fillOval(cx - 12, cy - 40, 6, 6);
        g.fillOval(cx + 6, cy - 40, 6, 6);
        g.fillOval(cx - 3, cy + 16, 7, 7);
        g.fillOval(cx - 3, cy + 32, 7, 7);
    }

    private static void drawRocket(Graphics2D g, int cx, int cy, Color hull, Color accent) {
        g.setColor(accent);
        g.fillPolygon(new int[] {cx - 26, cx - 48, cx - 22}, new int[] {cy + 20, cy + 54, cy + 44}, 3);
        g.fillPolygon(new int[] {cx + 26, cx + 48, cx + 22}, new int[] {cy + 20, cy + 54, cy + 44}, 3);
        g.setColor(new Color(251, 146, 60));
        g.fillPolygon(new int[] {cx - 16, cx, cx + 16}, new int[] {cy + 40, cy + 80, cy + 40}, 3);
        fillOutlinedOval(g, cx - 28, cy - 58, 56, 102, hull);
        fillOutlinedOval(g, cx - 14, cy - 24, 28, 28, new Color(224, 242, 254));
    }

    private static void drawSubmarine(Graphics2D g, int cx, int cy, Color hull, Color accent) {
        fillOutlinedRoundRect(g, cx - 18, cy - 56, 44, 30, 10, accent);
        fillOutlinedRoundRect(g, cx - 92, cy - 30, 184, 62, 32, hull);
        g.setColor(accent);
        g.fillPolygon(new int[] {cx + 90, cx + 124, cx + 90}, new int[] {cy - 14, cy + 2, cy + 20}, 3);
        for (int x = cx - 54; x <= cx + 42; x += 48) {
            fillOutlinedOval(g, x, cy - 12, 24, 24, new Color(224, 242, 254));
        }
    }

    private static void drawShip(Graphics2D g, int cx, int cy, Color wood, Color sail) {
        g.setColor(INK_DARK);
        g.setStroke(new BasicStroke(5f));
        g.drawLine(cx, cy - 72, cx, cy + 12);
        g.setColor(sail);
        g.fillPolygon(new int[] {cx + 4, cx + 68, cx + 4}, new int[] {cy - 68, cy - 20, cy - 6}, 3);
        g.setColor(Color.WHITE);
        g.fillPolygon(new int[] {cx - 4, cx - 54, cx - 4}, new int[] {cy - 54, cy - 12, cy - 6}, 3);
        g.setColor(wood);
        g.fillPolygon(new int[] {cx - 76, cx + 76, cx + 54, cx - 54}, new int[] {cy + 4, cy + 4, cy + 44, cy + 44}, 4);
        g.setColor(INK_DARK);
        g.setStroke(new BasicStroke(3f));
        g.drawPolygon(new int[] {cx - 76, cx + 76, cx + 54, cx - 54}, new int[] {cy + 4, cy + 4, cy + 44, cy + 44}, 4);
    }

    private static void drawCar(Graphics2D g, int cx, int cy, Color body, Color accent) {
        fillOutlinedRoundRect(g, cx - 56, cy - 42, 112, 42, 18, body);
        fillOutlinedRoundRect(g, cx - 84, cy - 12, 168, 44, 16, body);
        g.setColor(new Color(224, 242, 254));
        g.fillRoundRect(cx - 44, cy - 34, 38, 22, 8, 8);
        g.fillRoundRect(cx + 4, cy - 34, 38, 22, 8, 8);
        fillOutlinedOval(g, cx - 60, cy + 16, 32, 32, INK_DARK);
        fillOutlinedOval(g, cx + 28, cy + 16, 32, 32, INK_DARK);
        g.setColor(accent);
        g.fillOval(cx - 50, cy + 26, 12, 12);
        g.fillOval(cx + 38, cy + 26, 12, 12);
    }

    private static void drawHouseShop(Graphics2D g, int cx, int cy, Color wall, Color roof) {
        fillOutlinedRoundRect(g, cx - 66, cy - 26, 132, 86, 12, Color.WHITE);
        g.setColor(roof);
        g.fillPolygon(new int[] {cx - 78, cx, cx + 78}, new int[] {cy - 22, cy - 82, cy - 22}, 3);
        g.setColor(INK_DARK);
        g.setStroke(new BasicStroke(3f));
        g.drawPolygon(new int[] {cx - 78, cx, cx + 78}, new int[] {cy - 22, cy - 82, cy - 22}, 3);
        fillOutlinedRoundRect(g, cx - 18, cy + 10, 36, 50, 8, wall);
        fillOutlinedRoundRect(g, cx - 52, cy - 8, 24, 24, 6, new Color(254, 240, 138));
        fillOutlinedRoundRect(g, cx + 28, cy - 8, 24, 24, 6, new Color(254, 240, 138));
    }

    private static void drawExplorerPerson(Graphics2D g, int cx, int cy, Color outfit, Color accent, boolean helmet) {
        fillOutlinedRoundRect(g, cx - 30, cy - 6, 60, 64, 20, outfit);
        fillOutlinedOval(g, cx - 26, cy - 60, 52, 52, new Color(254, 215, 170));
        if (helmet) {
            g.setColor(new Color(224, 242, 254, 150));
            g.fillOval(cx - 34, cy - 68, 68, 68);
            g.setColor(INK_DARK);
            g.setStroke(new BasicStroke(3f));
            g.drawOval(cx - 34, cy - 68, 68, 68);
        }
        g.setColor(INK_DARK);
        g.fillOval(cx - 12, cy - 40, 7, 8);
        g.fillOval(cx + 6, cy - 40, 7, 8);
        g.setStroke(new BasicStroke(2.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.drawArc(cx - 10, cy - 30, 20, 12, 200, 140);
        g.setColor(accent);
        g.fillRoundRect(cx - 24, cy + 14, 48, 12, 6, 6);
    }

    private static void drawRamenBowl(Graphics2D g, int cx, int cy) {
        // Steam wisps
        g.setColor(new Color(148, 163, 184, 190));
        g.setStroke(new BasicStroke(3f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        for (int dx = -18; dx <= 18; dx += 18) {
            g.drawArc(cx + dx - 6, cy - 52, 12, 24, 90, 180);
        }
        // Bowl
        g.setColor(new Color(239, 68, 68));
        g.fillArc(cx - 46, cy - 24, 92, 68, 180, 180);
        g.setColor(new Color(253, 224, 71));
        g.fillOval(cx - 42, cy - 16, 84, 24);
        // Chopsticks
        g.setColor(new Color(120, 53, 15));
        g.setStroke(new BasicStroke(4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.drawLine(cx - 8, cy - 8, cx + 52, cy - 46);
        g.drawLine(cx + 4, cy - 4, cx + 58, cy - 34);
    }

    private static void drawPizzaOrCake(Graphics2D g, int cx, int cy) {
        g.setColor(new Color(251, 191, 36));
        g.fillPolygon(new int[] {cx - 34, cx + 38, cx}, new int[] {cy - 22, cy - 16, cy + 38}, 3);
        g.setColor(new Color(180, 83, 9));
        g.setStroke(new BasicStroke(7f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.drawLine(cx - 34, cy - 22, cx + 38, cy - 16);
        g.setColor(new Color(220, 38, 38));
        g.fillOval(cx - 12, cy - 10, 12, 12);
        g.fillOval(cx + 6, cy - 6, 11, 11);
        g.fillOval(cx - 4, cy + 8, 10, 10);
    }

    private static void drawCoffeeMug(Graphics2D g, int cx, int cy) {
        g.setColor(INK_DARK);
        g.setStroke(new BasicStroke(5f));
        g.drawArc(cx + 12, cy - 14, 28, 30, -90, 180);
        fillOutlinedRoundRect(g, cx - 24, cy - 22, 46, 48, 10, new Color(254, 243, 199));
        g.setColor(new Color(120, 53, 15));
        g.fillOval(cx - 20, cy - 20, 38, 12);
        g.setColor(new Color(148, 163, 184, 180));
        g.setStroke(new BasicStroke(2.8f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.drawArc(cx - 10, cy - 46, 10, 20, 90, 180);
        g.drawArc(cx + 4, cy - 48, 10, 20, 90, 180);
    }

    private static void drawUmbrella(Graphics2D g, int cx, int cy, Color canopy) {
        g.setColor(INK_DARK);
        g.setStroke(new BasicStroke(4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.drawLine(cx, cy - 8, cx, cy + 52);
        g.drawArc(cx - 12, cy + 44, 12, 12, 180, 180);
        g.setColor(canopy);
        g.fillArc(cx - 56, cy - 34, 112, 68, 0, 180);
        g.setColor(INK_DARK);
        g.setStroke(new BasicStroke(3f));
        g.drawArc(cx - 56, cy - 34, 112, 68, 0, 180);
    }

    private static void drawMusicNotes(Graphics2D g, int cx, int cy, Color noteColor) {
        g.setColor(noteColor);
        g.fillOval(cx - 22, cy + 16, 18, 14);
        g.fillOval(cx + 12, cy + 6, 18, 14);
        g.setStroke(new BasicStroke(4.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.drawLine(cx - 6, cy + 20, cx - 6, cy - 24);
        g.drawLine(cx + 28, cy + 10, cx + 28, cy - 34);
        g.drawLine(cx - 6, cy - 24, cx + 28, cy - 34);
    }

    private static void drawOpenBook(Graphics2D g, int cx, int cy) {
        fillOutlinedRoundRect(g, cx - 44, cy - 18, 44, 38, 6, Color.WHITE);
        fillOutlinedRoundRect(g, cx, cy - 18, 44, 38, 6, Color.WHITE);
        g.setColor(new Color(148, 163, 184));
        g.setStroke(new BasicStroke(2.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        for (int dy = -6; dy <= 10; dy += 8) {
            g.drawLine(cx - 34, cy + dy, cx - 10, cy + dy);
            g.drawLine(cx + 10, cy + dy, cx + 34, cy + dy);
        }
    }

    private static void drawSwordAndShield(Graphics2D g, int cx, int cy) {
        g.setColor(new Color(148, 163, 184));
        g.setStroke(new BasicStroke(6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.drawLine(cx - 12, cy + 26, cx + 28, cy - 42);
        g.setColor(new Color(234, 179, 8));
        g.drawLine(cx - 20, cy + 6, cx + 4, cy + 20);
    }

    private static void drawBalloons(Graphics2D g, int cx, int cy) {
        g.setColor(new Color(100, 116, 139));
        g.setStroke(new BasicStroke(2.2f));
        g.drawLine(cx - 10, cy + 18, cx, cy + 68);
        g.drawLine(cx + 18, cy + 26, cx, cy + 68);
        fillOutlinedOval(g, cx - 32, cy - 28, 44, 52, new Color(244, 63, 94));
        fillOutlinedOval(g, cx - 2, cy - 16, 40, 48, new Color(56, 189, 248));
    }

    private static void drawCamera(Graphics2D g, int cx, int cy) {
        fillOutlinedRoundRect(g, cx - 36, cy - 20, 72, 46, 12, INK_DARK);
        fillOutlinedOval(g, cx - 15, cy - 11, 30, 30, new Color(56, 189, 248));
        g.setColor(new Color(250, 204, 21));
        g.fillOval(cx + 18, cy - 14, 10, 10);
    }

    private static void drawTent(Graphics2D g, int cx, int cy, Color color) {
        g.setColor(color);
        g.fillPolygon(new int[] {cx - 56, cx, cx + 56}, new int[] {cy + 26, cy - 42, cy + 26}, 3);
        g.setColor(INK_DARK);
        g.fillPolygon(new int[] {cx - 16, cx, cx + 16}, new int[] {cy + 26, cy - 4, cy + 26}, 3);
        g.setStroke(new BasicStroke(3f));
        g.drawPolygon(new int[] {cx - 56, cx, cx + 56}, new int[] {cy + 26, cy - 42, cy + 26}, 3);
    }

    private static void drawSun(Graphics2D g, int cx, int cy) {
        g.setColor(new Color(253, 224, 71));
        g.fillOval(cx - 24, cy - 24, 48, 48);
        g.setColor(new Color(245, 158, 11));
        g.setStroke(new BasicStroke(3.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        for (int i = 0; i < 8; i++) {
            double rad = Math.toRadians(i * 45);
            g.drawLine((int) (cx + Math.cos(rad) * 30), (int) (cy + Math.sin(rad) * 30),
                    (int) (cx + Math.cos(rad) * 40), (int) (cy + Math.sin(rad) * 40));
        }
    }

    private static void drawCrescentMoon(Graphics2D g, int cx, int cy, Color moonColor, Color cutColor) {
        g.setColor(moonColor);
        g.fillOval(cx - 26, cy - 26, 52, 52);
        g.setColor(cutColor);
        g.fillOval(cx - 12, cy - 30, 48, 52);
    }

    private static void drawCloud(Graphics2D g, int cx, int cy, Color fill) {
        g.setColor(fill);
        g.fillOval(cx - 34, cy - 12, 36, 28);
        g.fillOval(cx - 14, cy - 24, 42, 36);
        g.fillOval(cx + 12, cy - 12, 34, 28);
    }

    private static void drawPineTree(Graphics2D g, int cx, int baseY, float scale) {
        int trunkW = Math.round(12 * scale);
        int trunkH = Math.round(24 * scale);
        g.setColor(new Color(120, 53, 15));
        g.fillRect(cx - trunkW / 2, baseY - trunkH, trunkW, trunkH);
        g.setColor(new Color(22, 163, 74));
        int w1 = Math.round(32 * scale);
        g.fillPolygon(new int[] {cx - w1, cx, cx + w1}, new int[] {baseY - trunkH + 4, baseY - Math.round(78 * scale), baseY - trunkH + 4}, 3);
    }

    private static void drawStar(Graphics2D g, int cx, int cy, int r, Color color) {
        int[] xs = new int[10];
        int[] ys = new int[10];
        for (int i = 0; i < 10; i++) {
            double angle = Math.toRadians(-90 + i * 36);
            int radius = i % 2 == 0 ? r : Math.max(3, r / 2);
            xs[i] = cx + (int) Math.round(Math.cos(angle) * radius);
            ys[i] = cy + (int) Math.round(Math.sin(angle) * radius);
        }
        g.setColor(color);
        g.fillPolygon(xs, ys, 10);
    }

    private static void fillOutlinedOval(Graphics2D g, int x, int y, int w, int h, Color fill) {
        g.setColor(fill);
        g.fillOval(x, y, w, h);
        g.setColor(INK_DARK);
        g.setStroke(new BasicStroke(3f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.drawOval(x, y, w, h);
    }

    private static void fillOutlinedRoundRect(Graphics2D g, int x, int y, int w, int h, int arc, Color fill) {
        g.setColor(fill);
        g.fillRoundRect(x, y, w, h, arc, arc);
        g.setColor(INK_DARK);
        g.setStroke(new BasicStroke(3f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.drawRoundRect(x, y, w, h, arc, arc);
    }

    private static boolean containsAny(String haystack, String... needles) {
        if (haystack == null || haystack.isEmpty()) {
            return false;
        }
        for (String needle : needles) {
            if (haystack.contains(needle)) {
                return true;
            }
        }
        return false;
    }

    private static boolean isOnlyRocket(String s) {
        return !containsAny(s, "고양이", "강아지", "공룡", "펭귄", "문어", "로봇", "마법사", "기사", "눈사람", "탐험가", "우주인");
    }

    private static Color palettePrimary(int seed, int style) {
        Color[] colors = style == 1
                ? new Color[] {new Color(244, 114, 182), new Color(56, 189, 248), new Color(251, 146, 60), new Color(167, 139, 250)}
                : new Color[] {new Color(59, 130, 246), new Color(249, 115, 22), new Color(16, 185, 129), new Color(139, 92, 246), new Color(239, 68, 68)};
        return colors[seed % colors.length];
    }

    private static Color paletteAccent(int seed, int style) {
        Color[] colors = new Color[] {new Color(245, 158, 11), new Color(244, 63, 94), new Color(20, 184, 166), new Color(236, 72, 153)};
        return colors[(seed / 7) % colors.length];
    }

    private static Color paletteSecondary(int seed, int style) {
        Color[] colors = new Color[] {new Color(99, 102, 241), new Color(14, 165, 233), new Color(234, 179, 8), new Color(34, 197, 94)};
        return colors[(seed / 13) % colors.length];
    }
}

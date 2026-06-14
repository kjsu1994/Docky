package community.game.tabletop.service;

import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;
import community.game.tabletop.dto.TabletopGameRoomDto;
import community.game.tabletop.entity.TabletopGameCode;
import community.game.tabletop.entity.TabletopGameVariant;
import org.springframework.stereotype.Component;

import javax.imageio.ImageIO;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.stream.Collectors;

@Component
public class TelestrationsRules {
    private static final int MAX_TEXT_LENGTH = 120;
    private static final int MAX_IMAGE_DATA_LENGTH = 160_000;
    private static final String FALLBACK_BOT_IMAGE_DATA = "data:image/png;base64,"
            + "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+/p9sAAAAASUVORK5CYII=";

    public State newGame(TabletopGameVariant variant, int playerCount) {
        TabletopGameVariant effectiveVariant = variant == null ? TabletopGameVariant.TELESTRATIONS_BASE : variant;
        if (effectiveVariant.getGameCode() != TabletopGameCode.TELESTRATIONS
                || playerCount < effectiveVariant.getMinPlayers()
                || playerCount > effectiveVariant.getMaxPlayers()) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        State state = new State();
        state.game = "TELESTRATIONS";
        state.variantCode = effectiveVariant.getCode();
        state.variantName = effectiveVariant.getDisplayName();
        state.playerCount = playerCount;
        state.totalSteps = playerCount;
        state.currentStep = 0;
        state.phase = "PROMPT";
        for (int seatNo = 1; seatNo <= playerCount; seatNo++) {
            Book book = new Book();
            book.ownerSeatNo = seatNo;
            state.books.add(book);
        }
        addEvent(state, "GAME_STARTED", 0, "각자 시작 문장을 적습니다.");
        return state;
    }

    public State newGame(TabletopGameVariant variant, int playerCount, List<Integer> botSeatNos) {
        State state = newGame(variant, playerCount);
        state.botSeatNos = sanitizedBotSeatNos(playerCount, botSeatNos);
        state.botProfiles = TabletopBotProfile.snapshotsFor("TELESTRATIONS", state.botSeatNos);
        playBots(state);
        return state;
    }

    public State applyAction(State state, int seatNo, TabletopGameRoomDto.ActionRequest request) {
        if (state == null || "FINISHED".equals(state.phase)) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        String actionType = request == null || request.getActionType() == null
                ? ""
                : request.getActionType().trim().toUpperCase();
        if ("END_GAME".equals(actionType)) {
            endGame(state);
            return state;
        }
        if ("SUBMIT_PROMPT".equals(actionType)) {
            submitPrompt(state, seatNo, request == null ? null : request.getText());
            playBots(state);
            return state;
        }
        if ("SUBMIT_DRAWING".equals(actionType)) {
            submitDrawing(state, seatNo, request == null ? null : request.getImageData());
            playBots(state);
            return state;
        }
        if ("SUBMIT_GUESS".equals(actionType)) {
            submitGuess(state, seatNo, request == null ? null : request.getText());
            playBots(state);
            return state;
        }
        throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
    }

    public void playBots(State state) {
        if (state == null || state.botSeatNos == null || state.botSeatNos.isEmpty()) {
            return;
        }
        int guard = 0;
        while (("PROMPT".equals(state.phase) || "DRAW".equals(state.phase) || "GUESS".equals(state.phase))
                && guard++ < 200) {
            Integer seatNo = state.botSeatNos.stream()
                    .filter(seat -> !state.completedSeatNos.contains(seat))
                    .findFirst()
                    .orElse(null);
            if (seatNo == null) {
                return;
            }
            if ("PROMPT".equals(state.phase)) {
                submitPrompt(state, seatNo, botText(state, seatNo, "prompt"));
            } else if ("DRAW".equals(state.phase)) {
                submitDrawing(state, seatNo, botImageData(state, seatNo));
            } else if ("GUESS".equals(state.phase)) {
                submitGuess(state, seatNo, botText(state, seatNo, "guess"));
            }
        }
    }

    public State sanitize(State source, Integer viewerSeatNo) {
        State target = copyBase(source);
        boolean reveal = "REVEAL".equals(source.phase);
        target.books = source.books.stream()
                .map(book -> reveal ? copyBook(book, true) : copyBookSummary(book))
                .collect(Collectors.toList());
        if (!reveal && viewerSeatNo != null && viewerSeatNo >= 1 && viewerSeatNo <= source.playerCount) {
            Book active = activeBook(source, viewerSeatNo);
            target.activeBook = copyActiveBook(source, active, viewerSeatNo);
            target.mySubmitted = hasCurrentEntry(active, source.currentStep);
            target.currentTask = currentTask(source, viewerSeatNo);
        }
        return target;
    }

    private void submitPrompt(State state, int seatNo, String text) {
        if (!"PROMPT".equals(state.phase) || state.currentStep != 0) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        Book book = bookByOwner(state, seatNo);
        submitEntry(state, book, entry(state, "PROMPT", seatNo, sanitizeText(text), null));
    }

    private void submitDrawing(State state, int seatNo, String imageData) {
        if (!"DRAW".equals(state.phase) || state.currentStep <= 0) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        Book book = activeBook(state, seatNo);
        submitEntry(state, book, entry(state, "DRAW", seatNo, null, sanitizeImageData(imageData)));
    }

    private void submitGuess(State state, int seatNo, String text) {
        if (!"GUESS".equals(state.phase) || state.currentStep <= 0) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        Book book = activeBook(state, seatNo);
        submitEntry(state, book, entry(state, "GUESS", seatNo, sanitizeText(text), null));
    }

    private void submitEntry(State state, Book book, Entry entry) {
        if (entry.authorSeatNo < 1 || entry.authorSeatNo > state.playerCount || hasCurrentEntry(book, state.currentStep)) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        if (state.completedSeatNos.contains(entry.authorSeatNo)) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        book.entries.add(entry);
        state.completedSeatNos.add(entry.authorSeatNo);
        addEvent(state, entry.type + "_SUBMITTED", entry.authorSeatNo, entry.type);
        if (state.completedSeatNos.size() >= state.playerCount) {
            advanceStep(state);
        }
    }

    private void advanceStep(State state) {
        state.completedSeatNos.clear();
        if (state.currentStep >= state.playerCount - 1) {
            state.phase = "REVEAL";
            state.activeSeatNo = 0;
            addEvent(state, "REVEAL_STARTED", 0, "모든 릴레이가 끝났습니다.");
            return;
        }
        state.currentStep += 1;
        state.phase = state.currentStep % 2 == 1 ? "DRAW" : "GUESS";
        addEvent(state, "STEP_STARTED", 0, state.phase);
    }

    private void endGame(State state) {
        if (!"REVEAL".equals(state.phase)) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        state.phase = "FINISHED";
        state.completedSeatNos.clear();
        addEvent(state, "GAME_FINISHED", 0, "게임 데이터가 정리됩니다.");
    }

    private Entry entry(State state, String type, int authorSeatNo, String text, String imageData) {
        Entry entry = new Entry();
        entry.stepNo = state.currentStep;
        entry.type = type;
        entry.authorSeatNo = authorSeatNo;
        entry.text = text;
        entry.imageData = imageData;
        return entry;
    }

    private Book activeBook(State state, int authorSeatNo) {
        if (state.currentStep == 0) {
            return bookByOwner(state, authorSeatNo);
        }
        int ownerSeatNo = ((authorSeatNo - state.currentStep - 1 + state.playerCount) % state.playerCount) + 1;
        return bookByOwner(state, ownerSeatNo);
    }

    private Book bookByOwner(State state, int ownerSeatNo) {
        return state.books.stream()
                .filter(book -> book.ownerSeatNo == ownerSeatNo)
                .findFirst()
                .orElseThrow(() -> new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE));
    }

    private boolean hasCurrentEntry(Book book, int currentStep) {
        return book.entries.stream().anyMatch(entry -> entry.stepNo == currentStep);
    }

    private String sanitizeText(String value) {
        String text = value == null ? "" : value.trim();
        if (text.isBlank() || text.length() > MAX_TEXT_LENGTH) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        return text;
    }

    private String sanitizeImageData(String value) {
        String imageData = value == null ? "" : value.trim();
        String lower = imageData.toLowerCase(Locale.ROOT);
        String mimeType;
        String payload;
        if (lower.startsWith("data:image/png;base64,")) {
            mimeType = "png";
            payload = imageData.substring("data:image/png;base64,".length());
        } else if (lower.startsWith("data:image/jpeg;base64,")) {
            mimeType = "jpeg";
            payload = imageData.substring("data:image/jpeg;base64,".length());
        } else if (lower.startsWith("data:image/jpg;base64,")) {
            mimeType = "jpeg";
            payload = imageData.substring("data:image/jpg;base64,".length());
        } else if (lower.startsWith("data:image/webp;base64,")) {
            mimeType = "webp";
            payload = imageData.substring("data:image/webp;base64,".length());
        } else {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        payload = payload.replaceAll("\\s+", "");
        String normalized = "data:image/" + ("jpeg".equals(mimeType) ? "jpeg" : mimeType) + ";base64," + payload;
        if (normalized.length() > MAX_IMAGE_DATA_LENGTH || payload.isBlank()) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        byte[] decoded;
        try {
            decoded = Base64.getDecoder().decode(payload);
        } catch (IllegalArgumentException exception) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        if (!hasSupportedImageMagic(decoded, mimeType)) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        if (!canDecodeCommonRaster(decoded, mimeType)) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        return normalized;
    }

    private boolean hasSupportedImageMagic(byte[] bytes, String mimeType) {
        if (bytes == null || bytes.length < 4) {
            return false;
        }
        if ("png".equals(mimeType)) {
            return bytes.length >= 8
                    && (bytes[0] & 0xff) == 0x89
                    && bytes[1] == 0x50
                    && bytes[2] == 0x4e
                    && bytes[3] == 0x47
                    && bytes[4] == 0x0d
                    && bytes[5] == 0x0a
                    && bytes[6] == 0x1a
                    && bytes[7] == 0x0a;
        }
        if ("jpeg".equals(mimeType)) {
            return bytes.length >= 3
                    && (bytes[0] & 0xff) == 0xff
                    && (bytes[1] & 0xff) == 0xd8
                    && (bytes[2] & 0xff) == 0xff;
        }
        if ("webp".equals(mimeType)) {
            return bytes.length >= 12
                    && bytes[0] == 0x52
                    && bytes[1] == 0x49
                    && bytes[2] == 0x46
                    && bytes[3] == 0x46
                    && bytes[8] == 0x57
                    && bytes[9] == 0x45
                    && bytes[10] == 0x42
                    && bytes[11] == 0x50;
        }
        return false;
    }

    private boolean canDecodeCommonRaster(byte[] bytes, String mimeType) {
        if (!"png".equals(mimeType) && !"jpeg".equals(mimeType)) {
            return true;
        }
        try {
            return ImageIO.read(new ByteArrayInputStream(bytes)) != null;
        } catch (Exception exception) {
            return false;
        }
    }

    private String currentTask(State state, int viewerSeatNo) {
        if ("PROMPT".equals(state.phase)) {
            return "내 비밀 시작 문장을 입력하세요.";
        }
        Book active = activeBook(state, viewerSeatNo);
        Entry previous = active.entries.stream()
                .filter(entry -> entry.stepNo == state.currentStep - 1)
                .findFirst()
                .orElse(null);
        if ("DRAW".equals(state.phase)) {
            return previous == null ? "이전 문장을 보고 그림을 그리세요." : "이 문장을 그림으로 표현하세요.";
        }
        if ("GUESS".equals(state.phase)) {
            return previous == null ? "이전 그림을 보고 문장을 추측하세요." : "그림만 보고 문장을 적으세요.";
        }
        return "";
    }

    private State copyBase(State source) {
        State target = new State();
        target.game = source.game;
        target.variantCode = source.variantCode;
        target.variantName = source.variantName;
        target.playerCount = source.playerCount;
        target.currentStep = source.currentStep;
        target.totalSteps = source.totalSteps;
        target.phase = source.phase;
        target.activeSeatNo = source.activeSeatNo;
        target.botSeatNos = new ArrayList<>(source.botSeatNos);
        target.botProfiles = TabletopBotProfile.copySnapshots(source.botProfiles, "TELESTRATIONS", target.botSeatNos);
        target.completedSeatNos = new ArrayList<>(source.completedSeatNos);
        target.events = source.events.stream().map(this::copyEvent).collect(Collectors.toList());
        return target;
    }

    private Book copyBook(Book source, boolean includeContent) {
        Book target = new Book();
        target.ownerSeatNo = source.ownerSeatNo;
        target.entries = source.entries.stream()
                .map(entry -> includeContent ? copyEntry(entry) : redactedEntry(entry))
                .collect(Collectors.toList());
        return target;
    }

    private Book copyBookSummary(Book source) {
        Book target = new Book();
        target.ownerSeatNo = source.ownerSeatNo;
        target.entries = source.entries.stream().map(this::redactedEntry).collect(Collectors.toList());
        return target;
    }

    private Book copyActiveBook(State source, Book active, int viewerSeatNo) {
        Book target = new Book();
        target.ownerSeatNo = active.ownerSeatNo;
        if (source.currentStep == 0) {
            return target;
        }
        active.entries.stream()
                .filter(entry -> entry.stepNo == source.currentStep - 1
                        || (entry.stepNo == source.currentStep && Objects.equals(entry.authorSeatNo, viewerSeatNo)))
                .map(this::copyEntry)
                .forEach(target.entries::add);
        return target;
    }

    private Entry copyEntry(Entry source) {
        Entry target = redactedEntry(source);
        target.text = source.text;
        target.imageData = source.imageData;
        return target;
    }

    private Entry redactedEntry(Entry source) {
        Entry target = new Entry();
        target.stepNo = source.stepNo;
        target.type = source.type;
        target.authorSeatNo = source.authorSeatNo;
        return target;
    }

    private Event copyEvent(Event source) {
        Event target = new Event();
        target.eventNo = source.eventNo;
        target.eventType = source.eventType;
        target.seatNo = source.seatNo;
        target.message = source.message;
        return target;
    }

    private void addEvent(State state, String eventType, int seatNo, String message) {
        Event event = new Event();
        event.eventNo = state.events.size() + 1;
        event.eventType = eventType;
        event.seatNo = seatNo;
        event.message = message;
        state.events.add(event);
        if (state.events.size() > 40) {
            state.events = new ArrayList<>(state.events.subList(state.events.size() - 40, state.events.size()));
        }
    }

    private String botText(State state, int seatNo, String kind) {
        TabletopBotProfile profile = TabletopBotProfile.forSeat("TELESTRATIONS", seatNo);
        if ("guess".equals(kind)) {
            String hint = botGuessHint(state, seatNo);
            if (!hint.isBlank()) {
                return "Maybe " + conciseBotText(hint);
            }
        }
        int bucket = (int) Math.floor(profile.noise(kind, state.currentStep, state.events.size()) * 6);
        List<String> subjects = List.of(
                "rocket bakery",
                "sleepy wizard",
                "rainy market",
                "tiny robot",
                "golden bridge",
                "moon picnic"
        );
        String subject = subjects.get(Math.max(0, Math.min(subjects.size() - 1, bucket)));
        if ("guess".equals(kind)) {
            return "Maybe " + subject;
        }
        return subject + " at seat " + seatNo;
    }

    private String botGuessHint(State state, int seatNo) {
        try {
            Book book = activeBook(state, seatNo);
            for (int stepNo = state.currentStep - 1; stepNo >= 0; stepNo--) {
                int current = stepNo;
                String text = book.entries.stream()
                        .filter(entry -> entry.stepNo == current)
                        .map(entry -> entry.text)
                        .filter(value -> value != null && !value.isBlank())
                        .findFirst()
                        .orElse("");
                if (!text.isBlank()) {
                    return text;
                }
            }
        } catch (BusinessLogicException exception) {
            return "";
        }
        return "";
    }

    private String conciseBotText(String text) {
        String normalized = text == null ? "" : text.replaceAll("\\s+", " ").trim();
        if (normalized.length() <= 80) {
            return normalized;
        }
        return normalized.substring(0, 80).trim();
    }

    private String botImageData(State state, int seatNo) {
        String subject = botDrawingSubject(state, seatNo);
        try {
            BufferedImage image = new BufferedImage(480, 315, BufferedImage.TYPE_INT_RGB);
            Graphics2D graphics = image.createGraphics();
            try {
                graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                graphics.setColor(new Color(255, 251, 235));
                graphics.fillRect(0, 0, image.getWidth(), image.getHeight());
                int seed = Math.abs(Objects.hash(subject, seatNo, state.currentStep));
                Color primary = new Color(
                        60 + seed % 130,
                        70 + (seed / 7) % 120,
                        90 + (seed / 13) % 130
                );
                Color accent = new Color(
                        180 + (seed / 17) % 55,
                        90 + (seed / 23) % 120,
                        55 + (seed / 29) % 130
                );
                graphics.setStroke(new BasicStroke(8f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                graphics.setColor(new Color(226, 232, 240));
                graphics.drawRoundRect(22, 22, 436, 271, 28, 28);
                drawSubjectSketch(graphics, subject, seed, primary, accent);
                graphics.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 22));
                graphics.drawString("AI sketch", 42, 52);
                graphics.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 18));
                drawWrappedText(graphics, subject, 48, 248, 384, 24);
            } finally {
                graphics.dispose();
            }
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            ImageIO.write(image, "png", output);
            return "data:image/png;base64," + Base64.getEncoder().encodeToString(output.toByteArray());
        } catch (Exception exception) {
            return FALLBACK_BOT_IMAGE_DATA;
        }
    }

    private String botDrawingSubject(State state, int seatNo) {
        try {
            Book book = activeBook(state, seatNo);
            return book.entries.stream()
                    .filter(entry -> entry.stepNo == state.currentStep - 1)
                    .map(entry -> entry.text)
                    .filter(text -> text != null && !text.isBlank())
                    .findFirst()
                    .orElseGet(() -> botText(state, seatNo, "drawing"));
        } catch (BusinessLogicException exception) {
            return botText(state, seatNo, "drawing");
        }
    }

    private void drawSubjectSketch(Graphics2D graphics, String subject, int seed, Color primary, Color accent) {
        String lower = subject == null ? "" : subject.toLowerCase(Locale.ROOT);
        graphics.setStroke(new BasicStroke(5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        graphics.setColor(new Color(203, 213, 225));
        graphics.drawLine(48, 222, 432, 222);
        if (lower.contains("rain")) {
            drawRain(graphics);
        }
        if (lower.contains("moon")) {
            drawMoon(graphics, accent);
        }
        if (lower.contains("rocket")) {
            drawRocket(graphics, primary, accent);
        }
        if (lower.contains("bakery")) {
            drawBakery(graphics, primary, accent);
        }
        if (lower.contains("wizard")) {
            drawWizard(graphics, primary, accent);
        }
        if (lower.contains("market")) {
            drawMarket(graphics, primary, accent);
        }
        if (lower.contains("robot")) {
            drawRobot(graphics, primary, accent);
        }
        if (lower.contains("bridge")) {
            drawBridge(graphics, primary, accent);
        }
        if (lower.contains("picnic")) {
            drawPicnic(graphics, primary, accent);
        }
        if (lower.contains("submarine")) {
            drawSubmarine(graphics, primary, accent);
        }
        if (!lower.contains("rocket")
                && !lower.contains("bakery")
                && !lower.contains("wizard")
                && !lower.contains("market")
                && !lower.contains("robot")
                && !lower.contains("bridge")
                && !lower.contains("picnic")
                && !lower.contains("submarine")) {
            drawGenericSketch(graphics, seed, primary, accent);
        }
    }

    private void drawRocket(Graphics2D graphics, Color primary, Color accent) {
        graphics.setColor(primary);
        graphics.fillPolygon(new int[] {120, 164, 208}, new int[] {178, 72, 178}, 3);
        graphics.setColor(new Color(255, 255, 255));
        graphics.fillOval(148, 116, 32, 32);
        graphics.setColor(accent);
        graphics.fillPolygon(new int[] {128, 104, 132}, new int[] {164, 202, 188}, 3);
        graphics.fillPolygon(new int[] {200, 228, 196}, new int[] {164, 202, 188}, 3);
        graphics.setColor(new Color(251, 146, 60));
        graphics.fillPolygon(new int[] {146, 164, 182}, new int[] {180, 224, 180}, 3);
    }

    private void drawBakery(Graphics2D graphics, Color primary, Color accent) {
        graphics.setColor(new Color(255, 255, 255));
        graphics.fillRoundRect(244, 112, 128, 92, 16, 16);
        graphics.setColor(primary);
        graphics.fillRect(244, 112, 128, 24);
        graphics.setColor(accent);
        for (int x = 250; x < 366; x += 28) {
            graphics.fillArc(x, 122, 28, 28, 0, 180);
        }
        graphics.setColor(new Color(120, 53, 15));
        graphics.fillOval(266, 164, 36, 18);
        graphics.fillOval(314, 164, 32, 18);
        graphics.drawString("BAKE", 284, 104);
    }

    private void drawWizard(Graphics2D graphics, Color primary, Color accent) {
        graphics.setColor(primary);
        graphics.fillPolygon(new int[] {225, 264, 303}, new int[] {86, 28, 86}, 3);
        graphics.setColor(accent);
        graphics.fillOval(236, 86, 56, 56);
        graphics.setColor(primary.darker());
        graphics.fillRoundRect(224, 136, 80, 78, 30, 30);
        drawStars(graphics, 76, 82);
        drawStars(graphics, 360, 88);
    }

    private void drawMarket(Graphics2D graphics, Color primary, Color accent) {
        graphics.setColor(primary);
        graphics.fillRect(76, 118, 152, 28);
        graphics.setColor(accent);
        for (int x = 80; x < 220; x += 38) {
            graphics.fillArc(x, 132, 38, 34, 0, 180);
        }
        graphics.setColor(new Color(255, 255, 255));
        graphics.fillRect(92, 148, 118, 54);
        graphics.setColor(new Color(22, 101, 52));
        graphics.fillOval(104, 166, 22, 18);
        graphics.setColor(new Color(220, 38, 38));
        graphics.fillOval(138, 166, 22, 18);
        graphics.setColor(new Color(234, 179, 8));
        graphics.fillOval(172, 166, 22, 18);
    }

    private void drawRobot(Graphics2D graphics, Color primary, Color accent) {
        graphics.setColor(primary);
        graphics.fillRoundRect(176, 80, 128, 86, 18, 18);
        graphics.fillRoundRect(194, 166, 92, 52, 18, 18);
        graphics.setColor(Color.WHITE);
        graphics.fillOval(206, 112, 20, 20);
        graphics.fillOval(254, 112, 20, 20);
        graphics.setColor(accent);
        graphics.fillRect(234, 58, 12, 26);
        graphics.fillOval(226, 44, 28, 18);
        graphics.setColor(new Color(15, 23, 42));
        graphics.drawLine(218, 148, 262, 148);
    }

    private void drawBridge(Graphics2D graphics, Color primary, Color accent) {
        graphics.setColor(primary);
        graphics.setStroke(new BasicStroke(12f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        graphics.drawArc(82, 116, 300, 130, 0, 180);
        graphics.drawLine(76, 184, 394, 184);
        graphics.setStroke(new BasicStroke(5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        graphics.setColor(accent);
        for (int x = 118; x <= 354; x += 48) {
            graphics.drawLine(x, 130, x, 184);
        }
    }

    private void drawPicnic(Graphics2D graphics, Color primary, Color accent) {
        graphics.setColor(accent);
        graphics.fillRoundRect(112, 174, 156, 42, 14, 14);
        graphics.setColor(primary);
        graphics.drawLine(128, 184, 252, 206);
        graphics.drawLine(128, 206, 252, 184);
        graphics.setColor(new Color(120, 53, 15));
        graphics.fillRoundRect(300, 160, 64, 48, 14, 14);
        graphics.setColor(new Color(255, 255, 255));
        graphics.drawArc(310, 142, 44, 36, 0, 180);
    }

    private void drawSubmarine(Graphics2D graphics, Color primary, Color accent) {
        graphics.setColor(new Color(186, 230, 253));
        graphics.fillRoundRect(62, 158, 356, 54, 24, 24);
        graphics.setColor(primary);
        graphics.fillRoundRect(126, 132, 220, 68, 34, 34);
        graphics.setColor(accent);
        graphics.fillRect(220, 106, 48, 32);
        graphics.fillPolygon(new int[] {344, 416, 344}, new int[] {152, 166, 188}, 3);
        graphics.setColor(new Color(255, 255, 255));
        for (int x = 162; x <= 282; x += 42) {
            graphics.fillOval(x, 154, 24, 24);
        }
    }

    private void drawRain(Graphics2D graphics) {
        graphics.setColor(new Color(56, 189, 248));
        graphics.setStroke(new BasicStroke(4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        for (int x = 58; x <= 420; x += 38) {
            graphics.drawLine(x, 70, x - 14, 102);
        }
    }

    private void drawMoon(Graphics2D graphics, Color accent) {
        graphics.setColor(accent);
        graphics.fillOval(356, 52, 54, 54);
        graphics.setColor(new Color(255, 251, 235));
        graphics.fillOval(372, 46, 54, 62);
    }

    private void drawStars(Graphics2D graphics, int x, int y) {
        graphics.setColor(new Color(234, 179, 8));
        graphics.fillPolygon(new int[] {x, x + 6, x + 18, x + 8, x + 12, x, x - 12, x - 8, x - 18, x - 6},
                new int[] {y - 18, y - 6, y - 6, y + 2, y + 16, y + 7, y + 16, y + 2, y - 6, y - 6},
                10);
    }

    private void drawGenericSketch(Graphics2D graphics, int seed, Color primary, Color accent) {
        graphics.setColor(primary);
        graphics.fillOval(72 + seed % 38, 70, 118, 94);
        graphics.setColor(accent);
        graphics.fillRoundRect(244, 74 + (seed / 5) % 24, 118, 96, 26, 26);
        graphics.setColor(new Color(15, 23, 42));
        graphics.drawLine(86, 225, 390, 110 + (seed / 11) % 76);
        graphics.drawLine(112, 104, 384, 230);
    }

    private void drawWrappedText(Graphics2D graphics, String text, int x, int y, int maxWidth, int lineHeight) {
        String safeText = text == null || text.isBlank() ? "drawing clue" : text.trim();
        StringBuilder line = new StringBuilder();
        int currentY = y;
        for (String word : safeText.split("\\s+")) {
            String candidate = line.length() == 0 ? word : line + " " + word;
            if (graphics.getFontMetrics().stringWidth(candidate) > maxWidth && line.length() > 0) {
                graphics.drawString(line.toString(), x, currentY);
                line = new StringBuilder(word);
                currentY += lineHeight;
            } else {
                line = new StringBuilder(candidate);
            }
            if (currentY > y + lineHeight) {
                break;
            }
        }
        if (line.length() > 0) {
            graphics.drawString(line.toString(), x, currentY);
        }
    }

    private List<Integer> sanitizedBotSeatNos(int playerCount, List<Integer> botSeatNos) {
        if (botSeatNos == null || botSeatNos.isEmpty()) {
            return new ArrayList<>();
        }
        return botSeatNos.stream()
                .filter(seatNo -> seatNo != null && seatNo >= 1 && seatNo <= playerCount)
                .distinct()
                .sorted()
                .collect(Collectors.toList());
    }

    public static class State {
        public String game;
        public String variantCode;
        public String variantName;
        public int playerCount;
        public int currentStep;
        public int totalSteps;
        public String phase;
        public int activeSeatNo;
        public List<Integer> botSeatNos = new ArrayList<>();
        public List<TabletopBotProfile.Snapshot> botProfiles = new ArrayList<>();
        public List<Integer> completedSeatNos = new ArrayList<>();
        public List<Book> books = new ArrayList<>();
        public List<Event> events = new ArrayList<>();
        public Book activeBook;
        public boolean mySubmitted;
        public String currentTask;
    }

    public static class Book {
        public int ownerSeatNo;
        public List<Entry> entries = new ArrayList<>();
    }

    public static class Entry {
        public int stepNo;
        public String type;
        public int authorSeatNo;
        public String text;
        public String imageData;
    }

    public static class Event {
        public int eventNo;
        public String eventType;
        public int seatNo;
        public String message;
    }
}

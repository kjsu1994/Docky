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
        } else if (lower.startsWith("data:image/webp;base64,")) {
            mimeType = "webp";
            payload = imageData.substring("data:image/webp;base64,".length());
        } else {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        if (imageData.length() > MAX_IMAGE_DATA_LENGTH || payload.isBlank()) {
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
        return imageData;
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
                graphics.setColor(primary);
                graphics.fillOval(72 + seed % 38, 70, 118, 94);
                graphics.setColor(accent);
                graphics.fillRoundRect(244, 74 + (seed / 5) % 24, 118, 96, 26, 26);
                graphics.setColor(new Color(15, 23, 42));
                graphics.drawLine(86, 225, 390, 110 + (seed / 11) % 76);
                graphics.drawLine(112, 104, 384, 230);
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

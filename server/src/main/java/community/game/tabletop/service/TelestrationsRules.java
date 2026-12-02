package community.game.tabletop.service;

import community.ai.service.OllamaChatService;
import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;
import community.game.tabletop.dto.TabletopGameRoomDto;
import community.game.tabletop.entity.TabletopGameCode;
import community.game.tabletop.entity.TabletopGameVariant;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import javax.imageio.ImageIO;
import java.io.ByteArrayInputStream;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Component
public class TelestrationsRules {
    private static final int MAX_TEXT_LENGTH = 120;
    private static final int MAX_IMAGE_DATA_LENGTH = 160_000;
    private static final int DEFAULT_TURN_SECONDS = 45;
    private static final Set<String> VALID_REACTIONS = Set.of("LAUGH", "ART", "TWIST", "CLAP");

    @Autowired(required = false)
    private OllamaChatService ollamaChatService;

    public State newGame(TabletopGameVariant variant, int playerCount) {
        return newGame(variant, playerCount, DEFAULT_TURN_SECONDS, List.of());
    }

    public State newGame(TabletopGameVariant variant, int playerCount, List<Integer> botSeatNos) {
        return newGame(variant, playerCount, DEFAULT_TURN_SECONDS, botSeatNos);
    }

    public State newGame(TabletopGameVariant variant, int playerCount, int turnTimeSeconds, List<Integer> botSeatNos) {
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
        state.turnTimeSeconds = Math.max(15, Math.min(180, turnTimeSeconds > 0 ? turnTimeSeconds : DEFAULT_TURN_SECONDS));
        state.stepDeadlineAt = nextDeadlineMillis(state.phase, state.turnTimeSeconds);
        for (int seatNo = 1; seatNo <= playerCount; seatNo++) {
            Book book = new Book();
            book.ownerSeatNo = seatNo;
            state.books.add(book);
        }
        state.botSeatNos = sanitizedBotSeatNos(playerCount, botSeatNos);
        state.botProfiles = TabletopBotProfile.snapshotsFor("TELESTRATIONS", state.botSeatNos);
        addEvent(state, "GAME_STARTED", 0, "각자 비밀 시작 문장을 작성합니다.");
        playBots(state);
        return state;
    }

    public State applyAction(State state, int seatNo, TabletopGameRoomDto.ActionRequest request) {
        return applyAction(state, seatNo, request, true);
    }

    public State applyAction(State state, int seatNo, TabletopGameRoomDto.ActionRequest request, boolean isHost) {
        if (state == null || "FINISHED".equals(state.phase)) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        String actionType = request == null || request.getActionType() == null
                ? ""
                : request.getActionType().trim().toUpperCase(Locale.ROOT);
        if ("END_GAME".equals(actionType)) {
            if (!isHost) {
                throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE, "방장만 게임을 종료할 수 있습니다.");
            }
            endGame(state);
            return state;
        }
        if ("REACT_ENTRY".equals(actionType)) {
            reactEntry(state, seatNo, request);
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
                submitPrompt(state, seatNo, botPromptText(state, seatNo));
            } else if ("DRAW".equals(state.phase)) {
                submitDrawing(state, seatNo, botImageData(state, seatNo));
            } else if ("GUESS".equals(state.phase)) {
                submitGuess(state, seatNo, botGuessText(state, seatNo));
            }
        }
    }

    public State sanitize(State source, Integer viewerSeatNo) {
        State target = copyBase(source);
        boolean reveal = "REVEAL".equals(source.phase);
        target.books = source.books.stream()
                .map(book -> reveal ? copyBook(book, true) : copyBookSummary(book))
                .collect(Collectors.toList());
        if (reveal) {
            target.awards = copyAwards(source.awards);
        }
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
        addEvent(state, entry.type + "_SUBMITTED", entry.authorSeatNo, koreanSubmitMessage(entry.type));
        if (state.completedSeatNos.size() >= state.playerCount) {
            advanceStep(state);
        }
    }

    private void advanceStep(State state) {
        state.completedSeatNos.clear();
        if (state.currentStep >= state.playerCount - 1) {
            state.phase = "REVEAL";
            state.activeSeatNo = 0;
            state.stepDeadlineAt = 0L;
            state.awards = computeAwards(state);
            addEvent(state, "REVEAL_STARTED", 0, "모든 릴레이가 완료되었습니다! 스케치북을 공개합니다.");
            return;
        }
        state.currentStep += 1;
        state.phase = state.currentStep % 2 == 1 ? "DRAW" : "GUESS";
        state.stepDeadlineAt = nextDeadlineMillis(state.phase, state.turnTimeSeconds);
        addEvent(state, "STEP_STARTED", 0, "DRAW".equals(state.phase) ? "그림 그리기 단계가 시작되었습니다." : "문장 추측 단계가 시작되었습니다.");
    }

    private void reactEntry(State state, int seatNo, TabletopGameRoomDto.ActionRequest request) {
        if (!"REVEAL".equals(state.phase) || seatNo < 1 || seatNo > state.playerCount) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        Integer ownerSeatNo = request == null ? null : request.getTargetSeatNo();
        Integer stepNo = request == null ? null : request.getAnchorX();
        String code = request == null || request.getPieceCode() == null
                ? ""
                : request.getPieceCode().trim().toUpperCase(Locale.ROOT);
        if (ownerSeatNo == null || stepNo == null || !VALID_REACTIONS.contains(code)) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        Book book = bookByOwner(state, ownerSeatNo);
        Entry targetEntry = book.entries.stream()
                .filter(e -> e.stepNo == stepNo)
                .findFirst()
                .orElseThrow(() -> new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE));
        if (targetEntry.reactions == null) {
            targetEntry.reactions = new LinkedHashMap<>();
        }
        List<Integer> seats = targetEntry.reactions.computeIfAbsent(code, k -> new ArrayList<>());
        if (seats.contains(seatNo)) {
            seats.remove(Integer.valueOf(seatNo));
            if (seats.isEmpty()) {
                targetEntry.reactions.remove(code);
            }
        } else {
            seats.add(seatNo);
        }
        state.awards = computeAwards(state);
    }

    private void endGame(State state) {
        if (!"REVEAL".equals(state.phase)) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        state.phase = "FINISHED";
        state.completedSeatNos.clear();
        addEvent(state, "GAME_FINISHED", 0, "공개 리플레이를 마치고 데이터를 정리합니다.");
    }

    private Awards computeAwards(State state) {
        Awards awards = new Awards();
        Map<Integer, Integer> artVotesByAuthor = new HashMap<>();
        Map<Integer, Integer> laughVotesByAuthor = new HashMap<>();

        int bestDriftScore = -1;
        int bestFaithfulScore = -1;

        for (Book book : state.books) {
            String firstText = "";
            String lastText = "";
            for (Entry e : book.entries) {
                if ("PROMPT".equals(e.type) && e.text != null && !e.text.isBlank()) {
                    firstText = e.text.trim();
                } else if ("GUESS".equals(e.type) && e.text != null && !e.text.isBlank()) {
                    lastText = e.text.trim();
                }
                if (e.reactions != null) {
                    int artCount = e.reactions.getOrDefault("ART", List.of()).size()
                            + e.reactions.getOrDefault("CLAP", List.of()).size();
                    int laughCount = e.reactions.getOrDefault("LAUGH", List.of()).size()
                            + e.reactions.getOrDefault("TWIST", List.of()).size();
                    if (artCount > 0 && "DRAW".equals(e.type)) {
                        artVotesByAuthor.merge(e.authorSeatNo, artCount, Integer::sum);
                    }
                    if (laughCount > 0) {
                        laughVotesByAuthor.merge(e.authorSeatNo, laughCount, Integer::sum);
                    }
                }
            }
            if (!firstText.isBlank() && !lastText.isBlank()) {
                int similarity = overlapScore(firstText, lastText);
                int drift = 100 - similarity;
                if (drift > bestDriftScore) {
                    bestDriftScore = drift;
                    awards.wildestDriftOwnerSeatNo = book.ownerSeatNo;
                }
                if (similarity > bestFaithfulScore) {
                    bestFaithfulScore = similarity;
                    awards.mostFaithfulOwnerSeatNo = book.ownerSeatNo;
                }
            }
        }

        awards.bestArtistSeatNo = artVotesByAuthor.entrySet().stream()
                .max(Map.Entry.comparingByValue())
                .map(Map.Entry::getKey)
                .orElse(0);
        awards.funniestSeatNo = laughVotesByAuthor.entrySet().stream()
                .max(Map.Entry.comparingByValue())
                .map(Map.Entry::getKey)
                .orElse(0);
        return awards;
    }

    private static int overlapScore(String a, String b) {
        String na = a.toLowerCase(Locale.ROOT).replaceAll("\\s+", "");
        String nb = b.toLowerCase(Locale.ROOT).replaceAll("\\s+", "");
        if (na.equals(nb)) {
            return 100;
        }
        Set<Character> setA = new HashSet<>();
        for (char c : na.toCharArray()) {
            setA.add(c);
        }
        Set<Character> setB = new HashSet<>();
        for (char c : nb.toCharArray()) {
            setB.add(c);
        }
        int common = 0;
        for (char c : setA) {
            if (setB.contains(c)) {
                common++;
            }
        }
        int union = setA.size() + setB.size() - common;
        return union == 0 ? 0 : (int) Math.round((common * 100.0) / union);
    }

    private long nextDeadlineMillis(String phase, int turnSeconds) {
        int base = turnSeconds > 0 ? turnSeconds : DEFAULT_TURN_SECONDS;
        int effective = "DRAW".equals(phase) ? Math.max(45, base) : Math.max(20, base);
        return System.currentTimeMillis() + effective * 1000L;
    }

    private String koreanSubmitMessage(String type) {
        if ("PROMPT".equals(type)) return "시작 문장을 제출했습니다.";
        if ("DRAW".equals(type)) return "그림을 완성해 넘겼습니다.";
        if ("GUESS".equals(type)) return "추측 문장을 제출했습니다.";
        return "입력을 완료했습니다.";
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
        target.turnTimeSeconds = source.turnTimeSeconds;
        target.stepDeadlineAt = source.stepDeadlineAt;
        target.botSeatNos = new ArrayList<>(source.botSeatNos);
        target.botProfiles = TabletopBotProfile.copySnapshots(source.botProfiles, "TELESTRATIONS", target.botSeatNos);
        target.completedSeatNos = new ArrayList<>(source.completedSeatNos);
        target.events = source.events.stream().map(this::copyEvent).collect(Collectors.toList());
        return target;
    }

    private Awards copyAwards(Awards source) {
        if (source == null) {
            return null;
        }
        Awards target = new Awards();
        target.bestArtistSeatNo = source.bestArtistSeatNo;
        target.funniestSeatNo = source.funniestSeatNo;
        target.wildestDriftOwnerSeatNo = source.wildestDriftOwnerSeatNo;
        target.mostFaithfulOwnerSeatNo = source.mostFaithfulOwnerSeatNo;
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
        if (source.reactions != null && !source.reactions.isEmpty()) {
            target.reactions = new LinkedHashMap<>();
            source.reactions.forEach((k, v) -> target.reactions.put(k, new ArrayList<>(v)));
        }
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

    private String botPromptText(State state, int seatNo) {
        TabletopBotProfile profile = TabletopBotProfile.forSeat("TELESTRATIONS", seatNo);
        Set<String> usedPrompts = state.books.stream()
                .flatMap(book -> book.entries.stream())
                .filter(e -> "PROMPT".equals(e.type) && e.text != null)
                .map(e -> e.text.trim())
                .collect(Collectors.toSet());
        return TelestrationsBotMind.pickPrompt(seatNo, state.playerCount + state.events.size(), usedPrompts, profile, ollamaChatService);
    }

    private String botGuessText(State state, int seatNo) {
        TabletopBotProfile profile = TabletopBotProfile.forSeat("TELESTRATIONS", seatNo);
        String hint = botGuessHint(state, seatNo);
        String previousDrawing = botPreviousDrawing(state, seatNo);
        return TelestrationsBotMind.generateGuess(hint, previousDrawing, seatNo, state.currentStep, profile, ollamaChatService);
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

    private String botPreviousDrawing(State state, int seatNo) {
        try {
            Book book = activeBook(state, seatNo);
            return book.entries.stream()
                    .filter(entry -> entry.stepNo == state.currentStep - 1)
                    .map(entry -> entry.imageData)
                    .filter(value -> value != null && !value.isBlank())
                    .findFirst()
                    .orElse("");
        } catch (BusinessLogicException exception) {
            return "";
        }
    }

    private String botImageData(State state, int seatNo) {
        TabletopBotProfile profile = TabletopBotProfile.forSeat("TELESTRATIONS", seatNo);
        String subject = botDrawingSubject(state, seatNo);
        return TelestrationsBotPainter.renderSketch(subject, seatNo, state.currentStep, profile, ollamaChatService);
    }

    private String botDrawingSubject(State state, int seatNo) {
        try {
            Book book = activeBook(state, seatNo);
            return book.entries.stream()
                    .filter(entry -> entry.stepNo == state.currentStep - 1)
                    .map(entry -> entry.text)
                    .filter(text -> text != null && !text.isBlank())
                    .findFirst()
                    .orElseGet(() -> botPromptText(state, seatNo));
        } catch (BusinessLogicException exception) {
            return botPromptText(state, seatNo);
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
        public int turnTimeSeconds;
        public long stepDeadlineAt;
        public List<Integer> botSeatNos = new ArrayList<>();
        public List<TabletopBotProfile.Snapshot> botProfiles = new ArrayList<>();
        public List<Integer> completedSeatNos = new ArrayList<>();
        public List<Book> books = new ArrayList<>();
        public List<Event> events = new ArrayList<>();
        public Book activeBook;
        public boolean mySubmitted;
        public String currentTask;
        public Awards awards;
    }

    public static class Awards {
        public int bestArtistSeatNo;
        public int funniestSeatNo;
        public int wildestDriftOwnerSeatNo;
        public int mostFaithfulOwnerSeatNo;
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
        public Map<String, List<Integer>> reactions;
    }

    public static class Event {
        public int eventNo;
        public String eventType;
        public int seatNo;
        public String message;
    }
}

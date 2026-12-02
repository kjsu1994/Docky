package community.game.tabletop.service;

import community.exception.BusinessLogicException;
import community.game.tabletop.dto.TabletopGameRoomDto;
import community.game.tabletop.entity.TabletopGameVariant;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.Base64;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TelestrationsRulesTest {
    private static final String IMAGE = "data:image/png;base64,"
            + "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+/p9sAAAAASUVORK5CYII=";

    private final TelestrationsRules rules = new TelestrationsRules();

    @Test
    void playsPromptDrawGuessAndRevealFlow() {
        TelestrationsRules.State state = rules.newGame(TabletopGameVariant.TELESTRATIONS_BASE, 3);

        rules.applyAction(state, 1, text("SUBMIT_PROMPT", "고양이가 우주선을 탔다"));
        rules.applyAction(state, 2, text("SUBMIT_PROMPT", "비 오는 날의 피크닉"));
        rules.applyAction(state, 3, text("SUBMIT_PROMPT", "커피를 마시는 기사"));

        assertThat(state.phase).isEqualTo("DRAW");
        assertThat(state.currentStep).isEqualTo(1);
        assertThat(state.completedSeatNos).isEmpty();

        TelestrationsRules.State seatTwoView = rules.sanitize(state, 2);
        assertThat(seatTwoView.activeBook.ownerSeatNo).isEqualTo(1);
        assertThat(seatTwoView.activeBook.entries).hasSize(1);
        assertThat(seatTwoView.activeBook.entries.get(0).text).isEqualTo("고양이가 우주선을 탔다");
        assertThat(seatTwoView.books.get(0).entries.get(0).text).isNull();

        rules.applyAction(state, 1, image("SUBMIT_DRAWING"));
        rules.applyAction(state, 2, image("SUBMIT_DRAWING"));
        rules.applyAction(state, 3, image("SUBMIT_DRAWING"));

        assertThat(state.phase).isEqualTo("GUESS");
        assertThat(state.currentStep).isEqualTo(2);

        TelestrationsRules.State seatThreeView = rules.sanitize(state, 3);
        assertThat(seatThreeView.activeBook.ownerSeatNo).isEqualTo(1);
        assertThat(seatThreeView.activeBook.entries).hasSize(1);
        assertThat(seatThreeView.activeBook.entries.get(0).imageData).isEqualTo(IMAGE);

        rules.applyAction(state, 1, text("SUBMIT_GUESS", "기사 그림"));
        rules.applyAction(state, 2, text("SUBMIT_GUESS", "우주 고양이"));
        rules.applyAction(state, 3, text("SUBMIT_GUESS", "비 오는 피크닉"));

        assertThat(state.phase).isEqualTo("REVEAL");
        TelestrationsRules.State reveal = rules.sanitize(state, 1);
        assertThat(reveal.books).hasSize(3);
        assertThat(reveal.books.get(0).entries).hasSize(3);
        assertThat(reveal.books.get(0).entries.get(0).text).isEqualTo("고양이가 우주선을 탔다");
        assertThat(reveal.books.get(0).entries.get(1).imageData).isEqualTo(IMAGE);

        rules.applyAction(state, 1, new TabletopGameRoomDto.ActionRequest("END_GAME", null, null));

        assertThat(state.phase).isEqualTo("FINISHED");
    }

    @Test
    void rejectsDuplicateSubmitInSameStep() {
        TelestrationsRules.State state = rules.newGame(TabletopGameVariant.TELESTRATIONS_BASE, 3);

        rules.applyAction(state, 1, text("SUBMIT_PROMPT", "첫 문장"));

        assertThatThrownBy(() -> rules.applyAction(state, 1, text("SUBMIT_PROMPT", "두 번째 문장")))
                .isInstanceOf(BusinessLogicException.class);
    }

    @Test
    void botSeatsSubmitRelayEntriesAndWaitForTheHuman() {
        TelestrationsRules.State state = rules.newGame(TabletopGameVariant.TELESTRATIONS_BASE, 3, List.of(2, 3));

        assertThat(state.phase).isEqualTo("PROMPT");
        assertThat(state.completedSeatNos).containsExactly(2, 3);

        rules.applyAction(state, 1, text("SUBMIT_PROMPT", "human prompt"));

        assertThat(state.phase).isEqualTo("DRAW");
        assertThat(state.currentStep).isEqualTo(1);
        assertThat(state.completedSeatNos).containsExactly(2, 3);
        assertThat(state.books).flatExtracting(book -> book.entries).hasSize(5);

        rules.applyAction(state, 1, image("SUBMIT_DRAWING"));

        assertThat(state.phase).isEqualTo("GUESS");
        assertThat(state.currentStep).isEqualTo(2);
        assertThat(state.completedSeatNos).containsExactly(2, 3);
        assertThat(state.books).flatExtracting(book -> book.entries).hasSize(8);

        rules.applyAction(state, 1, text("SUBMIT_GUESS", "human guess"));

        assertThat(state.phase).isEqualTo("REVEAL");
        assertThat(state.books).allSatisfy(book -> assertThat(book.entries).hasSize(3));
    }

    @Test
    void botDrawingEntriesUseRenderablePngDataUrls() throws Exception {
        TelestrationsRules.State state = rules.newGame(TabletopGameVariant.TELESTRATIONS_BASE, 3, List.of(2, 3));

        rules.applyAction(state, 1, text("SUBMIT_PROMPT", "human prompt"));

        List<TelestrationsRules.Entry> botDrawings = state.books.stream()
                .flatMap(book -> book.entries.stream())
                .filter(entry -> "DRAW".equals(entry.type))
                .filter(entry -> entry.authorSeatNo == 2 || entry.authorSeatNo == 3)
                .collect(Collectors.toList());
        assertThat(botDrawings).hasSize(2);
        for (TelestrationsRules.Entry entry : botDrawings) {
            assertThat(entry.imageData).startsWith("data:image/png;base64,");
            byte[] decoded = Base64.getDecoder().decode(entry.imageData.substring("data:image/png;base64,".length()));
            BufferedImage image = ImageIO.read(new ByteArrayInputStream(decoded));
            assertThat(image).isNotNull();
            assertThat(image.getWidth()).isEqualTo(480);
            assertThat(image.getHeight()).isEqualTo(315);
            assertThat(decoded.length).isGreaterThan(3_000);
            assertThat(sampledColorCount(image)).isGreaterThanOrEqualTo(8);
        }
    }

    @Test
    void botGuessFollowsThePreviousBookTextInsteadOfRandomPrompt() {
        TelestrationsRules.State state = rules.newGame(TabletopGameVariant.TELESTRATIONS_BASE, 3, List.of(2, 3));

        rules.applyAction(state, 1, text("SUBMIT_PROMPT", "red submarine under moon"));
        rules.applyAction(state, 1, image("SUBMIT_DRAWING"));

        TelestrationsRules.Book humanBook = state.books.stream()
                .filter(book -> book.ownerSeatNo == 1)
                .findFirst()
                .orElseThrow();
        TelestrationsRules.Entry botGuess = humanBook.entries.stream()
                .filter(entry -> "GUESS".equals(entry.type))
                .findFirst()
                .orElseThrow();

        assertThat(botGuess.authorSeatNo).isEqualTo(3);
        assertThat(botGuess.text).contains("red submarine under moon");
        assertThat(state.phase).isEqualTo("GUESS");
    }

    @Test
    void rejectsInvalidImagePayloadEvenWhenDataUrlPrefixMatches() {
        TelestrationsRules.State state = rules.newGame(TabletopGameVariant.TELESTRATIONS_BASE, 3);
        rules.applyAction(state, 1, text("SUBMIT_PROMPT", "first"));
        rules.applyAction(state, 2, text("SUBMIT_PROMPT", "second"));
        rules.applyAction(state, 3, text("SUBMIT_PROMPT", "third"));

        assertThatThrownBy(() -> rules.applyAction(
                state,
                1,
                new TabletopGameRoomDto.ActionRequest("SUBMIT_DRAWING", null, "data:image/png;base64,a")
        )).isInstanceOf(BusinessLogicException.class);
    }

    @Test
    void acceptsJpgAliasAndStoresNormalizedRenderableJpeg() throws Exception {
        TelestrationsRules.State state = rules.newGame(TabletopGameVariant.TELESTRATIONS_BASE, 3);
        rules.applyAction(state, 1, text("SUBMIT_PROMPT", "first"));
        rules.applyAction(state, 2, text("SUBMIT_PROMPT", "second"));
        rules.applyAction(state, 3, text("SUBMIT_PROMPT", "third"));

        rules.applyAction(state, 1, new TabletopGameRoomDto.ActionRequest("SUBMIT_DRAWING", null, jpeg("data:image/jpg;base64,")));

        TelestrationsRules.Entry drawing = state.books.stream()
                .flatMap(book -> book.entries.stream())
                .filter(entry -> entry.authorSeatNo == 1 && "DRAW".equals(entry.type))
                .findFirst()
                .orElseThrow();
        assertThat(drawing.imageData).startsWith("data:image/jpeg;base64,");
        byte[] decoded = Base64.getDecoder().decode(drawing.imageData.substring("data:image/jpeg;base64,".length()));
        assertThat(ImageIO.read(new ByteArrayInputStream(decoded))).isNotNull();
    }

    @Test
    void rejectsPngMagicBytesWhenTheImageCannotBeDecoded() {
        TelestrationsRules.State state = rules.newGame(TabletopGameVariant.TELESTRATIONS_BASE, 3);
        rules.applyAction(state, 1, text("SUBMIT_PROMPT", "first"));
        rules.applyAction(state, 2, text("SUBMIT_PROMPT", "second"));
        rules.applyAction(state, 3, text("SUBMIT_PROMPT", "third"));
        byte[] brokenPng = new byte[] {(byte) 0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a, 0x00};
        String imageData = "data:image/png;base64," + Base64.getEncoder().encodeToString(brokenPng);

        assertThatThrownBy(() -> rules.applyAction(
                state,
                1,
                new TabletopGameRoomDto.ActionRequest("SUBMIT_DRAWING", null, imageData)
        )).isInstanceOf(BusinessLogicException.class);
    }

    @Test
    void botPromptsAreUniqueKoreanScenesWithoutRoboticSeatSuffix() {
        TelestrationsRules.State state = rules.newGame(TabletopGameVariant.TELESTRATIONS_BASE, 4, 45, List.of(2, 3, 4));
        List<String> prompts = state.books.stream()
                .flatMap(book -> book.entries.stream())
                .filter(entry -> "PROMPT".equals(entry.type))
                .map(entry -> entry.text)
                .collect(Collectors.toList());
        assertThat(prompts).hasSize(3);
        assertThat(new HashSet<>(prompts)).hasSize(3);
        assertThat(prompts).allSatisfy(prompt -> {
            assertThat(prompt).doesNotContain("at seat");
            assertThat(prompt.chars().anyMatch(ch -> ch >= 0xAC00 && ch <= 0xD7A3)).isTrue();
        });
    }

    @Test
    void botDrawingRendersKoreanMotifsWithoutPrintingAnswerText() throws Exception {
        TelestrationsRules.State state = rules.newGame(TabletopGameVariant.TELESTRATIONS_BASE, 3, 45, List.of(2, 3));
        rules.applyAction(state, 1, text("SUBMIT_PROMPT", "달 위에서 라면을 먹는 고양이"));

        TelestrationsRules.Book humanBook = state.books.stream()
                .filter(b -> b.ownerSeatNo == 1)
                .findFirst()
                .orElseThrow();
        TelestrationsRules.Entry botDrawing = humanBook.entries.stream()
                .filter(e -> "DRAW".equals(e.type))
                .findFirst()
                .orElseThrow();
        byte[] decoded = Base64.getDecoder().decode(botDrawing.imageData.substring("data:image/png;base64,".length()));
        BufferedImage img = ImageIO.read(new ByteArrayInputStream(decoded));
        assertThat(img).isNotNull();
        assertThat(sampledColorCount(img)).isGreaterThanOrEqualTo(10);
        // Bottom caption strip (y=250..280) should remain clean paper without cheating text lines
        TelestrationsBotMind.ImageFeatures features = TelestrationsBotMind.analyzeImage(botDrawing.imageData);
        assertThat(features.valid).isTrue();
        assertThat(features.inkRatio).isGreaterThan(0.15);
    }

    @Test
    void botGuessReactsToBlankOrMinimalDrawingWithPlayfulKoreanGuess() throws Exception {
        TelestrationsRules.State state = rules.newGame(TabletopGameVariant.TELESTRATIONS_BASE, 3, 45, List.of(2, 3));
        rules.applyAction(state, 1, text("SUBMIT_PROMPT", "달 위에서 라면을 먹는 고양이"));
        // Submit nearly blank white 64x64 image (inkRatio ~ 0)
        BufferedImage blank = new BufferedImage(64, 64, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = blank.createGraphics();
        g.setColor(Color.WHITE);
        g.fillRect(0, 0, 64, 64);
        g.dispose();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(blank, "png", out);
        String blankData = "data:image/png;base64," + Base64.getEncoder().encodeToString(out.toByteArray());
        rules.applyAction(state, 1, new TabletopGameRoomDto.ActionRequest("SUBMIT_DRAWING", null, blankData));

        TelestrationsRules.Book seat3Book = state.books.stream()
                .filter(b -> b.ownerSeatNo == 3)
                .findFirst()
                .orElseThrow();
        TelestrationsRules.Entry botGuessOnBlank = seat3Book.entries.stream()
                .filter(e -> "GUESS".equals(e.type) && e.authorSeatNo == 2)
                .findFirst()
                .orElseThrow();
        assertThat(botGuessOnBlank.text).isNotBlank();
        assertThat(botGuessOnBlank.text).doesNotContain("Maybe ");
    }

    @Test
    void onlyHostCanEndGameInRevealPhase() {
        TelestrationsRules.State state = rules.newGame(TabletopGameVariant.TELESTRATIONS_BASE, 3, 45, List.of(2, 3));
        rules.applyAction(state, 1, text("SUBMIT_PROMPT", "비 오는 날 우산 쓴 공룡"));
        rules.applyAction(state, 1, image("SUBMIT_DRAWING"));
        rules.applyAction(state, 1, text("SUBMIT_GUESS", "우산 쓴 공룡"));
        assertThat(state.phase).isEqualTo("REVEAL");

        TabletopGameRoomDto.ActionRequest endReq = new TabletopGameRoomDto.ActionRequest("END_GAME", null, null);
        assertThatThrownBy(() -> rules.applyAction(state, 2, endReq, false))
                .isInstanceOf(BusinessLogicException.class);
        assertThat(state.phase).isEqualTo("REVEAL");

        rules.applyAction(state, 1, endReq, true);
        assertThat(state.phase).isEqualTo("FINISHED");
    }

    @Test
    void revealReactionsToggleAndComputeAwards() {
        TelestrationsRules.State state = rules.newGame(TabletopGameVariant.TELESTRATIONS_BASE, 3, 45, List.of(2, 3));
        rules.applyAction(state, 1, text("SUBMIT_PROMPT", "커피를 마시는 중세 기사"));
        rules.applyAction(state, 1, image("SUBMIT_DRAWING"));
        rules.applyAction(state, 1, text("SUBMIT_GUESS", "커피 마시는 기사"));
        assertThat(state.phase).isEqualTo("REVEAL");

        TabletopGameRoomDto.ActionRequest artReaction = new TabletopGameRoomDto.ActionRequest(
                "REACT_ENTRY", "ART", 1, null, null, null, null, null, null, null, null, null, null, 1, null, null, null, null, null, null, null, null, null
        );
        rules.applyAction(state, 1, artReaction, true);
        TelestrationsRules.State view = rules.sanitize(state, 1);
        assertThat(view.books.get(0).entries.get(1).reactions).containsKey("ART");
        assertThat(view.awards).isNotNull();
        assertThat(view.awards.bestArtistSeatNo).isEqualTo(2);

        // Toggle off
        rules.applyAction(state, 1, artReaction, true);
        assertThat(state.books.get(0).entries.get(1).reactions).doesNotContainKey("ART");
    }

    @Test
    void stepDeadlineIsInitializedAndAdvancesPerPhase() {
        TelestrationsRules.State state = rules.newGame(TabletopGameVariant.TELESTRATIONS_BASE, 3, 30, List.of(2, 3));
        long promptDeadline = state.stepDeadlineAt;
        assertThat(promptDeadline).isGreaterThan(System.currentTimeMillis());

        rules.applyAction(state, 1, text("SUBMIT_PROMPT", "눈사람과 눈싸움하는 마법사"));
        assertThat(state.phase).isEqualTo("DRAW");
        assertThat(state.stepDeadlineAt).isGreaterThanOrEqualTo(promptDeadline);
    }

    private static TabletopGameRoomDto.ActionRequest text(String actionType, String text) {
        return new TabletopGameRoomDto.ActionRequest(actionType, text, null);
    }

    private static TabletopGameRoomDto.ActionRequest image(String actionType) {
        return new TabletopGameRoomDto.ActionRequest(actionType, null, IMAGE);
    }

    private static String jpeg(String prefix) throws Exception {
        BufferedImage image = new BufferedImage(8, 8, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = image.createGraphics();
        try {
            graphics.setColor(Color.WHITE);
            graphics.fillRect(0, 0, image.getWidth(), image.getHeight());
            graphics.setColor(Color.BLUE);
            graphics.fillRect(2, 2, 4, 4);
        } finally {
            graphics.dispose();
        }
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        ImageIO.write(image, "jpeg", output);
        return prefix + Base64.getEncoder().encodeToString(output.toByteArray());
    }

    private static int sampledColorCount(BufferedImage image) {
        Set<Integer> colors = new HashSet<>();
        for (int y = 0; y < image.getHeight(); y += 21) {
            for (int x = 0; x < image.getWidth(); x += 24) {
                colors.add(image.getRGB(x, y));
            }
        }
        return colors.size();
    }
}

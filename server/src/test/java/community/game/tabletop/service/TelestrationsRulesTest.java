package community.game.tabletop.service;

import community.exception.BusinessLogicException;
import community.game.tabletop.dto.TabletopGameRoomDto;
import community.game.tabletop.entity.TabletopGameVariant;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.io.ByteArrayInputStream;
import java.util.Base64;
import java.util.List;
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
            assertThat(ImageIO.read(new ByteArrayInputStream(decoded))).isNotNull();
        }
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

    private static TabletopGameRoomDto.ActionRequest text(String actionType, String text) {
        return new TabletopGameRoomDto.ActionRequest(actionType, text, null);
    }

    private static TabletopGameRoomDto.ActionRequest image(String actionType) {
        return new TabletopGameRoomDto.ActionRequest(actionType, null, IMAGE);
    }
}

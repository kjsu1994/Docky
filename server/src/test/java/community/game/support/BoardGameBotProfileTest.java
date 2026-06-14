package community.game.support;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class BoardGameBotProfileTest {

    @Test
    void profilesExposeStableSeatNamesAndTraits() {
        BoardGameBotProfile first = BoardGameBotProfile.forSeat("LAS_VEGAS", 3);
        BoardGameBotProfile second = BoardGameBotProfile.forSeat("LAS_VEGAS", 3);

        assertThat(first.name).isEqualTo("AI Rook");
        assertThat(first.archetype).isNotBlank();
        assertThat(first.styleSummary).isNotBlank();
        assertThat(first.riskTolerance).isBetween(0.0, 1.0);
        assertThat(first.patience).isBetween(0.0, 1.0);
        assertThat(first.opportunism).isBetween(0.0, 1.0);
        assertThat(first.disruption).isBetween(0.0, 1.0);
        assertThat(first.noise("choice", 2, 5)).isEqualTo(second.noise("choice", 2, 5));
    }

    @Test
    void sameSeatKeepsIdentityAcrossGamesWhileAllowingGameTuning() {
        BoardGameBotProfile lasVegas = BoardGameBotProfile.forSeat("LAS_VEGAS", 4);
        BoardGameBotProfile noThanks = BoardGameBotProfile.forSeat("NO_THANKS", 4);

        assertThat(lasVegas.name).isEqualTo("AI Sia");
        assertThat(noThanks.name).isEqualTo("AI Sia");
        assertThat(lasVegas.riskTolerance).isBetween(0.0, 1.0);
        assertThat(noThanks.riskTolerance).isBetween(0.0, 1.0);
    }
}

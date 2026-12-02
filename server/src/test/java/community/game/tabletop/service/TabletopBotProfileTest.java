package community.game.tabletop.service;

import community.game.tabletop.entity.TabletopGameVariant;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class TabletopBotProfileTest {

    @Test
    void snapshotsExposeStableNamesAndPersonalityTraits() {
        List<TabletopBotProfile.Snapshot> first = TabletopBotProfile.snapshotsFor("MAHE", List.of(2, 3, 4));
        List<TabletopBotProfile.Snapshot> second = TabletopBotProfile.snapshotsFor("MAHE", List.of(2, 3, 4));

        assertThat(first).hasSize(3);
        assertThat(first).extracting(snapshot -> snapshot.seatNo).containsExactly(2, 3, 4);
        assertThat(first).extracting(snapshot -> snapshot.name).containsExactly("AI Mina", "AI Rook", "AI Sia");
        assertThat(first).usingRecursiveComparison().isEqualTo(second);
        assertThat(first).allSatisfy(snapshot -> {
            assertThat(snapshot.archetype).isNotBlank();
            assertThat(snapshot.styleSummary).isNotBlank();
            assertThat(snapshot.riskTolerance).isBetween(0.0, 1.0);
            assertThat(snapshot.patience).isBetween(0.0, 1.0);
            assertThat(snapshot.opportunism).isBetween(0.0, 1.0);
            assertThat(snapshot.disruption).isBetween(0.0, 1.0);
        });
    }

    @Test
    void tabletopStatesExposeBotProfilesForBotSeats() {
        assertProfiles(new CatanRules(() -> 3).newGame(TabletopGameVariant.CATAN_BASE, 3, List.of(2, 3)).botProfiles, 2, 3);
        assertProfiles(new BlokusRules().newGame(TabletopGameVariant.BLOKUS_BASE, 2, List.of(2)).botProfiles, 2);
        assertProfiles(new MaheRules(() -> 3).newGame(TabletopGameVariant.MAHE_BASE, 2, List.of(2)).botProfiles, 2);
        assertProfiles(new DalmutiRules().newGame(TabletopGameVariant.DALMUTI_BASE, 4, List.of(2, 3, 4)).botProfiles, 2, 3, 4);
        assertProfiles(new CitadelsRules().newGame(TabletopGameVariant.CITADELS_BASE, 2, List.of(2)).botProfiles, 2);
        assertProfiles(new SixNimmtRules().newGame(TabletopGameVariant.SIX_NIMMT_BASE, 2, List.of(2)).botProfiles, 2);
        assertProfiles(new TelestrationsRules().newGame(TabletopGameVariant.TELESTRATIONS_BASE, 3, List.of(2, 3)).botProfiles, 2, 3);
        assertProfiles(new MafiaRules().newGame(TabletopGameVariant.MAFIA_BASE, 5, 30, List.of(2, 3, 4, 5)).botProfiles, 2, 3, 4, 5);
        assertProfiles(new PokerRules().newGame(TabletopGameVariant.POKER_BASE, 1, 3).botProfiles, 2, 3, 4);
    }

    private void assertProfiles(List<TabletopBotProfile.Snapshot> profiles, int... seatNos) {
        assertThat(profiles).hasSize(seatNos.length);
        assertThat(profiles)
                .extracting(snapshot -> snapshot.seatNo)
                .containsExactly(Arrays.stream(seatNos).boxed().toArray(Integer[]::new));
        assertThat(profiles).allSatisfy(snapshot -> {
            assertThat(snapshot.name).startsWith("AI ");
            assertThat(snapshot.archetype).isNotBlank();
            assertThat(snapshot.styleSummary).isNotBlank();
        });
    }
}

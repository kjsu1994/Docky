package community.game.tabletop.service;

import community.game.tabletop.dto.TabletopGameRoomDto;
import community.game.tabletop.entity.TabletopGameVariant;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class MafiaRulesTest {
    private final MafiaRules rules = new MafiaRules();

    @Test
    void variantsTogglePoliceAndDoctorRoles() {
        MafiaRules.State base = rules.newGame(TabletopGameVariant.MAFIA_BASE, 6);
        MafiaRules.State policeOnly = rules.newGame(TabletopGameVariant.MAFIA_POLICE_ONLY, 6);
        MafiaRules.State doctorOnly = rules.newGame(TabletopGameVariant.MAFIA_DOCTOR_ONLY, 6);
        MafiaRules.State noSpecials = rules.newGame(TabletopGameVariant.MAFIA_NO_SPECIALS, 6);

        assertThat(base.policeEnabled).isTrue();
        assertThat(base.doctorEnabled).isTrue();
        assertThat(roleCount(base, "POLICE")).isEqualTo(1);
        assertThat(roleCount(base, "DOCTOR")).isEqualTo(1);

        assertThat(policeOnly.policeEnabled).isTrue();
        assertThat(policeOnly.doctorEnabled).isFalse();
        assertThat(roleCount(policeOnly, "POLICE")).isEqualTo(1);
        assertThat(roleCount(policeOnly, "DOCTOR")).isZero();

        assertThat(doctorOnly.policeEnabled).isFalse();
        assertThat(doctorOnly.doctorEnabled).isTrue();
        assertThat(roleCount(doctorOnly, "POLICE")).isZero();
        assertThat(roleCount(doctorOnly, "DOCTOR")).isEqualTo(1);

        assertThat(noSpecials.policeEnabled).isFalse();
        assertThat(noSpecials.doctorEnabled).isFalse();
        assertThat(roleCount(noSpecials, "POLICE")).isZero();
        assertThat(roleCount(noSpecials, "DOCTOR")).isZero();
    }

    @Test
    void playsProtectedNightPoliceCheckAndTownVoteWin() {
        MafiaRules.State state = rules.newGame(TabletopGameVariant.MAFIA_BASE, 6, 20);
        int mafia = seatWithRole(state, "MAFIA");
        int police = seatWithRole(state, "POLICE");
        int doctor = seatWithRole(state, "DOCTOR");
        int target = state.players.stream()
                .filter(player -> !"MAFIA".equals(player.role) && player.seatNo != doctor)
                .map(player -> player.seatNo)
                .findFirst()
                .orElseThrow();

        MafiaRules.State mafiaView = rules.sanitize(state, mafia);
        MafiaRules.State targetView = rules.sanitize(state, target);

        assertThat(mafiaView.mafiaSeatNos).contains(mafia);
        assertThat(mafiaView.players).filteredOn(player -> player.seatNo == mafia).first()
                .extracting(player -> player.role).isEqualTo("MAFIA");
        assertThat(targetView.players).filteredOn(player -> player.seatNo == mafia).first()
                .extracting(player -> player.role).isNull();

        rules.applyAction(state, 1, action("ADVANCE", null));
        assertThat(state.phase).isEqualTo("NIGHT_MAFIA");

        rules.applyAction(state, mafia, action("MAFIA_KILL", target));
        assertThat(rules.sanitize(state, mafia).completedSeatNos).containsExactly(mafia);
        assertThat(rules.sanitize(state, target).completedSeatNos).isEmpty();
        assertThat(rules.sanitize(state, target).aliveMafiaCount).isEqualTo(1);
        rules.applyAction(state, 1, action("ADVANCE", null));
        assertThat(state.phase).isEqualTo("NIGHT_POLICE");

        rules.applyAction(state, police, action("POLICE_CHECK", mafia));
        MafiaRules.State policeView = rules.sanitize(state, police);
        assertThat(policeView.myInvestigationResult.targetSeatNo).isEqualTo(mafia);
        assertThat(policeView.myInvestigationResult.mafia).isTrue();

        rules.applyAction(state, 1, action("ADVANCE", null));
        assertThat(state.phase).isEqualTo("NIGHT_DOCTOR");

        rules.applyAction(state, doctor, action("DOCTOR_SAVE", target));
        rules.applyAction(state, 1, action("ADVANCE", null));
        assertThat(state.phase).isEqualTo("DAWN");
        assertThat(state.lastNightResult.protectedByDoctor).isTrue();
        assertThat(state.players).filteredOn(player -> player.seatNo == target).first()
                .extracting(player -> player.alive).isEqualTo(true);

        rules.applyAction(state, 1, action("ADVANCE", null));
        rules.applyAction(state, 1, action("ADVANCE", null));
        assertThat(state.phase).isEqualTo("VOTING");

        for (MafiaRules.PlayerState player : state.players) {
            if (!player.alive) continue;
            int voteTarget = player.seatNo == mafia ? target : mafia;
            rules.applyAction(state, player.seatNo, action("VOTE", voteTarget));
        }
        rules.applyAction(state, 1, action("ADVANCE", null));

        assertThat(state.phase).isEqualTo("FINISHED");
        assertThat(state.winnerTeam).isEqualTo("TOWN");
        assertThat(state.players).filteredOn(player -> player.seatNo == mafia).first()
                .extracting(player -> player.alive).isEqualTo(false);
    }

    @Test
    void noSpecialsVariantSkipsPoliceAndDoctorNightSteps() {
        MafiaRules.State state = rules.newGame(TabletopGameVariant.MAFIA_NO_SPECIALS, 5, 20);
        int mafia = seatWithRole(state, "MAFIA");
        int target = state.players.stream()
                .filter(player -> !"MAFIA".equals(player.role))
                .map(player -> player.seatNo)
                .findFirst()
                .orElseThrow();

        rules.applyAction(state, 1, action("ADVANCE", null));
        rules.applyAction(state, mafia, action("MAFIA_KILL", target));
        rules.applyAction(state, 1, action("ADVANCE", null));

        assertThat(state.phase).isEqualTo("DAWN");
        assertThat(state.lastNightResult.killedSeatNo).isEqualTo(target);
        assertThat(state.players).filteredOn(player -> player.seatNo == target).first()
                .extracting(player -> player.revealedRole).isEqualTo("CITIZEN");
    }

    @Test
    void botNightActionAdvancesUntilTheNextHumanRoleDecision() {
        MafiaRules.State state = controlledState();
        state.phase = "NIGHT_MAFIA";
        state.roundNo = 1;

        rules.playBots(state);

        assertThat(state.phase).isEqualTo("NIGHT_POLICE");
        assertThat(state.mafiaVotes).containsKey(2);
        assertThat(state.policeSeatNo).isEqualTo(1);
        assertThat(state.completedSeatNos).isEmpty();
    }

    @Test
    void botVotesAreSubmittedButHumanVoteIsStillRequired() {
        MafiaRules.State state = controlledState();
        state.phase = "VOTING";

        rules.playBots(state);

        assertThat(state.phase).isEqualTo("VOTING");
        assertThat(state.votes).containsKeys(2, 3, 4, 5);
        assertThat(state.votes).doesNotContainKey(1);
        assertThat(state.completedSeatNos).containsExactly(2, 3, 4, 5);
    }

    private int roleCount(MafiaRules.State state, String role) {
        return (int) state.players.stream().filter(player -> role.equals(player.role)).count();
    }

    private int seatWithRole(MafiaRules.State state, String role) {
        return state.players.stream()
                .filter(player -> role.equals(player.role))
                .map(player -> player.seatNo)
                .findFirst()
                .orElseThrow();
    }

    private TabletopGameRoomDto.ActionRequest action(String actionType, Integer targetSeatNo) {
        return new TabletopGameRoomDto.ActionRequest(
                actionType,
                null,
                null,
                null,
                null,
                null,
                null,
                List.of(),
                null,
                null,
                null,
                null,
                targetSeatNo,
                null,
                null,
                null,
                null,
                null
        );
    }

    private MafiaRules.State controlledState() {
        MafiaRules.State state = new MafiaRules.State();
        state.game = "MAFIA";
        state.variantCode = "BASE";
        state.variantName = "Base";
        state.playerCount = 5;
        state.mafiaCount = 1;
        state.alivePlayerCount = 5;
        state.aliveMafiaCount = 1;
        state.aliveTownCount = 4;
        state.turnSeconds = 20;
        state.policeEnabled = true;
        state.doctorEnabled = true;
        state.policeSeatNo = 1;
        state.doctorSeatNo = 3;
        state.botSeatNos = new java.util.ArrayList<>(List.of(2, 3, 4, 5));
        state.players.add(player(1, "POLICE", "TOWN"));
        state.players.add(player(2, "MAFIA", "MAFIA"));
        state.players.add(player(3, "DOCTOR", "TOWN"));
        state.players.add(player(4, "CITIZEN", "TOWN"));
        state.players.add(player(5, "CITIZEN", "TOWN"));
        return state;
    }

    private MafiaRules.PlayerState player(int seatNo, String role, String team) {
        MafiaRules.PlayerState player = new MafiaRules.PlayerState();
        player.seatNo = seatNo;
        player.role = role;
        player.team = team;
        player.alive = true;
        return player;
    }
}

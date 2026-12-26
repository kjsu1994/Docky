package community.game.tabletop.service;

import community.exception.BusinessLogicException;
import community.game.tabletop.dto.TabletopGameRoomDto;
import community.game.tabletop.entity.TabletopGameVariant;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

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
    void sanitizedViewsExposeOnlyTheCurrentRoleActionForEachPhase() {
        MafiaRules.State state = rules.newGame(TabletopGameVariant.MAFIA_BASE, 6, 20);
        int mafia = seatWithRole(state, "MAFIA");
        int police = seatWithRole(state, "POLICE");
        int doctor = seatWithRole(state, "DOCTOR");
        int citizen = seatWithRole(state, "CITIZEN");
        int nightTarget = state.players.stream()
                .filter(player -> !"MAFIA".equals(player.role))
                .map(player -> player.seatNo)
                .findFirst()
                .orElseThrow();

        assertThat(rules.sanitize(state, mafia).availableActions).isEmpty();

        rules.applyAction(state, 1, action("ADVANCE", null));
        assertThat(state.phase).isEqualTo("NIGHT_MAFIA");
        assertThat(rules.sanitize(state, mafia).availableActions).containsExactly("MAFIA_KILL");
        assertThat(rules.sanitize(state, citizen).availableActions).isEmpty();

        rules.applyAction(state, mafia, action("MAFIA_KILL", nightTarget));
        assertThat(rules.sanitize(state, mafia).mySubmitted).isTrue();
        rules.applyAction(state, 1, action("ADVANCE", null));

        assertThat(state.phase).isEqualTo("NIGHT_POLICE");
        assertThat(rules.sanitize(state, police).availableActions).containsExactly("POLICE_CHECK");
        assertThat(rules.sanitize(state, mafia).availableActions).isEmpty();

        rules.applyAction(state, police, action("POLICE_CHECK", mafia));
        rules.applyAction(state, 1, action("ADVANCE", null));

        assertThat(state.phase).isEqualTo("NIGHT_DOCTOR");
        assertThat(rules.sanitize(state, doctor).availableActions).containsExactly("DOCTOR_SAVE");
        assertThat(rules.sanitize(state, police).availableActions).isEmpty();

        rules.applyAction(state, doctor, action("DOCTOR_SAVE", nightTarget));
        rules.applyAction(state, 1, action("ADVANCE", null));
        rules.applyAction(state, 1, action("ADVANCE", null));
        rules.applyAction(state, 1, action("ADVANCE", null));

        assertThat(state.phase).isEqualTo("VOTING");
        assertThat(rules.sanitize(state, mafia).availableActions).containsExactly("VOTE");
        assertThat(rules.sanitize(state, citizen).availableActions).containsExactly("VOTE");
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

    @Test
    void mafiaBotNightTargetPrioritizesPreviousAccuserOverHiddenSpecialRole() {
        MafiaRules.State state = controlledState();
        state.botSeatNos = new java.util.ArrayList<>(List.of(2));
        state.phase = "NIGHT_MAFIA";
        state.roundNo = 2;
        state.lastTrialResult = new MafiaRules.TrialResult();
        state.lastTrialResult.votes.put(4, 2);

        rules.playBots(state);

        assertThat(state.mafiaVotes).containsEntry(2, 4);
    }

    @Test
    void citizenBotFollowsPublicVotePressureInsteadOfHiddenRoleKnowledge() {
        MafiaRules.State state = controlledState();
        state.botSeatNos = new java.util.ArrayList<>(List.of(4));
        state.phase = "VOTING";
        state.roundNo = 2;
        state.votes.put(1, 5);
        state.votes.put(3, 5);

        rules.playBots(state);

        assertThat(state.votes).containsEntry(4, 5);
    }

    @Test
    void policeBotVotesForPositiveInvestigation() {
        MafiaRules.State state = controlledState();
        state.botSeatNos = new java.util.ArrayList<>(List.of(1));
        state.phase = "VOTING";
        state.roundNo = 2;
        state.votes.put(3, 5);
        state.votes.put(4, 5);
        state.policeInvestigation = new MafiaRules.Investigation();
        state.policeInvestigation.roundNo = 2;
        state.policeInvestigation.targetSeatNo = 2;
        state.policeInvestigation.mafia = true;

        rules.playBots(state);

        assertThat(state.votes).containsEntry(1, 2);
    }

    @Test
    void doctorBotRepeatsSuccessfulProtectionTarget() {
        MafiaRules.State state = controlledState();
        state.botSeatNos = new java.util.ArrayList<>(List.of(3));
        state.phase = "NIGHT_DOCTOR";
        state.roundNo = 2;
        state.lastNightResult = new MafiaRules.NightResult();
        state.lastNightResult.roundNo = 1;
        state.lastNightResult.targetSeatNo = 4;
        state.lastNightResult.doctorTargetSeatNo = 4;
        state.lastNightResult.protectedByDoctor = true;

        rules.playBots(state);

        assertThat(state.doctorTargetSeatNo).isEqualTo(4);
    }

    @Test
    void secondDayVotingStartsWithFreshHumanSubmissionState() {
        MafiaRules.State state = controlledState();
        state.botSeatNos = new java.util.ArrayList<>();
        state.phase = "VOTING";
        state.roundNo = 1;

        rules.applyAction(state, 1, action("VOTE", 2));
        rules.applyAction(state, 2, action("VOTE", 1));
        rules.applyAction(state, 3, action("VOTE", 2));
        rules.applyAction(state, 4, action("VOTE", 1));
        rules.applyAction(state, 5, action("VOTE", 3));
        assertThat(state.votes).hasSize(5);

        rules.applyAction(state, 1, action("ADVANCE", null));
        assertThat(state.phase).isEqualTo("TRIAL_RESULT");
        assertThat(state.lastTrialResult.executedSeatNo).isZero();

        rules.applyAction(state, 1, action("ADVANCE", null));
        assertThat(state.phase).isEqualTo("NIGHT_MAFIA");
        assertThat(state.roundNo).isEqualTo(2);

        rules.applyAction(state, 2, action("MAFIA_KILL", 4));
        rules.applyAction(state, 1, action("ADVANCE", null));
        rules.applyAction(state, 1, action("POLICE_CHECK", 2));
        rules.applyAction(state, 1, action("ADVANCE", null));
        rules.applyAction(state, 3, action("DOCTOR_SAVE", 4));
        rules.applyAction(state, 1, action("ADVANCE", null));
        assertThat(state.phase).isEqualTo("DAWN");
        assertThat(state.lastNightResult.protectedByDoctor).isTrue();

        rules.applyAction(state, 1, action("ADVANCE", null));
        rules.applyAction(state, 1, action("ADVANCE", null));
        assertThat(state.phase).isEqualTo("VOTING");
        assertThat(state.roundNo).isEqualTo(2);
        assertThat(state.votes).isEmpty();
        assertThat(state.votedSeatNos).isEmpty();
        assertThat(state.completedSeatNos).isEmpty();

        MafiaRules.State humanView = rules.sanitize(state, 1);
        assertThat(humanView.mySubmitted).isFalse();
        assertThat(humanView.availableActions).containsExactly("VOTE");

        rules.applyAction(state, 1, action("VOTE", 2));
        assertThat(rules.sanitize(state, 1).mySubmitted).isTrue();
    }

    @Test
    void policeBotDoesNotReinvestigateAlreadyCheckedSeat() {
        MafiaRules.State state = controlledState();
        state.botSeatNos = new java.util.ArrayList<>(List.of(1));
        state.phase = "NIGHT_POLICE";
        state.roundNo = 2;
        MafiaRules.Investigation prev = new MafiaRules.Investigation();
        prev.roundNo = 1;
        prev.targetSeatNo = 2;
        prev.mafia = false;
        state.policeInvestigation = prev;
        state.policeInvestigationHistory.add(prev);

        rules.playBots(state);

        assertThat(state.policeTargetSeatNo).isNotEqualTo(2);
        assertThat(state.policeInvestigationHistory).hasSize(2);
        assertThat(state.policeInvestigationHistory.get(1).targetSeatNo).isNotEqualTo(2);
    }

    @Test
    void mafiaBotTeamCoordinatesSameNightTarget() {
        MafiaRules.State state = controlledState();
        state.players.add(player(6, "MAFIA", "MAFIA"));
        state.playerCount = 6;
        state.mafiaCount = 2;
        state.alivePlayerCount = 6;
        state.aliveMafiaCount = 2;
        state.botSeatNos = new java.util.ArrayList<>(List.of(2, 6));
        state.phase = "NIGHT_MAFIA";
        state.roundNo = 2;
        // 2번 마피아가 이미 4번을 지목한 상태에서 6번 마피아가 행동하면 표 분산 대신 합의해야 한다.
        state.mafiaVotes.put(2, 4);

        rules.playBots(state);

        assertThat(state.mafiaVotes).containsEntry(6, 4);
    }

    @Test
    void discussionPhaseGeneratesRoleAwareAiStatementsAndPoliceClaim() {
        MafiaRules.State state = controlledState();
        state.botSeatNos = new java.util.ArrayList<>(List.of(1, 2, 3, 4));
        state.phase = "DAWN";
        state.roundNo = 2;
        MafiaRules.Investigation foundMafia = new MafiaRules.Investigation();
        foundMafia.roundNo = 1;
        foundMafia.targetSeatNo = 2;
        foundMafia.mafia = true;
        state.policeInvestigation = foundMafia;
        state.policeInvestigationHistory.add(foundMafia);

        rules.applyAction(state, 5, action("ADVANCE", null));

        assertThat(state.phase).isEqualTo("DISCUSSION");
        assertThat(state.publicRoleClaims).containsEntry(1, "POLICE");
        assertThat(state.discussionLog)
                .anySatisfy(stmt -> {
                    assertThat(stmt.seatNo).isEqualTo(1);
                    assertThat(stmt.kind).isEqualTo("POLICE_CLAIM");
                    assertThat(stmt.targetSeatNo).isEqualTo(2);
                });
        // 마피아 2번도 맞경찰 블러핑이나 반박 발언을 생성해야 한다.
        assertThat(state.discussionLog)
                .anySatisfy(stmt -> assertThat(stmt.seatNo).isEqualTo(2));
    }

    @Test
    void humanStatementUpdatesDiscussionLogAndInfluencesBotReaction() {
        MafiaRules.State state = controlledState();
        state.botSeatNos = new java.util.ArrayList<>(List.of(2, 3, 4, 5));
        state.phase = "DISCUSSION";
        state.roundNo = 1;

        rules.applyAction(state, 1, statementAction("CLAIM_POLICE_MAFIA", 2, null));

        assertThat(state.publicRoleClaims).containsEntry(1, "POLICE");
        assertThat(state.discussionLog)
                .anySatisfy(stmt -> {
                    assertThat(stmt.seatNo).isEqualTo(1);
                    assertThat(stmt.kind).isEqualTo("POLICE_CLAIM");
                    assertThat(stmt.targetSeatNo).isEqualTo(2);
                });
        // 마피아 2번이 즉각 반박/맞경찰 발언을 남기거나 시민팀 봇이 반응해야 한다.
        assertThat(state.discussionLog.size()).isGreaterThanOrEqualTo(2);
        assertThat(state.discussionLog)
                .anySatisfy(stmt -> assertThat(stmt.seatNo).isEqualTo(2));
    }

    private TabletopGameRoomDto.ActionRequest statementAction(String pieceCode, Integer targetSeatNo, String text) {
        return new TabletopGameRoomDto.ActionRequest(
                "STATEMENT",
                pieceCode,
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

    @Test
    void extendDiscussionAddsThirtySecondsUpToMaxTwoTimesAndResetsNextPhase() {
        MafiaRules.State state = controlledState();
        state.phase = "DISCUSSION";
        long initialEndsAt = System.currentTimeMillis() + 45_000L;
        state.phaseEndsAt = initialEndsAt;
        state.phaseDurationSeconds = 45;

        // Solo human + 4 bots -> 1 click immediately extends +30s
        rules.applyAction(state, 1, action("EXTEND_DISCUSSION", null), false, 30);
        assertThat(state.discussionExtensionsUsed).isEqualTo(1);
        assertThat(state.phaseDurationSeconds).isEqualTo(75);
        assertThat(state.phaseEndsAt).isGreaterThanOrEqualTo(initialEndsAt + 29_000L);

        rules.applyAction(state, 1, action("EXTEND_DISCUSSION", null), false, 30);
        assertThat(state.discussionExtensionsUsed).isEqualTo(2);
        assertThat(state.phaseDurationSeconds).isEqualTo(105);

        // 3rd extension is rejected
        assertThatThrownBy(() -> rules.applyAction(state, 1, action("EXTEND_DISCUSSION", null), false, 30))
                .isInstanceOf(BusinessLogicException.class);
    }

    @Test
    void multiHumanExtendAndSkipDiscussionRequireMajorityUnlessHost() {
        MafiaRules.State state = controlledState();
        state.botSeatNos = new java.util.ArrayList<>(); // all 5 seats are humans -> majority = 3
        state.phase = "DISCUSSION";
        state.phaseEndsAt = System.currentTimeMillis() + 50_000L;
        state.phaseDurationSeconds = 50;

        // Non-host vote 1 & 2 accumulate without extending yet
        rules.applyAction(state, 2, action("EXTEND_DISCUSSION", null), false, 30);
        assertThat(state.discussionExtensionsUsed).isEqualTo(0);
        assertThat(state.discussionExtendVoterSeatNos).containsExactly(2);

        rules.applyAction(state, 3, action("EXTEND_DISCUSSION", null), false, 30);
        assertThat(state.discussionExtensionsUsed).isEqualTo(0);
        assertThat(state.discussionExtendVoterSeatNos).containsExactly(2, 3);

        // 3rd human vote hits majority -> extends immediately and clears votes
        rules.applyAction(state, 4, action("EXTEND_DISCUSSION", null), false, 30);
        assertThat(state.discussionExtensionsUsed).isEqualTo(1);
        assertThat(state.phaseDurationSeconds).isEqualTo(80);
        assertThat(state.discussionExtendVoterSeatNos).isEmpty();

        // Host can skip discussion directly into VOTING
        rules.applyAction(state, 1, action("SKIP_DISCUSSION", null), true, 30);
        assertThat(state.phase).isEqualTo("VOTING");
        assertThat(state.discussionExtensionsUsed).isEqualTo(0);
    }

    @Test
    void deadPlayerCannotExtendDiscussion() {
        MafiaRules.State state = controlledState();
        state.phase = "DISCUSSION";
        state.players.get(0).alive = false;

        assertThatThrownBy(() -> rules.applyAction(state, 1, action("EXTEND_DISCUSSION", null), true, 30))
                .isInstanceOf(BusinessLogicException.class);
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

package community.game.tabletop.service;

import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;
import community.game.tabletop.dto.TabletopGameRoomDto;
import community.game.tabletop.entity.TabletopGameCode;
import community.game.tabletop.entity.TabletopGameVariant;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Random;
import java.util.stream.Collectors;

@Component
public class MafiaRules {
    private static final int MAX_EVENTS = 80;
    private static final int DISCUSSION_EXTEND_SECONDS = 30;
    private static final int MAX_DISCUSSION_EXTENSIONS = 2;

    public State newGame(TabletopGameVariant variant, int playerCount) {
        return newGame(variant, playerCount, 30);
    }

    public State newGame(TabletopGameVariant variant, int playerCount, int turnSeconds) {
        TabletopGameVariant effectiveVariant = variant == null ? TabletopGameVariant.MAFIA_BASE : variant;
        if (effectiveVariant.getGameCode() != TabletopGameCode.MAFIA
                || playerCount < effectiveVariant.getMinPlayers()
                || playerCount > effectiveVariant.getMaxPlayers()) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }

        State state = new State();
        state.game = "MAFIA";
        state.variantCode = effectiveVariant.getCode();
        state.variantName = effectiveVariant.getDisplayName();
        state.playerCount = playerCount;
        state.policeEnabled = !"DOCTOR_ONLY".equals(effectiveVariant.getCode()) && !"NO_SPECIALS".equals(effectiveVariant.getCode());
        state.doctorEnabled = !"POLICE_ONLY".equals(effectiveVariant.getCode()) && !"NO_SPECIALS".equals(effectiveVariant.getCode());
        state.turnSeconds = Math.max(10, Math.min(180, turnSeconds));
        assignRoles(state);
        beginPhase(state, "ROLE_REVEAL", 14, "역할을 확인하세요. 다른 사람에게는 내 역할이 보이지 않습니다.");
        return state;
    }

    public State newGame(TabletopGameVariant variant, int playerCount, int turnSeconds, List<Integer> botSeatNos) {
        State state = newGame(variant, playerCount, turnSeconds);
        state.botSeatNos = sanitizedBotSeatNos(playerCount, botSeatNos);
        state.botProfiles = TabletopBotProfile.snapshotsFor("MAFIA", state.botSeatNos);
        playBots(state);
        return state;
    }

    public State applyAction(State state, int seatNo, TabletopGameRoomDto.ActionRequest request) {
        return applyAction(state, seatNo, request, true, state == null ? 30 : state.turnSeconds);
    }

    public State applyAction(State state,
                             int seatNo,
                             TabletopGameRoomDto.ActionRequest request,
                             boolean host,
                             int turnSeconds) {
        if (state == null || "FINISHED".equals(state.phase)) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        state.turnSeconds = Math.max(10, Math.min(180, turnSeconds));
        String actionType = request == null || request.getActionType() == null
                ? ""
                : request.getActionType().trim().toUpperCase();
        if ("ADVANCE".equals(actionType)) {
            advance(state, host);
            playBots(state);
            return state;
        }
        PlayerState actor = player(state, seatNo);
        if (actor == null || !actor.alive) {
            throw new BusinessLogicException(ExceptionCode.ACCESS_DENIED);
        }
        if ("MAFIA_KILL".equals(actionType)) {
            mafiaKill(state, actor, request == null ? null : request.getTargetSeatNo());
            playBots(state);
            return state;
        }
        if ("POLICE_CHECK".equals(actionType)) {
            policeCheck(state, actor, request == null ? null : request.getTargetSeatNo());
            playBots(state);
            return state;
        }
        if ("DOCTOR_SAVE".equals(actionType)) {
            doctorSave(state, actor, request == null ? null : request.getTargetSeatNo());
            playBots(state);
            return state;
        }
        if ("VOTE".equals(actionType)) {
            vote(state, actor, request == null ? null : request.getTargetSeatNo());
            playBots(state);
            return state;
        }
        if ("STATEMENT".equals(actionType)) {
            submitStatement(state, actor, request);
            return state;
        }
        if ("EXTEND_DISCUSSION".equals(actionType)) {
            extendDiscussion(state, actor, host);
            return state;
        }
        if ("SKIP_DISCUSSION".equals(actionType)) {
            skipDiscussion(state, actor, host);
            return state;
        }
        throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
    }

    public void playBots(State state) {
        if (state == null || state.botSeatNos == null || state.botSeatNos.isEmpty()) {
            return;
        }
        int guard = 0;
        while (!"FINISHED".equals(state.phase) && guard++ < 200) {
            boolean acted = playBotActionsForCurrentPhase(state);
            if (hasHumanActionPending(state)) {
                return;
            }
            if (isAutoAdvanceBotPhase(state) && isPhaseActionComplete(state)) {
                advance(state, true);
                continue;
            }
            if (!acted) {
                return;
            }
        }
    }

    public State sanitize(State source, Integer viewerSeatNo) {
        State target = new State();
        target.game = source.game;
        target.variantCode = source.variantCode;
        target.variantName = source.variantName;
        target.playerCount = source.playerCount;
        refreshCounts(source);
        target.mafiaCount = source.mafiaCount;
        target.alivePlayerCount = source.alivePlayerCount;
        target.aliveMafiaCount = source.aliveMafiaCount;
        target.aliveTownCount = source.aliveTownCount;
        target.roundNo = source.roundNo;
        target.phase = source.phase;
        target.phaseStartedAt = source.phaseStartedAt;
        target.phaseEndsAt = source.phaseEndsAt;
        target.phaseDurationSeconds = source.phaseDurationSeconds;
        target.turnSeconds = source.turnSeconds;
        target.discussionExtensionsUsed = source.discussionExtensionsUsed;
        target.discussionMaxExtensions = MAX_DISCUSSION_EXTENSIONS;
        target.discussionExtendSeconds = DISCUSSION_EXTEND_SECONDS;
        target.discussionExtendVoterSeatNos = new ArrayList<>(source.discussionExtendVoterSeatNos);
        target.discussionSkipVoterSeatNos = new ArrayList<>(source.discussionSkipVoterSeatNos);
        target.discussionRequiredVotes = requiredHumanDiscussionVotes(source);
        target.policeEnabled = source.policeEnabled;
        target.doctorEnabled = source.doctorEnabled;
        target.botSeatNos = new ArrayList<>(source.botSeatNos);
        target.botProfiles = TabletopBotProfile.copySnapshots(source.botProfiles, "MAFIA", target.botSeatNos);
        target.winnerTeam = source.winnerTeam;
        target.outcomeMessage = source.outcomeMessage;
        target.narratorLine = source.narratorLine;
        PlayerState viewer = viewerSeatNo == null ? null : player(source, viewerSeatNo);
        boolean revealAll = "FINISHED".equals(source.phase);
        boolean viewerMafia = viewer != null && "MAFIA".equals(viewer.role);
        target.completedSeatNos = visibleCompletedSeatNos(source, viewer, revealAll, viewerMafia);
        target.votedSeatNos = new ArrayList<>(source.votedSeatNos);
        target.lastNightResult = copyNightResult(source.lastNightResult);
        target.lastTrialResult = copyTrialResult(source.lastTrialResult);
        target.events = source.events.stream().map(this::copyEvent).collect(Collectors.toList());
        target.discussionLog = source.discussionLog.stream().map(this::copyStatement).collect(Collectors.toList());
        target.publicRoleClaims = new LinkedHashMap<>(source.publicRoleClaims);

        if (viewer != null) {
            target.viewerSeatNo = viewer.seatNo;
            target.myRole = viewer.role;
            target.myTeam = viewer.team;
            target.myAlive = viewer.alive;
            target.mySubmitted = submittedForPhase(source, viewer.seatNo);
            target.myTask = taskFor(source, viewer);
            if ("POLICE".equals(viewer.role)) {
                if (source.policeInvestigation != null) {
                    target.myInvestigationResult = copyInvestigation(source.policeInvestigation);
                }
                target.myInvestigationHistory = source.policeInvestigationHistory.stream()
                        .map(this::copyInvestigation)
                        .collect(Collectors.toList());
            } else if (revealAll) {
                target.myInvestigationHistory = source.policeInvestigationHistory.stream()
                        .map(this::copyInvestigation)
                        .collect(Collectors.toList());
            }
        }

        for (PlayerState player : source.players) {
            PlayerState next = copyPublicPlayer(player);
            if (revealAll || Objects.equals(viewerSeatNo, player.seatNo) || (viewerMafia && "MAFIA".equals(player.role))) {
                next.role = player.role;
                next.team = player.team;
            }
            target.players.add(next);
        }

        if (viewerMafia || revealAll) {
            target.mafiaSeatNos = source.players.stream()
                    .filter(player -> "MAFIA".equals(player.role))
                    .map(player -> player.seatNo)
                    .collect(Collectors.toList());
            target.mafiaVotes = new LinkedHashMap<>(source.mafiaVotes);
            target.mafiaTargetSeatNo = consensusTarget(source.mafiaVotes);
        }
        if (Objects.equals(viewerSeatNo, source.policeSeatNo) || revealAll) {
            target.policeTargetSeatNo = source.policeTargetSeatNo;
        }
        if (Objects.equals(viewerSeatNo, source.doctorSeatNo) || revealAll) {
            target.doctorTargetSeatNo = source.doctorTargetSeatNo;
        }
        if ("TRIAL_RESULT".equals(source.phase) || revealAll) {
            target.votes = new LinkedHashMap<>(source.votes);
            target.voteCounts = voteCounts(source.votes);
        } else if (viewerSeatNo != null && source.votes.containsKey(viewerSeatNo)) {
            target.myVoteTargetSeatNo = source.votes.get(viewerSeatNo);
        }
        target.availableActions = availableActions(source, viewer);
        return target;
    }

    private void assignRoles(State state) {
        List<String> roles = new ArrayList<>();
        int mafiaCount = mafiaCount(state.playerCount);
        state.mafiaCount = mafiaCount;
        for (int index = 0; index < mafiaCount; index += 1) {
            roles.add("MAFIA");
        }
        if (state.policeEnabled) roles.add("POLICE");
        if (state.doctorEnabled) roles.add("DOCTOR");
        while (roles.size() < state.playerCount) {
            roles.add("CITIZEN");
        }
        Collections.shuffle(roles, new Random(System.nanoTime()));
        for (int seatNo = 1; seatNo <= state.playerCount; seatNo += 1) {
            PlayerState player = new PlayerState();
            player.seatNo = seatNo;
            player.role = roles.get(seatNo - 1);
            player.team = "MAFIA".equals(player.role) ? "MAFIA" : "TOWN";
            player.alive = true;
            state.players.add(player);
            if ("POLICE".equals(player.role)) state.policeSeatNo = seatNo;
            if ("DOCTOR".equals(player.role)) state.doctorSeatNo = seatNo;
        }
        refreshCounts(state);
    }

    private int mafiaCount(int playerCount) {
        if (playerCount >= 10) return 3;
        if (playerCount >= 7) return 2;
        return 1;
    }

    private void mafiaKill(State state, PlayerState actor, Integer targetSeatNo) {
        if (!"NIGHT_MAFIA".equals(state.phase) || !"MAFIA".equals(actor.role)) {
            throw new BusinessLogicException(ExceptionCode.ACCESS_DENIED);
        }
        PlayerState target = requireAliveTarget(state, targetSeatNo);
        if ("MAFIA".equals(target.role)) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        state.mafiaVotes.put(actor.seatNo, target.seatNo);
        markCompleted(state, actor.seatNo);
        addEvent(state, "MAFIA_SELECTED", actor.seatNo, "마피아가 밤 대상을 선택했습니다.");
    }

    private void policeCheck(State state, PlayerState actor, Integer targetSeatNo) {
        if (!"NIGHT_POLICE".equals(state.phase) || !"POLICE".equals(actor.role) || !state.policeEnabled) {
            throw new BusinessLogicException(ExceptionCode.ACCESS_DENIED);
        }
        PlayerState target = requireAliveTarget(state, targetSeatNo);
        if (target.seatNo == actor.seatNo) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        state.policeTargetSeatNo = target.seatNo;
        Investigation investigation = new Investigation();
        investigation.roundNo = state.roundNo;
        investigation.targetSeatNo = target.seatNo;
        investigation.mafia = "MAFIA".equals(target.role);
        state.policeInvestigation = investigation;
        state.policeInvestigationHistory.removeIf(item -> item.targetSeatNo == target.seatNo);
        state.policeInvestigationHistory.add(copyInvestigation(investigation));
        markCompleted(state, actor.seatNo);
        addEvent(state, "POLICE_CHECKED", actor.seatNo, "경찰 조사가 완료되었습니다.");
    }

    private void doctorSave(State state, PlayerState actor, Integer targetSeatNo) {
        if (!"NIGHT_DOCTOR".equals(state.phase) || !"DOCTOR".equals(actor.role) || !state.doctorEnabled) {
            throw new BusinessLogicException(ExceptionCode.ACCESS_DENIED);
        }
        PlayerState target = requireAliveTarget(state, targetSeatNo);
        state.doctorTargetSeatNo = target.seatNo;
        markCompleted(state, actor.seatNo);
        addEvent(state, "DOCTOR_SELECTED", actor.seatNo, "의사가 보호 대상을 선택했습니다.");
    }

    private void vote(State state, PlayerState actor, Integer targetSeatNo) {
        if (!"VOTING".equals(state.phase)) {
            throw new BusinessLogicException(ExceptionCode.ACCESS_DENIED);
        }
        PlayerState target = requireAliveTarget(state, targetSeatNo);
        if (target.seatNo == actor.seatNo) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        state.votes.put(actor.seatNo, target.seatNo);
        if (!state.votedSeatNos.contains(actor.seatNo)) {
            state.votedSeatNos.add(actor.seatNo);
        }
        markCompleted(state, actor.seatNo);
        addEvent(state, "VOTE_CAST", actor.seatNo, "투표가 접수되었습니다.");
    }

    private void advance(State state, boolean host) {
        if (!host && System.currentTimeMillis() < state.phaseEndsAt) {
            throw new BusinessLogicException(ExceptionCode.ACCESS_DENIED);
        }
        switch (state.phase) {
            case "ROLE_REVEAL":
                startNight(state);
                break;
            case "NIGHT_MAFIA":
                advanceAfterMafia(state);
                break;
            case "NIGHT_POLICE":
                advanceAfterPolice(state);
                break;
            case "NIGHT_DOCTOR":
                resolveNightAndStartDawn(state);
                break;
            case "DAWN":
                beginPhase(state, "DISCUSSION", Math.max(45, state.turnSeconds * 2), "낮 토론 시간입니다. 의심되는 점을 말하고 투표를 준비하세요.");
                generateBotDiscussionStatements(state);
                break;
            case "DISCUSSION":
                state.votes.clear();
                state.votedSeatNos.clear();
                beginPhase(state, "VOTING", state.turnSeconds, "투표 시간입니다. 처형할 사람을 선택하세요.");
                break;
            case "VOTING":
                resolveVoteAndStartResult(state);
                break;
            case "TRIAL_RESULT":
                if (!finishIfVictory(state)) {
                    startNight(state);
                }
                break;
            default:
                throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
    }

    private void startNight(State state) {
        state.roundNo += 1;
        state.mafiaVotes.clear();
        state.policeTargetSeatNo = 0;
        state.doctorTargetSeatNo = 0;
        state.completedSeatNos.clear();
        state.votes.clear();
        state.votedSeatNos.clear();
        beginPhase(state, "NIGHT_MAFIA", state.turnSeconds, state.roundNo + "번째 밤입니다. 마피아는 제거할 대상을 고르세요.");
    }

    private void advanceAfterMafia(State state) {
        if (aliveRoleSeatNo(state, "POLICE") > 0 && state.policeEnabled) {
            state.completedSeatNos.clear();
            beginPhase(state, "NIGHT_POLICE", state.turnSeconds, "경찰은 조사할 대상을 선택하세요.");
            return;
        }
        advanceAfterPolice(state);
    }

    private void advanceAfterPolice(State state) {
        if (aliveRoleSeatNo(state, "DOCTOR") > 0 && state.doctorEnabled) {
            state.completedSeatNos.clear();
            beginPhase(state, "NIGHT_DOCTOR", state.turnSeconds, "의사는 보호할 대상을 선택하세요.");
            return;
        }
        resolveNightAndStartDawn(state);
    }

    private void resolveNightAndStartDawn(State state) {
        resolveNight(state);
        if (!finishIfVictory(state)) {
            beginPhase(state, "DAWN", 10, state.lastNightResult.message);
        }
    }

    private void resolveNight(State state) {
        int targetSeatNo = consensusTarget(state.mafiaVotes);
        NightResult result = new NightResult();
        result.roundNo = state.roundNo;
        result.targetSeatNo = targetSeatNo;
        result.doctorTargetSeatNo = state.doctorTargetSeatNo;
        if (targetSeatNo <= 0) {
            result.message = "밤이 조용히 지나갔습니다. 마피아의 선택이 모이지 않았습니다.";
        } else if (targetSeatNo == state.doctorTargetSeatNo) {
            result.protectedByDoctor = true;
            result.message = "밤 습격이 있었지만 의사가 막아냈습니다.";
        } else {
            PlayerState target = player(state, targetSeatNo);
            if (target != null && target.alive) {
                target.alive = false;
                target.eliminatedAtRound = state.roundNo;
                target.deathReason = "NIGHT";
                target.revealedRole = target.role;
                result.killedSeatNo = target.seatNo;
                result.killedRole = target.role;
                result.message = target.seatNo + "번 플레이어가 밤에 쓰러졌습니다. 역할은 " + roleLabel(target.role) + "입니다.";
            } else {
                result.message = "밤이 조용히 지나갔습니다.";
            }
        }
        state.lastNightResult = result;
        addEvent(state, "NIGHT_RESOLVED", 0, result.message);
    }

    private void resolveVoteAndStartResult(State state) {
        TrialResult result = new TrialResult();
        result.roundNo = state.roundNo;
        result.votes = new LinkedHashMap<>(state.votes);
        result.voteCounts = voteCounts(state.votes);
        int executedSeatNo = uniqueHighestTarget(state.votes);
        if (executedSeatNo > 0) {
            PlayerState executed = player(state, executedSeatNo);
            if (executed != null && executed.alive) {
                executed.alive = false;
                executed.eliminatedAtRound = state.roundNo;
                executed.deathReason = "VOTE";
                executed.revealedRole = executed.role;
                result.executedSeatNo = executed.seatNo;
                result.executedRole = executed.role;
                result.message = executed.seatNo + "번 플레이어가 투표로 처형되었습니다. 역할은 " + roleLabel(executed.role) + "입니다.";
            }
        } else {
            result.message = state.votes.isEmpty()
                    ? "아무도 투표하지 않아 처형 없이 넘어갑니다."
                    : "최다 득표가 동률이라 처형 없이 넘어갑니다.";
        }
        state.lastTrialResult = result;
        addEvent(state, "VOTE_RESOLVED", 0, result.message);
        if (!finishIfVictory(state)) {
            beginPhase(state, "TRIAL_RESULT", 10, result.message);
        }
    }

    private boolean finishIfVictory(State state) {
        refreshCounts(state);
        int aliveMafia = state.aliveMafiaCount;
        int aliveTown = state.aliveTownCount;
        if (aliveMafia <= 0) {
            finish(state, "TOWN", "마피아가 모두 제거되어 시민팀이 승리했습니다.");
            return true;
        }
        if (aliveMafia >= aliveTown) {
            finish(state, "MAFIA", "마피아 수가 시민팀과 같거나 많아져 마피아가 승리했습니다.");
            return true;
        }
        return false;
    }

    private void finish(State state, String winnerTeam, String message) {
        state.winnerTeam = winnerTeam;
        state.outcomeMessage = message;
        state.players.forEach(player -> player.winner = Objects.equals(player.team, winnerTeam));
        beginPhase(state, "FINISHED", 0, message);
        addEvent(state, "GAME_FINISHED", 0, message);
    }

    private void beginPhase(State state, String phase, int durationSeconds, String narratorLine) {
        long now = System.currentTimeMillis();
        state.phase = phase;
        state.phaseStartedAt = now;
        state.phaseDurationSeconds = Math.max(0, durationSeconds);
        state.phaseEndsAt = now + (state.phaseDurationSeconds * 1000L);
        state.narratorLine = narratorLine;
        state.completedSeatNos.clear();
        state.discussionExtensionsUsed = 0;
        state.discussionExtendVoterSeatNos.clear();
        state.discussionSkipVoterSeatNos.clear();
        addEvent(state, "PHASE_" + phase, 0, narratorLine);
    }

    private int aliveHumanCount(State state) {
        if (state == null || state.players == null) return 0;
        return (int) state.players.stream()
                .filter(p -> p.alive && !isBot(state, p.seatNo))
                .count();
    }

    private int requiredHumanDiscussionVotes(State state) {
        int humans = aliveHumanCount(state);
        if (humans <= 2) return 1;
        return (humans / 2) + 1;
    }

    private void extendDiscussion(State state, PlayerState actor, boolean host) {
        if (!"DISCUSSION".equals(state.phase)) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        if (state.discussionExtensionsUsed >= MAX_DISCUSSION_EXTENSIONS) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        int required = requiredHumanDiscussionVotes(state);
        if (!state.discussionExtendVoterSeatNos.contains(actor.seatNo)) {
            state.discussionExtendVoterSeatNos.add(actor.seatNo);
            state.discussionExtendVoterSeatNos.sort(Comparator.naturalOrder());
        }
        if (host || state.discussionExtendVoterSeatNos.size() >= required) {
            long now = System.currentTimeMillis();
            state.phaseEndsAt = Math.max(now, state.phaseEndsAt) + (DISCUSSION_EXTEND_SECONDS * 1000L);
            state.phaseDurationSeconds += DISCUSSION_EXTEND_SECONDS;
            state.discussionExtensionsUsed += 1;
            state.discussionExtendVoterSeatNos.clear();
            String msg = "토론 시간이 " + DISCUSSION_EXTEND_SECONDS + "초 연장되었습니다. ("
                    + state.discussionExtensionsUsed + "/" + MAX_DISCUSSION_EXTENSIONS + ")";
            state.narratorLine = msg;
            addEvent(state, "DISCUSSION_EXTENDED", actor.seatNo, msg);
            return;
        }
        addEvent(
                state,
                "DISCUSSION_EXTEND_VOTE",
                actor.seatNo,
                "토론 시간 연장 요청 (" + state.discussionExtendVoterSeatNos.size() + "/" + required + ")"
        );
    }

    private void skipDiscussion(State state, PlayerState actor, boolean host) {
        if (!"DISCUSSION".equals(state.phase)) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        int required = requiredHumanDiscussionVotes(state);
        if (!state.discussionSkipVoterSeatNos.contains(actor.seatNo)) {
            state.discussionSkipVoterSeatNos.add(actor.seatNo);
            state.discussionSkipVoterSeatNos.sort(Comparator.naturalOrder());
        }
        if (host || state.discussionSkipVoterSeatNos.size() >= required) {
            state.discussionSkipVoterSeatNos.clear();
            addEvent(state, "DISCUSSION_SKIPPED", actor.seatNo, "토론을 마치고 바로 투표로 이동합니다.");
            advance(state, true);
            playBots(state);
            return;
        }
        addEvent(
                state,
                "DISCUSSION_SKIP_VOTE",
                actor.seatNo,
                "조기 투표 요청 (" + state.discussionSkipVoterSeatNos.size() + "/" + required + ")"
        );
    }

    private PlayerState requireAliveTarget(State state, Integer targetSeatNo) {
        int seatNo = targetSeatNo == null ? 0 : targetSeatNo;
        PlayerState target = player(state, seatNo);
        if (target == null || !target.alive) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        return target;
    }

    private PlayerState player(State state, int seatNo) {
        return state.players.stream()
                .filter(player -> player.seatNo == seatNo)
                .findFirst()
                .orElse(null);
    }

    private int aliveRoleSeatNo(State state, String role) {
        return state.players.stream()
                .filter(player -> player.alive && role.equals(player.role))
                .map(player -> player.seatNo)
                .findFirst()
                .orElse(0);
    }

    private void markCompleted(State state, int seatNo) {
        if (!state.completedSeatNos.contains(seatNo)) {
            state.completedSeatNos.add(seatNo);
            state.completedSeatNos.sort(Comparator.naturalOrder());
        }
    }

    private boolean playBotActionsForCurrentPhase(State state) {
        boolean acted = false;
        if ("NIGHT_MAFIA".equals(state.phase)) {
            for (PlayerState actor : state.players) {
                if (!actor.alive || !"MAFIA".equals(actor.role) || !isBot(state, actor.seatNo) || state.mafiaVotes.containsKey(actor.seatNo)) {
                    continue;
                }
                PlayerState target = chooseBotMafiaTarget(state, actor);
                if (target != null) {
                    mafiaKill(state, actor, target.seatNo);
                    acted = true;
                }
            }
        } else if ("NIGHT_POLICE".equals(state.phase)) {
            PlayerState actor = player(state, state.policeSeatNo);
            if (actor != null && actor.alive && isBot(state, actor.seatNo) && state.policeTargetSeatNo <= 0) {
                PlayerState target = chooseBotInvestigationTarget(state, actor);
                if (target != null) {
                    policeCheck(state, actor, target.seatNo);
                    acted = true;
                }
            }
        } else if ("NIGHT_DOCTOR".equals(state.phase)) {
            PlayerState actor = player(state, state.doctorSeatNo);
            if (actor != null && actor.alive && isBot(state, actor.seatNo) && state.doctorTargetSeatNo <= 0) {
                PlayerState target = chooseBotDoctorTarget(state, actor);
                if (target != null) {
                    doctorSave(state, actor, target.seatNo);
                    acted = true;
                }
            }
        } else if ("VOTING".equals(state.phase)) {
            for (PlayerState actor : state.players) {
                if (!actor.alive || !isBot(state, actor.seatNo) || state.votes.containsKey(actor.seatNo)) {
                    continue;
                }
                PlayerState target = chooseBotVoteTarget(state, actor);
                if (target != null) {
                    vote(state, actor, target.seatNo);
                    acted = true;
                }
            }
        }
        return acted;
    }

    private PlayerState chooseBotMafiaTarget(State state, PlayerState actor) {
        return bestBotTarget(state, actor, state.players.stream()
                .filter(player -> player.alive && !"MAFIA".equals(player.role))
                .collect(Collectors.toList()), "mafia");
    }

    private PlayerState chooseBotInvestigationTarget(State state, PlayerState actor) {
        return bestBotTarget(state, actor, state.players.stream()
                .filter(player -> player.alive && player.seatNo != actor.seatNo)
                .collect(Collectors.toList()), "police");
    }

    private PlayerState chooseBotDoctorTarget(State state, PlayerState actor) {
        return bestBotTarget(state, actor, state.players.stream()
                .filter(player -> player.alive)
                .collect(Collectors.toList()), "doctor");
    }

    private PlayerState chooseBotVoteTarget(State state, PlayerState actor) {
        List<PlayerState> candidates = state.players.stream()
                .filter(player -> player.alive && player.seatNo != actor.seatNo)
                .collect(Collectors.toList());
        if ("MAFIA".equals(actor.role)) {
            List<PlayerState> townCandidates = candidates.stream()
                    .filter(player -> !"MAFIA".equals(player.role))
                    .collect(Collectors.toList());
            if (!townCandidates.isEmpty()) {
                candidates = townCandidates;
            }
        }
        return bestBotTarget(state, actor, candidates, "vote");
    }

    private PlayerState bestBotTarget(State state, PlayerState actor, List<PlayerState> candidates, String context) {
        if (candidates.isEmpty()) {
            return null;
        }
        TabletopBotProfile profile = TabletopBotProfile.forSeat("MAFIA", actor.seatNo);
        PlayerState best = null;
        double bestScore = Double.NEGATIVE_INFINITY;
        for (PlayerState candidate : candidates) {
            double score = profile.noise(context, state.roundNo, candidate.seatNo) * 1.2;
            if ("mafia".equals(context)) {
                score += mafiaNightTargetScore(state, actor, candidate, profile);
            } else if ("police".equals(context)) {
                score += investigationTargetScore(state, candidate, profile);
            } else if ("doctor".equals(context)) {
                score += doctorProtectionScore(state, actor, candidate, profile);
            } else if ("vote".equals(context)) {
                score += voteTargetScore(state, actor, candidate, profile);
            }
            if (score > bestScore) {
                bestScore = score;
                best = candidate;
            }
        }
        return best;
    }

    private double mafiaNightTargetScore(State state,
                                         PlayerState actor,
                                         PlayerState candidate,
                                         TabletopBotProfile profile) {
        double score = 0.5 + profile.disruption;
        // 2인 이상 마피아 팀원끼리 이미 고른 밤 대상이 있으면 강력하게 합의한다(표 분산으로 습격 무산 방지).
        long teammateVotesOnCandidate = state.mafiaVotes.entrySet().stream()
                .filter(entry -> entry.getKey() != actor.seatNo && Objects.equals(entry.getValue(), candidate.seatNo))
                .count();
        if (teammateVotesOnCandidate > 0) {
            score += 7.5 * teammateVotesOnCandidate;
        }
        // 공개적으로 경찰을 주장한 시민팀 핵심 인물을 최우선 위협으로 평가한다.
        if ("POLICE".equals(state.publicRoleClaims.get(candidate.seatNo)) && !"MAFIA".equals(candidate.role)) {
            boolean savedLastNight = state.lastNightResult != null
                    && state.lastNightResult.protectedByDoctor
                    && state.lastNightResult.doctorTargetSeatNo == candidate.seatNo;
            score += savedLastNight ? 1.6 : 3.6 + profile.opportunism;
        }
        // 마피아를 공개 지목한 발언자 위협 가중
        if (accusedMafiaInDiscussion(state, candidate.seatNo)) {
            score += 1.8 + profile.disruption * 0.6;
        }
        score += votesAgainstMafiaTeam(state, candidate.seatNo) * (2.4 + profile.opportunism);
        score -= lastTrialVoteCount(state, candidate.seatNo) * (0.55 + profile.patience * 0.4);
        score -= currentVoteCount(state, candidate.seatNo) * 0.45;
        if (!isBot(state, candidate.seatNo)) {
            score += 0.5 + profile.riskTolerance * 0.5;
        }
        if (candidate.seatNo == actor.seatNo) {
            score -= 100.0;
        }
        return score;
    }

    private double investigationTargetScore(State state,
                                            PlayerState candidate,
                                            TabletopBotProfile profile) {
        double score = publicSuspicionScore(state, candidate, profile);
        // 이미 조사 완료한 플레이어는 누적 기록으로 기억해 중복 조사를 피한다.
        if (hasInvestigated(state, candidate.seatNo)) {
            score -= 22.0 + profile.patience;
        }
        // 맞경찰 주장자나 공개적으로 누군가를 강하게 몰아간 용의자를 우선 검증한다.
        if ("POLICE".equals(state.publicRoleClaims.get(candidate.seatNo)) && candidate.seatNo != state.policeSeatNo) {
            score += 4.2 + profile.opportunism;
        }
        score += discussionSuspicionDelta(state, candidate.seatNo) * 0.55;
        if (!isBot(state, candidate.seatNo)) {
            score += 0.35;
        }
        return score;
    }

    private double doctorProtectionScore(State state,
                                         PlayerState actor,
                                         PlayerState candidate,
                                         TabletopBotProfile profile) {
        double score = 0.0;
        if (candidate.seatNo == actor.seatNo) {
            score += 0.8 + profile.patience;
        }
        if (state.lastNightResult != null && state.lastNightResult.protectedByDoctor) {
            if (candidate.seatNo == state.lastNightResult.targetSeatNo
                    || candidate.seatNo == state.lastNightResult.doctorTargetSeatNo) {
                score += 4.5 + profile.patience;
            }
        }
        // 공개 경찰 주장자(단독이거나 입증된 경찰)를 우선 보호한다.
        if ("POLICE".equals(state.publicRoleClaims.get(candidate.seatNo))) {
            long policeClaimCount = state.publicRoleClaims.values().stream().filter("POLICE"::equals).count();
            score += policeClaimCount == 1 ? (3.2 + profile.patience * 0.8) : 1.1;
        }
        score += Math.max(0.0, 2.5 - publicSuspicionScore(state, candidate, profile)) * 0.35;
        if (!isBot(state, candidate.seatNo)) {
            score += 0.45;
        }
        return score;
    }

    private double voteTargetScore(State state,
                                   PlayerState actor,
                                   PlayerState candidate,
                                   TabletopBotProfile profile) {
        if ("MAFIA".equals(actor.role)) {
            double score = 1.2 + profile.disruption;
            score += currentVoteCount(state, candidate.seatNo) * (2.0 + profile.opportunism * 0.5);
            score += lastTrialVoteCount(state, candidate.seatNo) * (0.9 + profile.disruption * 0.5);
            score += votedForSeat(state, candidate.seatNo, actor.seatNo) ? 1.5 + profile.riskTolerance : 0.0;
            if (accusedMafiaInDiscussion(state, candidate.seatNo)) {
                score += 2.2 + profile.disruption * 0.6;
            }
            if ("POLICE".equals(state.publicRoleClaims.get(candidate.seatNo))) {
                score += 2.6 + profile.opportunism;
            }
            if (!isBot(state, candidate.seatNo)) {
                score += 0.4 + profile.riskTolerance * 0.4;
            }
            return score;
        }

        double score = publicSuspicionScore(state, candidate, profile);
        // 경찰 AI는 누적 조사 기록 전체를 기억해 확정 마피아는 최우선 투표, 확정 시민은 회피한다.
        if ("POLICE".equals(actor.role)) {
            Investigation known = findInvestigation(state, candidate.seatNo);
            if (known != null) {
                if (known.mafia) {
                    score += 9.5 + profile.opportunism;
                } else {
                    score -= 7.5 + profile.patience;
                }
            }
        } else {
            // 시민·의사 AI는 낮 토론의 경찰 고발/맞경찰 구도와 공개 의심을 읽고 추리 투표한다.
            score += discussionSuspicionDelta(state, candidate.seatNo) * (0.9 + profile.opportunism * 0.25);
        }
        if (votedForSeat(state, candidate.seatNo, actor.seatNo)) {
            score += 0.6 + profile.riskTolerance * 0.4;
        }
        return score;
    }

    private void submitStatement(State state, PlayerState actor, TabletopGameRoomDto.ActionRequest request) {
        if (!"DISCUSSION".equals(state.phase) && !"VOTING".equals(state.phase)) {
            throw new BusinessLogicException(ExceptionCode.ACCESS_DENIED);
        }
        long myCountThisRound = state.discussionLog.stream()
                .filter(s -> s.roundNo == state.roundNo && s.seatNo == actor.seatNo)
                .count();
        if (myCountThisRound >= 3) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        String kind = request == null || request.getPieceCode() == null
                ? "ACCUSE"
                : request.getPieceCode().trim().toUpperCase();
        Integer targetSeatNo = request == null ? null : request.getTargetSeatNo();
        int safeTarget = targetSeatNo == null ? 0 : targetSeatNo;
        if (safeTarget > 0) {
            requireAliveTarget(state, safeTarget);
        }
        String customText = request == null || request.getText() == null ? "" : request.getText().trim();
        String claimedRole = null;
        String message;
        if ("CLAIM_POLICE_MAFIA".equals(kind)) {
            if (safeTarget <= 0 || safeTarget == actor.seatNo) {
                throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
            }
            claimedRole = "POLICE";
            state.publicRoleClaims.put(actor.seatNo, "POLICE");
            message = customText.isEmpty()
                    ? String.format("경찰 커밍아웃! %d번을 조사해 보니 마피아입니다. 오늘 %d번을 투표합시다!", safeTarget, safeTarget)
                    : customText;
            addStatement(state, actor.seatNo, "POLICE_CLAIM", safeTarget, claimedRole, message);
        } else if ("CLAIM_POLICE_TOWN".equals(kind)) {
            if (safeTarget <= 0 || safeTarget == actor.seatNo) {
                throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
            }
            claimedRole = "POLICE";
            state.publicRoleClaims.put(actor.seatNo, "POLICE");
            message = customText.isEmpty()
                    ? String.format("경찰입니다. %d번은 시민으로 확인됐으니 다른 용의자를 좁혀봅시다.", safeTarget)
                    : customText;
            addStatement(state, actor.seatNo, "POLICE_CLEAR", safeTarget, claimedRole, message);
        } else if ("TRUST".equals(kind)) {
            if (safeTarget <= 0 || safeTarget == actor.seatNo) {
                throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
            }
            message = customText.isEmpty()
                    ? String.format("%d번은 행동과 흐름을 볼 때 시민 쪽으로 신뢰합니다.", safeTarget)
                    : customText;
            addStatement(state, actor.seatNo, "TRUST", safeTarget, null, message);
        } else if ("DEFEND".equals(kind)) {
            message = customText.isEmpty()
                    ? "저는 시민팀입니다! 성급하게 몰지 말고 어젯밤 단서와 투표 흐름을 다시 봅시다."
                    : customText;
            addStatement(state, actor.seatNo, "DEFEND", 0, null, message);
        } else {
            if (safeTarget <= 0 || safeTarget == actor.seatNo) {
                throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
            }
            message = customText.isEmpty()
                    ? String.format("%d번의 움직임이 가장 수상합니다. 오늘 %d번을 검증해 봅시다.", safeTarget, safeTarget)
                    : customText;
            addStatement(state, actor.seatNo, "ACCUSE", safeTarget, null, message);
        }
        triggerBotReactionsToHumanStatement(state, actor.seatNo, kind, safeTarget);
    }

    private void generateBotDiscussionStatements(State state) {
        if (state == null || state.botSeatNos == null || state.botSeatNos.isEmpty()) {
            return;
        }
        // 1) AI 경찰이 마피아를 찾았으면 먼저 공개 고발하도록 우선 순회
        List<PlayerState> orderedBots = state.players.stream()
                .filter(p -> p.alive && isBot(state, p.seatNo))
                .sorted((a, b) -> {
                    int pa = "POLICE".equals(a.role) ? 0 : "MAFIA".equals(a.role) ? 1 : 2;
                    int pb = "POLICE".equals(b.role) ? 0 : "MAFIA".equals(b.role) ? 1 : 2;
                    return Integer.compare(pa, pb);
                })
                .collect(Collectors.toList());

        for (PlayerState bot : orderedBots) {
            boolean alreadySpoke = state.discussionLog.stream()
                    .anyMatch(s -> s.roundNo == state.roundNo && s.seatNo == bot.seatNo);
            if (alreadySpoke) continue;
            TabletopBotProfile profile = TabletopBotProfile.forSeat("MAFIA", bot.seatNo);
            generateSingleBotStatement(state, bot, profile);
        }
    }

    private void generateSingleBotStatement(State state, PlayerState bot, TabletopBotProfile profile) {
        if ("POLICE".equals(bot.role)) {
            Investigation foundMafia = findLatestAliveInvestigation(state, true);
            if (foundMafia != null) {
                state.publicRoleClaims.put(bot.seatNo, "POLICE");
                addStatement(
                        state,
                        bot.seatNo,
                        "POLICE_CLAIM",
                        foundMafia.targetSeatNo,
                        "POLICE",
                        String.format("제가 경찰입니다! 조사 결과 %d번이 마피아로 드러났습니다. 오늘 %d번에 표를 모읍시다!", foundMafia.targetSeatNo, foundMafia.targetSeatNo)
                );
                return;
            }
            Investigation foundTown = findLatestAliveInvestigation(state, false);
            if (foundTown != null) {
                addStatement(
                        state,
                        bot.seatNo,
                        "TRUST",
                        foundTown.targetSeatNo,
                        null,
                        String.format("어젯밤 정황상 %d번은 시민 쪽으로 보입니다. 다른 생존자들 반응을 지켜보죠.", foundTown.targetSeatNo)
                );
                return;
            }
        }

        if ("MAFIA".equals(bot.role)) {
            Statement accusingPolice = state.discussionLog.stream()
                    .filter(s -> s.roundNo == state.roundNo
                            && "POLICE_CLAIM".equals(s.kind)
                            && isMafiaSeat(state, s.targetSeatNo))
                    .findFirst()
                    .orElse(null);
            if (accusingPolice != null && (profile.riskTolerance >= 0.35 || state.aliveMafiaCount == 1)) {
                PlayerState frame = pickLivingNonMafia(state, accusingPolice.seatNo);
                int frameSeat = frame != null ? frame.seatNo : accusingPolice.seatNo;
                state.publicRoleClaims.put(bot.seatNo, "POLICE");
                addStatement(
                        state,
                        bot.seatNo,
                        "COUNTER_CLAIM",
                        accusingPolice.seatNo,
                        "POLICE",
                        String.format("잠깐, 제가 진짜 경찰입니다! %d번은 가짜예요. 어젯밤 %d번을 조사했는데 마피아였습니다!", accusingPolice.seatNo, frameSeat)
                );
                return;
            }
            PlayerState scapegoat = pickBestSuspectForBot(state, bot, true);
            if (scapegoat != null) {
                String line = profile.disruption >= 0.55
                        ? String.format("%d번이 일부러 시선을 돌리는 느낌입니다. 오늘 %d번을 투표 후보로 올려보죠.", scapegoat.seatNo, scapegoat.seatNo)
                        : String.format("조용히 숨어 있는 %d번 쪽이 제일 수상해 보입니다. 해명이 필요해요.", scapegoat.seatNo);
                addStatement(state, bot.seatNo, "ACCUSE", scapegoat.seatNo, null, line);
                return;
            }
        }

        if ("DOCTOR".equals(bot.role) && state.lastNightResult != null && state.lastNightResult.protectedByDoctor) {
            addStatement(
                    state,
                    bot.seatNo,
                    "SAVE_HINT",
                    0,
                    null,
                    "어젯밤 습격을 완벽히 막아냈네요! 시민팀이 유리하니 침착하게 마피아를 좁혀봅시다."
            );
            return;
        }

        // 시민·의사 일반 추리 발언: 경찰 주장이 있으면 반응, 맞경찰이면 대결 지목
        List<Integer> policeClaimants = state.publicRoleClaims.entrySet().stream()
                .filter(e -> "POLICE".equals(e.getValue()) && isAliveSeat(state, e.getKey()))
                .map(Map.Entry::getKey)
                .collect(Collectors.toList());
        if (policeClaimants.size() >= 2) {
            int p1 = policeClaimants.get(0);
            int p2 = policeClaimants.get(1);
            int pick = profile.noise("duel", state.roundNo, bot.seatNo) >= 0.5 ? p2 : p1;
            addStatement(
                    state,
                    bot.seatNo,
                    "SUSPECT",
                    pick,
                    null,
                    String.format("경찰 주장이 %d번과 %d번으로 갈렸네요! 둘 중 가짜를 찾아야 합니다. 일단 %d번이 더 의심스럽습니다.", p1, p2, pick)
            );
            return;
        }
        if (policeClaimants.size() == 1) {
            int claimant = policeClaimants.get(0);
            Statement claim = state.discussionLog.stream()
                    .filter(s -> s.seatNo == claimant && "POLICE_CLAIM".equals(s.kind) && isAliveSeat(state, s.targetSeatNo))
                    .reduce((first, second) -> second)
                    .orElse(null);
            if (claim != null && claim.targetSeatNo != bot.seatNo) {
                addStatement(
                        state,
                        bot.seatNo,
                        "ACCUSE",
                        claim.targetSeatNo,
                        null,
                        String.format("%d번의 경찰 증언이 구체적이네요. 오늘 %d번에게 표를 모아보는 게 맞겠습니다.", claimant, claim.targetSeatNo)
                );
                return;
            }
        }
        PlayerState suspect = pickBestSuspectForBot(state, bot, false);
        if (suspect != null) {
            String line = state.roundNo <= 1
                    ? String.format("첫날이라 단서가 적지만 %d번 쪽 분위기가 조금 수상합니다. 의견 들어보죠.", suspect.seatNo)
                    : String.format("지난 투표 흐름을 되짚어보면 %d번이 가장 의심됩니다.", suspect.seatNo);
            addStatement(state, bot.seatNo, "SUSPECT", suspect.seatNo, null, line);
        }
    }

    private void triggerBotReactionsToHumanStatement(State state, int humanSeatNo, String kind, int targetSeatNo) {
        if (state.botSeatNos == null || state.botSeatNos.isEmpty()) return;
        int reacted = 0;
        // 1) 지목당한 AI가 마피아라면 반박/맞경찰 블러핑, 시민이라면 결백 호소
        if (targetSeatNo > 0 && isBot(state, targetSeatNo) && isAliveSeat(state, targetSeatNo)
                && ("ACCUSE".equals(kind) || "CLAIM_POLICE_MAFIA".equals(kind))) {
            PlayerState targetBot = player(state, targetSeatNo);
            long replies = state.discussionLog.stream()
                    .filter(s -> s.roundNo == state.roundNo && s.seatNo == targetSeatNo)
                    .count();
            if (targetBot != null && replies < 2) {
                if ("MAFIA".equals(targetBot.role) && "CLAIM_POLICE_MAFIA".equals(kind)
                        && !state.publicRoleClaims.containsKey(targetSeatNo)) {
                    state.publicRoleClaims.put(targetSeatNo, "POLICE");
                    addStatement(
                            state,
                            targetSeatNo,
                            "COUNTER_CLAIM",
                            humanSeatNo,
                            "POLICE",
                            String.format("거짓말하지 마세요! 제가 진짜 경찰입니다. %d번이 마피아라 선제공격하는 거예요!", humanSeatNo)
                    );
                } else {
                    addStatement(
                            state,
                            targetSeatNo,
                            "DEFEND",
                            humanSeatNo,
                            null,
                            String.format("억울합니다! 저는 시민팀인데 %d번이 너무 급하게 몰아가네요. 오히려 %d번이 수상합니다.", humanSeatNo, humanSeatNo)
                    );
                }
                reacted += 1;
            }
        }
        // 2) 사람 플레이어가 경찰 커밍아웃하면 AI 시민 1명이 즉시 호응
        if (reacted < 2 && "CLAIM_POLICE_MAFIA".equals(kind)) {
            PlayerState citizenBot = state.players.stream()
                    .filter(p -> p.alive && isBot(state, p.seatNo) && !"MAFIA".equals(p.role) && p.seatNo != targetSeatNo)
                    .filter(p -> state.discussionLog.stream().filter(s -> s.roundNo == state.roundNo && s.seatNo == p.seatNo).count() < 2)
                    .findFirst()
                    .orElse(null);
            if (citizenBot != null) {
                addStatement(
                        state,
                        citizenBot.seatNo,
                        "ACCUSE",
                        targetSeatNo,
                        null,
                        String.format("%d번이 경찰로 나오셨으니 이번 라운드는 %d번을 유심히 보고 투표하겠습니다.", humanSeatNo, targetSeatNo)
                );
            }
        }
    }

    private boolean hasInvestigated(State state, int seatNo) {
        if (state.policeInvestigation != null && state.policeInvestigation.targetSeatNo == seatNo) {
            return true;
        }
        return state.policeInvestigationHistory.stream().anyMatch(item -> item.targetSeatNo == seatNo);
    }

    private Investigation findInvestigation(State state, int seatNo) {
        for (int i = state.policeInvestigationHistory.size() - 1; i >= 0; i -= 1) {
            Investigation inv = state.policeInvestigationHistory.get(i);
            if (inv.targetSeatNo == seatNo) {
                return inv;
            }
        }
        if (state.policeInvestigation != null && state.policeInvestigation.targetSeatNo == seatNo) {
            return state.policeInvestigation;
        }
        return null;
    }

    private Investigation findLatestAliveInvestigation(State state, boolean mafia) {
        for (int i = state.policeInvestigationHistory.size() - 1; i >= 0; i -= 1) {
            Investigation inv = state.policeInvestigationHistory.get(i);
            if (inv.mafia == mafia && isAliveSeat(state, inv.targetSeatNo)) {
                return inv;
            }
        }
        if (state.policeInvestigation != null
                && state.policeInvestigation.mafia == mafia
                && isAliveSeat(state, state.policeInvestigation.targetSeatNo)) {
            return state.policeInvestigation;
        }
        return null;
    }

    private boolean isAliveSeat(State state, int seatNo) {
        PlayerState p = player(state, seatNo);
        return p != null && p.alive;
    }

    private boolean isMafiaSeat(State state, int seatNo) {
        PlayerState p = player(state, seatNo);
        return p != null && "MAFIA".equals(p.role);
    }

    private boolean accusedMafiaInDiscussion(State state, int speakerSeatNo) {
        return state.discussionLog.stream()
                .filter(s -> s.roundNo == state.roundNo && s.seatNo == speakerSeatNo && s.targetSeatNo > 0)
                .anyMatch(s -> ("POLICE_CLAIM".equals(s.kind) || "ACCUSE".equals(s.kind)) && isMafiaSeat(state, s.targetSeatNo));
    }

    private double discussionSuspicionDelta(State state, int candidateSeatNo) {
        double delta = 0.0;
        long activePoliceClaims = state.publicRoleClaims.entrySet().stream()
                .filter(e -> "POLICE".equals(e.getValue()) && isAliveSeat(state, e.getKey()))
                .count();
        for (Statement s : state.discussionLog) {
            if (s.targetSeatNo != candidateSeatNo) continue;
            boolean speakerProvenPolice = isProvenPoliceClaimant(state, s.seatNo);
            if ("POLICE_CLAIM".equals(s.kind)) {
                if (speakerProvenPolice) {
                    delta += 6.0;
                } else {
                    delta += activePoliceClaims <= 1 ? 2.4 : 1.1;
                }
            } else if ("COUNTER_CLAIM".equals(s.kind)) {
                delta += 1.4;
            } else if ("ACCUSE".equals(s.kind) && s.roundNo == state.roundNo) {
                delta += 0.65;
            } else if (("POLICE_CLEAR".equals(s.kind) || "TRUST".equals(s.kind)) && speakerProvenPolice) {
                delta -= 3.5;
            }
        }
        return delta;
    }

    private boolean isProvenPoliceClaimant(State state, int seatNo) {
        if (!"POLICE".equals(state.publicRoleClaims.get(seatNo))) return false;
        return state.discussionLog.stream()
                .filter(s -> s.seatNo == seatNo && "POLICE_CLAIM".equals(s.kind) && s.targetSeatNo > 0)
                .anyMatch(s -> {
                    PlayerState target = player(state, s.targetSeatNo);
                    return target != null && !target.alive && "MAFIA".equals(target.revealedRole);
                });
    }

    private PlayerState pickLivingNonMafia(State state, int excludeSeatNo) {
        return state.players.stream()
                .filter(p -> p.alive && !"MAFIA".equals(p.role) && p.seatNo != excludeSeatNo)
                .findFirst()
                .orElse(null);
    }

    private PlayerState pickBestSuspectForBot(State state, PlayerState bot, boolean mafiaSpeaker) {
        List<PlayerState> pool = state.players.stream()
                .filter(p -> p.alive && p.seatNo != bot.seatNo && (!mafiaSpeaker || !"MAFIA".equals(p.role)))
                .collect(Collectors.toList());
        if (pool.isEmpty()) return null;
        return bestBotTarget(state, bot, pool, "vote");
    }

    private void addStatement(State state, int seatNo, String kind, int targetSeatNo, String claimedRole, String message) {
        Statement statement = new Statement();
        statement.id = state.discussionLog.size() + 1;
        statement.roundNo = state.roundNo;
        statement.seatNo = seatNo;
        statement.kind = kind;
        statement.targetSeatNo = targetSeatNo;
        statement.claimedRole = claimedRole;
        statement.message = message;
        state.discussionLog.add(statement);
        if (state.discussionLog.size() > 40) {
            state.discussionLog = new ArrayList<>(state.discussionLog.subList(state.discussionLog.size() - 40, state.discussionLog.size()));
        }
    }

    private Statement copyStatement(Statement source) {
        Statement target = new Statement();
        target.id = source.id;
        target.roundNo = source.roundNo;
        target.seatNo = source.seatNo;
        target.kind = source.kind;
        target.targetSeatNo = source.targetSeatNo;
        target.claimedRole = source.claimedRole;
        target.message = source.message;
        return target;
    }

    private double publicSuspicionScore(State state, PlayerState candidate, TabletopBotProfile profile) {
        double score = currentVoteCount(state, candidate.seatNo) * (2.2 + profile.opportunism * 0.4);
        score += lastTrialVoteCount(state, candidate.seatNo) * (1.0 + profile.disruption * 0.35);
        score += state.roundNo > 1 ? 0.2 : 0.0;
        if (!isBot(state, candidate.seatNo)) {
            score += profile.riskTolerance * 0.35;
        }
        return score;
    }

    private int currentVoteCount(State state, int targetSeatNo) {
        return (int) state.votes.values().stream()
                .filter(voteTargetSeatNo -> voteTargetSeatNo == targetSeatNo)
                .count();
    }

    private int lastTrialVoteCount(State state, int targetSeatNo) {
        if (state.lastTrialResult == null) {
            return 0;
        }
        if (state.lastTrialResult.voteCounts != null && !state.lastTrialResult.voteCounts.isEmpty()) {
            return state.lastTrialResult.voteCounts.getOrDefault(targetSeatNo, 0);
        }
        if (state.lastTrialResult.votes == null) {
            return 0;
        }
        return (int) state.lastTrialResult.votes.values().stream()
                .filter(voteTargetSeatNo -> voteTargetSeatNo == targetSeatNo)
                .count();
    }

    private int votesAgainstMafiaTeam(State state, int voterSeatNo) {
        if (state.lastTrialResult == null || state.lastTrialResult.votes == null) {
            return 0;
        }
        Integer targetSeatNo = state.lastTrialResult.votes.get(voterSeatNo);
        if (targetSeatNo == null) {
            return 0;
        }
        PlayerState target = player(state, targetSeatNo);
        return target != null && "MAFIA".equals(target.role) ? 1 : 0;
    }

    private boolean votedForSeat(State state, int voterSeatNo, int targetSeatNo) {
        if (state.lastTrialResult == null || state.lastTrialResult.votes == null) {
            return false;
        }
        return Objects.equals(state.lastTrialResult.votes.get(voterSeatNo), targetSeatNo);
    }

    private boolean hasHumanActionPending(State state) {
        return requiredActionSeatNos(state).stream()
                .filter(seatNo -> !isBot(state, seatNo))
                .anyMatch(seatNo -> !submittedForPhase(state, seatNo));
    }

    private boolean isPhaseActionComplete(State state) {
        List<Integer> required = requiredActionSeatNos(state);
        return !required.isEmpty() && required.stream().allMatch(seatNo -> submittedForPhase(state, seatNo));
    }

    private boolean isAutoAdvanceBotPhase(State state) {
        return "NIGHT_MAFIA".equals(state.phase)
                || "NIGHT_POLICE".equals(state.phase)
                || "NIGHT_DOCTOR".equals(state.phase)
                || "VOTING".equals(state.phase);
    }

    private List<Integer> requiredActionSeatNos(State state) {
        if ("NIGHT_MAFIA".equals(state.phase)) {
            return state.players.stream()
                    .filter(player -> player.alive && "MAFIA".equals(player.role))
                    .map(player -> player.seatNo)
                    .collect(Collectors.toList());
        }
        if ("NIGHT_POLICE".equals(state.phase)) {
            int seatNo = aliveRoleSeatNo(state, "POLICE");
            return seatNo > 0 && state.policeEnabled ? List.of(seatNo) : List.of();
        }
        if ("NIGHT_DOCTOR".equals(state.phase)) {
            int seatNo = aliveRoleSeatNo(state, "DOCTOR");
            return seatNo > 0 && state.doctorEnabled ? List.of(seatNo) : List.of();
        }
        if ("VOTING".equals(state.phase)) {
            return state.players.stream()
                    .filter(player -> player.alive)
                    .map(player -> player.seatNo)
                    .collect(Collectors.toList());
        }
        return List.of();
    }

    private boolean isBot(State state, int seatNo) {
        return state.botSeatNos != null && state.botSeatNos.contains(seatNo);
    }

    private List<Integer> visibleCompletedSeatNos(State state, PlayerState viewer, boolean revealAll, boolean viewerMafia) {
        if (revealAll || "VOTING".equals(state.phase)) {
            return new ArrayList<>(state.completedSeatNos);
        }
        if ("NIGHT_MAFIA".equals(state.phase)) {
            return viewerMafia ? new ArrayList<>(state.completedSeatNos) : new ArrayList<>();
        }
        if ("NIGHT_POLICE".equals(state.phase)) {
            return viewer != null && "POLICE".equals(viewer.role) ? new ArrayList<>(state.completedSeatNos) : new ArrayList<>();
        }
        if ("NIGHT_DOCTOR".equals(state.phase)) {
            return viewer != null && "DOCTOR".equals(viewer.role) ? new ArrayList<>(state.completedSeatNos) : new ArrayList<>();
        }
        return new ArrayList<>(state.completedSeatNos);
    }

    private void refreshCounts(State state) {
        state.mafiaCount = state.mafiaCount > 0
                ? state.mafiaCount
                : (int) state.players.stream().filter(player -> "MAFIA".equals(player.role)).count();
        state.alivePlayerCount = (int) state.players.stream().filter(player -> player.alive).count();
        state.aliveMafiaCount = (int) state.players.stream().filter(player -> player.alive && "MAFIA".equals(player.role)).count();
        state.aliveTownCount = state.alivePlayerCount - state.aliveMafiaCount;
    }

    private int consensusTarget(Map<Integer, Integer> votes) {
        Map<Integer, Integer> counts = voteCounts(votes);
        if (counts.isEmpty()) return 0;
        int bestCount = counts.values().stream().mapToInt(Integer::intValue).max().orElse(0);
        List<Integer> bestTargets = counts.entrySet().stream()
                .filter(entry -> entry.getValue() == bestCount)
                .map(Map.Entry::getKey)
                .collect(Collectors.toList());
        return bestTargets.size() == 1 ? bestTargets.get(0) : 0;
    }

    private int uniqueHighestTarget(Map<Integer, Integer> votes) {
        return consensusTarget(votes);
    }

    private Map<Integer, Integer> voteCounts(Map<Integer, Integer> votes) {
        Map<Integer, Integer> counts = new LinkedHashMap<>();
        votes.values().forEach(targetSeatNo -> counts.put(targetSeatNo, counts.getOrDefault(targetSeatNo, 0) + 1));
        return counts;
    }

    private boolean submittedForPhase(State state, int seatNo) {
        if ("NIGHT_MAFIA".equals(state.phase)) return state.mafiaVotes.containsKey(seatNo);
        if ("NIGHT_POLICE".equals(state.phase)) return state.policeTargetSeatNo > 0 && seatNo == state.policeSeatNo;
        if ("NIGHT_DOCTOR".equals(state.phase)) return state.doctorTargetSeatNo > 0 && seatNo == state.doctorSeatNo;
        if ("VOTING".equals(state.phase)) return state.votes.containsKey(seatNo);
        return false;
    }

    private List<String> availableActions(State state, PlayerState viewer) {
        if (viewer == null || !viewer.alive) return List.of();
        if ("NIGHT_MAFIA".equals(state.phase) && "MAFIA".equals(viewer.role)) return List.of("MAFIA_KILL");
        if ("NIGHT_POLICE".equals(state.phase) && "POLICE".equals(viewer.role)) return List.of("POLICE_CHECK");
        if ("NIGHT_DOCTOR".equals(state.phase) && "DOCTOR".equals(viewer.role)) return List.of("DOCTOR_SAVE");
        if ("DISCUSSION".equals(state.phase)) {
            List<String> actions = new ArrayList<>();
            if (state.discussionExtensionsUsed < MAX_DISCUSSION_EXTENSIONS) {
                actions.add("EXTEND_DISCUSSION");
            }
            actions.add("SKIP_DISCUSSION");
            return actions;
        }
        if ("VOTING".equals(state.phase)) return List.of("VOTE");
        return List.of();
    }

    private String taskFor(State state, PlayerState viewer) {
        if (viewer == null) return "";
        if (!viewer.alive) return "탈락했습니다. 역할 정보는 더 볼 수 있지만 투표와 밤 행동은 할 수 없습니다.";
        if ("ROLE_REVEAL".equals(state.phase)) return "내 역할을 확인하고 밤 진행을 기다리세요.";
        if ("NIGHT_MAFIA".equals(state.phase)) {
            return "MAFIA".equals(viewer.role) ? "마피아 대상을 선택하세요. 마피아끼리 같은 사람을 고르면 성공합니다." : "밤입니다. 다른 플레이어의 행동을 기다리세요.";
        }
        if ("NIGHT_POLICE".equals(state.phase)) {
            return "POLICE".equals(viewer.role) ? "조사할 사람을 선택하세요. 결과는 나에게만 보입니다." : "경찰이 조사를 진행하는 중입니다.";
        }
        if ("NIGHT_DOCTOR".equals(state.phase)) {
            return "DOCTOR".equals(viewer.role) ? "보호할 사람을 선택하세요. 자기 자신도 보호할 수 있습니다." : "의사가 보호 대상을 고르는 중입니다.";
        }
        if ("DAWN".equals(state.phase)) return "밤 결과를 확인하세요.";
        if ("DISCUSSION".equals(state.phase)) return "낮 토론 시간입니다. 의심되는 사람과 근거를 이야기하세요.";
        if ("VOTING".equals(state.phase)) return "처형할 사람에게 투표하세요.";
        if ("TRIAL_RESULT".equals(state.phase)) return "투표 결과를 확인하세요. 다음 밤이 곧 시작됩니다.";
        if ("FINISHED".equals(state.phase)) return "게임이 종료되었습니다. 모든 역할이 공개됩니다.";
        return "";
    }

    private PlayerState copyPublicPlayer(PlayerState source) {
        PlayerState target = new PlayerState();
        target.seatNo = source.seatNo;
        target.alive = source.alive;
        target.eliminatedAtRound = source.eliminatedAtRound;
        target.deathReason = source.deathReason;
        target.revealedRole = source.revealedRole;
        target.winner = source.winner;
        return target;
    }

    private NightResult copyNightResult(NightResult source) {
        if (source == null) return null;
        NightResult target = new NightResult();
        target.roundNo = source.roundNo;
        target.targetSeatNo = source.targetSeatNo;
        target.doctorTargetSeatNo = source.doctorTargetSeatNo;
        target.killedSeatNo = source.killedSeatNo;
        target.killedRole = source.killedRole;
        target.protectedByDoctor = source.protectedByDoctor;
        target.message = source.message;
        return target;
    }

    private TrialResult copyTrialResult(TrialResult source) {
        if (source == null) return null;
        TrialResult target = new TrialResult();
        target.roundNo = source.roundNo;
        target.executedSeatNo = source.executedSeatNo;
        target.executedRole = source.executedRole;
        target.message = source.message;
        target.votes = new LinkedHashMap<>(source.votes);
        target.voteCounts = new LinkedHashMap<>(source.voteCounts);
        return target;
    }

    private Investigation copyInvestigation(Investigation source) {
        Investigation target = new Investigation();
        target.roundNo = source.roundNo;
        target.targetSeatNo = source.targetSeatNo;
        target.mafia = source.mafia;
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

    private String roleLabel(String role) {
        if ("MAFIA".equals(role)) return "마피아";
        if ("POLICE".equals(role)) return "경찰";
        if ("DOCTOR".equals(role)) return "의사";
        return "시민";
    }

    private void addEvent(State state, String eventType, int seatNo, String message) {
        Event event = new Event();
        event.eventNo = state.events.size() + 1;
        event.eventType = eventType;
        event.seatNo = seatNo;
        event.message = message;
        state.events.add(event);
        if (state.events.size() > MAX_EVENTS) {
            state.events = new ArrayList<>(state.events.subList(state.events.size() - MAX_EVENTS, state.events.size()));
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
        public int mafiaCount;
        public int alivePlayerCount;
        public int aliveMafiaCount;
        public int aliveTownCount;
        public int roundNo;
        public String phase;
        public long phaseStartedAt;
        public long phaseEndsAt;
        public int phaseDurationSeconds;
        public int turnSeconds;
        public int discussionExtensionsUsed;
        public int discussionMaxExtensions = MAX_DISCUSSION_EXTENSIONS;
        public int discussionExtendSeconds = DISCUSSION_EXTEND_SECONDS;
        public int discussionRequiredVotes;
        public List<Integer> discussionExtendVoterSeatNos = new ArrayList<>();
        public List<Integer> discussionSkipVoterSeatNos = new ArrayList<>();
        public boolean policeEnabled;
        public boolean doctorEnabled;
        public int policeSeatNo;
        public int doctorSeatNo;
        public int mafiaTargetSeatNo;
        public int policeTargetSeatNo;
        public int doctorTargetSeatNo;
        public String winnerTeam;
        public String outcomeMessage;
        public String narratorLine;
        public int viewerSeatNo;
        public String myRole;
        public String myTeam;
        public boolean myAlive;
        public boolean mySubmitted;
        public String myTask;
        public int myVoteTargetSeatNo;
        public Investigation myInvestigationResult;
        public List<Investigation> myInvestigationHistory = new ArrayList<>();
        public List<String> availableActions = new ArrayList<>();
        public List<PlayerState> players = new ArrayList<>();
        public List<Integer> mafiaSeatNos = new ArrayList<>();
        public List<Integer> botSeatNos = new ArrayList<>();
        public List<TabletopBotProfile.Snapshot> botProfiles = new ArrayList<>();
        public List<Integer> completedSeatNos = new ArrayList<>();
        public List<Integer> votedSeatNos = new ArrayList<>();
        public Map<Integer, Integer> mafiaVotes = new LinkedHashMap<>();
        public Map<Integer, Integer> votes = new LinkedHashMap<>();
        public Map<Integer, Integer> voteCounts = new LinkedHashMap<>();
        public Investigation policeInvestigation;
        public List<Investigation> policeInvestigationHistory = new ArrayList<>();
        public Map<Integer, String> publicRoleClaims = new LinkedHashMap<>();
        public List<Statement> discussionLog = new ArrayList<>();
        public NightResult lastNightResult;
        public TrialResult lastTrialResult;
        public List<Event> events = new ArrayList<>();
    }

    public static class PlayerState {
        public int seatNo;
        public String role;
        public String team;
        public boolean alive;
        public int eliminatedAtRound;
        public String deathReason;
        public String revealedRole;
        public boolean winner;
    }

    public static class Investigation {
        public int roundNo;
        public int targetSeatNo;
        public boolean mafia;
    }

    public static class NightResult {
        public int roundNo;
        public int targetSeatNo;
        public int doctorTargetSeatNo;
        public int killedSeatNo;
        public String killedRole;
        public boolean protectedByDoctor;
        public String message;
    }

    public static class TrialResult {
        public int roundNo;
        public int executedSeatNo;
        public String executedRole;
        public String message;
        public Map<Integer, Integer> votes = new LinkedHashMap<>();
        public Map<Integer, Integer> voteCounts = new LinkedHashMap<>();
    }

    public static class Statement {
        public int id;
        public int roundNo;
        public int seatNo;
        public String kind;
        public int targetSeatNo;
        public String claimedRole;
        public String message;
    }

    public static class Event {
        public int eventNo;
        public String eventType;
        public int seatNo;
        public String message;
    }
}

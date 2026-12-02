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
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Component
public class CitadelsRules {
    private static final int COMPLETED_CITY_SIZE = 8;
    private static final List<CharacterCard> CHARACTER_CARDS = List.of(
            character("ASSASSIN", 1, "Assassin", null),
            character("THIEF", 2, "Thief", null),
            character("MAGICIAN", 3, "Magician", null),
            character("KING", 4, "King", "YELLOW"),
            character("BISHOP", 5, "Bishop", "BLUE"),
            character("MERCHANT", 6, "Merchant", "GREEN"),
            character("ARCHITECT", 7, "Architect", null),
            character("WARLORD", 8, "Warlord", "RED")
    );

    public State newGame(TabletopGameVariant variant, int playerCount) {
        return newGame(variant, playerCount, List.of());
    }

    public State newGame(TabletopGameVariant variant, int playerCount, List<Integer> botSeatNos) {
        validatePlayerCount(variant, playerCount);
        State state = new State();
        state.game = "CITADELS";
        state.variantCode = variant.getCode();
        state.variantName = variant.getDisplayName();
        state.playerCount = playerCount;
        state.botSeatNos = sanitizedBotSeatNos(botSeatNos, playerCount);
        state.botProfiles = TabletopBotProfile.snapshotsFor("CITADELS", state.botSeatNos);
        state.crownSeatNo = 1;
        state.districtDeck = newDistrictDeck();
        Collections.shuffle(state.districtDeck);
        for (int seatNo = 1; seatNo <= playerCount; seatNo++) {
            PlayerState player = new PlayerState();
            player.seatNo = seatNo;
            player.gold = 2;
            drawDistricts(state, player, 4);
            state.players.add(player);
        }
        beginCharacterSelection(state);
        playBots(state);
        return state;
    }

    public void applyAction(State state, int seatNo, TabletopGameRoomDto.ActionRequest request) {
        if (state == null || "FINISHED".equals(state.phase)) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        String actionType = normalize(request == null ? null : request.getActionType());
        if ("CHOOSE_CHARACTER".equals(actionType)) {
            chooseCharacter(state, seatNo, normalize(request == null ? null : request.getPieceCode()));
            playBots(state);
            return;
        }
        if ("DISCARD_CHARACTER".equals(actionType)) {
            discardCharacter(state, seatNo, normalize(request == null ? null : request.getPieceCode()));
            playBots(state);
            return;
        }
        if ("TAKE_GOLD".equals(actionType)) {
            takeGold(state, seatNo);
            playBots(state);
            return;
        }
        if ("DRAW_DISTRICTS".equals(actionType)) {
            drawDistrictChoice(state, seatNo);
            playBots(state);
            return;
        }
        if ("KEEP_DISTRICT_CARDS".equals(actionType)) {
            keepDistrictChoice(state, seatNo, request == null ? null : request.getCardIds());
            playBots(state);
            return;
        }
        if ("BUILD_DISTRICT".equals(actionType)) {
            buildDistrict(state, seatNo, oneCardId(request == null ? null : request.getCardIds()));
            playBots(state);
            return;
        }
        if ("ASSASSIN_TARGET".equals(actionType)) {
            useAssassin(state, seatNo, normalize(request == null ? null : request.getPieceCode()));
            playBots(state);
            return;
        }
        if ("THIEF_TARGET".equals(actionType)) {
            useThief(state, seatNo, normalize(request == null ? null : request.getPieceCode()));
            playBots(state);
            return;
        }
        if ("MAGICIAN_EXCHANGE".equals(actionType)) {
            useMagicianExchange(state, seatNo, request == null ? null : request.getTargetSeatNo());
            playBots(state);
            return;
        }
        if ("MAGICIAN_REDRAW".equals(actionType)) {
            useMagicianRedraw(state, seatNo, request == null ? null : request.getCardIds());
            playBots(state);
            return;
        }
        if ("COLLECT_COLOR_INCOME".equals(actionType)) {
            collectColorIncome(state, seatNo);
            playBots(state);
            return;
        }
        if ("LABORATORY_DISCARD".equals(actionType)) {
            useLaboratory(state, seatNo, oneCardId(request == null ? null : request.getCardIds()));
            playBots(state);
            return;
        }
        if ("SMITHY_DRAW".equals(actionType)) {
            useSmithy(state, seatNo);
            playBots(state);
            return;
        }
        if ("WARLORD_DESTROY".equals(actionType)) {
            useWarlordDestroy(state, seatNo, request == null ? null : request.getTargetSeatNo(), oneCardId(request == null ? null : request.getCardIds()));
            playBots(state);
            return;
        }
        if ("GRAVEYARD_KEEP".equals(actionType)) {
            resolveGraveyard(state, seatNo, true);
            playBots(state);
            return;
        }
        if ("GRAVEYARD_DECLINE".equals(actionType)) {
            resolveGraveyard(state, seatNo, false);
            playBots(state);
            return;
        }
        if ("END_TURN".equals(actionType)) {
            endTurn(state, seatNo);
            playBots(state);
            return;
        }
        throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
    }

    public State sanitize(State source, Integer viewerSeatNo) {
        State target = new State();
        target.game = source.game;
        target.variantCode = source.variantCode;
        target.variantName = source.variantName;
        target.playerCount = source.playerCount;
        target.botSeatNos = new ArrayList<>(source.botSeatNos);
        target.botProfiles = TabletopBotProfile.copySnapshots(source.botProfiles, "CITADELS", target.botSeatNos);
        target.roundNo = source.roundNo;
        target.phase = source.phase;
        target.crownSeatNo = source.crownSeatNo;
        target.chooserSeatNo = source.chooserSeatNo;
        target.selectionStep = source.selectionStep;
        target.activeSeatNo = source.activeSeatNo;
        target.activeCharacterCode = source.activeCharacterCode;
        target.turnCharacterRank = source.turnCharacterRank;
        target.murderedCharacterCode = source.murderedCharacterCode;
        target.thiefTargetCharacterCode = source.thiefTargetCharacterCode;
        target.thiefSeatNo = source.thiefSeatNo;
        target.actionTaken = source.actionTaken;
        target.incomeTaken = source.incomeTaken;
        target.characterAbilityUsed = source.characterAbilityUsed;
        target.warlordDestroyed = source.warlordDestroyed;
        target.laboratoryUsed = source.laboratoryUsed;
        target.smithyUsed = source.smithyUsed;
        target.builtThisTurn = source.builtThisTurn;
        target.pendingChoiceSeatNo = source.pendingChoiceSeatNo;
        target.pendingKeepCount = source.pendingKeepCount;
        target.pendingGraveyardSeatNo = source.pendingGraveyardSeatNo;
        target.pendingGraveyardCard = source.pendingGraveyardCard == null ? null : copyDistrict(source.pendingGraveyardCard);
        target.finalRound = source.finalRound;
        target.firstCompletedSeatNo = source.firstCompletedSeatNo;
        target.winnerSeatNo = source.winnerSeatNo;
        target.districtDeckRemaining = source.districtDeck.size();
        target.faceUpRemovedCharacters = copyCharacters(source.faceUpRemovedCharacters);
        target.revealedCharacterCodes = new ArrayList<>(source.revealedCharacterCodes);
        target.events = source.events.stream().map(this::copyEvent).collect(Collectors.toList());
        if (viewerSeatNo != null && viewerSeatNo == source.chooserSeatNo) {
            target.availableCharacters = copyCharacters(source.availableCharacters);
            if (source.playerCount == 7 && source.selectionQueueIndex == source.selectionQueue.size() - 1 && source.faceDownRemovedCharacter != null) {
                target.availableCharacters.add(copyCharacter(source.faceDownRemovedCharacter));
            }
        }
        if (viewerSeatNo != null && viewerSeatNo == source.pendingChoiceSeatNo) {
            target.pendingDistrictChoices = copyDistricts(source.pendingDistrictChoices);
        }
        for (PlayerState player : source.players) {
            PlayerState next = new PlayerState();
            next.seatNo = player.seatNo;
            next.gold = player.gold;
            next.handCount = player.hand.size();
            next.city = copyDistricts(player.city);
            next.score = player.score;
            next.districtScore = player.districtScore;
            next.bonusScore = player.bonusScore;
            next.characterCodes = visibleCharacters(source, player, viewerSeatNo);
            if (viewerSeatNo != null && viewerSeatNo == player.seatNo) {
                next.hand = copyDistricts(player.hand);
            }
            target.players.add(next);
        }
        return target;
    }

    private List<String> visibleCharacters(State source, PlayerState player, Integer viewerSeatNo) {
        if (viewerSeatNo != null && viewerSeatNo == player.seatNo) {
            return new ArrayList<>(player.characterCodes);
        }
        return player.characterCodes.stream()
                .filter(source.revealedCharacterCodes::contains)
                .collect(Collectors.toList());
    }

    private void beginCharacterSelection(State state) {
        state.roundNo++;
        state.phase = "CHARACTER_SELECTION";
        state.activeSeatNo = 0;
        state.activeCharacterCode = null;
        state.turnCharacterRank = 0;
        state.murderedCharacterCode = null;
        state.murderedKingSeatNo = 0;
        state.thiefTargetCharacterCode = null;
        state.thiefSeatNo = 0;
        state.actionTaken = false;
        state.incomeTaken = false;
        state.characterAbilityUsed = false;
        state.warlordDestroyed = false;
        state.laboratoryUsed = false;
        state.smithyUsed = false;
        state.builtThisTurn = 0;
        state.merchantBonusTaken = false;
        state.architectBonusTaken = false;
        state.pendingChoiceSeatNo = 0;
        state.pendingKeepCount = 0;
        state.pendingDistrictChoices.clear();
        clearPendingGraveyardChoice(state);
        state.revealedCharacterCodes.clear();
        state.selectedCharacterSeatNos.clear();
        state.faceUpRemovedCharacters.clear();
        state.faceDownRemovedCharacter = null;
        state.availableCharacters = copyCharacters(CHARACTER_CARDS);
        Collections.shuffle(state.availableCharacters);
        state.players.forEach(player -> player.characterCodes.clear());
        removeCharactersBeforeSelection(state);
        state.selectionQueue = selectionQueue(state.playerCount, state.crownSeatNo);
        state.selectionQueueIndex = 0;
        applyCurrentSelectionStep(state);
        addEvent(state, "ROUND_START", 0, null, null, 0);
    }

    private void removeCharactersBeforeSelection(State state) {
        state.faceDownRemovedCharacter = removeRandomCharacter(state.availableCharacters);
        int faceUpCount = faceUpRemoveCount(state.playerCount);
        for (int count = 0; count < faceUpCount; count++) {
            CharacterCard card = removeRandomNonKing(state.availableCharacters);
            state.faceUpRemovedCharacters.add(card);
        }
    }

    private int faceUpRemoveCount(int playerCount) {
        if (playerCount == 4) return 2;
        if (playerCount == 5) return 1;
        return 0;
    }

    private CharacterCard removeRandomNonKing(List<CharacterCard> cards) {
        for (int attempt = 0; attempt < 20; attempt++) {
            CharacterCard card = removeRandomCharacter(cards);
            if (!"KING".equals(card.code)) {
                return card;
            }
            cards.add(card);
            Collections.shuffle(cards);
        }
        return cards.remove(0);
    }

    private CharacterCard removeRandomCharacter(List<CharacterCard> cards) {
        if (cards.isEmpty()) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        return cards.remove(0);
    }

    private List<SelectionStep> selectionQueue(int playerCount, int crownSeatNo) {
        List<Integer> order = clockwiseOrder(playerCount, crownSeatNo);
        List<SelectionStep> queue = new ArrayList<>();
        if (playerCount == 2) {
            queue.add(step(order.get(0), "CHOOSE"));
            queue.add(step(order.get(1), "CHOOSE"));
            queue.add(step(order.get(1), "DISCARD"));
            queue.add(step(order.get(0), "CHOOSE"));
            queue.add(step(order.get(0), "DISCARD"));
            queue.add(step(order.get(1), "CHOOSE"));
            return queue;
        }
        if (playerCount == 3) {
            for (int round = 0; round < 2; round++) {
                for (Integer seatNo : order) {
                    queue.add(step(seatNo, "CHOOSE"));
                }
            }
            return queue;
        }
        for (Integer seatNo : order) {
            queue.add(step(seatNo, "CHOOSE"));
        }
        return queue;
    }

    private List<Integer> clockwiseOrder(int playerCount, int startSeatNo) {
        List<Integer> order = new ArrayList<>();
        for (int offset = 0; offset < playerCount; offset++) {
            int seatNo = ((startSeatNo - 1 + offset) % playerCount) + 1;
            order.add(seatNo);
        }
        return order;
    }

    private SelectionStep step(int seatNo, String stepType) {
        SelectionStep step = new SelectionStep();
        step.seatNo = seatNo;
        step.stepType = stepType;
        return step;
    }

    private void applyCurrentSelectionStep(State state) {
        if (state.selectionQueueIndex >= state.selectionQueue.size()) {
            finishCharacterSelection(state);
            return;
        }
        SelectionStep step = state.selectionQueue.get(state.selectionQueueIndex);
        state.chooserSeatNo = step.seatNo;
        state.selectionStep = step.stepType;
    }

    private void chooseCharacter(State state, int seatNo, String characterCode) {
        verifyPhase(state, "CHARACTER_SELECTION");
        verifySelectionStep(state, seatNo, "CHOOSE");
        CharacterCard selected = removeAvailableCharacter(state, characterCode);
        player(state, seatNo).characterCodes.add(selected.code);
        state.selectedCharacterSeatNos.put(selected.code, seatNo);
        addEvent(state, "CHOOSE_CHARACTER", seatNo, selected.code, null, 0);
        advanceSelection(state);
    }

    private void discardCharacter(State state, int seatNo, String characterCode) {
        verifyPhase(state, "CHARACTER_SELECTION");
        verifySelectionStep(state, seatNo, "DISCARD");
        CharacterCard discarded = removeAvailableCharacter(state, characterCode);
        state.faceDownDiscardedCharacters.add(discarded);
        addEvent(state, "DISCARD_CHARACTER", seatNo, null, null, 0);
        advanceSelection(state);
    }

    private CharacterCard removeAvailableCharacter(State state, String characterCode) {
        if (characterCode == null || characterCode.isBlank()) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        if (state.playerCount == 7
                && state.selectionQueueIndex == state.selectionQueue.size() - 1
                && state.faceDownRemovedCharacter != null
                && characterCode.equals(state.faceDownRemovedCharacter.code)) {
            CharacterCard selected = state.faceDownRemovedCharacter;
            state.faceDownRemovedCharacter = state.availableCharacters.isEmpty() ? null : state.availableCharacters.remove(0);
            return selected;
        }
        for (int index = 0; index < state.availableCharacters.size(); index++) {
            if (characterCode.equals(state.availableCharacters.get(index).code)) {
                return state.availableCharacters.remove(index);
            }
        }
        throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
    }

    private void advanceSelection(State state) {
        state.selectionQueueIndex++;
        applyCurrentSelectionStep(state);
    }

    private void finishCharacterSelection(State state) {
        state.faceDownDiscardedCharacters.addAll(state.availableCharacters);
        state.availableCharacters.clear();
        state.chooserSeatNo = 0;
        state.selectionStep = null;
        state.phase = "TURN_ACTION";
        state.turnCharacterRank = 0;
        beginNextCharacterTurn(state);
    }

    private void beginNextCharacterTurn(State state) {
        clearTurnFlags(state);
        for (int rank = state.turnCharacterRank + 1; rank <= CHARACTER_CARDS.size(); rank++) {
            CharacterCard character = characterByRank(rank);
            Integer seatNo = state.selectedCharacterSeatNos.get(character.code);
            state.turnCharacterRank = rank;
            if (seatNo == null) {
                continue;
            }
            state.revealedCharacterCodes.add(character.code);
            if (character.code.equals(state.murderedCharacterCode)) {
                if ("KING".equals(character.code)) {
                    state.murderedKingSeatNo = seatNo;
                }
                addEvent(state, "CHARACTER_SKIPPED", seatNo, character.code, null, 0);
                continue;
            }
            state.phase = "TURN_ACTION";
            state.activeSeatNo = seatNo;
            state.activeCharacterCode = character.code;
            if ("KING".equals(character.code)) {
                state.crownSeatNo = seatNo;
                addEvent(state, "CROWN_TAKEN", seatNo, character.code, null, 0);
            }
            if (character.code.equals(state.thiefTargetCharacterCode) && state.thiefSeatNo > 0 && state.thiefSeatNo != seatNo) {
                PlayerState target = player(state, seatNo);
                PlayerState thief = player(state, state.thiefSeatNo);
                int stolen = target.gold;
                target.gold = 0;
                thief.gold += stolen;
                addEvent(state, "THIEF_STEAL", state.thiefSeatNo, character.code, null, stolen);
            }
            addEvent(state, "CHARACTER_CALLED", seatNo, character.code, null, 0);
            return;
        }
        finishRoundOrGame(state);
    }

    private void clearTurnFlags(State state) {
        state.activeSeatNo = 0;
        state.activeCharacterCode = null;
        state.actionTaken = false;
        state.incomeTaken = false;
        state.characterAbilityUsed = false;
        state.warlordDestroyed = false;
        state.laboratoryUsed = false;
        state.smithyUsed = false;
        state.builtThisTurn = 0;
        state.pendingChoiceSeatNo = 0;
        state.pendingKeepCount = 0;
        state.pendingDistrictChoices.clear();
        clearPendingGraveyardChoice(state);
    }

    private void finishRoundOrGame(State state) {
        if (state.murderedKingSeatNo > 0) {
            state.crownSeatNo = state.murderedKingSeatNo;
            addEvent(state, "CROWN_TAKEN", state.murderedKingSeatNo, "KING", null, 0);
        }
        if (state.finalRound) {
            finishGame(state);
            return;
        }
        beginCharacterSelection(state);
    }

    private void takeGold(State state, int seatNo) {
        verifyActiveTurn(state, seatNo);
        verifyNoMainAction(state);
        player(state, seatNo).gold += 2;
        state.actionTaken = true;
        addEvent(state, "TAKE_GOLD", seatNo, state.activeCharacterCode, null, 2);
        applyPostActionCharacterBenefits(state, seatNo);
    }

    private void drawDistrictChoice(State state, int seatNo) {
        verifyActiveTurn(state, seatNo);
        verifyNoMainAction(state);
        PlayerState player = player(state, seatNo);
        int drawCount = hasDistrict(player, "OBSERVATORY") ? 3 : 2;
        int keepCount = hasDistrict(player, "LIBRARY") ? Math.min(2, drawCount) : 1;
        state.pendingDistrictChoices = drawFromDeck(state, drawCount);
        state.pendingChoiceSeatNo = seatNo;
        state.pendingKeepCount = keepCount;
        state.phase = "DISTRICT_CHOICE";
        addEvent(state, "DRAW_DISTRICTS", seatNo, state.activeCharacterCode, null, drawCount);
    }

    private void keepDistrictChoice(State state, int seatNo, List<String> cardIds) {
        verifyPhase(state, "DISTRICT_CHOICE");
        if (state.pendingChoiceSeatNo != seatNo) {
            throw new BusinessLogicException(ExceptionCode.ACCESS_DENIED);
        }
        List<String> selectedIds = normalizedCardIds(cardIds);
        if (selectedIds.size() != state.pendingKeepCount) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        Set<String> choiceIds = state.pendingDistrictChoices.stream().map(card -> card.id).collect(Collectors.toSet());
        if (!choiceIds.containsAll(selectedIds)) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        PlayerState player = player(state, seatNo);
        List<DistrictCard> kept = state.pendingDistrictChoices.stream()
                .filter(card -> selectedIds.contains(card.id))
                .collect(Collectors.toList());
        List<DistrictCard> returned = state.pendingDistrictChoices.stream()
                .filter(card -> !selectedIds.contains(card.id))
                .collect(Collectors.toList());
        player.hand.addAll(kept);
        state.districtDeck.addAll(returned);
        state.pendingDistrictChoices.clear();
        state.pendingChoiceSeatNo = 0;
        state.pendingKeepCount = 0;
        state.phase = "TURN_ACTION";
        state.actionTaken = true;
        addEvent(state, "KEEP_DISTRICTS", seatNo, state.activeCharacterCode, selectedIds, kept.size());
        applyPostActionCharacterBenefits(state, seatNo);
    }

    private void applyPostActionCharacterBenefits(State state, int seatNo) {
        if ("MERCHANT".equals(state.activeCharacterCode) && !state.merchantBonusTaken) {
            player(state, seatNo).gold += 1;
            state.merchantBonusTaken = true;
            addEvent(state, "MERCHANT_BONUS", seatNo, "MERCHANT", null, 1);
        }
        if ("ARCHITECT".equals(state.activeCharacterCode) && !state.architectBonusTaken) {
            PlayerState player = player(state, seatNo);
            player.hand.addAll(drawFromDeck(state, 2));
            state.architectBonusTaken = true;
            addEvent(state, "ARCHITECT_DRAW", seatNo, "ARCHITECT", null, 2);
        }
    }

    private void buildDistrict(State state, int seatNo, String cardId) {
        verifyActiveTurn(state, seatNo);
        if (!state.actionTaken) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        verifyNotAfterWarlordDestruction(state);
        int buildLimit = "ARCHITECT".equals(state.activeCharacterCode) ? 3 : 1;
        if (state.builtThisTurn >= buildLimit) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        PlayerState player = player(state, seatNo);
        DistrictCard card = removeDistrictFromHand(player, cardId);
        if (player.gold < card.cost || !canBuildDuplicate(player, card)) {
            player.hand.add(card);
            sortHand(player);
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        player.gold -= card.cost;
        player.city.add(card);
        state.builtThisTurn++;
        addEvent(state, "BUILD_DISTRICT", seatNo, state.activeCharacterCode, List.of(card.id), card.cost);
        if (!state.finalRound && player.city.size() >= COMPLETED_CITY_SIZE) {
            state.finalRound = true;
            state.firstCompletedSeatNo = seatNo;
            addEvent(state, "CITY_COMPLETED", seatNo, state.activeCharacterCode, null, player.city.size());
        }
    }

    private boolean canBuildDuplicate(PlayerState player, DistrictCard card) {
        long existing = player.city.stream().filter(item -> item.templateCode.equals(card.templateCode)).count();
        if (existing == 0) {
            return true;
        }
        return hasDistrict(player, "QUARRY") && existing < 2;
    }

    private void useAssassin(State state, int seatNo, String targetCharacterCode) {
        verifyActiveCharacter(state, seatNo, "ASSASSIN");
        verifyAbilityUnused(state);
        if (targetCharacterCode == null
                || "ASSASSIN".equals(targetCharacterCode)
                || !characterCodes().contains(targetCharacterCode)) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        state.murderedCharacterCode = targetCharacterCode;
        state.characterAbilityUsed = true;
        addEvent(state, "ASSASSIN_TARGET", seatNo, "ASSASSIN", List.of(targetCharacterCode), 0);
    }

    private void useThief(State state, int seatNo, String targetCharacterCode) {
        verifyActiveCharacter(state, seatNo, "THIEF");
        verifyAbilityUnused(state);
        if (targetCharacterCode == null
                || "ASSASSIN".equals(targetCharacterCode)
                || "THIEF".equals(targetCharacterCode)
                || targetCharacterCode.equals(state.murderedCharacterCode)
                || !characterCodes().contains(targetCharacterCode)) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        state.thiefTargetCharacterCode = targetCharacterCode;
        state.thiefSeatNo = seatNo;
        state.characterAbilityUsed = true;
        addEvent(state, "THIEF_TARGET", seatNo, "THIEF", List.of(targetCharacterCode), 0);
    }

    private void useMagicianExchange(State state, int seatNo, Integer targetSeatNo) {
        verifyActiveCharacter(state, seatNo, "MAGICIAN");
        verifyAbilityUnused(state);
        if (targetSeatNo == null || targetSeatNo == seatNo) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        PlayerState me = player(state, seatNo);
        PlayerState target = player(state, targetSeatNo);
        List<DistrictCard> myHand = me.hand;
        me.hand = target.hand;
        target.hand = myHand;
        sortHand(me);
        sortHand(target);
        state.characterAbilityUsed = true;
        addEvent(state, "MAGICIAN_EXCHANGE", seatNo, "MAGICIAN", null, targetSeatNo);
    }

    private void useMagicianRedraw(State state, int seatNo, List<String> cardIds) {
        verifyActiveCharacter(state, seatNo, "MAGICIAN");
        verifyAbilityUnused(state);
        List<String> selectedIds = normalizedCardIds(cardIds);
        PlayerState me = player(state, seatNo);
        List<DistrictCard> removed = removeDistrictsFromHand(me, selectedIds);
        state.districtDeck.addAll(removed);
        me.hand.addAll(drawFromDeck(state, removed.size()));
        sortHand(me);
        state.characterAbilityUsed = true;
        addEvent(state, "MAGICIAN_REDRAW", seatNo, "MAGICIAN", selectedIds, removed.size());
    }

    private void collectColorIncome(State state, int seatNo) {
        verifyActiveTurn(state, seatNo);
        verifyNotAfterWarlordDestruction(state);
        CharacterCard character = characterByCode(state.activeCharacterCode);
        if (character.incomeColor == null || state.incomeTaken) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        PlayerState player = player(state, seatNo);
        int income = (int) player.city.stream()
                .filter(card -> character.incomeColor.equals(card.color) || ("MAGIC_SCHOOL".equals(card.templateCode) && character.incomeColor != null))
                .count();
        player.gold += income;
        state.incomeTaken = true;
        addEvent(state, "COLOR_INCOME", seatNo, state.activeCharacterCode, null, income);
    }

    private void useLaboratory(State state, int seatNo, String cardId) {
        verifyActiveTurn(state, seatNo);
        verifyNotAfterWarlordDestruction(state);
        PlayerState player = player(state, seatNo);
        if (!hasDistrict(player, "LABORATORY") || state.laboratoryUsed) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        DistrictCard discarded = removeDistrictFromHand(player, cardId);
        state.districtDiscard.add(discarded);
        player.gold += 2;
        state.laboratoryUsed = true;
        addEvent(state, "LABORATORY_DISCARD", seatNo, "LABORATORY", List.of(discarded.id), 2);
    }

    private void useSmithy(State state, int seatNo) {
        verifyActiveTurn(state, seatNo);
        verifyNotAfterWarlordDestruction(state);
        PlayerState player = player(state, seatNo);
        if (!hasDistrict(player, "SMITHY") || state.smithyUsed || player.gold < 2) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        player.gold -= 2;
        List<DistrictCard> drawn = drawFromDeck(state, 3);
        player.hand.addAll(drawn);
        sortHand(player);
        state.smithyUsed = true;
        addEvent(state, "SMITHY_DRAW", seatNo, "SMITHY", null, drawn.size());
    }

    private void useWarlordDestroy(State state, int seatNo, Integer targetSeatNo, String cardId) {
        verifyActiveCharacter(state, seatNo, "WARLORD");
        if (!state.actionTaken || state.warlordDestroyed || targetSeatNo == null) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        PlayerState target = player(state, targetSeatNo);
        if (target.city.size() >= COMPLETED_CITY_SIZE || protectedByBishop(state, targetSeatNo)) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        DistrictCard card = target.city.stream()
                .filter(item -> item.id.equals(cardId))
                .findFirst()
                .orElseThrow(() -> new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE));
        if ("KEEP".equals(card.templateCode)) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        int destroyCost = Math.max(0, card.cost - 1 + (hasDistrict(target, "GREAT_WALL") ? 1 : 0));
        PlayerState warlord = player(state, seatNo);
        if (warlord.gold < destroyCost) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        warlord.gold -= destroyCost;
        target.city.remove(card);
        state.warlordDestroyed = true;
        addEvent(state, "WARLORD_DESTROY", seatNo, "WARLORD", List.of(card.id), destroyCost);
        if (canOfferGraveyard(state, seatNo, targetSeatNo, target, card)) {
            state.phase = "GRAVEYARD_CHOICE";
            state.pendingGraveyardSeatNo = targetSeatNo;
            state.pendingGraveyardCard = card;
            addEvent(state, "GRAVEYARD_OFFER", targetSeatNo, "GRAVEYARD", List.of(card.id), 1);
            return;
        }
        state.districtDiscard.add(card);
    }

    private boolean canOfferGraveyard(State state, int warlordSeatNo, int targetSeatNo, PlayerState target, DistrictCard destroyedCard) {
        return warlordSeatNo != targetSeatNo
                && hasDistrict(target, "GRAVEYARD")
                && target.gold > 0
                && !"GRAVEYARD".equals(destroyedCard.templateCode);
    }

    private void resolveGraveyard(State state, int seatNo, boolean keep) {
        verifyPhase(state, "GRAVEYARD_CHOICE");
        if (state.pendingGraveyardSeatNo != seatNo || state.pendingGraveyardCard == null) {
            throw new BusinessLogicException(ExceptionCode.ACCESS_DENIED);
        }
        PlayerState target = player(state, seatNo);
        DistrictCard card = state.pendingGraveyardCard;
        if (keep) {
            if (target.gold < 1) {
                throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
            }
            target.gold -= 1;
            target.hand.add(card);
            sortHand(target);
            addEvent(state, "GRAVEYARD_SAVE", seatNo, "GRAVEYARD", List.of(card.id), 1);
        } else {
            state.districtDiscard.add(card);
            addEvent(state, "GRAVEYARD_DECLINE", seatNo, "GRAVEYARD", List.of(card.id), 0);
        }
        clearPendingGraveyardChoice(state);
        state.phase = "TURN_ACTION";
    }

    private void clearPendingGraveyardChoice(State state) {
        state.pendingGraveyardSeatNo = 0;
        state.pendingGraveyardCard = null;
    }

    private void playBots(State state) {
        int guard = 0;
        while (guard++ < 200 && state != null && !"FINISHED".equals(state.phase)) {
            if ("CHARACTER_SELECTION".equals(state.phase)) {
                if (!isBot(state, state.chooserSeatNo)) {
                    return;
                }
                if ("CHOOSE".equals(state.selectionStep)) {
                    chooseCharacter(state, state.chooserSeatNo, chooseBotCharacter(state, state.chooserSeatNo).code);
                    continue;
                }
                if ("DISCARD".equals(state.selectionStep)) {
                    discardCharacter(state, state.chooserSeatNo, chooseBotDiscardCharacter(state, state.chooserSeatNo).code);
                    continue;
                }
                return;
            }
            if ("DISTRICT_CHOICE".equals(state.phase)) {
                if (!isBot(state, state.pendingChoiceSeatNo)) {
                    return;
                }
                keepDistrictChoice(state, state.pendingChoiceSeatNo, chooseBotDistrictKeeps(state, state.pendingChoiceSeatNo));
                continue;
            }
            if ("GRAVEYARD_CHOICE".equals(state.phase)) {
                if (!isBot(state, state.pendingGraveyardSeatNo)) {
                    return;
                }
                resolveGraveyard(state, state.pendingGraveyardSeatNo, shouldBotKeepGraveyardCard(state));
                continue;
            }
            if ("TURN_ACTION".equals(state.phase)) {
                if (!isBot(state, state.activeSeatNo)) {
                    return;
                }
                playBotTurn(state, state.activeSeatNo);
                continue;
            }
            return;
        }
    }

    private void playBotTurn(State state, int seatNo) {
        TabletopBotProfile profile = TabletopBotProfile.forSeat("CITADELS", seatNo);
        PlayerState bot = player(state, seatNo);
        useBotCharacterAbility(state, seatNo, profile);
        if (!"TURN_ACTION".equals(state.phase) || state.activeSeatNo != seatNo) {
            return;
        }
        if (!state.actionTaken) {
            if (shouldBotDrawDistricts(state, bot, profile)) {
                drawDistrictChoice(state, seatNo);
                return;
            }
            takeGold(state, seatNo);
        }
        if (!"TURN_ACTION".equals(state.phase) || state.activeSeatNo != seatNo) {
            return;
        }
        collectBotColorIncome(state, seatNo);
        useBotDistrictEngine(state, seatNo, profile);
        buildBotDistricts(state, seatNo);
        useBotWarlordDestroy(state, seatNo, profile);
        if ("TURN_ACTION".equals(state.phase) && state.activeSeatNo == seatNo && state.actionTaken) {
            endTurn(state, seatNo);
        }
    }

    private void useBotCharacterAbility(State state, int seatNo, TabletopBotProfile profile) {
        if (state.characterAbilityUsed) {
            return;
        }
        if ("ASSASSIN".equals(state.activeCharacterCode)) {
            String target = chooseBotTargetCharacter(state, seatNo, List.of("ASSASSIN"));
            if (target != null) {
                useAssassin(state, seatNo, target);
            }
            return;
        }
        if ("THIEF".equals(state.activeCharacterCode)) {
            String target = chooseBotTargetCharacter(state, seatNo, List.of("ASSASSIN", "THIEF", state.murderedCharacterCode));
            if (target != null) {
                useThief(state, seatNo, target);
            }
            return;
        }
        if ("MAGICIAN".equals(state.activeCharacterCode)) {
            PlayerState bot = player(state, seatNo);
            List<String> redrawIds = bot.hand.stream()
                    .filter(card -> card.cost > bot.gold + 2 || !canBuildDuplicate(bot, card))
                    .sorted(Comparator.comparingInt((DistrictCard card) -> districtValue(card, bot)).thenComparing(card -> card.id))
                    .limit(profile.patience > 0.6 ? 2 : 1)
                    .map(card -> card.id)
                    .collect(Collectors.toList());
            if (!redrawIds.isEmpty()) {
                useMagicianRedraw(state, seatNo, redrawIds);
            }
        }
    }

    private CharacterCard chooseBotCharacter(State state, int seatNo) {
        TabletopBotProfile profile = TabletopBotProfile.forSeat("CITADELS", seatNo);
        return availableCharactersForBot(state).stream()
                .max(Comparator.comparingDouble(card -> botCharacterScore(state, seatNo, card, profile)))
                .orElseThrow(() -> new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE));
    }

    private CharacterCard chooseBotDiscardCharacter(State state, int seatNo) {
        TabletopBotProfile profile = TabletopBotProfile.forSeat("CITADELS", seatNo);
        return availableCharactersForBot(state).stream()
                .min(Comparator.comparingDouble(card -> botCharacterScore(state, seatNo, card, profile)))
                .orElseThrow(() -> new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE));
    }

    private List<CharacterCard> availableCharactersForBot(State state) {
        List<CharacterCard> cards = new ArrayList<>(state.availableCharacters);
        if (state.playerCount == 7
                && state.selectionQueueIndex == state.selectionQueue.size() - 1
                && state.faceDownRemovedCharacter != null) {
            cards.add(state.faceDownRemovedCharacter);
        }
        return cards;
    }

    private double botCharacterScore(State state, int seatNo, CharacterCard card, TabletopBotProfile profile) {
        PlayerState bot = player(state, seatNo);
        int incomeCount = card.incomeColor == null ? 0 : colorIncomeCount(bot, card.incomeColor);
        int affordableCount = affordableBuildCount(bot);
        int biggestOpponentCity = state.players.stream()
                .filter(player -> player.seatNo != seatNo)
                .mapToInt(player -> player.city.size())
                .max()
                .orElse(0);
        double score = card.rank * 0.15 + profile.noise("character", state.roundNo, card.rank);
        if ("ASSASSIN".equals(card.code)) {
            score += profile.disruption * 2.0 + biggestOpponentCity * 0.25;
        } else if ("THIEF".equals(card.code)) {
            score += profile.opportunism * 2.2;
        } else if ("MAGICIAN".equals(card.code)) {
            score += bot.hand.size() <= 2 ? 2.0 : Math.max(0, 5 - affordableCount) * 0.35;
        } else if ("KING".equals(card.code)) {
            score += seatNo == state.crownSeatNo ? 0.6 : 1.3;
            score += incomeCount * 0.5;
        } else if ("BISHOP".equals(card.code)) {
            score += bot.city.size() * 0.3 + incomeCount * 0.5 + profile.patience;
            if (bot.city.size() >= COMPLETED_CITY_SIZE - 2) {
                score += 1.7 + profile.patience;
            }
        } else if ("MERCHANT".equals(card.code)) {
            score += 1.4 + incomeCount * 0.6 + (bot.gold <= 2 ? 1.2 : 0.2);
        } else if ("ARCHITECT".equals(card.code)) {
            int affordablePlan = affordableBuildPlanCount(bot, 3);
            score += 1.2 + (bot.gold >= 4 ? 1.2 : 0.3) + Math.max(0, 3 - bot.hand.size()) * 0.4;
            score += affordablePlan * 0.6;
            if (bot.city.size() + affordablePlan >= COMPLETED_CITY_SIZE) {
                score += 2.4 + profile.opportunism;
            }
        } else if ("WARLORD".equals(card.code)) {
            score += profile.disruption * 1.8 + biggestOpponentCity * 0.25;
        }
        return score;
    }

    private boolean shouldBotDrawDistricts(State state, PlayerState bot, TabletopBotProfile profile) {
        int affordableCount = affordableBuildCount(bot);
        if (bot.hand.isEmpty()) {
            return true;
        }
        if (affordableCount == 0 && bot.gold >= 3) {
            return true;
        }
        return bot.hand.size() <= 2 && profile.patience + profile.noise("draw", state.roundNo, bot.hand.size()) > 1.05;
    }

    private List<String> chooseBotDistrictKeeps(State state, int seatNo) {
        PlayerState bot = player(state, seatNo);
        return state.pendingDistrictChoices.stream()
                .sorted(Comparator.comparingDouble((DistrictCard card) -> districtChoiceScore(state, seatNo, card)).reversed().thenComparing(card -> card.id))
                .limit(state.pendingKeepCount)
                .map(card -> card.id)
                .collect(Collectors.toList());
    }

    private boolean shouldBotKeepGraveyardCard(State state) {
        PlayerState bot = player(state, state.pendingGraveyardSeatNo);
        DistrictCard card = state.pendingGraveyardCard;
        return card != null
                && bot.gold > 1
                && canBuildDuplicate(bot, card)
                && districtValue(card, bot) >= 3;
    }

    private void collectBotColorIncome(State state, int seatNo) {
        CharacterCard character = characterByCode(state.activeCharacterCode);
        if (character.incomeColor == null || state.incomeTaken) {
            return;
        }
        if (colorIncomeCount(player(state, seatNo), character.incomeColor) > 0) {
            collectColorIncome(state, seatNo);
        }
    }

    private void useBotDistrictEngine(State state, int seatNo, TabletopBotProfile profile) {
        if (!"TURN_ACTION".equals(state.phase) || state.activeSeatNo != seatNo || state.warlordDestroyed) {
            return;
        }
        DistrictCard laboratoryDiscard = chooseBotLaboratoryDiscard(state, seatNo, profile);
        if (laboratoryDiscard != null) {
            useLaboratory(state, seatNo, laboratoryDiscard.id);
        }
        if (!"TURN_ACTION".equals(state.phase) || state.activeSeatNo != seatNo || state.warlordDestroyed) {
            return;
        }
        if (shouldBotUseSmithy(state, seatNo, profile)) {
            useSmithy(state, seatNo);
        }
    }

    private DistrictCard chooseBotLaboratoryDiscard(State state, int seatNo, TabletopBotProfile profile) {
        PlayerState bot = player(state, seatNo);
        if (!hasDistrict(bot, "LABORATORY") || state.laboratoryUsed || bot.hand.isEmpty()) {
            return null;
        }
        DistrictCard best = null;
        double bestScore = Double.NEGATIVE_INFINITY;
        for (DistrictCard card : bot.hand) {
            double score = laboratoryDiscardScore(state, seatNo, bot, card, profile);
            if (best == null || score > bestScore || (score == bestScore && card.id.compareTo(best.id) < 0)) {
                best = card;
                bestScore = score;
            }
        }
        double threshold = bot.hand.size() <= 2 ? 1.2 : 0.4;
        return bestScore >= threshold ? best : null;
    }

    private double laboratoryDiscardScore(State state,
                                          int seatNo,
                                          PlayerState bot,
                                          DistrictCard card,
                                          TabletopBotProfile profile) {
        double score = profile.noise("laboratory", state.roundNo, card.cost + card.id.hashCode()) * 0.35;
        boolean buildableAfterDiscard = bot.gold + 2 >= card.cost && canBuildDuplicate(bot, card);
        if (!canBuildDuplicate(bot, card)) {
            score += 5.0;
        }
        if (bot.city.stream().anyMatch(existing -> existing.templateCode.equals(card.templateCode))) {
            score += 1.1;
        }
        if (bot.gold + 2 < card.cost) {
            score += 1.8 + Math.max(0, card.cost - bot.gold - 2) * 0.25;
        } else if (bot.gold < card.cost) {
            score += 0.6;
        }
        if (card.cost >= 5) {
            score += 0.45;
        }
        if (buildableAfterDiscard) {
            score -= 2.0;
        }
        if (wouldAddMissingColor(bot, card)) {
            score -= 2.2;
        }
        if (wouldCompleteFiveColors(bot, card)) {
            score -= 5.5;
        }
        CharacterCard character = characterByCode(state.activeCharacterCode);
        if (character.incomeColor != null && character.incomeColor.equals(card.color)) {
            score -= 1.0;
        }
        if (scoreValue(card) >= 5) {
            score -= 1.0 + profile.patience;
        }
        return score;
    }

    private boolean shouldBotUseSmithy(State state, int seatNo, TabletopBotProfile profile) {
        PlayerState bot = player(state, seatNo);
        if (!hasDistrict(bot, "SMITHY") || state.smithyUsed || bot.gold < 2 || state.districtDeck.isEmpty()) {
            return false;
        }
        int affordableCount = affordableBuildCount(bot);
        if (bot.hand.isEmpty()) {
            return true;
        }
        if (affordableCount == 0 && bot.gold >= 2) {
            return true;
        }
        if (bot.hand.size() <= 1 && bot.gold >= 4) {
            return true;
        }
        if ("ARCHITECT".equals(state.activeCharacterCode) && bot.hand.size() <= 2 && bot.gold >= 4) {
            return true;
        }
        return bot.city.size() >= COMPLETED_CITY_SIZE - 2
                && bot.hand.size() <= 2
                && profile.opportunism + profile.noise("smithy", state.roundNo, bot.hand.size()) > 0.9;
    }

    private void buildBotDistricts(State state, int seatNo) {
        PlayerState bot = player(state, seatNo);
        int buildLimit = "ARCHITECT".equals(state.activeCharacterCode) ? 3 : 1;
        while (state.builtThisTurn < buildLimit) {
            DistrictCard card = bestBuildableDistrict(state, seatNo, bot);
            if (card == null) {
                return;
            }
            buildDistrict(state, seatNo, card.id);
        }
    }

    private void useBotWarlordDestroy(State state, int seatNo, TabletopBotProfile profile) {
        if (!"WARLORD".equals(state.activeCharacterCode)
                || !state.actionTaken
                || state.warlordDestroyed
                || profile.disruption + profile.noise("warlord", state.roundNo, state.builtThisTurn) < 0.95) {
            return;
        }
        PlayerState warlord = player(state, seatNo);
        DestroyChoice choice = null;
        for (PlayerState target : state.players) {
            if (target.seatNo == seatNo || target.city.isEmpty() || target.city.size() >= COMPLETED_CITY_SIZE || protectedByBishop(state, target.seatNo)) {
                continue;
            }
            for (DistrictCard card : target.city) {
                if ("KEEP".equals(card.templateCode)) {
                    continue;
                }
                int destroyCost = Math.max(0, card.cost - 1 + (hasDistrict(target, "GREAT_WALL") ? 1 : 0));
                if (warlord.gold < destroyCost) {
                    continue;
                }
                double score = card.cost + target.city.size() * 0.5 - destroyCost + profile.noise("destroy", state.roundNo, target.seatNo);
                if (choice == null || score > choice.score) {
                    choice = new DestroyChoice();
                    choice.targetSeatNo = target.seatNo;
                    choice.cardId = card.id;
                    choice.score = score;
                }
            }
        }
        if (choice != null) {
            useWarlordDestroy(state, seatNo, choice.targetSeatNo, choice.cardId);
        }
    }

    private String chooseBotTargetCharacter(State state, int seatNo, List<String> excludedCodes) {
        Set<String> excluded = excludedCodes.stream().filter(Objects::nonNull).collect(Collectors.toSet());
        return CHARACTER_CARDS.stream()
                .filter(card -> !excluded.contains(card.code))
                .filter(card -> {
                    Integer owner = state.selectedCharacterSeatNos.get(card.code);
                    return owner == null || owner != seatNo;
                })
                .max(Comparator.comparingDouble(card -> botTargetCharacterScore(state, seatNo, card)))
                .map(card -> card.code)
                .orElse(null);
    }

    private double botTargetCharacterScore(State state, int seatNo, CharacterCard card) {
        Integer owner = state.selectedCharacterSeatNos.get(card.code);
        double score = card.rank * 0.2 + TabletopBotProfile.forSeat("CITADELS", seatNo).noise("target", state.roundNo, card.rank);
        if (owner != null) {
            PlayerState target = player(state, owner);
            score += target.gold * 0.35 + target.city.size() * 0.45;
        }
        if ("MERCHANT".equals(card.code) || "ARCHITECT".equals(card.code) || "WARLORD".equals(card.code)) {
            score += 0.8;
        }
        return score;
    }

    private DistrictCard bestBuildableDistrict(State state, int seatNo, PlayerState player) {
        return player.hand.stream()
                .filter(card -> player.gold >= card.cost && canBuildDuplicate(player, card))
                .max(Comparator.comparingDouble((DistrictCard card) -> buildCandidateScore(state, seatNo, player, card)).thenComparing(card -> card.id))
                .orElse(null);
    }

    private double districtChoiceScore(State state, int seatNo, DistrictCard card) {
        PlayerState player = player(state, seatNo);
        double score = districtValue(card, player);
        if (player.gold >= card.cost && canBuildDuplicate(player, card)) {
            score += buildCandidateScore(state, seatNo, player, card) * 0.35;
        }
        if (wouldAddMissingColor(player, card)) {
            score += 1.4;
        }
        return score;
    }

    private double buildCandidateScore(State state, int seatNo, PlayerState player, DistrictCard card) {
        TabletopBotProfile profile = TabletopBotProfile.forSeat("CITADELS", seatNo);
        int buildLimit = "ARCHITECT".equals(state.activeCharacterCode) ? 3 : 1;
        int remainingBuilds = Math.max(1, buildLimit - state.builtThisTurn);
        int neededForCompletion = Math.max(0, COMPLETED_CITY_SIZE - player.city.size());
        double score = districtValue(card, player) + profile.noise("build", state.roundNo, card.cost + card.id.hashCode()) * 0.3;
        if (wouldAddMissingColor(player, card)) {
            score += 2.2;
        }
        if (wouldCompleteFiveColors(player, card)) {
            score += 4.0;
        }
        if (neededForCompletion > 0 && neededForCompletion <= remainingBuilds) {
            score += 6.0 + Math.max(0, 7 - card.cost) * 1.8;
        } else if (neededForCompletion == 1) {
            score += 3.0;
        }
        CharacterCard character = characterByCode(state.activeCharacterCode);
        if (character.incomeColor != null && character.incomeColor.equals(card.color)) {
            score += 0.8;
        }
        if ("ARCHITECT".equals(state.activeCharacterCode) && remainingBuilds > 1) {
            int followUpCount = affordableFollowUpBuildCount(player, card, remainingBuilds - 1);
            score += followUpCount * 2.0;
            if (player.city.size() + 1 + followUpCount >= COMPLETED_CITY_SIZE) {
                score += 4.5 + profile.opportunism;
            }
            score += Math.max(0, 6 - card.cost) * 0.7;
        }
        if (player.gold - card.cost <= 1 && player.hand.stream().anyMatch(next -> !next.id.equals(card.id) && next.cost <= 2 && canBuildDuplicate(player, next))) {
            score -= profile.patience * 1.2;
        }
        return score;
    }

    private int affordableBuildPlanCount(PlayerState player, int maxBuilds) {
        int gold = player.gold;
        int count = 0;
        Set<String> plannedTemplates = new HashSet<>();
        List<DistrictCard> candidates = player.hand.stream()
                .filter(card -> canBuildDuplicate(player, card))
                .sorted(Comparator.comparingInt((DistrictCard card) -> card.cost)
                        .thenComparing(Comparator.comparingInt((DistrictCard card) -> districtValue(card, player)).reversed()))
                .collect(Collectors.toList());
        for (DistrictCard card : candidates) {
            if (count >= maxBuilds) {
                break;
            }
            if (plannedTemplates.contains(card.templateCode) && !hasDistrict(player, "QUARRY")) {
                continue;
            }
            if (gold < card.cost) {
                continue;
            }
            gold -= card.cost;
            plannedTemplates.add(card.templateCode);
            count++;
        }
        return count;
    }

    private int affordableFollowUpBuildCount(PlayerState player, DistrictCard firstCard, int maxBuilds) {
        int gold = player.gold - firstCard.cost;
        int count = 0;
        Set<String> plannedTemplates = new HashSet<>();
        plannedTemplates.add(firstCard.templateCode);
        List<DistrictCard> candidates = player.hand.stream()
                .filter(card -> !card.id.equals(firstCard.id))
                .filter(card -> canBuildDuplicate(player, card))
                .sorted(Comparator.comparingInt((DistrictCard card) -> card.cost)
                        .thenComparing(Comparator.comparingInt((DistrictCard card) -> districtValue(card, player)).reversed()))
                .collect(Collectors.toList());
        for (DistrictCard card : candidates) {
            if (count >= maxBuilds) {
                break;
            }
            if (plannedTemplates.contains(card.templateCode) && !hasDistrict(player, "QUARRY")) {
                continue;
            }
            if (gold < card.cost) {
                continue;
            }
            gold -= card.cost;
            plannedTemplates.add(card.templateCode);
            count++;
        }
        return count;
    }

    private int affordableBuildCount(PlayerState player) {
        return (int) player.hand.stream()
                .filter(card -> player.gold >= card.cost && canBuildDuplicate(player, card))
                .count();
    }

    private int colorIncomeCount(PlayerState player, String color) {
        return (int) player.city.stream()
                .filter(card -> color.equals(card.color) || ("MAGIC_SCHOOL".equals(card.templateCode) && color != null))
                .count();
    }

    private boolean wouldAddMissingColor(PlayerState player, DistrictCard card) {
        return card.color != null
                && player.city.stream().noneMatch(existing -> card.color.equals(existing.color));
    }

    private boolean wouldCompleteFiveColors(PlayerState player, DistrictCard card) {
        Set<String> colors = player.city.stream()
                .map(existing -> existing.color)
                .filter(Objects::nonNull)
                .collect(Collectors.toCollection(HashSet::new));
        if (card.color != null) {
            colors.add(card.color);
        }
        if (colors.containsAll(List.of("YELLOW", "BLUE", "GREEN", "RED", "PURPLE"))) {
            return true;
        }
        if (hasDistrict(player, "HAUNTED_CITY")) {
            long missingColorCount = List.of("YELLOW", "BLUE", "GREEN", "RED", "PURPLE").stream()
                    .filter(color -> !colors.contains(color))
                    .count();
            return missingColorCount <= 1;
        }
        return false;
    }

    private int districtValue(DistrictCard card, PlayerState player) {
        int value = scoreValue(card);
        if (!player.city.stream().map(item -> item.color).collect(Collectors.toSet()).contains(card.color)) {
            value += 2;
        }
        if ("QUARRY".equals(card.templateCode) || "LABORATORY".equals(card.templateCode) || "SMITHY".equals(card.templateCode)) {
            value += 2;
        }
        if (!canBuildDuplicate(player, card)) {
            value -= 5;
        }
        return value;
    }

    private boolean isBot(State state, int seatNo) {
        return seatNo > 0 && state.botSeatNos.contains(seatNo);
    }

    private List<Integer> sanitizedBotSeatNos(List<Integer> botSeatNos, int playerCount) {
        if (botSeatNos == null || botSeatNos.isEmpty()) {
            return new ArrayList<>();
        }
        return botSeatNos.stream()
                .filter(Objects::nonNull)
                .filter(seatNo -> seatNo >= 1 && seatNo <= playerCount)
                .distinct()
                .sorted()
                .collect(Collectors.toCollection(ArrayList::new));
    }

    private boolean protectedByBishop(State state, int targetSeatNo) {
        Integer bishopSeatNo = state.selectedCharacterSeatNos.get("BISHOP");
        return bishopSeatNo != null
                && bishopSeatNo == targetSeatNo
                && !"BISHOP".equals(state.murderedCharacterCode);
    }

    private void endTurn(State state, int seatNo) {
        verifyActiveTurn(state, seatNo);
        if (!state.actionTaken) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        addEvent(state, "END_TURN", seatNo, state.activeCharacterCode, null, 0);
        beginNextCharacterTurn(state);
    }

    private void finishGame(State state) {
        state.phase = "FINISHED";
        state.activeSeatNo = 0;
        state.activeCharacterCode = null;
        int winnerSeatNo = 0;
        int bestScore = Integer.MIN_VALUE;
        int bestDistrictScore = Integer.MIN_VALUE;
        int bestGold = Integer.MIN_VALUE;
        for (PlayerState player : state.players) {
            Score score = score(player, state.firstCompletedSeatNo);
            player.score = score.total;
            player.districtScore = score.district;
            player.bonusScore = score.bonus;
            if (score.total > bestScore
                    || (score.total == bestScore && score.district > bestDistrictScore)
                    || (score.total == bestScore && score.district == bestDistrictScore && player.gold > bestGold)) {
                winnerSeatNo = player.seatNo;
                bestScore = score.total;
                bestDistrictScore = score.district;
                bestGold = player.gold;
            }
        }
        state.winnerSeatNo = winnerSeatNo;
        addEvent(state, "GAME_FINISHED", winnerSeatNo, null, null, bestScore);
    }

    private Score score(PlayerState player, int firstCompletedSeatNo) {
        int districtScore = player.city.stream().mapToInt(this::scoreValue).sum();
        int bonus = 0;
        if (hasFiveColors(player)) {
            bonus += 3;
        }
        if (player.city.size() >= COMPLETED_CITY_SIZE) {
            bonus += player.seatNo == firstCompletedSeatNo ? 4 : 2;
        }
        Score score = new Score();
        score.total = districtScore + bonus;
        score.district = districtScore;
        score.bonus = bonus;
        return score;
    }

    private boolean hasFiveColors(PlayerState player) {
        Set<String> colors = player.city.stream().map(card -> card.color).collect(Collectors.toCollection(HashSet::new));
        if (colors.containsAll(List.of("YELLOW", "BLUE", "GREEN", "RED", "PURPLE"))) {
            return true;
        }
        if (hasDistrict(player, "HAUNTED_CITY")) {
            long missingColorCount = List.of("YELLOW", "BLUE", "GREEN", "RED", "PURPLE").stream()
                    .filter(color -> !colors.contains(color))
                    .count();
            return missingColorCount <= 1;
        }
        return false;
    }

    private int scoreValue(DistrictCard card) {
        if ("DRAGON_GATE".equals(card.templateCode) || "UNIVERSITY".equals(card.templateCode)) {
            return 8;
        }
        return card.cost;
    }

    private List<DistrictCard> drawFromDeck(State state, int count) {
        List<DistrictCard> cards = new ArrayList<>();
        for (int index = 0; index < count; index++) {
            if (state.districtDeck.isEmpty()) {
                state.districtDeck.addAll(state.districtDiscard);
                state.districtDiscard.clear();
                Collections.shuffle(state.districtDeck);
            }
            if (state.districtDeck.isEmpty()) {
                break;
            }
            cards.add(state.districtDeck.remove(0));
        }
        return cards;
    }

    private void drawDistricts(State state, PlayerState player, int count) {
        player.hand.addAll(drawFromDeck(state, count));
        sortHand(player);
    }

    private DistrictCard removeDistrictFromHand(PlayerState player, String cardId) {
        if (cardId == null || cardId.isBlank()) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        for (int index = 0; index < player.hand.size(); index++) {
            if (cardId.equals(player.hand.get(index).id)) {
                return player.hand.remove(index);
            }
        }
        throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
    }

    private List<DistrictCard> removeDistrictsFromHand(PlayerState player, List<String> cardIds) {
        if (cardIds == null || cardIds.isEmpty()) {
            return List.of();
        }
        Set<String> unique = new HashSet<>(cardIds);
        if (unique.size() != cardIds.size()) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        List<DistrictCard> removed = new ArrayList<>();
        for (String cardId : cardIds) {
            removed.add(removeDistrictFromHand(player, cardId));
        }
        return removed;
    }

    private boolean hasDistrict(PlayerState player, String templateCode) {
        return player.city.stream().anyMatch(card -> templateCode.equals(card.templateCode));
    }

    private void sortHand(PlayerState player) {
        player.hand.sort(Comparator.comparing((DistrictCard card) -> card.color).thenComparingInt(card -> card.cost).thenComparing(card -> card.name));
    }

    private void verifySelectionStep(State state, int seatNo, String stepType) {
        if (state.chooserSeatNo != seatNo || !stepType.equals(state.selectionStep)) {
            throw new BusinessLogicException(ExceptionCode.ACCESS_DENIED);
        }
    }

    private void verifyActiveTurn(State state, int seatNo) {
        verifyPhase(state, "TURN_ACTION");
        if (state.activeSeatNo != seatNo) {
            throw new BusinessLogicException(ExceptionCode.ACCESS_DENIED);
        }
    }

    private void verifyActiveCharacter(State state, int seatNo, String characterCode) {
        verifyActiveTurn(state, seatNo);
        if (!characterCode.equals(state.activeCharacterCode)) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
    }

    private void verifyAbilityUnused(State state) {
        if (state.characterAbilityUsed) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
    }

    private void verifyNoMainAction(State state) {
        if (state.actionTaken) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
    }

    private void verifyNotAfterWarlordDestruction(State state) {
        if ("WARLORD".equals(state.activeCharacterCode) && state.warlordDestroyed) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
    }

    private void verifyPhase(State state, String phase) {
        if (!phase.equals(state.phase)) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
    }

    private PlayerState player(State state, int seatNo) {
        return state.players.stream()
                .filter(player -> player.seatNo == seatNo)
                .findFirst()
                .orElseThrow(() -> new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE));
    }

    private static CharacterCard character(String code, int rank, String name, String incomeColor) {
        CharacterCard card = new CharacterCard();
        card.code = code;
        card.rank = rank;
        card.name = name;
        card.incomeColor = incomeColor;
        return card;
    }

    private CharacterCard characterByCode(String code) {
        return CHARACTER_CARDS.stream()
                .filter(card -> card.code.equals(code))
                .findFirst()
                .orElseThrow(() -> new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE));
    }

    private CharacterCard characterByRank(int rank) {
        return CHARACTER_CARDS.stream()
                .filter(card -> card.rank == rank)
                .findFirst()
                .orElseThrow(() -> new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE));
    }

    private Set<String> characterCodes() {
        return CHARACTER_CARDS.stream().map(card -> card.code).collect(Collectors.toSet());
    }

    private List<DistrictCard> newDistrictDeck() {
        List<DistrictCard> cards = new ArrayList<>();
        addDistricts(cards, "TEMPLE", "Temple", "BLUE", 1, 3);
        addDistricts(cards, "CHURCH", "Church", "BLUE", 2, 3);
        addDistricts(cards, "MONASTERY", "Monastery", "BLUE", 3, 3);
        addDistricts(cards, "CATHEDRAL", "Cathedral", "BLUE", 5, 2);
        addDistricts(cards, "WATCHTOWER", "Watchtower", "RED", 1, 3);
        addDistricts(cards, "PRISON", "Prison", "RED", 2, 3);
        addDistricts(cards, "BATTLEFIELD", "Battlefield", "RED", 3, 3);
        addDistricts(cards, "FORTRESS", "Fortress", "RED", 5, 2);
        addDistricts(cards, "TAVERN", "Tavern", "GREEN", 1, 5);
        addDistricts(cards, "MARKET", "Market", "GREEN", 2, 4);
        addDistricts(cards, "TRADING_POST", "Trading Post", "GREEN", 2, 3);
        addDistricts(cards, "DOCKS", "Docks", "GREEN", 3, 3);
        addDistricts(cards, "HARBOR", "Harbor", "GREEN", 4, 3);
        addDistricts(cards, "TOWN_HALL", "Town Hall", "GREEN", 5, 2);
        addDistricts(cards, "MANOR", "Manor", "YELLOW", 3, 5);
        addDistricts(cards, "CASTLE", "Castle", "YELLOW", 4, 4);
        addDistricts(cards, "PALACE", "Palace", "YELLOW", 5, 3);
        addDistricts(cards, "HAUNTED_CITY", "Haunted City", "PURPLE", 2, 1);
        addDistricts(cards, "KEEP", "Keep", "PURPLE", 3, 1);
        addDistricts(cards, "LABORATORY", "Laboratory", "PURPLE", 5, 1);
        addDistricts(cards, "SMITHY", "Smithy", "PURPLE", 5, 1);
        addDistricts(cards, "OBSERVATORY", "Observatory", "PURPLE", 5, 1);
        addDistricts(cards, "LIBRARY", "Library", "PURPLE", 6, 1);
        addDistricts(cards, "GRAVEYARD", "Graveyard", "PURPLE", 5, 1);
        addDistricts(cards, "DRAGON_GATE", "Dragon Gate", "PURPLE", 6, 1);
        addDistricts(cards, "UNIVERSITY", "University", "PURPLE", 6, 1);
        addDistricts(cards, "MAGIC_SCHOOL", "Magic School", "PURPLE", 6, 1);
        addDistricts(cards, "GREAT_WALL", "Great Wall", "PURPLE", 6, 1);
        addDistricts(cards, "QUARRY", "Quarry", "PURPLE", 5, 1);
        return cards;
    }

    private void addDistricts(List<DistrictCard> cards, String templateCode, String name, String color, int cost, int copies) {
        for (int copy = 1; copy <= copies; copy++) {
            DistrictCard card = new DistrictCard();
            card.id = templateCode + "-" + copy;
            card.templateCode = templateCode;
            card.name = name;
            card.color = color;
            card.cost = cost;
            cards.add(card);
        }
    }

    private void validatePlayerCount(TabletopGameVariant variant, int playerCount) {
        if (variant == null
                || variant.getGameCode() != TabletopGameCode.CITADELS
                || playerCount < variant.getMinPlayers()
                || playerCount > variant.getMaxPlayers()) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
    }

    private String normalize(String value) {
        return value == null ? "" : value.trim().toUpperCase();
    }

    private List<String> normalizedCardIds(List<String> cardIds) {
        if (cardIds == null) {
            return List.of();
        }
        return cardIds.stream()
                .filter(Objects::nonNull)
                .map(String::trim)
                .filter(id -> !id.isBlank())
                .collect(Collectors.toList());
    }

    private String oneCardId(List<String> cardIds) {
        List<String> normalized = normalizedCardIds(cardIds);
        return normalized.size() == 1 ? normalized.get(0) : "";
    }

    private List<CharacterCard> copyCharacters(List<CharacterCard> cards) {
        return cards.stream().map(this::copyCharacter).collect(Collectors.toList());
    }

    private CharacterCard copyCharacter(CharacterCard source) {
        if (source == null) return null;
        return character(source.code, source.rank, source.name, source.incomeColor);
    }

    private List<DistrictCard> copyDistricts(List<DistrictCard> cards) {
        return cards.stream().map(this::copyDistrict).collect(Collectors.toList());
    }

    private DistrictCard copyDistrict(DistrictCard source) {
        DistrictCard target = new DistrictCard();
        target.id = source.id;
        target.templateCode = source.templateCode;
        target.name = source.name;
        target.color = source.color;
        target.cost = source.cost;
        return target;
    }

    private Event copyEvent(Event source) {
        Event target = new Event();
        target.eventNo = source.eventNo;
        target.eventType = source.eventType;
        target.seatNo = source.seatNo;
        target.characterCode = source.characterCode;
        target.cardIds = source.cardIds == null ? List.of() : new ArrayList<>(source.cardIds);
        target.amount = source.amount;
        return target;
    }

    private void addEvent(State state, String eventType, int seatNo, String characterCode, List<String> cardIds, int amount) {
        Event event = new Event();
        event.eventNo = state.events.size() + 1;
        event.eventType = eventType;
        event.seatNo = seatNo;
        event.characterCode = characterCode;
        event.cardIds = cardIds == null ? List.of() : new ArrayList<>(cardIds);
        event.amount = amount;
        state.events.add(event);
    }

    public static class State {
        public String game;
        public String variantCode;
        public String variantName;
        public int playerCount;
        public List<Integer> botSeatNos = new ArrayList<>();
        public List<TabletopBotProfile.Snapshot> botProfiles = new ArrayList<>();
        public int roundNo;
        public String phase;
        public int crownSeatNo;
        public List<CharacterCard> availableCharacters = new ArrayList<>();
        public List<CharacterCard> faceUpRemovedCharacters = new ArrayList<>();
        public CharacterCard faceDownRemovedCharacter;
        public List<CharacterCard> faceDownDiscardedCharacters = new ArrayList<>();
        public List<SelectionStep> selectionQueue = new ArrayList<>();
        public int selectionQueueIndex;
        public int chooserSeatNo;
        public String selectionStep;
        public Map<String, Integer> selectedCharacterSeatNos = new LinkedHashMap<>();
        public List<String> revealedCharacterCodes = new ArrayList<>();
        public int turnCharacterRank;
        public int activeSeatNo;
        public String activeCharacterCode;
        public String murderedCharacterCode;
        public int murderedKingSeatNo;
        public String thiefTargetCharacterCode;
        public int thiefSeatNo;
        public boolean actionTaken;
        public boolean incomeTaken;
        public boolean characterAbilityUsed;
        public boolean warlordDestroyed;
        public boolean laboratoryUsed;
        public boolean smithyUsed;
        public int builtThisTurn;
        public boolean merchantBonusTaken;
        public boolean architectBonusTaken;
        public int pendingChoiceSeatNo;
        public int pendingKeepCount;
        public List<DistrictCard> pendingDistrictChoices = new ArrayList<>();
        public int pendingGraveyardSeatNo;
        public DistrictCard pendingGraveyardCard;
        public boolean finalRound;
        public int firstCompletedSeatNo;
        public int winnerSeatNo;
        public int districtDeckRemaining;
        public List<DistrictCard> districtDeck = new ArrayList<>();
        public List<DistrictCard> districtDiscard = new ArrayList<>();
        public List<PlayerState> players = new ArrayList<>();
        public List<Event> events = new ArrayList<>();
    }

    public static class SelectionStep {
        public int seatNo;
        public String stepType;
    }

    public static class CharacterCard {
        public String code;
        public int rank;
        public String name;
        public String incomeColor;
    }

    public static class DistrictCard {
        public String id;
        public String templateCode;
        public String name;
        public String color;
        public int cost;
    }

    public static class PlayerState {
        public int seatNo;
        public int gold;
        public int handCount;
        public int score;
        public int districtScore;
        public int bonusScore;
        public List<String> characterCodes = new ArrayList<>();
        public List<DistrictCard> hand = new ArrayList<>();
        public List<DistrictCard> city = new ArrayList<>();
    }

    public static class Event {
        public int eventNo;
        public String eventType;
        public int seatNo;
        public String characterCode;
        public List<String> cardIds = new ArrayList<>();
        public int amount;
    }

    private static class Score {
        private int total;
        private int district;
        private int bonus;
    }

    private static class DestroyChoice {
        private int targetSeatNo;
        private String cardId;
        private double score;
    }
}

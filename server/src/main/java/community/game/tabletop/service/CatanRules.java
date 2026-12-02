package community.game.tabletop.service;

import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;
import community.game.tabletop.dto.TabletopGameRoomDto;
import community.game.tabletop.entity.TabletopGameVariant;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.IntSupplier;
import java.util.stream.Collectors;

@Component
public class CatanRules {
    private static final int BASE_RADIUS = 2;
    private static final int LARGE_RADIUS = 3;
    private static final int SEAFARERS_RADIUS = 4;
    private static final int WINNING_POINTS = 10;
    private static final int SEAFARERS_WINNING_POINTS = 14;
    private static final int SEAFARERS_FOG_ISLANDS_WINNING_POINTS = 12;
    private static final int SEAFARERS_FORGOTTEN_TRIBE_WINNING_POINTS = 13;
    private static final int SEAFARERS_CLOTH_WINNING_POINTS = 14;
    private static final int FOREIGN_ISLAND_BONUS_POINTS = 2;
    private static final int CARAVANS_WINNING_POINTS = 12;
    private static final int CARAVANS_CAMEL_SUPPLY = 22;
    private static final int BARBARIAN_ATTACK_WINNING_POINTS = 12;
    private static final int BARBARIAN_ATTACK_SUPPLY = 36;
    private static final int BARBARIAN_ATTACK_KNIGHT_SUPPLY = 6;
    private static final List<String> BASE_TERRAINS = List.of(
            "FOREST", "FOREST", "FOREST", "FOREST",
            "PASTURE", "PASTURE", "PASTURE", "PASTURE",
            "FIELD", "FIELD", "FIELD", "FIELD",
            "HILL", "HILL", "HILL",
            "MOUNTAIN", "MOUNTAIN", "MOUNTAIN",
            "DESERT"
    );
    private static final List<Integer> BASE_NUMBERS = List.of(5, 2, 6, 3, 8, 10, 9, 12, 11, 4, 8, 10, 9, 4, 5, 6, 3, 11);
    private static final List<String> FIVE_SIX_EXTENSION_TERRAINS = List.of(
            "FOREST", "FOREST",
            "PASTURE", "PASTURE",
            "FIELD", "FIELD",
            "HILL", "HILL",
            "MOUNTAIN", "MOUNTAIN",
            "DESERT"
    );
    private static final List<Integer> FIVE_SIX_EXTENSION_NUMBERS = List.of(2, 3, 4, 5, 6, 8, 9, 10, 11, 12);
    private static final Set<String> FIVE_SIX_EXTENSION_COORDS = Set.of(
            "-3:1", "-3:2",
            "-2:-1", "-2:3",
            "-1:-2", "-1:3",
            "0:-3",
            "1:-3", "1:2",
            "2:-3", "2:1"
    );
    private static final Map<String, String> RESOURCE_BY_TERRAIN = Map.of(
            "FOREST", "LUMBER",
            "PASTURE", "WOOL",
            "FIELD", "GRAIN",
            "HILL", "BRICK",
            "MOUNTAIN", "ORE"
    );
    public static final int RESOURCE_CARD_SUPPLY = 19;
    private static final Map<String, String> COMMODITY_BY_TERRAIN = Map.of(
            "FOREST", "PAPER",
            "PASTURE", "CLOTH",
            "MOUNTAIN", "COIN"
    );
    private static final Map<String, Integer> ROAD_COST = Map.of("BRICK", 1, "LUMBER", 1);
    private static final Map<String, Integer> BRIDGE_COST = Map.of("BRICK", 2, "LUMBER", 1);
    private static final Map<String, Integer> SHIP_COST = Map.of("LUMBER", 1, "WOOL", 1);
    private static final Map<String, Integer> SETTLEMENT_COST = Map.of("BRICK", 1, "LUMBER", 1, "WOOL", 1, "GRAIN", 1);
    private static final Map<String, Integer> CITY_COST = Map.of("GRAIN", 2, "ORE", 3);
    private static final Map<String, Integer> HARBOR_SETTLEMENT_COST = Map.of("GRAIN", 2, "ORE", 2);
    private static final Map<String, Integer> CREW_COST = Map.of("ORE", 1, "WOOL", 1);
    private static final Map<String, Integer> DEVELOPMENT_CARD_COST = Map.of("GRAIN", 1, "WOOL", 1, "ORE", 1);
    private static final Map<String, Integer> KNIGHT_COST = Map.of("ORE", 1, "WOOL", 1);
    private static final Map<String, Integer> KNIGHT_ACTIVATION_COST = Map.of("GRAIN", 1);
    private static final Set<String> EXPLORERS_PIRATES_CARGO_TYPES = Set.of("SETTLER", "FISH", "SPICE", "CREW");
    private static final Set<String> EXPLORERS_PIRATES_LARGE_CARGO_TYPES = Set.of("SETTLER", "FISH");
    private static final Set<String> EXPLORERS_PIRATES_SMALL_CARGO_TYPES = Set.of("SPICE", "CREW");
    private static final int EXPLORERS_PIRATES_FISH_SUPPLY = 6;
    private static final int EXPLORERS_PIRATES_MISSION_TRACK_MAX = 3;
    private static final int EXPLORERS_PIRATES_CREW_SUPPLY = 9;
    private static final int EXPLORERS_PIRATES_PIRATE_LAIR_CREWS = 3;
    private static final int EXPLORERS_PIRATES_BASE_SHIP_MOVES = 4;
    private static final int FISHERMEN_TOKEN_LIMIT = 7;
    private static final int FISHERMEN_MOVE_ROBBER_COST = 2;
    private static final int FISHERMEN_STEAL_RESOURCE_COST = 3;
    private static final int FISHERMEN_TAKE_RESOURCE_COST = 4;
    private static final int FISHERMEN_BUILD_ROAD_COST = 5;
    private static final int FISHERMEN_DRAW_DEVELOPMENT_COST = 7;
    private static final List<Integer> FISHERMEN_NUMBERS = List.of(4, 5, 6, 8, 9, 10);
    private static final List<Integer> FISHERMEN_TOKEN_BAG = List.of(
            1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1,
            2, 2, 2, 2, 2, 2, 2, 2, 2, 2,
            3, 3, 3, 3, 3, 3, 3, 3,
            0
    );
    private static final List<String> EXPLORERS_PIRATES_SPICE_ADVANTAGES = List.of(
            "SWIFT_VOYAGE", "SWIFT_VOYAGE",
            "PIRATE_BONUS", "PIRATE_BONUS",
            "FAST_GOLD", "FAST_GOLD"
    );
    private static final Map<String, String> RESOURCE_LABELS = Map.of(
            "BRICK", "벽돌",
            "LUMBER", "목재",
            "WOOL", "양털",
            "GRAIN", "곡물",
            "ORE", "광석"
    );
    private static final Map<String, String> COMMODITY_LABELS = Map.of(
            "PAPER", "종이",
            "CLOTH", "직물",
            "COIN", "동전"
    );
    private static final Map<String, String> CITY_IMPROVEMENT_LABELS = Map.of(
            "SCIENCE", "과학",
            "TRADE", "상업",
            "POLITICS", "정치"
    );
    private static final Map<String, String> CITY_IMPROVEMENT_COMMODITY = Map.of(
            "SCIENCE", "PAPER",
            "TRADE", "CLOTH",
            "POLITICS", "COIN"
    );
    private static final Map<String, String> DEVELOPMENT_CARD_LABELS = Map.of(
            "KNIGHT", "기사",
            "VICTORY_POINT", "승점",
            "ROAD_BUILDING", "도로 건설",
            "YEAR_OF_PLENTY", "풍년",
            "MONOPOLY", "독점"
    );
    private static final Map<String, String> PROGRESS_CARD_LABELS = progressCardLabels();
    private static final Map<String, Integer> CITY_WALL_COST = Map.of("BRICK", 2);
    private static final List<String> BASE_PORT_TYPES = List.of(
            "ANY", "BRICK", "ANY", "LUMBER", "ANY", "WOOL", "ANY", "GRAIN", "ORE"
    );
    private static final List<String> FORGOTTEN_TRIBE_GIFTS = List.of(
            "VICTORY_POINT", "DEVELOPMENT_CARD", "HARBOR",
            "VICTORY_POINT", "DEVELOPMENT_CARD", "HARBOR",
            "VICTORY_POINT", "HARBOR",
            "VICTORY_POINT", "DEVELOPMENT_CARD", "HARBOR",
            "VICTORY_POINT", "HARBOR",
            "VICTORY_POINT", "DEVELOPMENT_CARD", "HARBOR"
    );
    private static final List<String> FORGOTTEN_TRIBE_PORT_GIFTS = List.of("ANY", "BRICK", "LUMBER", "WOOL", "GRAIN", "ORE");
    private static final int CLOTH_VILLAGE_STARTING_SUPPLY = 5;
    private static final int CLOTH_GENERAL_SUPPLY = 10;
    private static final int CLOTH_DEPLETION_ENDING_THRESHOLD = 3;

    private final IntSupplier dieSupplier;

    private static Map<String, String> progressCardLabels() {
        Map<String, String> labels = new LinkedHashMap<>();
        labels.put("ALCHEMIST", "연금술사");
        labels.put("CRANE", "기중기");
        labels.put("ENGINEER", "기술자");
        labels.put("INVENTOR", "발명가");
        labels.put("IRRIGATION", "관개");
        labels.put("MEDICINE", "의학");
        labels.put("MINING", "채광");
        labels.put("PRINTER", "인쇄술");
        labels.put("ROAD_BUILDING", "도로 건설");
        labels.put("SMITH", "대장장이");
        labels.put("COMMERCIAL_HARBOR", "상업 항구");
        labels.put("MASTER_MERCHANT", "대상인");
        labels.put("MERCHANT", "상인");
        labels.put("MERCHANT_FLEET", "상선단");
        labels.put("RESOURCE_MONOPOLY", "자원 독점");
        labels.put("TRADE_MONOPOLY", "상품 독점");
        labels.put("BISHOP", "주교");
        labels.put("CONSTITUTION", "헌법");
        labels.put("DESERTER", "탈영병");
        labels.put("DIPLOMAT", "외교관");
        labels.put("INTRIGUE", "음모");
        labels.put("SABOTEUR", "파괴 공작");
        labels.put("SPY", "첩자");
        labels.put("WARLORD", "장군");
        labels.put("WEDDING", "혼례");
        return labels;
    }

    public CatanRules() {
        this(() -> ThreadLocalRandom.current().nextInt(1, 7));
    }

    CatanRules(IntSupplier dieSupplier) {
        this.dieSupplier = dieSupplier;
    }

    public State newGame(TabletopGameVariant variant, int playerCount) {
        return newGame(variant, playerCount, List.of());
    }

    public State newGame(TabletopGameVariant variant, int playerCount, List<Integer> botSeatNos) {
        if (playerCount < variant.getMinPlayers() || playerCount > variant.getMaxPlayers()) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        State state = new State();
        state.game = "CATAN";
        state.variantCode = variant.getCode();
        state.variantName = variant.getDisplayName();
        state.playerCount = playerCount;
        state.botSeatNos = sanitizedBotSeatNos(botSeatNos, playerCount);
        state.botProfiles = TabletopBotProfile.snapshotsFor("CATAN", state.botSeatNos);
        state.phase = "SETUP";
        state.setupStepIndex = 0;
        state.activeSeatNo = 1;
        state.turnNo = 0;
        state.citiesKnightsRule = citiesKnightsVariant(variant);
        state.tradersBarbariansRule = tradersBarbariansVariant(variant);
        state.fishermenRule = fishermenVariant(variant);
        state.riversRule = riversVariant(variant);
        state.caravansRule = caravansVariant(variant);
        state.barbarianAttackRule = barbarianAttackVariant(variant);
        state.explorersPiratesRule = explorersPiratesVariant(variant);
        state.seafarersRule = seafarersVariant(variant);
        state.seafarersScenarioCode = seafarersScenarioCode(variant);
        state.friendlyRobberRule = friendlyRobberVariant(variant);
        state.winningPoints = state.explorersPiratesRule
                ? 17
                : state.citiesKnightsRule
                ? 13
                : state.barbarianAttackRule
                ? BARBARIAN_ATTACK_WINNING_POINTS
                : state.caravansRule
                ? CARAVANS_WINNING_POINTS
                : state.tradersBarbariansRule
                ? 11
                : state.seafarersRule
                ? fourIslandsScenario(state)
                ? 13
                : fogIslandsScenario(state)
                ? SEAFARERS_FOG_ISLANDS_WINNING_POINTS
                : forgottenTribeScenario(state)
                ? SEAFARERS_FORGOTTEN_TRIBE_WINNING_POINTS
                : clothForCatanScenario(state)
                ? SEAFARERS_CLOTH_WINNING_POINTS
                : SEAFARERS_WINNING_POINTS
                : WINNING_POINTS;
        state.pairedTurnRule = playerCount > 4;
        state.catanianOneSeatNo = state.pairedTurnRule ? 1 : 0;
        state.catanianTwoSeatNo = state.pairedTurnRule ? thirdPlayerToLeft(1, playerCount) : 0;
        state.resourceLabels = RESOURCE_LABELS;
        state.commodityLabels = COMMODITY_LABELS;
        state.cityImprovementLabels = CITY_IMPROVEMENT_LABELS;
        state.developmentCardLabels = DEVELOPMENT_CARD_LABELS;
        state.progressCardLabels = PROGRESS_CARD_LABELS;
        state.developmentDeck = state.citiesKnightsRule || state.explorersPiratesRule ? new ArrayList<>() : developmentDeck();
        state.progressDecksByType = state.citiesKnightsRule ? progressDecks() : new LinkedHashMap<>();
        state.fishermenTokenSupply = state.fishermenRule ? fishermenTokenBag() : new ArrayList<>();
        state.camelSupply = state.caravansRule ? CARAVANS_CAMEL_SUPPLY : 0;
        state.barbarianAttackSupply = state.barbarianAttackRule ? BARBARIAN_ATTACK_SUPPLY : 0;
        for (int seatNo = 1; seatNo <= playerCount; seatNo++) {
            PlayerState player = new PlayerState();
            player.seatNo = seatNo;
            player.color = colorForSeat(seatNo);
            player.resources = emptyResources();
            player.commodities = emptyCommodities();
            player.cityImprovements = emptyCityImprovements();
            player.remainingShips = state.explorersPiratesRule ? 3 : state.seafarersRule ? 15 : 0;
            player.remainingHarborSettlements = state.explorersPiratesRule ? 4 : 0;
            player.remainingKnights = state.citiesKnightsRule ? 6 : 0;
            player.remainingBridges = state.riversRule ? 3 : 0;
            player.remainingBarbarianKnights = state.barbarianAttackRule ? BARBARIAN_ATTACK_KNIGHT_SUPPLY : 0;
            player.gold = state.explorersPiratesRule ? 2 : 0;
            player.remainingSettlers = state.explorersPiratesRule ? 2 : 0;
            player.remainingCrews = state.explorersPiratesRule ? EXPLORERS_PIRATES_CREW_SUPPLY : 0;
            state.players.add(player);
        }
        int radius = state.seafarersRule
                ? SEAFARERS_RADIUS
                : largeVariant(variant)
                ? LARGE_RADIUS
                : BASE_RADIUS;
        generateBoard(state, radius);
        state.setupOrder = clothForCatanScenario(state) ? clothSetupOrder(playerCount) : setupOrder(playerCount);
        state.activeSeatNo = state.setupOrder.get(0);
        refreshVictoryPoints(state);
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
        boolean applied = false;
        try {
            switch (actionType) {
                case "SETUP_BUILD":
                    setupBuild(state, seatNo, request);
                    applied = true;
                    return state;
                case "ROLL_DICE":
                    rollDice(state, seatNo);
                    applied = true;
                    return state;
                case "DISCARD_RESOURCES":
                    discardResources(state, seatNo, request);
                    applied = true;
                    return state;
                case "DISCARD_PROGRESS_CARD":
                    discardProgressCard(state, seatNo, request);
                    applied = true;
                    return state;
                case "CHOOSE_GOLD_RESOURCE":
                    chooseGoldResources(state, seatNo, request);
                    applied = true;
                    return state;
                case "CHOOSE_AQUEDUCT_RESOURCE":
                    chooseAqueductResource(state, seatNo, request);
                    applied = true;
                    return state;
                case "MOVE_ROBBER":
                    moveRobber(state, seatNo, request);
                    applied = true;
                    return state;
                case "MOVE_PIRATE":
                    movePirate(state, seatNo, request);
                    applied = true;
                    return state;
                case "BUY_DEVELOPMENT_CARD":
                    buyDevelopmentCard(state, seatNo);
                    applied = true;
                    return state;
                case "PLAY_DEVELOPMENT_CARD":
                    playDevelopmentCard(state, seatNo, request);
                    applied = true;
                    return state;
                case "BUILD_ROAD":
                    buildRoad(state, seatNo, request == null ? null : request.getEdgeId());
                    applied = true;
                    return state;
                case "BUILD_BRIDGE":
                    buildBridge(state, seatNo, request == null ? null : request.getEdgeId());
                    applied = true;
                    return state;
                case "BUILD_SHIP":
                    buildShip(state, seatNo, request == null ? null : request.getEdgeId());
                    applied = true;
                    return state;
                case "MOVE_SHIP":
                    moveShip(state, seatNo, request == null ? null : request.getEdgeIds());
                    applied = true;
                    return state;
                case "BUILD_SETTLER":
                    buildSettler(state, seatNo, request);
                    applied = true;
                    return state;
                case "LOAD_SETTLER":
                    loadSettler(state, seatNo, request);
                    applied = true;
                    return state;
                case "BUILD_CREW":
                    buildCrew(state, seatNo, request);
                    applied = true;
                    return state;
                case "UNLOAD_CREW_TO_PIRATE_LAIR":
                    unloadCrewToPirateLair(state, seatNo, request);
                    applied = true;
                    return state;
                case "ROLL_FISH_HAUL":
                    rollFishHaul(state, seatNo);
                    applied = true;
                    return state;
                case "CATCH_FISH":
                    catchFish(state, seatNo, request);
                    applied = true;
                    return state;
                case "COLLECT_SPICE":
                    collectSpice(state, seatNo, request);
                    applied = true;
                    return state;
                case "SELL_RESOURCE_FOR_GOLD":
                    sellResourceForGold(state, seatNo, request);
                    applied = true;
                    return state;
                case "CHASE_AWAY_PIRATE":
                    chaseAwayPirate(state, seatNo, request);
                    applied = true;
                    return state;
                case "TRANSFER_CARGO":
                    transferCargo(state, seatNo, request);
                    applied = true;
                    return state;
                case "DELIVER_CARGO":
                    deliverCargo(state, seatNo, request);
                    applied = true;
                    return state;
                case "FOUND_SETTLEMENT_FROM_SHIP":
                    foundSettlementFromShip(state, seatNo, request);
                    applied = true;
                    return state;
                case "SPEND_FISH_MOVE_ROBBER":
                    spendFishMoveRobber(state, seatNo);
                    applied = true;
                    return state;
                case "SPEND_FISH_STEAL_RESOURCE":
                    spendFishStealResource(state, seatNo, request == null ? null : request.getTargetSeatNo());
                    applied = true;
                    return state;
                case "SPEND_FISH_TAKE_RESOURCE":
                    spendFishTakeResource(state, seatNo, request == null ? null : request.getResourceType());
                    applied = true;
                    return state;
                case "SPEND_FISH_BUILD_ROAD":
                    spendFishBuildRoad(state, seatNo, request == null ? null : request.getEdgeId());
                    applied = true;
                    return state;
                case "SPEND_FISH_DRAW_DEVELOPMENT":
                    spendFishDrawDevelopment(state, seatNo);
                    applied = true;
                    return state;
                case "GIVE_OLD_BOOT":
                    giveOldBoot(state, seatNo, request == null ? null : request.getTargetSeatNo());
                    applied = true;
                    return state;
                case "SPEND_GOLD_FOR_RESOURCE":
                    spendRiverGoldForResource(state, seatNo, request == null ? null : request.getResourceType());
                    applied = true;
                    return state;
                case "BID_CAMEL":
                    bidCamel(state, seatNo, request);
                    applied = true;
                    return state;
                case "PLACE_CAMEL":
                    placeCamel(state, seatNo, request == null ? null : request.getEdgeId());
                    applied = true;
                    return state;
                case "RECRUIT_BARBARIAN_KNIGHT":
                    recruitBarbarianKnight(state, seatNo, request);
                    applied = true;
                    return state;
                case "EXPEL_BARBARIANS":
                    expelBarbarians(state, seatNo, request == null ? null : request.getHexId());
                    applied = true;
                    return state;
                case "BUILD_KNIGHT":
                    buildKnight(state, seatNo, request == null ? null : request.getVertexId());
                    applied = true;
                    return state;
                case "ACTIVATE_KNIGHT":
                    activateKnight(state, seatNo, request == null ? null : request.getVertexId());
                    applied = true;
                    return state;
                case "PROMOTE_KNIGHT":
                    promoteKnight(state, seatNo, request == null ? null : request.getVertexId());
                    applied = true;
                    return state;
                case "MOVE_KNIGHT":
                    moveKnight(state, seatNo, request);
                    applied = true;
                    return state;
                case "CHASE_ROBBER_WITH_KNIGHT":
                    chaseRobberWithKnight(state, seatNo, request);
                    applied = true;
                    return state;
                case "BUILD_CITY_IMPROVEMENT":
                    buildCityImprovement(state, seatNo, request);
                    applied = true;
                    return state;
                case "BUILD_CITY_WALL":
                    buildCityWall(state, seatNo, request == null ? null : request.getVertexId());
                    applied = true;
                    return state;
                case "PLAY_PROGRESS_CARD":
                    playProgressCard(state, seatNo, request);
                    applied = true;
                    return state;
                case "REMOVE_DESERTER_KNIGHT":
                    removeDeserterKnight(state, seatNo, request == null ? null : request.getVertexId());
                    applied = true;
                    return state;
                case "PLACE_DESERTER_KNIGHT":
                    placeDeserterKnight(state, seatNo, request == null ? null : request.getVertexId());
                    applied = true;
                    return state;
                case "MOVE_INTRIGUE_KNIGHT":
                    moveIntrigueKnight(state, seatNo, request == null ? null : request.getVertexId());
                    applied = true;
                    return state;
                case "MOVE_DISPLACED_KNIGHT":
                    moveDisplacedKnight(state, seatNo, request == null ? null : request.getVertexId());
                    applied = true;
                    return state;
                case "RESPOND_COMMERCIAL_HARBOR":
                    respondCommercialHarbor(state, seatNo, request == null ? null : request.getResourceType());
                    applied = true;
                    return state;
                case "CHOOSE_MASTER_MERCHANT_CARDS":
                    chooseMasterMerchantCards(state, seatNo, request);
                    applied = true;
                    return state;
                case "CHOOSE_SPY_PROGRESS_CARD":
                    chooseSpyProgressCard(state, seatNo, request);
                    applied = true;
                    return state;
                case "CHOOSE_DEFENDER_PROGRESS_CARD":
                    chooseDefenderProgressCard(state, seatNo, request == null ? null : request.getImprovementType());
                    applied = true;
                    return state;
                case "RESPOND_WEDDING_CARDS":
                    respondWeddingCards(state, seatNo, request);
                    applied = true;
                    return state;
                case "BUILD_SETTLEMENT":
                    buildSettlement(state, seatNo, request == null ? null : request.getVertexId());
                    applied = true;
                    return state;
                case "BUILD_HARBOR_SETTLEMENT":
                    buildHarborSettlement(state, seatNo, request == null ? null : request.getVertexId());
                    applied = true;
                    return state;
                case "BUILD_CITY":
                    buildCity(state, seatNo, request == null ? null : request.getVertexId());
                    applied = true;
                    return state;
                case "MARITIME_TRADE":
                    maritimeTrade(state, seatNo, request);
                    applied = true;
                    return state;
                case "PROPOSE_TRADE":
                    proposeDomesticTrade(state, seatNo, request);
                    applied = true;
                    return state;
                case "ACCEPT_TRADE":
                    acceptDomesticTrade(state, seatNo);
                    applied = true;
                    return state;
                case "REJECT_TRADE":
                    rejectDomesticTrade(state, seatNo);
                    applied = true;
                    return state;
                case "CANCEL_TRADE":
                    cancelDomesticTrade(state, seatNo);
                    applied = true;
                    return state;
                case "END_TURN":
                    endTurn(state, seatNo);
                    applied = true;
                    return state;
                default:
                    throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
            }
        } finally {
            if (applied) {
                playBots(state);
            }
        }
    }

    private void playBots(State state) {
        int guard = 0;
        while (guard++ < 500 && state != null && !"FINISHED".equals(state.phase)) {
            if ("ACTION".equals(state.phase)
                    && state.pendingDomesticTrade != null
                    && isBot(state, state.pendingDomesticTrade.targetSeatNo)) {
                DomesticTrade trade = state.pendingDomesticTrade;
                if (shouldBotAcceptDomesticTrade(state, trade)) {
                    try {
                        acceptDomesticTrade(state, trade.targetSeatNo);
                    } catch (BusinessLogicException ignored) {
                        if (state.pendingDomesticTrade != null) {
                            rejectDomesticTrade(state, trade.targetSeatNo);
                        }
                    }
                } else {
                    rejectDomesticTrade(state, trade.targetSeatNo);
                }
                continue;
            }
            if ("SETUP".equals(state.phase)) {
                if (!isBot(state, state.activeSeatNo)) {
                    return;
                }
                if (!playBotSetup(state, state.activeSeatNo)) {
                    return;
                }
                continue;
            }
            if ("ROLL".equals(state.phase)) {
                if (!isBot(state, state.activeSeatNo)) {
                    return;
                }
                rollDice(state, state.activeSeatNo);
                continue;
            }
            if ("DISCARD".equals(state.phase)) {
                Integer seatNo = firstPendingBot(state, state.pendingDiscardSeatNos);
                if (seatNo == null) {
                    return;
                }
                discardBotResources(state, seatNo);
                continue;
            }
            if ("PROGRESS_DISCARD".equals(state.phase)) {
                Integer seatNo = firstPendingBot(state, state.pendingProgressDiscardSeatNos);
                if (seatNo == null) {
                    return;
                }
                discardBotProgressCard(state, seatNo);
                continue;
            }
            if ("DEFENDER_PROGRESS_CHOICE".equals(state.phase)) {
                Integer seatNo = firstPendingBot(state, state.pendingDefenderProgressSeatNos);
                if (seatNo == null) {
                    return;
                }
                chooseDefenderProgressCard(state, seatNo, chooseBotDefenderImprovement(state, seatNo));
                continue;
            }
            if ("GOLD_CHOICE".equals(state.phase)) {
                GoldChoice choice = state.pendingGoldChoices.stream()
                        .filter(item -> isBot(state, item.seatNo))
                        .findFirst()
                        .orElse(null);
                if (choice == null) {
                    return;
                }
                chooseGoldResources(state, choice.seatNo, botResourceChoiceRequest("CHOOSE_GOLD_RESOURCE", state, choice.seatNo, choice.amount));
                continue;
            }
            if ("AQUEDUCT_CHOICE".equals(state.phase)) {
                AqueductChoice choice = state.pendingAqueductChoices.stream()
                        .filter(item -> isBot(state, item.seatNo))
                        .findFirst()
                        .orElse(null);
                if (choice == null) {
                    return;
                }
                chooseAqueductResource(state, choice.seatNo, botSimpleRequest("CHOOSE_AQUEDUCT_RESOURCE", null, null, null, null, chooseBotResource(state, player(state, choice.seatNo))));
                continue;
            }
            if ("COMMERCIAL_HARBOR".equals(state.phase)) {
                Integer seatNo = firstPendingBot(state, state.pendingCommercialHarborSeatNos);
                if (seatNo == null) {
                    return;
                }
                String commodity = chooseBotCommercialHarborCommodity(state, seatNo);
                if (commodity == null) {
                    return;
                }
                respondCommercialHarbor(state, seatNo, commodity);
                continue;
            }
            if ("WEDDING_GIVE".equals(state.phase)) {
                Integer seatNo = firstPendingBot(state, state.pendingWeddingSeatNos);
                if (seatNo == null) {
                    return;
                }
                respondWeddingCards(state, seatNo, botWeddingGiveRequest(state, seatNo));
                continue;
            }
            if ("DISPLACED_KNIGHT_MOVE".equals(state.phase)) {
                int seatNo = state.pendingDisplacedKnightTargetSeatNo;
                if (!isBot(state, seatNo)) {
                    return;
                }
                Vertex destination = chooseBotKnightDestination(state, seatNo, state.pendingDisplacedKnightSourceVertexId, "displaced");
                if (destination == null) {
                    return;
                }
                moveDisplacedKnight(state, seatNo, destination.id);
                continue;
            }
            if ("INTRIGUE_MOVE".equals(state.phase)) {
                int seatNo = state.pendingIntrigueTargetSeatNo;
                if (!isBot(state, seatNo)) {
                    return;
                }
                Vertex destination = chooseBotKnightDestination(state, seatNo, state.pendingIntrigueSourceVertexId, "intrigue");
                if (destination == null) {
                    return;
                }
                moveIntrigueKnight(state, seatNo, destination.id);
                continue;
            }
            if ("DESERTER_REMOVE".equals(state.phase)) {
                int seatNo = state.pendingDeserterTargetSeatNo;
                if (!isBot(state, seatNo)) {
                    return;
                }
                Vertex knight = chooseBotDeserterKnightToRemove(state, seatNo);
                if (knight == null) {
                    return;
                }
                removeDeserterKnight(state, seatNo, knight.id);
                continue;
            }
            if ("DESERTER_PLACE".equals(state.phase)) {
                int seatNo = state.pendingDeserterAttackerSeatNo;
                if (!isBot(state, seatNo)) {
                    return;
                }
                Vertex destination = chooseBotDeserterPlacement(state, seatNo);
                if (destination == null) {
                    return;
                }
                placeDeserterKnight(state, seatNo, destination.id);
                continue;
            }
            if ("MASTER_MERCHANT_CHOOSE".equals(state.phase)) {
                int seatNo = state.pendingMasterMerchantAttackerSeatNo;
                if (!isBot(state, seatNo)) {
                    return;
                }
                chooseMasterMerchantCards(state, seatNo, botMasterMerchantRequest(state, seatNo));
                continue;
            }
            if ("SPY_CHOOSE".equals(state.phase)) {
                int seatNo = state.pendingSpyAttackerSeatNo;
                if (!isBot(state, seatNo)) {
                    return;
                }
                TabletopGameRoomDto.ActionRequest request = botSpyProgressRequest(state, seatNo);
                if (request == null) {
                    return;
                }
                chooseSpyProgressCard(state, seatNo, request);
                continue;
            }
            if ("CAMEL_BID".equals(state.phase)) {
                if (!isBot(state, state.activeSeatNo)) {
                    return;
                }
                bidCamel(state, state.activeSeatNo, botCamelBidRequest(state, state.activeSeatNo));
                continue;
            }
            if ("PLACE_CAMEL".equals(state.phase)) {
                if (!isBot(state, state.activeSeatNo)) {
                    return;
                }
                Edge edge = chooseBotCamelEdge(state, state.activeSeatNo);
                if (edge == null) {
                    return;
                }
                placeCamel(state, state.activeSeatNo, edge.id);
                continue;
            }
            if ("ROBBER".equals(state.phase)) {
                if (!isBot(state, state.activeSeatNo)) {
                    return;
                }
                if (state.explorersPiratesRule) {
                    moveBotPirate(state, state.activeSeatNo);
                } else {
                    moveBotRobber(state, state.activeSeatNo);
                }
                continue;
            }
            if ("ACTION".equals(state.phase)) {
                if (!isBot(state, state.activeSeatNo)) {
                    return;
                }
                playBotAction(state, state.activeSeatNo);
                continue;
            }
            return;
        }
    }

    private boolean playBotSetup(State state, int seatNo) {
        List<SetupChoice> choices = new ArrayList<>();
        for (Vertex vertex : state.vertices) {
            if (vertex.ownerSeatNo != null || vertex.knightOwnerSeatNo != null) {
                continue;
            }
            for (Integer edgeId : vertex.edgeIds) {
                Edge edge = edge(state, edgeId);
                if (edge.ownerSeatNo != null) {
                    continue;
                }
                SetupChoice choice = new SetupChoice();
                choice.vertexId = vertex.id;
                choice.edgeId = edge.id;
                choice.score = setupChoiceScore(state, seatNo, vertex, edge);
                choices.add(choice);
            }
        }
        choices.sort(Comparator.comparingDouble((SetupChoice choice) -> choice.score).reversed());
        for (SetupChoice choice : choices) {
            try {
                setupBuild(state, seatNo, botSimpleRequest("SETUP_BUILD", choice.vertexId, choice.edgeId, null, null, null));
                return true;
            } catch (BusinessLogicException ignored) {
            }
        }
        return false;
    }

    private double setupChoiceScore(State state, int seatNo, Vertex vertex, Edge edge) {
        TabletopBotProfile profile = TabletopBotProfile.forSeat("CATAN", seatNo);
        Set<String> resources = new HashSet<>();
        double score = profile.noise("setup", state.setupStepIndex, vertex.id);
        for (Integer hexId : vertex.hexIds) {
            Hex hex = hex(state, hexId);
            String resource = RESOURCE_BY_TERRAIN.get(hex.terrain);
            if (resource == null || hex.numberToken == null) {
                continue;
            }
            resources.add(resource);
            score += productionWeight(hex.numberToken) * resourceSetupWeight(resource, profile);
        }
        score += resources.size() * 1.2;
        if (vertex.portType != null) {
            score += "ANY".equals(vertex.portType) ? 1.1 : 0.7;
        }
        if (state.riversRule && (touchesRiverHex(state, vertex) || touchesRiverHex(state, edge))) {
            score += 0.8;
        }
        if (state.setupStepIndex >= state.playerCount && resources.isEmpty()) {
            score -= 5.0;
        }
        return score;
    }

    private double productionWeight(int numberToken) {
        int distance = Math.abs(7 - numberToken);
        return Math.max(0, 6 - distance);
    }

    private double resourceSetupWeight(String resource, TabletopBotProfile profile) {
        if ("ORE".equals(resource) || "GRAIN".equals(resource)) {
            return 1.05 + profile.patience * 0.25;
        }
        if ("BRICK".equals(resource) || "LUMBER".equals(resource)) {
            return 1.05 + profile.opportunism * 0.2;
        }
        return 0.95 + profile.riskTolerance * 0.1;
    }

    private void discardBotResources(State state, int seatNo) {
        PlayerState player = player(state, seatNo);
        int required = cardTotal(player) / 2;
        CatanDiscardChoice choice = chooseBotDiscards(player, required);
        discardResources(state, seatNo, botFullRequest("DISCARD_RESOURCES", null, null, null, null, null, null, null, choice.resources, choice.commodities));
    }

    private CatanDiscardChoice chooseBotDiscards(PlayerState player, int required) {
        CatanDiscardChoice choice = new CatanDiscardChoice();
        choice.resources = emptyResources();
        choice.commodities = emptyCommodities();
        int remaining = required;
        while (remaining > 0) {
            String selected = null;
            boolean commodity = false;
            double bestScore = Double.MAX_VALUE;
            for (String resource : RESOURCE_LABELS.keySet()) {
                int available = player.resources.getOrDefault(resource, 0) - choice.resources.getOrDefault(resource, 0);
                if (available <= 0) {
                    continue;
                }
                double score = botCardKeepScore(resource, false);
                if (score < bestScore) {
                    selected = resource;
                    commodity = false;
                    bestScore = score;
                }
            }
            for (String item : COMMODITY_LABELS.keySet()) {
                int available = player.commodities.getOrDefault(item, 0) - choice.commodities.getOrDefault(item, 0);
                if (available <= 0) {
                    continue;
                }
                double score = botCardKeepScore(item, true);
                if (score < bestScore) {
                    selected = item;
                    commodity = true;
                    bestScore = score;
                }
            }
            if (selected == null) {
                break;
            }
            if (commodity) {
                choice.commodities.put(selected, choice.commodities.getOrDefault(selected, 0) + 1);
            } else {
                choice.resources.put(selected, choice.resources.getOrDefault(selected, 0) + 1);
            }
            remaining--;
        }
        return choice;
    }

    private double botCardKeepScore(String cardType, boolean commodity) {
        if (commodity) {
            return 4.0;
        }
        if ("ORE".equals(cardType)) {
            return 3.4;
        }
        if ("GRAIN".equals(cardType)) {
            return 3.2;
        }
        if ("LUMBER".equals(cardType) || "BRICK".equals(cardType)) {
            return 2.6;
        }
        return 2.0;
    }

    private void discardBotProgressCard(State state, int seatNo) {
        PlayerState player = player(state, seatNo);
        if (player.progressCards.isEmpty()) {
            return;
        }
        String cardId = player.progressCards.stream()
                .min(Comparator.comparing((ProgressCard card) -> card.deckType).thenComparing(card -> card.type).thenComparing(card -> card.id))
                .map(card -> card.id)
                .orElse("");
        discardProgressCard(state, seatNo, botFullRequest("DISCARD_PROGRESS_CARD", null, null, null, null, List.of(cardId), null, null, null, null));
    }

    private void moveBotRobber(State state, int seatNo) {
        List<Hex> candidates = state.hexes.stream()
                .filter(hex -> !"SEA".equals(hex.terrain))
                .filter(hex -> hex.numberToken != null)
                .filter(hex -> hex.id != state.robberHexId)
                .sorted(Comparator.comparingDouble((Hex hex) -> robberHexScore(state, seatNo, hex)).reversed())
                .collect(Collectors.toList());
        for (Hex hex : candidates) {
            Integer targetSeatNo = bestRobberTarget(state, seatNo, hex);
            try {
                moveRobber(state, seatNo, botSimpleRequest("MOVE_ROBBER", null, null, hex.id, targetSeatNo, null));
                return;
            } catch (BusinessLogicException ignored) {
            }
        }
    }

    private void moveBotPirate(State state, int seatNo) {
        List<Hex> candidates = state.hexes.stream()
                .filter(hex -> "SEA".equals(hex.terrain))
                .filter(hex -> hex.id != state.pirateHexId)
                .sorted(Comparator.comparingDouble((Hex hex) -> pirateHexScore(state, seatNo, hex)).reversed())
                .collect(Collectors.toList());
        for (Hex hex : candidates) {
            Integer targetSeatNo = pirateTargets(state, seatNo, hex).stream()
                    .filter(target -> pirateStealableTotal(state, player(state, target)) > 0)
                    .max(Comparator.comparingInt(target -> pirateStealableTotal(state, player(state, target))))
                    .orElse(null);
            try {
                movePirate(state, seatNo, botSimpleRequest("MOVE_PIRATE", null, null, hex.id, targetSeatNo, null));
                return;
            } catch (BusinessLogicException ignored) {
            }
        }
    }

    private double robberHexScore(State state, int seatNo, Hex hex) {
        TabletopBotProfile profile = TabletopBotProfile.forSeat("CATAN", seatNo);
        PlayerState bot = player(state, seatNo);
        double production = productionWeight(Optional.ofNullable(hex.numberToken).orElse(7));
        double score = production;
        for (Integer vertexId : hex.vertexIds) {
            Vertex vertex = vertex(state, vertexId);
            if (vertex.ownerSeatNo == null) {
                continue;
            }
            if (vertex.ownerSeatNo == seatNo) {
                score -= 8.5 + production * 0.8;
            } else {
                PlayerState target = player(state, vertex.ownerSeatNo);
                int pointLead = Math.max(0, target.victoryPoints - bot.victoryPoints);
                score += 2.0
                        + cardTotal(target) * 0.18
                        + pointLead * (0.45 + profile.disruption * 0.4)
                        + ("CITY".equals(vertex.buildingType) ? 0.8 : 0);
            }
        }
        return score;
    }

    private double pirateHexScore(State state, int seatNo, Hex hex) {
        double score = TabletopBotProfile.forSeat("CATAN", seatNo).noise("pirate", state.turnNo, hex.id);
        for (Integer target : pirateTargets(state, seatNo, hex)) {
            score += 1.0 + pirateStealableTotal(state, player(state, target)) * 0.2;
        }
        return score;
    }

    private Integer bestRobberTarget(State state, int seatNo, Hex hex) {
        PlayerState bot = player(state, seatNo);
        return robberTargets(state, seatNo, hex).stream()
                .filter(target -> stealableTotal(state, player(state, target)) > 0)
                .max(Comparator.comparingDouble(target -> {
                    PlayerState targetPlayer = player(state, target);
                    return stealableTotal(state, targetPlayer)
                            + Math.max(0, targetPlayer.victoryPoints - bot.victoryPoints) * 1.4
                            + targetPlayer.publicVictoryPoints * 0.15;
                }))
                .orElse(null);
    }

    private boolean shouldBotAcceptDomesticTrade(State state, DomesticTrade trade) {
        if (trade == null || !isBot(state, trade.targetSeatNo)) {
            return false;
        }
        PlayerState proposer = player(state, trade.proposerSeatNo);
        PlayerState target = player(state, trade.targetSeatNo);
        if (!hasResourceBundle(target, trade.requestResources)) {
            return false;
        }
        TabletopBotProfile profile = TabletopBotProfile.forSeat("CATAN", target.seatNo);
        Map<String, Integer> before = resourceSnapshot(target.resources);
        Map<String, Integer> after = projectedResourcesAfterTrade(before, trade.offerResources, trade.requestResources);

        double score = botResourcePlanScore(state, target, after, profile)
                - botResourcePlanScore(state, target, before, profile);
        score += (resourceCountTotal(trade.offerResources) - resourceCountTotal(trade.requestResources))
                * (0.65 + profile.opportunism * 0.35);
        score += resourceAccessSwing(state, target.seatNo, before, after)
                * (0.75 + profile.opportunism * 0.25);

        int proposerPoints = Math.max(proposer.victoryPoints, proposer.publicVictoryPoints);
        int botPoints = Math.max(target.victoryPoints, target.publicVictoryPoints);
        score -= Math.max(0, proposerPoints - botPoints) * (0.35 + profile.disruption * 0.35);
        score += profile.noise("domestic-trade", state.turnNo, trade.tradeNo) * 0.4 - 0.2;

        double threshold = 0.35 + profile.patience * 0.45 - profile.riskTolerance * 0.2;
        return score >= threshold;
    }

    private boolean hasResourceBundle(PlayerState player, Map<String, Integer> resources) {
        if (player == null || resources == null) {
            return false;
        }
        for (Map.Entry<String, Integer> entry : resources.entrySet()) {
            int amount = Math.max(0, Optional.ofNullable(entry.getValue()).orElse(0));
            if (player.resources.getOrDefault(entry.getKey(), 0) < amount) {
                return false;
            }
        }
        return true;
    }

    private Map<String, Integer> resourceSnapshot(Map<String, Integer> source) {
        Map<String, Integer> snapshot = emptyResources();
        if (source == null) {
            return snapshot;
        }
        for (String resource : RESOURCE_LABELS.keySet()) {
            snapshot.put(resource, Math.max(0, source.getOrDefault(resource, 0)));
        }
        return snapshot;
    }

    private Map<String, Integer> projectedResourcesAfterTrade(Map<String, Integer> before,
                                                              Map<String, Integer> gain,
                                                              Map<String, Integer> loss) {
        Map<String, Integer> after = resourceSnapshot(before);
        if (gain != null) {
            for (Map.Entry<String, Integer> entry : gain.entrySet()) {
                int amount = Math.max(0, Optional.ofNullable(entry.getValue()).orElse(0));
                after.put(entry.getKey(), after.getOrDefault(entry.getKey(), 0) + amount);
            }
        }
        if (loss != null) {
            for (Map.Entry<String, Integer> entry : loss.entrySet()) {
                int amount = Math.max(0, Optional.ofNullable(entry.getValue()).orElse(0));
                after.put(entry.getKey(), Math.max(0, after.getOrDefault(entry.getKey(), 0) - amount));
            }
        }
        return after;
    }

    private double botResourcePlanScore(State state,
                                        PlayerState player,
                                        Map<String, Integer> resources,
                                        TabletopBotProfile profile) {
        double score = 0.0;
        if (!state.explorersPiratesRule && hasUpgradeableSettlement(state, player.seatNo)) {
            score += buildCompletionScore(resources, CITY_COST, 20.0 + profile.patience * 3.0);
        }
        if (hasReachableSettlementSite(state, player.seatNo)) {
            score += buildCompletionScore(resources, SETTLEMENT_COST, 11.0 + profile.opportunism * 2.0);
        }
        if (hasExpandableRoadLine(state, player.seatNo)) {
            score += buildCompletionScore(resources, ROAD_COST, 5.5 + profile.opportunism);
        }
        if (!state.citiesKnightsRule
                && !state.explorersPiratesRule
                && !state.developmentDeck.isEmpty()) {
            score += buildCompletionScore(resources, DEVELOPMENT_CARD_COST, 4.5 + profile.patience);
        }
        Set<String> productive = productiveResourcesForSeat(state, player.seatNo);
        for (String resource : RESOURCE_LABELS.keySet()) {
            int count = resources.getOrDefault(resource, 0);
            if (count > 0 && !productive.contains(resource)) {
                score += Math.min(2, count) * 0.65;
            }
            if (count >= 4) {
                score -= (count - 3) * (0.15 + profile.riskTolerance * 0.1);
            }
        }
        score -= Math.max(0, resourceMapTotal(resources) - discardLimit(player)) * 0.25;
        return score;
    }

    private double buildCompletionScore(Map<String, Integer> resources,
                                        Map<String, Integer> cost,
                                        double completeValue) {
        int requiredTotal = cost.values().stream().mapToInt(Integer::intValue).sum();
        if (requiredTotal <= 0) {
            return 0.0;
        }
        int missingTotal = 0;
        for (Map.Entry<String, Integer> entry : cost.entrySet()) {
            missingTotal += Math.max(0, entry.getValue() - resources.getOrDefault(entry.getKey(), 0));
        }
        if (missingTotal == 0) {
            return completeValue;
        }
        int presentTotal = requiredTotal - missingTotal;
        return completeValue * 0.55 * presentTotal / requiredTotal;
    }

    private double resourceAccessSwing(State state,
                                       int seatNo,
                                       Map<String, Integer> before,
                                       Map<String, Integer> after) {
        Set<String> productive = productiveResourcesForSeat(state, seatNo);
        double score = 0.0;
        for (String resource : RESOURCE_LABELS.keySet()) {
            boolean hadBefore = before.getOrDefault(resource, 0) > 0;
            boolean hasAfter = after.getOrDefault(resource, 0) > 0;
            if (!hadBefore && hasAfter && !productive.contains(resource)) {
                score += 1.0;
            }
            if (hadBefore && !hasAfter) {
                score -= productive.contains(resource) ? 0.45 : 0.75;
            }
        }
        return score;
    }

    private int resourceMapTotal(Map<String, Integer> resources) {
        if (resources == null) {
            return 0;
        }
        return resources.values().stream().mapToInt(value -> Math.max(0, Optional.ofNullable(value).orElse(0))).sum();
    }

    private void playBotAction(State state, int seatNo) {
        if (!"ACTION".equals(state.phase) || state.activeSeatNo != seatNo) {
            return;
        }
        PlayerState player = player(state, seatNo);
        TabletopBotProfile profile = TabletopBotProfile.forSeat("CATAN", seatNo);
        boolean built = false;
        if (!state.caravansRule) {
            built = tryBuildBotCity(state, seatNo)
                    || tryBuildBotSettlement(state, seatNo)
                    || tryBuildBotRoadOrShip(state, seatNo);
        } else {
            built = tryBuildBotRoadOrShip(state, seatNo);
        }
        if (!built && profile.patience > 0.45 && !state.citiesKnightsRule && !state.explorersPiratesRule && canPay(player, DEVELOPMENT_CARD_COST) && !state.developmentDeck.isEmpty()) {
            buyDevelopmentCard(state, seatNo);
        }
        if ("ACTION".equals(state.phase) && state.activeSeatNo == seatNo) {
            endTurn(state, seatNo);
        }
    }

    private boolean tryBuildBotCity(State state, int seatNo) {
        PlayerState player = player(state, seatNo);
        if (state.explorersPiratesRule || !canPay(player, CITY_COST)) {
            return false;
        }
        List<Vertex> candidates = state.vertices.stream()
                .filter(vertex -> Objects.equals(vertex.ownerSeatNo, seatNo))
                .filter(vertex -> "SETTLEMENT".equals(vertex.buildingType))
                .sorted(Comparator.comparingDouble((Vertex vertex) -> vertexProductionScore(state, vertex)).reversed())
                .collect(Collectors.toList());
        for (Vertex vertex : candidates) {
            try {
                buildCity(state, seatNo, vertex.id);
                return true;
            } catch (BusinessLogicException ignored) {
            }
        }
        return false;
    }

    private boolean tryBuildBotSettlement(State state, int seatNo) {
        PlayerState player = player(state, seatNo);
        if (!canPay(player, SETTLEMENT_COST)) {
            return false;
        }
        List<Vertex> candidates = state.vertices.stream()
                .filter(vertex -> vertex.ownerSeatNo == null)
                .filter(vertex -> vertex.knightOwnerSeatNo == null)
                .filter(vertex -> touchesOwnRoad(state, seatNo, vertex.id))
                .sorted(Comparator.comparingDouble((Vertex vertex) -> settlementTargetScore(state, seatNo, vertex)).reversed())
                .collect(Collectors.toList());
        for (Vertex vertex : candidates) {
            try {
                buildSettlement(state, seatNo, vertex.id);
                return true;
            } catch (BusinessLogicException ignored) {
            }
        }
        return false;
    }

    private boolean tryBuildBotRoadOrShip(State state, int seatNo) {
        PlayerState player = player(state, seatNo);
        if (state.seafarersRule && canPay(player, SHIP_COST)) {
            List<Edge> ships = state.edges.stream()
                    .filter(edge -> edge.ownerSeatNo == null)
                    .filter(edge -> isWaterEdge(state, edge))
                    .sorted(Comparator.comparingDouble((Edge edge) -> routeExpansionScore(state, seatNo, edge)).reversed())
                    .collect(Collectors.toList());
            for (Edge edge : ships) {
                try {
                    buildShip(state, seatNo, edge.id);
                    return true;
                } catch (BusinessLogicException ignored) {
                }
            }
        }
        if (!canPay(player, ROAD_COST)) {
            return false;
        }
        List<Edge> roads = state.edges.stream()
                .filter(edge -> edge.ownerSeatNo == null)
                .filter(edge -> !isWaterEdge(state, edge))
                .sorted(Comparator.comparingDouble((Edge edge) -> routeExpansionScore(state, seatNo, edge)).reversed())
                .collect(Collectors.toList());
        for (Edge edge : roads) {
            try {
                buildRoad(state, seatNo, edge.id);
                return true;
            } catch (BusinessLogicException ignored) {
            }
        }
        return false;
    }

    private double vertexProductionScore(State state, Vertex vertex) {
        double score = 0;
        Set<String> resources = new HashSet<>();
        for (Integer hexId : vertex.hexIds) {
            Hex hex = hex(state, hexId);
            String resource = RESOURCE_BY_TERRAIN.get(hex.terrain);
            if (resource != null) {
                resources.add(resource);
            }
            if (hex.numberToken != null) {
                score += productionWeight(hex.numberToken);
            }
        }
        return score + resources.size();
    }

    private double settlementTargetScore(State state, int seatNo, Vertex vertex) {
        TabletopBotProfile profile = TabletopBotProfile.forSeat("CATAN", seatNo);
        Set<String> currentResources = productiveResourcesForSeat(state, seatNo);
        Map<String, Double> candidateResources = vertexResourceWeights(state, vertex);
        double score = vertexProductionScore(state, vertex) + profile.noise("settlement", state.turnNo, vertex.id) * 0.35;
        for (Map.Entry<String, Double> entry : candidateResources.entrySet()) {
            String resource = entry.getKey();
            double production = entry.getValue();
            if (!currentResources.contains(resource)) {
                score += 2.2 + production * 0.28;
            } else {
                score += 0.25;
            }
            if ("ORE".equals(resource) || "GRAIN".equals(resource)) {
                score += 0.25 + profile.patience * 0.35;
            }
            if ("BRICK".equals(resource) || "LUMBER".equals(resource)) {
                score += profile.opportunism * 0.22;
            }
        }
        if (vertex.portType != null) {
            if ("ANY".equals(vertex.portType)) {
                score += 1.1;
            } else if (currentResources.contains(vertex.portType) || candidateResources.containsKey(vertex.portType)) {
                score += 0.9;
            } else {
                score += 0.35;
            }
        }
        return score;
    }

    private double routeExpansionScore(State state, int seatNo, Edge edge) {
        TabletopBotProfile profile = TabletopBotProfile.forSeat("CATAN", seatNo);
        double score = profile.noise("route", state.turnNo, edge.id) * 0.4;
        for (Integer vertexId : List.of(edge.vertexAId, edge.vertexBId)) {
            Vertex vertex = vertex(state, vertexId);
            if (Objects.equals(vertex.ownerSeatNo, seatNo)) {
                score += 1.2;
            }
            if (vertex.ownerSeatNo == null && distanceRulePasses(state, vertex.id)) {
                score += settlementTargetScore(state, seatNo, vertex);
            }
            if (vertex.ownerSeatNo == null) {
                for (Integer nextEdgeId : vertex.edgeIds) {
                    if (nextEdgeId == edge.id) {
                        continue;
                    }
                    Edge nextEdge = edge(state, nextEdgeId);
                    int nextVertexId = nextEdge.vertexAId == vertex.id ? nextEdge.vertexBId : nextEdge.vertexAId;
                    Vertex nextVertex = vertex(state, nextVertexId);
                    if (nextEdge.ownerSeatNo == null
                            && nextVertex.ownerSeatNo == null
                            && nextVertex.knightOwnerSeatNo == null
                            && distanceRulePasses(state, nextVertex.id)) {
                        score += settlementTargetScore(state, seatNo, nextVertex) * 0.35;
                    }
                }
            }
        }
        return score;
    }

    private TabletopGameRoomDto.ActionRequest botResourceChoiceRequest(String actionType, State state, int seatNo, int amount) {
        Map<String, Integer> resources = emptyResources();
        PlayerState player = player(state, seatNo);
        for (int index = 0; index < amount; index++) {
            String resource = chooseBotResource(state, player, resources);
            resources.put(resource, resources.getOrDefault(resource, 0) + 1);
        }
        return botFullRequest(actionType, null, null, null, null, null, null, null, resources, null);
    }

    private String chooseBotResource(State state, PlayerState player) {
        return chooseBotResource(state, player, emptyResources());
    }

    private String chooseBotResource(State state, PlayerState player, Map<String, Integer> alreadyChosen) {
        return RESOURCE_LABELS.keySet().stream()
                .filter(resource -> availableResourceCards(state, resource) - alreadyChosen.getOrDefault(resource, 0) > 0)
                .max(Comparator.comparingDouble(resource -> botResourceNeedScore(state, player, resource, alreadyChosen)))
                .orElse("ORE");
    }

    private double botResourceNeedScore(State state, PlayerState player, String resource, Map<String, Integer> alreadyChosen) {
        Map<String, Integer> projected = new LinkedHashMap<>(player.resources);
        alreadyChosen.forEach((key, value) -> projected.put(key, projected.getOrDefault(key, 0) + value));
        double score = 0;
        if (hasUpgradeableSettlement(state, player.seatNo)) {
            score += buildCompletionNeedScore(projected, CITY_COST, resource, 4.0);
        }
        if (hasReachableSettlementSite(state, player.seatNo)) {
            score += buildCompletionNeedScore(projected, SETTLEMENT_COST, resource, 4.8);
        }
        if (hasExpandableRoadLine(state, player.seatNo)) {
            score += buildCompletionNeedScore(projected, ROAD_COST, resource, 2.0);
        }
        if (!state.citiesKnightsRule && !state.explorersPiratesRule && !state.developmentDeck.isEmpty()) {
            score += buildCompletionNeedScore(projected, DEVELOPMENT_CARD_COST, resource, 1.4);
        }
        if (!productiveResourcesForSeat(state, player.seatNo).contains(resource)) {
            score += 1.0;
        }
        if ("ORE".equals(resource) || "GRAIN".equals(resource)) {
            score += 0.4;
        }
        return score;
    }

    private double buildCompletionNeedScore(Map<String, Integer> resources, Map<String, Integer> cost, String resource, double weight) {
        int required = cost.getOrDefault(resource, 0);
        if (required <= 0) {
            return 0;
        }
        int missingTotal = 0;
        for (Map.Entry<String, Integer> entry : cost.entrySet()) {
            missingTotal += Math.max(0, entry.getValue() - resources.getOrDefault(entry.getKey(), 0));
        }
        int missingResource = Math.max(0, required - resources.getOrDefault(resource, 0));
        if (missingResource <= 0) {
            return 0.15;
        }
        return weight * missingResource / Math.max(1, missingTotal);
    }

    private boolean hasUpgradeableSettlement(State state, int seatNo) {
        return state.vertices.stream()
                .anyMatch(vertex -> Objects.equals(vertex.ownerSeatNo, seatNo) && "SETTLEMENT".equals(vertex.buildingType));
    }

    private boolean hasReachableSettlementSite(State state, int seatNo) {
        return state.vertices.stream()
                .anyMatch(vertex -> vertex.ownerSeatNo == null
                        && vertex.knightOwnerSeatNo == null
                        && touchesBuildableLandHex(state, vertex)
                        && distanceRulePasses(state, vertex.id)
                        && touchesOwnRoad(state, seatNo, vertex.id));
    }

    private boolean hasExpandableRoadLine(State state, int seatNo) {
        return state.edges.stream()
                .filter(edge -> edge.ownerSeatNo == null)
                .filter(edge -> !isWaterEdge(state, edge))
                .anyMatch(edge -> canBuildRoadAt(state, seatNo, edge));
    }

    private Set<String> productiveResourcesForSeat(State state, int seatNo) {
        Set<String> resources = new HashSet<>();
        for (Vertex vertex : state.vertices) {
            if (!Objects.equals(vertex.ownerSeatNo, seatNo)) {
                continue;
            }
            for (Integer hexId : vertex.hexIds) {
                Hex hex = hex(state, hexId);
                String resource = RESOURCE_BY_TERRAIN.get(hex.terrain);
                if (resource != null && hex.numberToken != null) {
                    resources.add(resource);
                }
            }
        }
        return resources;
    }

    private Map<String, Double> vertexResourceWeights(State state, Vertex vertex) {
        Map<String, Double> weights = new LinkedHashMap<>();
        for (Integer hexId : vertex.hexIds) {
            Hex hex = hex(state, hexId);
            String resource = RESOURCE_BY_TERRAIN.get(hex.terrain);
            if (resource == null || hex.numberToken == null) {
                continue;
            }
            weights.put(resource, weights.getOrDefault(resource, 0.0) + productionWeight(hex.numberToken));
        }
        return weights;
    }

    private boolean canPay(PlayerState player, Map<String, Integer> cost) {
        for (Map.Entry<String, Integer> entry : cost.entrySet()) {
            if (player.resources.getOrDefault(entry.getKey(), 0) < entry.getValue()) {
                return false;
            }
        }
        return true;
    }

    private Integer firstPendingBot(State state, List<Integer> seatNos) {
        return seatNos.stream()
                .filter(seatNo -> isBot(state, seatNo))
                .findFirst()
                .orElse(null);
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

    private TabletopGameRoomDto.ActionRequest botSimpleRequest(String actionType,
                                                               Integer vertexId,
                                                               Integer edgeId,
                                                               Integer hexId,
                                                               Integer targetSeatNo,
                                                               String resourceType) {
        return botFullRequest(actionType, vertexId, null, edgeId, null, null, hexId, targetSeatNo, resourceType, null, null);
    }

    private TabletopGameRoomDto.ActionRequest botFullRequest(String actionType,
                                                             Integer vertexId,
                                                             Integer targetVertexId,
                                                             Integer edgeId,
                                                             List<Integer> edgeIds,
                                                             List<String> cardIds,
                                                             Integer hexId,
                                                             Integer targetSeatNo,
                                                             Map<String, Integer> resources,
                                                             Map<String, Integer> commodities) {
        return botFullRequest(actionType, vertexId, targetVertexId, edgeId, edgeIds, cardIds, hexId, targetSeatNo, null, resources, commodities);
    }

    private TabletopGameRoomDto.ActionRequest botFullRequest(String actionType,
                                                             Integer vertexId,
                                                             Integer targetVertexId,
                                                             Integer edgeId,
                                                             List<Integer> edgeIds,
                                                             List<String> cardIds,
                                                             Integer hexId,
                                                             Integer targetSeatNo,
                                                             String resourceType,
                                                             Map<String, Integer> resources,
                                                             Map<String, Integer> commodities) {
        return new TabletopGameRoomDto.ActionRequest(
                actionType,
                null,
                null,
                null,
                null,
                null,
                null,
                cardIds,
                vertexId,
                targetVertexId,
                edgeId,
                edgeIds,
                hexId,
                targetSeatNo,
                resourceType,
                null,
                null,
                resources,
                commodities
        );
    }

    private void setupBuild(State state, int seatNo, TabletopGameRoomDto.ActionRequest request) {
        verifyPhase(state, "SETUP");
        if (seatNo != state.activeSeatNo || request == null || request.getVertexId() == null || request.getEdgeId() == null) {
            throw new BusinessLogicException(ExceptionCode.ACCESS_DENIED);
        }
        Vertex vertex = vertex(state, request.getVertexId());
        Edge edge = edge(state, request.getEdgeId());
        if (vertex.ownerSeatNo != null
                || vertex.knightOwnerSeatNo != null
                || !edgeContainsVertex(edge, vertex.id)
                || edge.ownerSeatNo != null
                || (!state.seafarersRule && !state.explorersPiratesRule && !edgeTouchesBuildableLandHex(state, edge))
                || (state.riversRule && edge.bridgeSite)
                || !touchesBuildableLandHex(state, vertex)
                || ((newShoresScenario(state) || throughDesertScenario(state)) && foreignIslandIdAtVertex(state, vertex) != 0)) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        if (!distanceRulePasses(state, vertex.id)) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        PlayerState player = player(state, seatNo);
        int currentSetupStep = state.setupStepIndex;
        boolean secondSetup = currentSetupStep >= state.playerCount;
        boolean explorersHarborSetup = state.explorersPiratesRule && !secondSetup;
        if (explorersHarborSetup && !isWaterEdge(state, edge)) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        if (state.explorersPiratesRule && secondSetup && isWaterEdge(state, edge)) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        String buildingType = explorersHarborSetup ? "HARBOR_SETTLEMENT" : state.citiesKnightsRule && secondSetup ? "CITY" : "SETTLEMENT";
        String routeType = explorersHarborSetup || (!state.explorersPiratesRule && state.seafarersRule && isWaterEdge(state, edge)) ? "SHIP" : "ROAD";
        if ("SHIP".equals(routeType)) {
            if (player.remainingShips <= 0 || edge.hexIds.contains(state.pirateHexId)) {
                throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
            }
        } else if (player.remainingRoads <= 0) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        if ("CITY".equals(buildingType) && player.remainingCities <= 0) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        if ("HARBOR_SETTLEMENT".equals(buildingType) && player.remainingHarborSettlements <= 0) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        if ("SETTLEMENT".equals(buildingType) && player.remainingSettlements <= 0) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        vertex.ownerSeatNo = seatNo;
        vertex.buildingType = buildingType;
        edge.ownerSeatNo = seatNo;
        edge.routeType = routeType;
        edge.builtTurnNo = state.turnNo;
        if ("SHIP".equals(edge.routeType)) {
            player.remainingShips--;
            connectClothVillagesFromEdge(state, seatNo, edge);
        } else {
            player.remainingRoads--;
        }
        if (fourIslandsScenario(state)) {
            int homeIslandId = islandIdAtVertex(state, vertex);
            if (homeIslandId > 0 && !player.homeIslandIds.contains(homeIslandId)) {
                player.homeIslandIds.add(homeIslandId);
            }
        }
        if ("CITY".equals(vertex.buildingType)) {
            player.remainingCities--;
        } else if ("HARBOR_SETTLEMENT".equals(vertex.buildingType)) {
            player.remainingHarborSettlements--;
        } else {
            player.remainingSettlements--;
        }
        player.setupSettlements++;
        if (secondSetup) {
            grantStartingResources(state, seatNo, vertex);
            grantStartingFishIfNeeded(state, seatNo, vertex);
        }
        awardRiverGoldForSetup(state, player, vertex, edge);
        addEvent(state, "SETUP_BUILD", seatNo, vertex.id, edge.id, 0);
        state.setupStepIndex++;
        if (state.setupStepIndex >= state.setupOrder.size()) {
            state.phase = state.pendingGoldChoices.isEmpty() ? "ROLL" : "GOLD_CHOICE";
            if (state.pairedTurnRule) {
                state.catanianOneSeatNo = 1;
                state.catanianTwoSeatNo = thirdPlayerToLeft(1, state.playerCount);
                state.activeSeatNo = state.catanianOneSeatNo;
            } else {
                state.activeSeatNo = 1;
            }
            state.turnNo = 1;
            if (!state.pendingGoldChoices.isEmpty()) {
                state.postGoldChoicePhase = "ROLL";
            }
        } else {
            state.activeSeatNo = state.setupOrder.get(state.setupStepIndex);
        }
        refreshVictoryPoints(state);
    }

    private void rollDice(State state, int seatNo) {
        verifyRollTurn(state, seatNo);
        resolveProductionRoll(state, seatNo, roll(), roll(), state.citiesKnightsRule ? roll() : null);
    }

    private void resolveProductionRoll(State state, int seatNo, int first, int second, Integer eventDieRoll) {
        validateDieValue(first);
        validateDieValue(second);
        state.dice = List.of(first, second);
        state.redDie = first;
        state.lastRoll = first + second;
        if (state.citiesKnightsRule) {
            if (eventDieRoll == null) {
                throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
            }
            validateDieValue(eventDieRoll);
            state.eventDie = eventDie(eventDieRoll);
            resolveCitiesKnightsEvent(state);
            if ("FINISHED".equals(state.phase)) {
                return;
            }
            if ("DEFENDER_PROGRESS_CHOICE".equals(state.phase)) {
                return;
            }
            setProgressDiscardIfNeeded(state, false, "ROLL_RESOLUTION");
            if ("PROGRESS_DISCARD".equals(state.phase)) {
                return;
            }
        } else {
            state.eventDie = null;
        }
        resolvePippedDiceResult(state);
    }

    private void verifyRollTurn(State state, int seatNo) {
        verifyPhase(state, "ROLL");
        verifyTurn(state, seatNo);
        if (state.pairedTurnRule && seatNo != state.catanianOneSeatNo) {
            throw new BusinessLogicException(ExceptionCode.ACCESS_DENIED);
        }
    }

    private void resolvePippedDiceResult(State state) {
        if (state.lastRoll == 7) {
            state.pendingDiscardSeatNos = state.players.stream()
                    .filter(player -> cardTotal(player) > discardLimit(player))
                    .map(player -> player.seatNo)
                    .collect(Collectors.toCollection(ArrayList::new));
            String nextPhase = robberLockedByCitiesKnights(state) ? "ACTION" : "ROBBER";
            state.postDiscardPhase = state.pendingDiscardSeatNos.isEmpty() ? null : nextPhase;
            state.phase = state.pendingDiscardSeatNos.isEmpty() ? nextPhase : "DISCARD";
            addEvent(state, "ROLL_SEVEN", state.activeSeatNo, null, null, state.lastRoll);
            return;
        }
        Set<Integer> producedSeatNos = produceResources(state, state.lastRoll);
        produceFishermenTokens(state, state.lastRoll);
        produceClothFromVillages(state, state.lastRoll);
        if ("FINISHED".equals(state.phase)) {
            return;
        }
        addAqueductChoicesIfNeeded(state, producedSeatNos);
        if (!state.pendingGoldChoices.isEmpty()) {
            state.phase = "GOLD_CHOICE";
            state.postGoldChoicePhase = state.pendingAqueductChoices.isEmpty() ? "ACTION" : "AQUEDUCT_CHOICE";
        } else if (!state.pendingAqueductChoices.isEmpty()) {
            state.phase = "AQUEDUCT_CHOICE";
        } else {
            state.phase = "ACTION";
        }
        addEvent(state, "ROLL", state.activeSeatNo, null, null, state.lastRoll);
    }

    private void discardResources(State state, int seatNo, TabletopGameRoomDto.ActionRequest request) {
        verifyPhase(state, "DISCARD");
        if (!state.pendingDiscardSeatNos.contains(seatNo)) {
            throw new BusinessLogicException(ExceptionCode.ACCESS_DENIED);
        }
        PlayerState player = player(state, seatNo);
        Map<String, Integer> discards = normalizeResourceCounts(request == null ? null : request.getResources());
        Map<String, Integer> commodityDiscards = normalizeCommodityCounts(request == null ? null : request.getCommodities());
        int required = cardTotal(player) / 2;
        int total = discards.values().stream().mapToInt(Integer::intValue).sum()
                + commodityDiscards.values().stream().mapToInt(Integer::intValue).sum();
        if (total != required) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        for (Map.Entry<String, Integer> entry : discards.entrySet()) {
            if (player.resources.getOrDefault(entry.getKey(), 0) < entry.getValue()) {
                throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
            }
        }
        for (Map.Entry<String, Integer> entry : commodityDiscards.entrySet()) {
            if (player.commodities.getOrDefault(entry.getKey(), 0) < entry.getValue()) {
                throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
            }
        }
        for (Map.Entry<String, Integer> entry : discards.entrySet()) {
            player.resources.put(entry.getKey(), player.resources.get(entry.getKey()) - entry.getValue());
        }
        for (Map.Entry<String, Integer> entry : commodityDiscards.entrySet()) {
            player.commodities.put(entry.getKey(), player.commodities.get(entry.getKey()) - entry.getValue());
        }
        state.pendingDiscardSeatNos.remove(Integer.valueOf(seatNo));
        addEvent(state, "DISCARD_RESOURCES", seatNo, null, null, total);
        if (state.pendingDiscardSeatNos.isEmpty()) {
            state.phase = Optional.ofNullable(state.postDiscardPhase).orElse("ROBBER");
            state.postDiscardPhase = null;
        }
    }

    private void discardProgressCard(State state, int seatNo, TabletopGameRoomDto.ActionRequest request) {
        verifyPhase(state, "PROGRESS_DISCARD");
        if (!state.pendingProgressDiscardSeatNos.contains(seatNo)) {
            throw new BusinessLogicException(ExceptionCode.ACCESS_DENIED);
        }
        PlayerState player = player(state, seatNo);
        if (request == null || request.getCardIds() == null || request.getCardIds().isEmpty()) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        String cardId = request.getCardIds().get(0);
        ProgressCard card = player.progressCards.stream()
                .filter(item -> Objects.equals(item.id, cardId))
                .findFirst()
                .orElseThrow(() -> new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE));
        if (isProgressVictoryPoint(card)) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        player.progressCards.remove(card);
        state.progressDiscardsByType.computeIfAbsent(card.deckType, key -> new ArrayList<>()).add(card);
        addEvent(state, "DISCARD_PROGRESS_CARD", seatNo, null, null, 0, null, null, card.type);
        if (progressHandSize(player) <= 4) {
            state.pendingProgressDiscardSeatNos.remove(Integer.valueOf(seatNo));
        }
        if (!state.pendingProgressDiscardSeatNos.isEmpty()) {
            return;
        }
        String next = state.postProgressDiscardPhase;
        state.postProgressDiscardPhase = null;
        if ("ROLL_RESOLUTION".equals(next)) {
            resolvePippedDiceResult(state);
        } else if ("END_TURN".equals(next)) {
            completeEndTurn(state, state.pendingProgressDiscardOriginSeatNo);
        } else {
            state.phase = "ACTION";
        }
        state.pendingProgressDiscardOriginSeatNo = 0;
    }

    private void chooseGoldResources(State state, int seatNo, TabletopGameRoomDto.ActionRequest request) {
        verifyPhase(state, "GOLD_CHOICE");
        GoldChoice choice = state.pendingGoldChoices.stream()
                .filter(item -> item.seatNo == seatNo)
                .findFirst()
                .orElseThrow(() -> new BusinessLogicException(ExceptionCode.ACCESS_DENIED));
        Map<String, Integer> resources = normalizeResourceCounts(request == null ? null : request.getResources());
        int total = resources.values().stream().mapToInt(Integer::intValue).sum();
        if (total != choice.amount) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        verifyResourceBankAvailability(state, resources);
        PlayerState player = player(state, seatNo);
        for (Map.Entry<String, Integer> entry : resources.entrySet()) {
            gainResource(player, entry.getKey(), entry.getValue());
        }
        state.pendingGoldChoices.remove(choice);
        addEvent(state, "CHOOSE_GOLD_RESOURCE", seatNo, null, null, choice.amount, choice.hexId, null, null);
        if (state.pendingGoldChoices.isEmpty()) {
            state.phase = state.postGoldChoicePhase == null || state.postGoldChoicePhase.isBlank() ? "ACTION" : state.postGoldChoicePhase;
            state.postGoldChoicePhase = null;
        }
    }

    private void chooseAqueductResource(State state, int seatNo, TabletopGameRoomDto.ActionRequest request) {
        verifyPhase(state, "AQUEDUCT_CHOICE");
        AqueductChoice choice = state.pendingAqueductChoices.stream()
                .filter(item -> item.seatNo == seatNo)
                .findFirst()
                .orElseThrow(() -> new BusinessLogicException(ExceptionCode.ACCESS_DENIED));
        String resource = normalizeResource(request == null ? null : request.getResourceType());
        verifyResourceBankAvailability(state, Map.of(resource, 1));
        gainResource(player(state, seatNo), resource, 1);
        state.pendingAqueductChoices.remove(choice);
        addEvent(state, "CHOOSE_AQUEDUCT_RESOURCE", seatNo, null, null, 1, null, null, resource);
        if (state.pendingAqueductChoices.isEmpty()) {
            state.phase = "ACTION";
        }
    }

    private void moveRobber(State state, int seatNo, TabletopGameRoomDto.ActionRequest request) {
        verifyPhase(state, "ROBBER");
        verifyTurn(state, seatNo);
        if (state.explorersPiratesRule) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        verifyRobberCanMove(state);
        moveRobberAndSteal(state, seatNo, request == null ? null : request.getHexId(), request == null ? null : request.getTargetSeatNo());
        state.phase = "ACTION";
    }

    private void movePirate(State state, int seatNo, TabletopGameRoomDto.ActionRequest request) {
        verifyPhase(state, "ROBBER");
        verifyTurn(state, seatNo);
        if (!state.seafarersRule) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        movePirateAndSteal(state, seatNo, request == null ? null : request.getHexId(), request == null ? null : request.getTargetSeatNo());
        state.phase = "ACTION";
    }

    private void buyDevelopmentCard(State state, int seatNo) {
        verifyPhase(state, "ACTION");
        verifyTurn(state, seatNo);
        if (state.citiesKnightsRule || state.explorersPiratesRule) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        if (state.developmentDeck.isEmpty()) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        PlayerState player = player(state, seatNo);
        pay(player, DEVELOPMENT_CARD_COST);
        DevelopmentCard card = state.developmentDeck.remove(0);
        card.purchasedTurnNo = state.turnNo;
        player.developmentCards.add(card);
        refreshVictoryPoints(state);
        addEvent(state, "BUY_DEVELOPMENT_CARD", seatNo, null, null, 0);
        finishIfWinner(state, player);
    }

    private void playDevelopmentCard(State state, int seatNo, TabletopGameRoomDto.ActionRequest request) {
        if (!"ROLL".equals(state.phase) && !"ACTION".equals(state.phase)) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        if (state.citiesKnightsRule || state.explorersPiratesRule) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        verifyTurn(state, seatNo);
        PlayerState player = player(state, seatNo);
        if (player.devCardPlayedTurnNo == state.turnNo || request == null || request.getCardIds() == null || request.getCardIds().isEmpty()) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        String cardId = request.getCardIds().get(0);
        DevelopmentCard card = player.developmentCards.stream()
                .filter(item -> Objects.equals(item.id, cardId))
                .findFirst()
                .orElseThrow(() -> new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE));
        if (card.purchasedTurnNo >= state.turnNo || "VICTORY_POINT".equals(card.type)) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        if ("YEAR_OF_PLENTY".equals(card.type)) {
            Map<String, Integer> requestedResources = new LinkedHashMap<>();
            requestedResources.merge(normalizeResource(request.getResourceType()), 1, Integer::sum);
            requestedResources.merge(normalizeResource(Optional.ofNullable(request.getTargetResourceType()).orElse(request.getResourceType())), 1, Integer::sum);
            verifyResourceBankAvailability(state, requestedResources);
        }

        switch (card.type) {
            case "KNIGHT":
                Hex targetHex = hex(state, request.getHexId());
                if (state.seafarersRule && "SEA".equals(targetHex.terrain)) {
                    movePirateAndSteal(state, seatNo, targetHex.id, request.getTargetSeatNo());
                } else {
                    moveRobberAndSteal(state, seatNo, targetHex.id, request.getTargetSeatNo());
                }
                player.playedKnightCount++;
                refreshLargestArmy(state);
                break;
            case "ROAD_BUILDING":
                playRoadBuilding(state, seatNo, request.getEdgeIds());
                break;
            case "YEAR_OF_PLENTY":
                gainResource(player, normalizeResource(request.getResourceType()), 1);
                gainResource(player, normalizeResource(Optional.ofNullable(request.getTargetResourceType()).orElse(request.getResourceType())), 1);
                break;
            case "MONOPOLY":
                monopoly(state, seatNo, normalizeResource(request.getResourceType()));
                break;
            default:
                throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        player.developmentCards.remove(card);
        card.playedTurnNo = state.turnNo;
        state.developmentDiscard.add(card);
        player.devCardPlayedTurnNo = state.turnNo;
        refreshVictoryPoints(state);
        addEvent(state, "PLAY_DEVELOPMENT_CARD", seatNo, null, null, 0, null, null, card.type);
        finishIfWinner(state, player);
    }

    private void buildRoad(State state, int seatNo, Integer edgeId) {
        verifyPhase(state, "ACTION");
        verifyTurn(state, seatNo);
        PlayerState player = player(state, seatNo);
        Edge edge = edge(state, edgeId);
        if (player.remainingRoads <= 0
                || edge.ownerSeatNo != null
                || !edgeTouchesBuildableLandHex(state, edge)
                || (state.seafarersRule && isWaterEdge(state, edge))
                || (state.riversRule && edge.bridgeSite)
                || !canBuildRoadAt(state, seatNo, edge)) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        pay(player, ROAD_COST);
        edge.ownerSeatNo = seatNo;
        edge.routeType = "ROAD";
        edge.builtTurnNo = state.turnNo;
        player.remainingRoads--;
        awardRiverGoldForRoad(state, player, edge);
        discoverFogIslandsFromEdge(state, seatNo, edge);
        refreshLongestRoad(state);
        refreshVictoryPoints(state);
        addEvent(state, "BUILD_ROAD", seatNo, null, edge.id, 0);
        finishIfWinner(state, player);
    }

    private void buildBridge(State state, int seatNo, Integer edgeId) {
        verifyPhase(state, "ACTION");
        verifyTurn(state, seatNo);
        if (!state.riversRule) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        PlayerState player = player(state, seatNo);
        Edge edge = edge(state, edgeId);
        if (player.remainingBridges <= 0
                || !edge.bridgeSite
                || edge.ownerSeatNo != null
                || !canBuildRoadAt(state, seatNo, edge)) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        pay(player, BRIDGE_COST);
        edge.ownerSeatNo = seatNo;
        edge.routeType = "BRIDGE";
        edge.builtTurnNo = state.turnNo;
        player.remainingBridges--;
        gainGold(player, 2);
        addEvent(state, "BUILD_BRIDGE", seatNo, null, edge.id, 2, null, null, "RIVER");
        refreshLongestRoad(state);
        refreshVictoryPoints(state);
        finishIfWinner(state, player);
    }

    private void buildShip(State state, int seatNo, Integer edgeId) {
        verifyPhase(state, "ACTION");
        verifyTurn(state, seatNo);
        if (!state.seafarersRule) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        PlayerState player = player(state, seatNo);
        Edge edge = edge(state, edgeId);
        if (player.remainingShips <= 0 || edge.ownerSeatNo != null || !canBuildShipAt(state, seatNo, edge)) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        pay(player, SHIP_COST);
        edge.ownerSeatNo = seatNo;
        edge.routeType = "SHIP";
        edge.builtTurnNo = state.turnNo;
        player.remainingShips--;
        discoverFogIslandsFromEdge(state, seatNo, edge);
        claimForgottenTribeGift(state, seatNo, edge);
        connectClothVillagesFromEdge(state, seatNo, edge);
        refreshLongestRoad(state);
        refreshVictoryPoints(state);
        addEvent(state, "BUILD_SHIP", seatNo, null, edge.id, 0);
        finishIfWinner(state, player);
    }

    private void buildKnight(State state, int seatNo, Integer vertexId) {
        verifyPhase(state, "ACTION");
        verifyTurn(state, seatNo);
        verifyCitiesKnights(state);
        PlayerState player = player(state, seatNo);
        Vertex vertex = vertex(state, vertexId);
        if (player.remainingKnights <= 0
                || vertex.ownerSeatNo != null
                || vertex.knightOwnerSeatNo != null
                || !touchesOwnRoad(state, seatNo, vertex.id)) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        pay(player, KNIGHT_COST);
        vertex.knightOwnerSeatNo = seatNo;
        vertex.knightLevel = 1;
        vertex.knightActive = false;
        vertex.knightBuiltTurnNo = state.turnNo;
        player.remainingKnights--;
        addEvent(state, "BUILD_KNIGHT", seatNo, vertex.id, null, 1);
    }

    private void activateKnight(State state, int seatNo, Integer vertexId) {
        verifyPhase(state, "ACTION");
        verifyTurn(state, seatNo);
        verifyCitiesKnights(state);
        PlayerState player = player(state, seatNo);
        Vertex vertex = vertex(state, vertexId);
        if (!Objects.equals(vertex.knightOwnerSeatNo, seatNo) || vertex.knightActive) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        pay(player, KNIGHT_ACTIVATION_COST);
        vertex.knightActive = true;
        vertex.knightActivatedTurnNo = state.turnNo;
        addEvent(state, "ACTIVATE_KNIGHT", seatNo, vertex.id, null, vertex.knightLevel);
    }

    private void promoteKnight(State state, int seatNo, Integer vertexId) {
        verifyPhase(state, "ACTION");
        verifyTurn(state, seatNo);
        verifyCitiesKnights(state);
        PlayerState player = player(state, seatNo);
        Vertex vertex = vertex(state, vertexId);
        if (!Objects.equals(vertex.knightOwnerSeatNo, seatNo)
                || !canPromoteKnight(player, vertex)
                || player.knightPromotedTurnNo == state.turnNo) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        pay(player, KNIGHT_COST);
        vertex.knightLevel++;
        player.knightPromotedTurnNo = state.turnNo;
        addEvent(state, "PROMOTE_KNIGHT", seatNo, vertex.id, null, vertex.knightLevel);
    }

    private void moveKnight(State state, int seatNo, TabletopGameRoomDto.ActionRequest request) {
        verifyPhase(state, "ACTION");
        verifyTurn(state, seatNo);
        verifyCitiesKnights(state);
        Vertex source = vertex(state, request == null ? null : request.getVertexId());
        Vertex destination = vertex(state, request == null ? null : request.getTargetVertexId());
        if (!Objects.equals(source.knightOwnerSeatNo, seatNo)
                || !source.knightActive
                || source.knightActivatedTurnNo == state.turnNo
                || source.id == destination.id
                || destination.ownerSeatNo != null
                || !connectedByKnightRoadNetwork(state, seatNo, source.id, destination.id)) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        Integer displacedSeatNo = destination.knightOwnerSeatNo;
        if (displacedSeatNo != null && (Objects.equals(displacedSeatNo, seatNo) || destination.knightLevel >= source.knightLevel)) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }

        int movingLevel = source.knightLevel;
        int movingBuiltTurnNo = source.knightBuiltTurnNo;
        int displacedLevel = destination.knightLevel;
        boolean displacedActive = destination.knightActive;
        removeKnightFromVertex(state, source);
        destination.knightOwnerSeatNo = seatNo;
        destination.knightLevel = movingLevel;
        destination.knightActive = false;
        destination.knightBuiltTurnNo = movingBuiltTurnNo;
        destination.knightActivatedTurnNo = 0;
        addEvent(state, "MOVE_KNIGHT", seatNo, source.id, null, movingLevel, destination.id, displacedSeatNo, null);

        if (displacedSeatNo == null) {
            return;
        }
        List<Integer> destinations = displacedKnightDestinations(state, destination.id, displacedSeatNo);
        if (destinations.isEmpty()) {
            player(state, displacedSeatNo).remainingKnights++;
            addEvent(state, "KNIGHT_DISPLACED_REMOVED", displacedSeatNo, destination.id, null, displacedLevel, null, seatNo, null);
            return;
        }
        state.pendingDisplacedKnightAttackerSeatNo = seatNo;
        state.pendingDisplacedKnightTargetSeatNo = displacedSeatNo;
        state.pendingDisplacedKnightSourceVertexId = destination.id;
        state.pendingDisplacedKnightLevel = displacedLevel;
        state.pendingDisplacedKnightActive = displacedActive;
        state.phase = "DISPLACED_KNIGHT_MOVE";
        addEvent(state, "KNIGHT_DISPLACED", displacedSeatNo, destination.id, null, displacedLevel, null, seatNo, null);
    }

    private void moveDisplacedKnight(State state, int seatNo, Integer vertexId) {
        verifyPhase(state, "DISPLACED_KNIGHT_MOVE");
        if (seatNo != state.pendingDisplacedKnightTargetSeatNo) {
            throw new BusinessLogicException(ExceptionCode.ACCESS_DENIED);
        }
        Vertex destination = vertex(state, vertexId);
        if (!displacedKnightDestinations(state, state.pendingDisplacedKnightSourceVertexId, seatNo).contains(destination.id)) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        destination.knightOwnerSeatNo = seatNo;
        destination.knightLevel = state.pendingDisplacedKnightLevel;
        destination.knightActive = state.pendingDisplacedKnightActive;
        destination.knightBuiltTurnNo = 0;
        destination.knightActivatedTurnNo = destination.knightActive ? state.turnNo : 0;
        int attackerSeatNo = state.pendingDisplacedKnightAttackerSeatNo;
        int knightLevel = state.pendingDisplacedKnightLevel;
        clearDisplacedKnight(state);
        state.phase = "ACTION";
        addEvent(state, "MOVE_DISPLACED_KNIGHT", seatNo, destination.id, null, knightLevel, null, attackerSeatNo, null);
    }

    private void chaseRobberWithKnight(State state, int seatNo, TabletopGameRoomDto.ActionRequest request) {
        verifyPhase(state, "ACTION");
        verifyTurn(state, seatNo);
        verifyCitiesKnights(state);
        verifyRobberCanMove(state);
        Vertex knight = vertex(state, request == null ? null : request.getVertexId());
        Hex destination = hex(state, request == null ? null : request.getHexId());
        if (!Objects.equals(knight.knightOwnerSeatNo, seatNo)
                || !knight.knightActive
                || knight.knightActivatedTurnNo == state.turnNo
                || !knight.hexIds.contains(state.robberHexId)
                || "SEA".equals(destination.terrain)
                || destination.numberToken == null
                || destination.id == state.robberHexId) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        moveRobberAndSteal(state, seatNo, destination.id, request.getTargetSeatNo());
        knight.knightActive = false;
        knight.knightActivatedTurnNo = 0;
        addEvent(state, "CHASE_ROBBER_WITH_KNIGHT", seatNo, knight.id, null, knight.knightLevel, destination.id, null, null);
    }

    private void buildCityImprovement(State state, int seatNo, TabletopGameRoomDto.ActionRequest request) {
        verifyPhase(state, "ACTION");
        verifyTurn(state, seatNo);
        verifyCitiesKnights(state);
        PlayerState player = player(state, seatNo);
        String improvementType = normalizeImprovementType(request == null ? null : request.getImprovementType());
        purchaseCityImprovement(state, player, improvementType, 0);
        finishIfWinner(state, player);
    }

    private void purchaseCityImprovement(State state, PlayerState player, String improvementType, int discount) {
        if (!hasCity(state, player.seatNo)) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        int currentLevel = player.cityImprovements.getOrDefault(improvementType, 0);
        if (currentLevel >= 5) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        String commodity = CITY_IMPROVEMENT_COMMODITY.get(improvementType);
        int cost = Math.max(0, currentLevel + 1 - discount);
        if (player.commodities.getOrDefault(commodity, 0) < cost) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        player.commodities.put(commodity, player.commodities.getOrDefault(commodity, 0) - cost);
        player.cityImprovements.put(improvementType, currentLevel + 1);
        updateMetropolis(state, player, improvementType);
        refreshVictoryPoints(state);
        addEvent(state, "BUILD_CITY_IMPROVEMENT", player.seatNo, null, null, currentLevel + 1, null, null, improvementType);
    }

    private void buildCityWall(State state, int seatNo, Integer vertexId) {
        verifyPhase(state, "ACTION");
        verifyTurn(state, seatNo);
        verifyCitiesKnights(state);
        PlayerState player = player(state, seatNo);
        placeCityWall(state, player, vertexId, false);
    }

    private void playProgressCard(State state, int seatNo, TabletopGameRoomDto.ActionRequest request) {
        verifyTurn(state, seatNo);
        verifyCitiesKnights(state);
        PlayerState player = player(state, seatNo);
        if (request == null || request.getCardIds() == null || request.getCardIds().isEmpty()) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        String cardId = request.getCardIds().get(0);
        ProgressCard card = player.progressCards.stream()
                .filter(item -> Objects.equals(item.id, cardId))
                .findFirst()
                .orElseThrow(() -> new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE));
        if ("ALCHEMIST".equals(card.type)) {
            verifyRollTurn(state, seatNo);
        } else {
            verifyPhase(state, "ACTION");
        }
        applyProgressCardEffect(state, player, card, request);
        player.progressCards.remove(card);
        card.playedTurnNo = state.turnNo;
        state.progressDiscardsByType.computeIfAbsent(card.deckType, key -> new ArrayList<>()).add(card);
        refreshLongestRoad(state);
        refreshVictoryPoints(state);
        addEvent(state, "PLAY_PROGRESS_CARD", seatNo, null, null, 0, null, null, card.type);
        finishIfWinner(state, player);
    }

    private void applyProgressCardEffect(State state,
                                         PlayerState player,
                                         ProgressCard card,
                                         TabletopGameRoomDto.ActionRequest request) {
        switch (card.type) {
            case "ALCHEMIST":
                alchemist(state, player.seatNo, request.getAnchorX(), request.getAnchorY());
                break;
            case "CRANE":
                purchaseCityImprovement(state, player, normalizeImprovementType(request.getImprovementType()), 1);
                break;
            case "ENGINEER":
                placeCityWall(state, player, request.getVertexId(), true);
                break;
            case "INVENTOR":
                inventor(state, player.seatNo, request.getEdgeIds());
                break;
            case "INTRIGUE":
                intrigue(state, player.seatNo, request.getVertexId());
                break;
            case "IRRIGATION":
                gainResource(player, "GRAIN", productiveHexCount(state, player.seatNo, "FIELD") * 2);
                break;
            case "MEDICINE":
                upgradeSettlementToCity(state, player, request.getVertexId(), Map.of("GRAIN", 1, "ORE", 2), "PROGRESS_MEDICINE");
                break;
            case "MINING":
                gainResource(player, "ORE", productiveHexCount(state, player.seatNo, "MOUNTAIN") * 2);
                break;
            case "ROAD_BUILDING":
                playRoadBuilding(state, player.seatNo, request.getEdgeIds());
                break;
            case "SMITH":
                smith(state, player.seatNo);
                break;
            case "WARLORD":
                activateAllKnights(state, player.seatNo);
                break;
            case "RESOURCE_MONOPOLY":
                resourceMonopoly(state, player.seatNo, normalizeResource(request.getResourceType()), 2);
                break;
            case "TRADE_MONOPOLY":
                commodityMonopoly(state, player.seatNo, normalizeCommodity(request.getResourceType()), 2);
                break;
            case "BISHOP":
                bishop(state, player.seatNo, request.getHexId());
                break;
            case "COMMERCIAL_HARBOR":
                commercialHarbor(state, player.seatNo, request.getResourceType());
                break;
            case "DESERTER":
                deserter(state, player.seatNo, request.getTargetSeatNo());
                break;
            case "DIPLOMAT":
                diplomat(state, player.seatNo, request.getEdgeIds());
                break;
            case "MASTER_MERCHANT":
                masterMerchant(state, player.seatNo, request.getTargetSeatNo());
                break;
            case "MERCHANT":
                placeMerchant(state, player.seatNo, request.getHexId());
                break;
            case "MERCHANT_FLEET":
                merchantFleet(state, player.seatNo, request.getResourceType());
                break;
            case "SPY":
                spy(state, player.seatNo, request.getTargetSeatNo(), request.getCardIds());
                break;
            case "SABOTEUR":
                saboteur(state, player.seatNo);
                break;
            case "WEDDING":
                wedding(state, player.seatNo);
                break;
            default:
                throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
    }

    private void placeCityWall(State state, PlayerState player, Integer vertexId, boolean free) {
        Vertex vertex = vertex(state, vertexId);
        if (!Objects.equals(vertex.ownerSeatNo, player.seatNo)
                || !"CITY".equals(vertex.buildingType)
                || vertex.cityWall
                || player.cityWallCount >= 3) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        if (!free) {
            pay(player, CITY_WALL_COST);
        }
        vertex.cityWall = true;
        player.cityWallCount++;
        addEvent(state, "BUILD_CITY_WALL", player.seatNo, vertex.id, null, free ? 1 : 0);
    }

    private void alchemist(State state, int seatNo, Integer redDieValue, Integer whiteDieValue) {
        if (redDieValue == null || whiteDieValue == null) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        resolveProductionRoll(state, seatNo, redDieValue, whiteDieValue, roll());
        addEvent(state, "PROGRESS_ALCHEMIST", seatNo, null, null, redDieValue + whiteDieValue);
    }

    private void inventor(State state, int seatNo, List<Integer> hexIds) {
        if (hexIds == null || hexIds.size() < 2 || hexIds.get(0) == null || hexIds.get(1) == null) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        Hex first = hex(state, hexIds.get(0));
        Hex second = hex(state, hexIds.get(1));
        if (first.id == second.id
                || !canInventorMove(first.numberToken)
                || !canInventorMove(second.numberToken)) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        int firstNumber = first.numberToken;
        first.numberToken = second.numberToken;
        second.numberToken = firstNumber;
        addEvent(state, "PROGRESS_INVENTOR", seatNo, null, null, 0, first.id, null, String.valueOf(second.id));
    }

    private boolean canInventorMove(Integer numberToken) {
        return numberToken != null
                && numberToken != 2
                && numberToken != 6
                && numberToken != 8
                && numberToken != 12;
    }

    private void intrigue(State state, int seatNo, Integer vertexId) {
        Vertex target = vertex(state, vertexId);
        Integer targetSeatNo = target.knightOwnerSeatNo;
        if (targetSeatNo == null
                || targetSeatNo == seatNo
                || !touchesOwnRoad(state, seatNo, target.id)) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        int knightLevel = target.knightLevel;
        boolean knightActive = target.knightActive;
        removeKnightFromVertex(state, target);
        List<Integer> destinations = displacedKnightDestinations(state, target.id, targetSeatNo);
        if (destinations.isEmpty()) {
            player(state, targetSeatNo).remainingKnights++;
            addEvent(state, "PROGRESS_INTRIGUE", seatNo, target.id, null, knightLevel, null, targetSeatNo, null);
            return;
        }
        state.pendingIntrigueAttackerSeatNo = seatNo;
        state.pendingIntrigueTargetSeatNo = targetSeatNo;
        state.pendingIntrigueSourceVertexId = target.id;
        state.pendingIntrigueKnightLevel = knightLevel;
        state.pendingIntrigueKnightActive = knightActive;
        state.phase = "INTRIGUE_MOVE";
        addEvent(state, "PROGRESS_INTRIGUE", seatNo, target.id, null, knightLevel, null, targetSeatNo, null);
    }

    private void moveIntrigueKnight(State state, int seatNo, Integer vertexId) {
        verifyPhase(state, "INTRIGUE_MOVE");
        if (seatNo != state.pendingIntrigueTargetSeatNo) {
            throw new BusinessLogicException(ExceptionCode.ACCESS_DENIED);
        }
        Vertex destination = vertex(state, vertexId);
        if (!displacedKnightDestinations(state, state.pendingIntrigueSourceVertexId, seatNo).contains(destination.id)) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        destination.knightOwnerSeatNo = seatNo;
        destination.knightLevel = state.pendingIntrigueKnightLevel;
        destination.knightActive = state.pendingIntrigueKnightActive;
        destination.knightBuiltTurnNo = 0;
        destination.knightActivatedTurnNo = destination.knightActive ? state.turnNo : 0;
        int attackerSeatNo = state.pendingIntrigueAttackerSeatNo;
        clearIntrigue(state);
        state.phase = "ACTION";
        addEvent(state, "INTRIGUE_MOVE_KNIGHT", seatNo, destination.id, null, destination.knightLevel, null, attackerSeatNo, null);
    }

    private List<Integer> displacedKnightDestinations(State state, int sourceVertexId, int ownerSeatNo) {
        Set<Integer> visited = new HashSet<>();
        List<Integer> frontier = new ArrayList<>();
        List<Integer> destinations = new ArrayList<>();
        visited.add(sourceVertexId);
        frontier.add(sourceVertexId);
        while (!frontier.isEmpty()) {
            int currentId = frontier.remove(0);
            Vertex current = vertex(state, currentId);
            boolean currentIsSource = currentId == sourceVertexId;
            if (!currentIsSource && blocksKnightPath(current, ownerSeatNo)) {
                continue;
            }
            if (!currentIsSource && current.ownerSeatNo == null && current.knightOwnerSeatNo == null) {
                destinations.add(current.id);
            }
            for (Integer edgeId : current.edgeIds) {
                Edge edge = edge(state, edgeId);
                if (!Objects.equals(edge.ownerSeatNo, ownerSeatNo)) {
                    continue;
                }
                int nextId = edge.vertexAId == currentId ? edge.vertexBId : edge.vertexAId;
                if (visited.add(nextId)) {
                    frontier.add(nextId);
                }
            }
        }
        return destinations;
    }

    private boolean connectedByKnightRoadNetwork(State state, int seatNo, int sourceVertexId, int destinationVertexId) {
        Set<Integer> visited = new HashSet<>();
        List<Integer> frontier = new ArrayList<>();
        visited.add(sourceVertexId);
        frontier.add(sourceVertexId);
        while (!frontier.isEmpty()) {
            int currentId = frontier.remove(0);
            if (currentId == destinationVertexId) {
                return true;
            }
            Vertex current = vertex(state, currentId);
            boolean currentIsSource = currentId == sourceVertexId;
            if (!currentIsSource && blocksKnightPath(current, seatNo)) {
                continue;
            }
            for (Integer edgeId : current.edgeIds) {
                Edge edge = edge(state, edgeId);
                if (!Objects.equals(edge.ownerSeatNo, seatNo)) {
                    continue;
                }
                int nextId = edge.vertexAId == currentId ? edge.vertexBId : edge.vertexAId;
                if (visited.add(nextId)) {
                    frontier.add(nextId);
                }
            }
        }
        return false;
    }

    private boolean blocksKnightPath(Vertex vertex, int ownerSeatNo) {
        if (vertex.ownerSeatNo != null && !Objects.equals(vertex.ownerSeatNo, ownerSeatNo)) {
            return true;
        }
        return vertex.knightOwnerSeatNo != null && !Objects.equals(vertex.knightOwnerSeatNo, ownerSeatNo);
    }

    private void moveShip(State state, int seatNo, List<Integer> edgeIds) {
        verifyPhase(state, "ACTION");
        verifyTurn(state, seatNo);
        if (state.explorersPiratesRule) {
            moveExplorersPiratesShip(state, seatNo, edgeIds);
            return;
        }
        if (!state.seafarersRule
                || player(state, seatNo).shipMovedTurnNo == state.turnNo
                || edgeIds == null
                || edgeIds.size() < 2) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        Edge from = edge(state, edgeIds.get(0));
        Edge to = edge(state, edgeIds.get(1));
        if (!Objects.equals(from.ownerSeatNo, seatNo)
                || !"SHIP".equals(from.routeType)
                || from.builtTurnNo == state.turnNo
                || !isOpenShip(state, seatNo, from)
                || to.ownerSeatNo != null) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        int originalBuiltTurnNo = from.builtTurnNo;
        from.ownerSeatNo = null;
        from.routeType = null;
        from.builtTurnNo = 0;
        if (!canBuildShipAt(state, seatNo, to)) {
            from.ownerSeatNo = seatNo;
            from.routeType = "SHIP";
            from.builtTurnNo = originalBuiltTurnNo;
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        to.ownerSeatNo = seatNo;
        to.routeType = "SHIP";
        to.builtTurnNo = state.turnNo;
        player(state, seatNo).shipMovedTurnNo = state.turnNo;
        discoverFogIslandsFromEdge(state, seatNo, to);
        boolean giftClaimed = claimForgottenTribeGift(state, seatNo, to);
        boolean clothClaimed = connectClothVillagesFromEdge(state, seatNo, to);
        refreshLongestRoad(state);
        refreshVictoryPoints(state);
        addEvent(state, "MOVE_SHIP", seatNo, null, to.id, from.id);
        if (giftClaimed || clothClaimed) {
            finishIfWinner(state, player(state, seatNo));
            finishIfClothDepleted(state);
        }
    }

    private void moveExplorersPiratesShip(State state, int seatNo, List<Integer> edgeIds) {
        if (!state.seafarersRule || edgeIds == null || edgeIds.size() < 2) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        PlayerState player = player(state, seatNo);
        int maxPathSize = 1 + EXPLORERS_PIRATES_BASE_SHIP_MOVES + spiceAdvantageCount(state, seatNo, "SWIFT_VOYAGE");
        if (edgeIds.size() > maxPathSize) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        List<Edge> path = edgeIds.stream().map(edgeId -> edge(state, edgeId)).collect(Collectors.toList());
        Edge from = path.get(0);
        Edge to = path.get(path.size() - 1);
        if (!Objects.equals(from.ownerSeatNo, seatNo)
                || !"SHIP".equals(from.routeType)
                || from.builtTurnNo == state.turnNo
                || from.movedTurnNo == state.turnNo
                || to.ownerSeatNo != null) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        Set<Integer> visitedEdges = new HashSet<>();
        boolean tributeRequired = false;
        for (int index = 0; index < path.size(); index++) {
            Edge current = path.get(index);
            if (!visitedEdges.add(current.id) || !isWaterEdge(state, current)) {
                throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
            }
            if (index > 0) {
                Edge previous = path.get(index - 1);
                if (!edgesShareVertex(previous, current) || current.ownerSeatNo != null) {
                    throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
                }
                if (index < path.size() - 1 && hasUndiscoveredAdjacentHex(state, current)) {
                    throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
                }
            }
            if (current.hexIds.contains(state.pirateHexId)
                    && state.pirateOwnerSeatNo != 0
                    && state.pirateOwnerSeatNo != seatNo) {
                tributeRequired = true;
            }
        }
        if (tributeRequired) {
            if (player.gold <= 0) {
                throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
            }
            player.gold--;
            addEvent(state, "PAY_PIRATE_TRIBUTE", seatNo, null, null, 1, state.pirateHexId, state.pirateOwnerSeatNo, "GOLD");
        }
        int originalBuiltTurnNo = from.builtTurnNo;
        List<String> cargoTypes = new ArrayList<>(edgeCargoTypes(from));
        from.ownerSeatNo = null;
        from.routeType = null;
        from.builtTurnNo = 0;
        from.movedTurnNo = 0;
        clearEdgeCargo(from);
        to.ownerSeatNo = seatNo;
        to.routeType = "SHIP";
        to.builtTurnNo = originalBuiltTurnNo;
        to.movedTurnNo = state.turnNo;
        setEdgeCargo(to, cargoTypes);
        discoverFromShip(state, seatNo, to);
        refreshVictoryPoints(state);
        addEvent(state, "MOVE_SHIP", seatNo, null, to.id, path.size() - 1);
    }

    private void buildSettlement(State state, int seatNo, Integer vertexId) {
        verifyPhase(state, "ACTION");
        verifyTurn(state, seatNo);
        PlayerState player = player(state, seatNo);
        Vertex vertex = vertex(state, vertexId);
        if (player.remainingSettlements <= 0
                || vertex.ownerSeatNo != null
                || vertex.knightOwnerSeatNo != null
                || !touchesBuildableLandHex(state, vertex)
                || !distanceRulePasses(state, vertex.id)
                || !touchesOwnRoad(state, seatNo, vertex.id)) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        pay(player, SETTLEMENT_COST);
        vertex.ownerSeatNo = seatNo;
        vertex.buildingType = "SETTLEMENT";
        player.remainingSettlements--;
        awardForeignIslandBonusIfNeeded(state, player, vertex);
        awardRiverGoldForSettlement(state, player, vertex);
        placePendingForgottenTribeHarbors(state, player);
        refreshLongestRoad(state);
        refreshVictoryPoints(state);
        addEvent(state, "BUILD_SETTLEMENT", seatNo, vertex.id, null, 0);
        markPendingCamelPlacement(state);
        placeBarbarianAttackWave(state, vertex.id);
        finishIfWinner(state, player);
    }

    private void buildCity(State state, int seatNo, Integer vertexId) {
        verifyPhase(state, "ACTION");
        verifyTurn(state, seatNo);
        if (state.explorersPiratesRule) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        PlayerState player = player(state, seatNo);
        upgradeSettlementToCity(state, player, vertexId, CITY_COST, "BUILD_CITY");
        finishIfWinner(state, player);
    }

    private void buildHarborSettlement(State state, int seatNo, Integer vertexId) {
        verifyPhase(state, "ACTION");
        verifyTurn(state, seatNo);
        if (!state.explorersPiratesRule) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        PlayerState player = player(state, seatNo);
        Vertex vertex = vertex(state, vertexId);
        if (player.remainingHarborSettlements <= 0
                || !Objects.equals(vertex.ownerSeatNo, player.seatNo)
                || !"SETTLEMENT".equals(vertex.buildingType)
                || !isCoastalVertex(state, vertex)) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        pay(player, HARBOR_SETTLEMENT_COST);
        vertex.buildingType = "HARBOR_SETTLEMENT";
        player.remainingSettlements++;
        player.remainingHarborSettlements--;
        refreshVictoryPoints(state);
        addEvent(state, "BUILD_HARBOR_SETTLEMENT", player.seatNo, vertex.id, null, 0);
        finishIfWinner(state, player);
    }

    private void buildSettler(State state, int seatNo, TabletopGameRoomDto.ActionRequest request) {
        verifyPhase(state, "ACTION");
        verifyTurn(state, seatNo);
        if (!state.explorersPiratesRule || request == null) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        PlayerState player = player(state, seatNo);
        if (player.remainingSettlers <= 0) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        boolean placed = false;
        Integer vertexId = request.getVertexId();
        Integer edgeId = request.getEdgeId();
        if (vertexId != null) {
            Vertex harbor = vertex(state, vertexId);
            if (!Objects.equals(harbor.ownerSeatNo, seatNo)
                    || !"HARBOR_SETTLEMENT".equals(harbor.buildingType)
                    || !canAddVertexCargo(harbor, "SETTLER")) {
                throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
            }
            pay(player, SETTLEMENT_COST);
            addVertexCargo(harbor, "SETTLER");
            placed = true;
            addEvent(state, "BUILD_SETTLER", seatNo, harbor.id, null, 1);
        } else if (edgeId != null) {
            Edge ship = edge(state, edgeId);
            if (!Objects.equals(ship.ownerSeatNo, seatNo)
                    || !"SHIP".equals(ship.routeType)
                    || !canAddEdgeCargo(ship, "SETTLER")) {
                throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
            }
            pay(player, SETTLEMENT_COST);
            addEdgeCargo(ship, "SETTLER");
            placed = true;
            addEvent(state, "BUILD_SETTLER", seatNo, null, ship.id, 1);
        }
        if (!placed) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        player.remainingSettlers--;
    }

    private void loadSettler(State state, int seatNo, TabletopGameRoomDto.ActionRequest request) {
        verifyPhase(state, "ACTION");
        verifyTurn(state, seatNo);
        if (!state.explorersPiratesRule || request == null || request.getVertexId() == null || request.getEdgeId() == null) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        Vertex harbor = vertex(state, request.getVertexId());
        Edge ship = edge(state, request.getEdgeId());
        if (!Objects.equals(harbor.ownerSeatNo, seatNo)
                || !"HARBOR_SETTLEMENT".equals(harbor.buildingType)
                || !vertexCargoTypes(harbor).contains("SETTLER")
                || !edgeContainsVertex(ship, harbor.id)
                || !Objects.equals(ship.ownerSeatNo, seatNo)
                || !"SHIP".equals(ship.routeType)
                || !canAddEdgeCargo(ship, "SETTLER")) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        removeVertexCargo(harbor, "SETTLER");
        addEdgeCargo(ship, "SETTLER");
        addEvent(state, "LOAD_SETTLER", seatNo, harbor.id, ship.id, 1);
    }

    private void buildCrew(State state, int seatNo, TabletopGameRoomDto.ActionRequest request) {
        verifyPhase(state, "ACTION");
        verifyTurn(state, seatNo);
        if (!state.explorersPiratesRule || request == null) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        PlayerState player = player(state, seatNo);
        if (player.remainingCrews <= 0) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        Integer vertexId = request.getVertexId();
        Integer edgeId = request.getEdgeId();
        boolean placed = false;
        if (vertexId != null) {
            Vertex harbor = vertex(state, vertexId);
            if (!Objects.equals(harbor.ownerSeatNo, seatNo)
                    || !"HARBOR_SETTLEMENT".equals(harbor.buildingType)
                    || !canAddVertexCargo(harbor, "CREW")) {
                throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
            }
            pay(player, CREW_COST);
            addVertexCargo(harbor, "CREW");
            placed = true;
            addEvent(state, "BUILD_CREW", seatNo, harbor.id, null, 1);
        } else if (edgeId != null) {
            Edge ship = edge(state, edgeId);
            if (!Objects.equals(ship.ownerSeatNo, seatNo)
                    || !"SHIP".equals(ship.routeType)
                    || !canAddEdgeCargo(ship, "CREW")
                    || !touchesOwnedHarborSettlement(state, ship, seatNo)) {
                throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
            }
            pay(player, CREW_COST);
            addEdgeCargo(ship, "CREW");
            placed = true;
            addEvent(state, "BUILD_CREW", seatNo, null, ship.id, 1);
        }
        if (!placed) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        player.remainingCrews--;
    }

    private void unloadCrewToPirateLair(State state, int seatNo, TabletopGameRoomDto.ActionRequest request) {
        verifyPhase(state, "ACTION");
        verifyTurn(state, seatNo);
        if (!state.explorersPiratesRule || request == null || request.getEdgeId() == null || request.getHexId() == null) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        Edge ship = edge(state, request.getEdgeId());
        Hex lairHex = hex(state, request.getHexId());
        if (!Objects.equals(ship.ownerSeatNo, seatNo)
                || !"SHIP".equals(ship.routeType)
                || !edgeCargoTypes(ship).contains("CREW")
                || !"PIRATE_LAIR".equals(lairHex.missionType)
                || !lairHex.discovered
                || lairHex.pirateLairCaptured
                || !ship.hexIds.contains(lairHex.id)) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        removeEdgeCargo(ship, "CREW");
        lairHex.crewSeatNos.add(seatNo);
        addEvent(state, "UNLOAD_CREW_TO_PIRATE_LAIR", seatNo, null, ship.id, 1, lairHex.id, null, "CREW");
        if (lairHex.crewSeatNos.size() >= EXPLORERS_PIRATES_PIRATE_LAIR_CREWS) {
            resolvePirateLair(state, seatNo, lairHex);
        }
    }

    private void resolvePirateLair(State state, int activeSeatNo, Hex lairHex) {
        List<Integer> involvedSeatNos = involvedSeatsInTurnOrder(state, activeSeatNo, lairHex.crewSeatNos);
        for (Integer involvedSeatNo : involvedSeatNos) {
            PlayerState player = player(state, involvedSeatNo);
            gainGold(player, 2);
            player.pirateLairsCaptured++;
        }
        int heroSeatNo = pirateLairHeroSeatNo(state, involvedSeatNos, lairHex);
        PlayerState hero = player(state, heroSeatNo);
        hero.pirateLairsCaptured++;
        hero.remainingCrews = Math.min(EXPLORERS_PIRATES_CREW_SUPPLY, hero.remainingCrews + 1);
        lairHex.crewSeatNos.remove(Integer.valueOf(heroSeatNo));
        lairHex.pirateLairCaptured = true;
        refreshVictoryPoints(state);
        addEvent(state, "PIRATE_LAIR_CAPTURED", activeSeatNo, null, null, involvedSeatNos.size(), lairHex.id, heroSeatNo, "CREW");
        finishIfWinner(state, hero);
    }

    private List<Integer> involvedSeatsInTurnOrder(State state, int activeSeatNo, List<Integer> crewSeatNos) {
        Set<Integer> involvedSeats = new HashSet<>(crewSeatNos);
        List<Integer> ordered = new ArrayList<>();
        int seatNo = activeSeatNo;
        for (int index = 0; index < state.players.size(); index++) {
            if (involvedSeats.contains(seatNo)) {
                ordered.add(seatNo);
            }
            seatNo = nextSeat(seatNo, state.players.size());
        }
        return ordered;
    }

    private int pirateLairHeroSeatNo(State state, List<Integer> involvedSeatNos, Hex lairHex) {
        List<Integer> candidates = new ArrayList<>(involvedSeatNos);
        int rerollCount = 0;
        while (candidates.size() > 1 && rerollCount < 100) {
            rerollCount++;
            Map<Integer, Integer> scores = new LinkedHashMap<>();
            int bestScore = Integer.MIN_VALUE;
            for (Integer involvedSeatNo : candidates) {
                int score = roll() + Collections.frequency(lairHex.crewSeatNos, involvedSeatNo);
                scores.put(involvedSeatNo, score);
                bestScore = Math.max(bestScore, score);
            }
            int topScore = bestScore;
            candidates = candidates.stream()
                    .filter(seatNo -> scores.get(seatNo) == topScore)
                    .collect(Collectors.toList());
            if (candidates.size() == 1) {
                return candidates.get(0);
            }
            int bestCrewCount = candidates.stream()
                    .mapToInt(seatNo -> Collections.frequency(lairHex.crewSeatNos, seatNo))
                    .max()
                    .orElse(0);
            candidates = candidates.stream()
                    .filter(seatNo -> Collections.frequency(lairHex.crewSeatNos, seatNo) == bestCrewCount)
                    .collect(Collectors.toList());
        }
        if (candidates.isEmpty()) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        return candidates.get(0);
    }

    private void rollFishHaul(State state, int seatNo) {
        verifyPhase(state, "ACTION");
        verifyTurn(state, seatNo);
        if (!state.explorersPiratesRule || state.fishHaulsInSupply <= 0 || state.fishHaulRolledTurnNo == state.turnNo) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        int die = roll();
        state.fishHaulDie = die;
        state.fishHaulRolledTurnNo = state.turnNo;
        Optional<Hex> target = state.hexes.stream()
                .filter(hex -> "FISH".equals(hex.missionType))
                .filter(hex -> hex.discovered)
                .filter(hex -> Objects.equals(hex.numberToken, die))
                .filter(hex -> hex.cargoType == null)
                .filter(hex -> hex.id != state.pirateHexId)
                .findFirst();
        if (target.isEmpty()) {
            addEvent(state, "ROLL_FISH_HAUL", seatNo, null, null, die, null, null, "MISS");
            return;
        }
        Hex fishHex = target.get();
        fishHex.cargoType = "FISH";
        state.fishHaulsInSupply--;
        addEvent(state, "ROLL_FISH_HAUL", seatNo, null, null, die, fishHex.id, null, "FISH");
    }

    private void catchFish(State state, int seatNo, TabletopGameRoomDto.ActionRequest request) {
        verifyPhase(state, "ACTION");
        verifyTurn(state, seatNo);
        if (!state.explorersPiratesRule || request == null || request.getEdgeId() == null || request.getHexId() == null) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        Edge ship = edge(state, request.getEdgeId());
        Hex fishHex = hex(state, request.getHexId());
        if (!Objects.equals(ship.ownerSeatNo, seatNo)
                || !"SHIP".equals(ship.routeType)
                || !canAddEdgeCargo(ship, "FISH")
                || !"FISH".equals(fishHex.missionType)
                || !fishHex.discovered
                || !"FISH".equals(fishHex.cargoType)
                || !ship.hexIds.contains(fishHex.id)) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        fishHex.cargoType = null;
        addEdgeCargo(ship, "FISH");
        addEvent(state, "CATCH_FISH", seatNo, null, ship.id, 1, fishHex.id, null, "FISH");
    }

    private void collectSpice(State state, int seatNo, TabletopGameRoomDto.ActionRequest request) {
        verifyPhase(state, "ACTION");
        verifyTurn(state, seatNo);
        if (!state.explorersPiratesRule || request == null || request.getEdgeId() == null || request.getHexId() == null) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        Edge ship = edge(state, request.getEdgeId());
        Hex spiceHex = hex(state, request.getHexId());
        if (!Objects.equals(ship.ownerSeatNo, seatNo)
                || !"SHIP".equals(ship.routeType)
                || !edgeCargoTypes(ship).contains("CREW")
                || !"SPICE".equals(spiceHex.missionType)
                || !spiceHex.discovered
                || !"SPICE".equals(spiceHex.cargoType)
                || spiceHex.crewSeatNos.contains(seatNo)
                || !ship.hexIds.contains(spiceHex.id)) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        removeEdgeCargo(ship, "CREW");
        if (!canAddEdgeCargo(ship, "SPICE")) {
            addEdgeCargo(ship, "CREW");
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        spiceHex.cargoType = null;
        spiceHex.crewSeatNos.add(seatNo);
        addEdgeCargo(ship, "SPICE");
        addEvent(state, "COLLECT_SPICE", seatNo, null, ship.id, 1, spiceHex.id, null, spiceHex.spiceAdvantageType);
    }

    private void sellResourceForGold(State state, int seatNo, TabletopGameRoomDto.ActionRequest request) {
        verifyPhase(state, "ACTION");
        verifyTurn(state, seatNo);
        if (!state.explorersPiratesRule || request == null) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        PlayerState player = player(state, seatNo);
        int allowance = spiceAdvantageCount(state, seatNo, "FAST_GOLD");
        if (allowance <= 0) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        if (player.fastGoldSalesTurnNo != state.turnNo) {
            player.fastGoldSalesTurnNo = state.turnNo;
            player.fastGoldSalesThisTurn = 0;
        }
        if (player.fastGoldSalesThisTurn >= allowance) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        String resource = normalizeResource(request.getResourceType());
        if (player.resources.getOrDefault(resource, 0) <= 0) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        player.resources.put(resource, player.resources.get(resource) - 1);
        gainGold(player, 1);
        player.fastGoldSalesThisTurn++;
        addEvent(state, "SELL_RESOURCE_FOR_GOLD", seatNo, null, null, 1, null, null, resource);
    }

    private void chaseAwayPirate(State state, int seatNo, TabletopGameRoomDto.ActionRequest request) {
        verifyPhase(state, "ACTION");
        verifyTurn(state, seatNo);
        if (!state.explorersPiratesRule || request == null || request.getHexId() == null) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        int bonusCount = spiceAdvantageCount(state, seatNo, "PIRATE_BONUS");
        Hex targetHex = hex(state, request.getHexId());
        if (bonusCount <= 0
                || !"SEA".equals(targetHex.terrain)
                || targetHex.id == state.pirateHexId
                || !validPirateDestination(state, targetHex)
                || !playerShipTouchesHex(state, seatNo, state.pirateHexId)) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        int die = roll();
        int successThreshold = bonusCount >= 2 ? 4 : 5;
        if (die >= successThreshold) {
            state.pirateHexId = targetHex.id;
            state.pirateOwnerSeatNo = seatNo;
            addEvent(state, "CHASE_AWAY_PIRATE", seatNo, null, null, die, targetHex.id, null, "SUCCESS");
            return;
        }
        addEvent(state, "CHASE_AWAY_PIRATE", seatNo, null, null, die, state.pirateHexId, null, "MISS");
    }

    private void transferCargo(State state, int seatNo, TabletopGameRoomDto.ActionRequest request) {
        verifyPhase(state, "ACTION");
        verifyTurn(state, seatNo);
        if (!state.explorersPiratesRule || request == null || request.getVertexId() == null || request.getEdgeId() == null) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        Vertex harbor = vertex(state, request.getVertexId());
        Edge ship = edge(state, request.getEdgeId());
        if (!Objects.equals(harbor.ownerSeatNo, seatNo)
                || !"HARBOR_SETTLEMENT".equals(harbor.buildingType)
                || !Objects.equals(ship.ownerSeatNo, seatNo)
                || !"SHIP".equals(ship.routeType)
                || !edgeContainsVertex(ship, harbor.id)
                || (vertexCargoTypes(harbor).isEmpty() && edgeCargoTypes(ship).isEmpty())
                || !validCargoTypes(vertexCargoTypes(harbor))
                || !validCargoTypes(edgeCargoTypes(ship))) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        List<String> harborCargo = new ArrayList<>(vertexCargoTypes(harbor));
        List<String> shipCargo = new ArrayList<>(edgeCargoTypes(ship));
        setVertexCargo(harbor, shipCargo);
        setEdgeCargo(ship, harborCargo);
        addEvent(state, "TRANSFER_CARGO", seatNo, harbor.id, ship.id, Math.max(harborCargo.size(), shipCargo.size()), null, null, firstCargoType(shipCargo, harborCargo));
    }

    private void deliverCargo(State state, int seatNo, TabletopGameRoomDto.ActionRequest request) {
        verifyPhase(state, "ACTION");
        verifyTurn(state, seatNo);
        if (!state.explorersPiratesRule || request == null || request.getEdgeId() == null) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        PlayerState player = player(state, seatNo);
        Edge ship = edge(state, request.getEdgeId());
        String cargoType = normalizeDeliverableCargo(request.getResourceType(), edgeCargoTypes(ship));
        if (!Objects.equals(ship.ownerSeatNo, seatNo)
                || !"SHIP".equals(ship.routeType)
                || (!"FISH".equals(cargoType) && !"SPICE".equals(cargoType))
                || !touchesCouncilDock(state, ship, seatNo)) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        removeEdgeCargo(ship, cargoType);
        if ("FISH".equals(cargoType)) {
            player.fishDelivered++;
            state.fishHaulsInSupply = Math.min(EXPLORERS_PIRATES_FISH_SUPPLY, state.fishHaulsInSupply + 1);
        } else {
            player.spiceDelivered++;
        }
        refreshVictoryPoints(state);
        addEvent(state, "DELIVER_CARGO", seatNo, null, ship.id, 1, null, null, cargoType);
        finishIfWinner(state, player);
    }

    private void foundSettlementFromShip(State state, int seatNo, TabletopGameRoomDto.ActionRequest request) {
        verifyPhase(state, "ACTION");
        verifyTurn(state, seatNo);
        if (!state.explorersPiratesRule || request == null || request.getVertexId() == null || request.getEdgeId() == null) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        PlayerState player = player(state, seatNo);
        Edge ship = edge(state, request.getEdgeId());
        Vertex destination = vertex(state, request.getVertexId());
        if (player.remainingSettlements <= 0
                || !Objects.equals(ship.ownerSeatNo, seatNo)
                || !"SHIP".equals(ship.routeType)
                || !edgeCargoTypes(ship).contains("SETTLER")
                || !edgeContainsVertex(ship, destination.id)
                || destination.ownerSeatNo != null
                || destination.knightOwnerSeatNo != null
                || !touchesLandHex(state, destination)
                || !allAdjacentLandHexesDiscovered(state, destination)
                || !distanceRulePasses(state, destination.id)) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        removeEdgeCargo(ship, "SETTLER");
        destination.ownerSeatNo = seatNo;
        destination.buildingType = "SETTLEMENT";
        player.remainingSettlements--;
        player.remainingSettlers++;
        refreshVictoryPoints(state);
        addEvent(state, "FOUND_SETTLEMENT_FROM_SHIP", seatNo, destination.id, ship.id, 1);
        finishIfWinner(state, player);
    }

    private void spendFishMoveRobber(State state, int seatNo) {
        verifyFishermenAction(state, seatNo);
        PlayerState player = player(state, seatNo);
        spendFishermenFish(state, player, FISHERMEN_MOVE_ROBBER_COST);
        state.robberHexId = desertHexId(state);
        addEvent(state, "SPEND_FISH_MOVE_ROBBER", seatNo, null, null, FISHERMEN_MOVE_ROBBER_COST, state.robberHexId, null, "FISH");
    }

    private void spendFishStealResource(State state, int seatNo, Integer targetSeatNo) {
        verifyFishermenAction(state, seatNo);
        if (targetSeatNo == null || targetSeatNo == seatNo) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        PlayerState target = player(state, targetSeatNo);
        if (cardTotal(target) <= 0) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        PlayerState player = player(state, seatNo);
        spendFishermenFish(state, player, FISHERMEN_STEAL_RESOURCE_COST);
        String stolenResource = stealRandomResource(target, player);
        addEvent(state, "SPEND_FISH_STEAL_RESOURCE", seatNo, null, null, FISHERMEN_STEAL_RESOURCE_COST, null, targetSeatNo, stolenResource);
    }

    private void spendFishTakeResource(State state, int seatNo, String resourceType) {
        verifyFishermenAction(state, seatNo);
        PlayerState player = player(state, seatNo);
        String resource = normalizeResource(resourceType);
        spendFishermenFish(state, player, FISHERMEN_TAKE_RESOURCE_COST);
        gainResource(player, resource, 1);
        addEvent(state, "SPEND_FISH_TAKE_RESOURCE", seatNo, null, null, FISHERMEN_TAKE_RESOURCE_COST, null, null, resource);
    }

    private void spendFishBuildRoad(State state, int seatNo, Integer edgeId) {
        verifyFishermenAction(state, seatNo);
        PlayerState player = player(state, seatNo);
        Edge edge = edge(state, edgeId);
        if (player.remainingRoads <= 0
                || edge.ownerSeatNo != null
                || !edgeTouchesBuildableLandHex(state, edge)
                || (state.seafarersRule && isWaterEdge(state, edge))
                || (state.riversRule && edge.bridgeSite)
                || !canBuildRoadAt(state, seatNo, edge)) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        spendFishermenFish(state, player, FISHERMEN_BUILD_ROAD_COST);
        edge.ownerSeatNo = seatNo;
        edge.routeType = "ROAD";
        edge.builtTurnNo = state.turnNo;
        player.remainingRoads--;
        refreshLongestRoad(state);
        refreshVictoryPoints(state);
        addEvent(state, "SPEND_FISH_BUILD_ROAD", seatNo, null, edge.id, FISHERMEN_BUILD_ROAD_COST, null, null, "FISH");
        finishIfWinner(state, player);
    }

    private void spendFishDrawDevelopment(State state, int seatNo) {
        verifyFishermenAction(state, seatNo);
        if (state.citiesKnightsRule || state.explorersPiratesRule || state.developmentDeck.isEmpty()) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        PlayerState player = player(state, seatNo);
        spendFishermenFish(state, player, FISHERMEN_DRAW_DEVELOPMENT_COST);
        DevelopmentCard card = state.developmentDeck.remove(0);
        card.purchasedTurnNo = state.turnNo;
        player.developmentCards.add(card);
        refreshVictoryPoints(state);
        addEvent(state, "SPEND_FISH_DRAW_DEVELOPMENT", seatNo, null, null, FISHERMEN_DRAW_DEVELOPMENT_COST, null, null, card.type);
        finishIfWinner(state, player);
    }

    private void giveOldBoot(State state, int seatNo, Integer targetSeatNo) {
        verifyFishermenAction(state, seatNo);
        PlayerState player = player(state, seatNo);
        if (!player.hasOldBoot || targetSeatNo == null || targetSeatNo == seatNo) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        PlayerState target = player(state, targetSeatNo);
        if (target.publicVictoryPoints < player.publicVictoryPoints || playerHasSoloLead(state, player)) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        player.hasOldBoot = false;
        target.hasOldBoot = true;
        addEvent(state, "GIVE_OLD_BOOT", seatNo, null, null, 0, null, targetSeatNo, "OLD_BOOT");
        finishIfAnyWinner(state);
    }

    private void spendRiverGoldForResource(State state, int seatNo, String resourceType) {
        verifyPhase(state, "ACTION");
        verifyTurn(state, seatNo);
        if (!state.riversRule) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        PlayerState player = player(state, seatNo);
        if (player.riverGoldTradeTurnNo != state.turnNo) {
            player.riverGoldTradeTurnNo = state.turnNo;
            player.riverGoldTradesThisTurn = 0;
        }
        if (player.gold < 2 || player.riverGoldTradesThisTurn >= 2) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        String resource = normalizeResource(resourceType);
        player.gold -= 2;
        player.riverGoldTradesThisTurn++;
        gainResource(player, resource, 1);
        refreshVictoryPoints(state);
        addEvent(state, "SPEND_GOLD_FOR_RESOURCE", seatNo, null, null, 2, null, null, resource);
    }

    private void markPendingCamelPlacement(State state) {
        if (state.caravansRule && state.camelSupply > 0) {
            state.pendingCamelPlacements = Math.max(1, state.pendingCamelPlacements);
        }
    }

    private boolean startCamelBidIfNeeded(State state, int seatNo) {
        if (!state.caravansRule || state.pendingCamelPlacements <= 0 || state.camelSupply <= 0) {
            state.pendingCamelPlacements = 0;
            return false;
        }
        if (state.edges.stream().noneMatch(edge -> isLegalCamelPlacement(state, edge))) {
            state.pendingCamelPlacements = 0;
            return false;
        }
        state.phase = "CAMEL_BID";
        state.camelPlacementTurnSeatNo = seatNo;
        state.camelBidStarterSeatNo = seatNo;
        state.camelBidCurrentSeatNo = seatNo;
        state.camelPlacerSeatNo = 0;
        state.activeSeatNo = seatNo;
        state.camelBids.clear();
        addEvent(state, "CAMEL_BID_START", seatNo, null, null, state.camelSupply);
        return true;
    }

    private void bidCamel(State state, int seatNo, TabletopGameRoomDto.ActionRequest request) {
        verifyPhase(state, "CAMEL_BID");
        if (seatNo != state.camelBidCurrentSeatNo || seatNo != state.activeSeatNo
                || state.camelBids.stream().anyMatch(bid -> bid.seatNo == seatNo)) {
            throw new BusinessLogicException(ExceptionCode.ACCESS_DENIED);
        }
        Map<String, Integer> bidResources = normalizeCamelBid(request == null ? null : request.getResources());
        int bidTotal = bidResources.values().stream().mapToInt(Integer::intValue).sum();
        PlayerState player = player(state, seatNo);
        if (bidTotal > 0) {
            pay(player, bidResources);
        }
        CamelBid bid = new CamelBid();
        bid.seatNo = seatNo;
        bid.wool = bidResources.getOrDefault("WOOL", 0);
        bid.grain = bidResources.getOrDefault("GRAIN", 0);
        bid.total = bidTotal;
        state.camelBids.add(bid);
        addEvent(state, "BID_CAMEL", seatNo, null, null, bidTotal, null, null, "WOOL_GRAIN");
        if (state.camelBids.size() >= state.playerCount) {
            finishCamelBid(state);
            return;
        }
        state.camelBidCurrentSeatNo = nextSeat(seatNo, state.playerCount);
        state.activeSeatNo = state.camelBidCurrentSeatNo;
    }

    private Map<String, Integer> normalizeCamelBid(Map<String, Integer> resources) {
        Map<String, Integer> bid = new LinkedHashMap<>();
        int wool = Math.max(0, Optional.ofNullable(resources).map(map -> map.get("WOOL")).orElse(0));
        int grain = Math.max(0, Optional.ofNullable(resources).map(map -> map.get("GRAIN")).orElse(0));
        if (resources != null) {
            for (Map.Entry<String, Integer> entry : resources.entrySet()) {
                String resource = normalizeResource(entry.getKey());
                int amount = Math.max(0, Optional.ofNullable(entry.getValue()).orElse(0));
                if (!"WOOL".equals(resource) && !"GRAIN".equals(resource) && amount > 0) {
                    throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
                }
            }
        }
        bid.put("WOOL", wool);
        bid.put("GRAIN", grain);
        return bid;
    }

    private void finishCamelBid(State state) {
        int topBid = state.camelBids.stream().mapToInt(bid -> bid.total).max().orElse(0);
        List<CamelBid> leaders = state.camelBids.stream()
                .filter(bid -> bid.total == topBid)
                .collect(Collectors.toList());
        int placerSeatNo = leaders.size() == 1 ? leaders.get(0).seatNo : state.camelBidStarterSeatNo;
        state.camelPlacerSeatNo = placerSeatNo;
        state.camelBidCurrentSeatNo = 0;
        state.phase = "PLACE_CAMEL";
        state.activeSeatNo = placerSeatNo;
        addEvent(state, "CAMEL_PLACER", placerSeatNo, null, null, topBid);
    }

    private void placeCamel(State state, int seatNo, Integer edgeId) {
        verifyPhase(state, "PLACE_CAMEL");
        if (seatNo != state.camelPlacerSeatNo || seatNo != state.activeSeatNo) {
            throw new BusinessLogicException(ExceptionCode.ACCESS_DENIED);
        }
        Edge edge = edge(state, edgeId);
        if (!isLegalCamelPlacement(state, edge)) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        edge.camel = true;
        edge.camelOrder = CARAVANS_CAMEL_SUPPLY - state.camelSupply + 1;
        state.camelSupply--;
        state.pendingCamelPlacements = Math.max(0, state.pendingCamelPlacements - 1);
        refreshLongestRoad(state);
        refreshVictoryPoints(state);
        addEvent(state, "PLACE_CAMEL", seatNo, null, edge.id, edge.camelOrder);
        finishIfAnyWinner(state);
        if ("FINISHED".equals(state.phase)) {
            return;
        }
        int turnSeatNo = state.camelPlacementTurnSeatNo;
        state.camelBids.clear();
        state.camelPlacerSeatNo = 0;
        state.camelBidStarterSeatNo = 0;
        state.camelPlacementTurnSeatNo = 0;
        if (state.pendingCamelPlacements > 0 && startCamelBidIfNeeded(state, turnSeatNo)) {
            return;
        }
        advanceTurnAfterEnd(state, turnSeatNo);
    }

    private TabletopGameRoomDto.ActionRequest botCamelBidRequest(State state, int seatNo) {
        PlayerState player = player(state, seatNo);
        Map<String, Integer> bid = emptyResources();
        int available = player.resources.getOrDefault("WOOL", 0) + player.resources.getOrDefault("GRAIN", 0);
        if (available <= 0) {
            return botFullRequest("BID_CAMEL", null, null, null, null, null, null, null, bid, null);
        }
        int topBid = state.camelBids.stream().mapToInt(item -> item.total).max().orElse(0);
        if (topBid >= available) {
            return botFullRequest("BID_CAMEL", null, null, null, null, null, null, null, bid, null);
        }
        TabletopBotProfile profile = TabletopBotProfile.forSeat("CATAN", seatNo);
        double placementScore = state.edges.stream()
                .filter(edge -> isLegalCamelPlacement(state, edge))
                .mapToDouble(edge -> botCamelPlacementScore(state, seatNo, edge, profile))
                .max()
                .orElse(0.0);
        double bidLine = 0.7 + topBid * (0.85 + profile.patience * 0.45) - profile.opportunism * 0.45;
        bidLine += profile.noise("camel-bid", state.turnNo, state.camelBids.size()) * 0.3;
        int amount = placementScore >= bidLine ? Math.min(available, topBid + 1) : 0;
        int wool = Math.min(player.resources.getOrDefault("WOOL", 0), amount);
        int grain = Math.min(player.resources.getOrDefault("GRAIN", 0), amount - wool);
        bid.put("WOOL", wool);
        bid.put("GRAIN", grain);
        return botFullRequest("BID_CAMEL", null, null, null, null, null, null, null, bid, null);
    }

    private Edge chooseBotCamelEdge(State state, int seatNo) {
        TabletopBotProfile profile = TabletopBotProfile.forSeat("CATAN", seatNo);
        return state.edges.stream()
                .filter(edge -> isLegalCamelPlacement(state, edge))
                .max(Comparator.comparingDouble(edge -> botCamelPlacementScore(state, seatNo, edge, profile)))
                .orElse(null);
    }

    private double botCamelPlacementScore(State state, int seatNo, Edge edge, TabletopBotProfile profile) {
        boolean hasCamel = state.edges.stream().anyMatch(item -> item.camel);
        double score = profile.noise("camel-place", state.turnNo, edge.id) * 0.5;
        if (!hasCamel && state.camelStartEdgeIds.contains(edge.id)) {
            score += 8.0;
        }
        if (edge.ownerSeatNo != null) {
            score += Objects.equals(edge.ownerSeatNo, seatNo)
                    ? 2.0 + profile.opportunism
                    : profile.disruption * 0.7;
        }
        for (Integer vertexId : List.of(edge.vertexAId, edge.vertexBId)) {
            Vertex vertex = vertex(state, vertexId);
            if (Objects.equals(vertex.ownerSeatNo, seatNo)) {
                score += 4.0;
            } else if (vertex.ownerSeatNo != null) {
                score += profile.disruption * 0.8;
            } else if (distanceRulePasses(state, vertex.id)) {
                score += 0.5;
            }
            long ownRoutes = vertex.edgeIds.stream()
                    .map(routeId -> edge(state, routeId))
                    .filter(route -> Objects.equals(route.ownerSeatNo, seatNo))
                    .count();
            score += ownRoutes * (0.9 + profile.opportunism * 0.4);
        }
        if (sharesCamelEndpoint(state, edge)) {
            score += 4.5 + profile.patience;
        }
        return score;
    }

    private boolean sharesCamelEndpoint(State state, Edge edge) {
        return state.edges.stream()
                .filter(item -> item.camel)
                .anyMatch(item -> sharesVertex(edge, item));
    }

    private boolean sharesVertex(Edge first, Edge second) {
        return first.vertexAId == second.vertexAId
                || first.vertexAId == second.vertexBId
                || first.vertexBId == second.vertexAId
                || first.vertexBId == second.vertexBId;
    }

    private boolean isLegalCamelPlacement(State state, Edge edge) {
        if (!state.caravansRule || edge == null || edge.camel || state.camelSupply <= 0) {
            return false;
        }
        boolean hasCamel = state.edges.stream().anyMatch(item -> item.camel);
        Map<Integer, Integer> degreeByVertex = camelDegreeByVertex(state);
        int degreeA = degreeByVertex.getOrDefault(edge.vertexAId, 0);
        int degreeB = degreeByVertex.getOrDefault(edge.vertexBId, 0);
        if (state.camelStartEdgeIds.contains(edge.id) && (!hasCamel || (degreeA == 0 && degreeB == 0))) {
            return true;
        }
        if (!hasCamel || degreeA > 1 || degreeB > 1) {
            return false;
        }
        return degreeA + degreeB > 0 && degreeA + 1 <= 2 && degreeB + 1 <= 2;
    }

    private Map<Integer, Integer> camelDegreeByVertex(State state) {
        Map<Integer, Integer> degreeByVertex = new HashMap<>();
        for (Edge edge : state.edges) {
            if (!edge.camel) {
                continue;
            }
            degreeByVertex.merge(edge.vertexAId, 1, Integer::sum);
            degreeByVertex.merge(edge.vertexBId, 1, Integer::sum);
        }
        return degreeByVertex;
    }

    private void placeBarbarianAttackWave(State state, Integer sourceVertexId) {
        if (!state.barbarianAttackRule || state.barbarianAttackSupply <= 0) {
            return;
        }
        for (int i = 0; i < 3 && state.barbarianAttackSupply > 0; i++) {
            Optional<Hex> target = state.hexes.stream()
                    .filter(hex -> hex.barbarianCoastal)
                    .filter(hex -> hex.barbarianCount < 3)
                    .min(Comparator
                            .comparingInt((Hex hex) -> hex.barbarianCount)
                            .thenComparingInt(hex -> hex.id));
            if (target.isEmpty()) {
                return;
            }
            Hex hex = target.get();
            hex.barbarianCount++;
            hex.barbarianConquered = hex.barbarianCount >= 3;
            state.barbarianAttackSupply--;
            addEvent(state, "BARBARIAN_LANDS", 0, sourceVertexId, null, hex.barbarianCount, hex.id, null, null);
        }
        refreshVictoryPoints(state);
    }

    private void recruitBarbarianKnight(State state, int seatNo, TabletopGameRoomDto.ActionRequest request) {
        verifyPhase(state, "ACTION");
        verifyTurn(state, seatNo);
        if (!state.barbarianAttackRule
                || request == null
                || request.getCardIds() == null
                || request.getCardIds().isEmpty()
                || request.getEdgeId() == null) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        PlayerState player = player(state, seatNo);
        if (player.remainingBarbarianKnights <= 0 || player.devCardPlayedTurnNo == state.turnNo) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        String cardId = request.getCardIds().get(0);
        DevelopmentCard card = player.developmentCards.stream()
                .filter(item -> Objects.equals(item.id, cardId))
                .findFirst()
                .orElseThrow(() -> new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE));
        if (!"KNIGHT".equals(card.type) || card.purchasedTurnNo >= state.turnNo) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        Edge edge = edge(state, request.getEdgeId());
        if (edge.barbarianKnightOwnerSeatNo != null || edge.hexIds.stream().map(hexId -> hex(state, hexId)).noneMatch(hex -> !"SEA".equals(hex.terrain))) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        player.developmentCards.remove(card);
        card.playedTurnNo = state.turnNo;
        state.developmentDiscard.add(card);
        player.devCardPlayedTurnNo = state.turnNo;
        player.remainingBarbarianKnights--;
        edge.barbarianKnightOwnerSeatNo = seatNo;
        addEvent(state, "RECRUIT_BARBARIAN_KNIGHT", seatNo, null, edge.id, 1);
    }

    private void expelBarbarians(State state, int seatNo, Integer hexId) {
        verifyPhase(state, "ACTION");
        verifyTurn(state, seatNo);
        if (!state.barbarianAttackRule) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        Hex hex = hex(state, hexId);
        if (hex.barbarianCount <= 0) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        List<Edge> knightEdges = hex.edgeIds.stream()
                .map(edgeId -> edge(state, edgeId))
                .filter(edge -> edge.barbarianKnightOwnerSeatNo != null)
                .collect(Collectors.toList());
        if (knightEdges.size() <= hex.barbarianCount) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        List<Integer> captors = knightEdges.stream()
                .map(edge -> edge.barbarianKnightOwnerSeatNo)
                .sorted()
                .collect(Collectors.toList());
        int captured = hex.barbarianCount;
        for (int i = 0; i < captured; i++) {
            player(state, captors.get(i % captors.size())).capturedBarbarians++;
        }
        hex.barbarianCount = 0;
        hex.barbarianConquered = false;
        refreshVictoryPoints(state);
        addEvent(state, "EXPEL_BARBARIANS", seatNo, null, null, captured, hex.id, null, null);
        finishIfAnyWinner(state);
    }

    private boolean allAdjacentLandHexesDiscovered(State state, Vertex vertex) {
        return vertex.hexIds.stream()
                .map(hexId -> hex(state, hexId))
                .filter(hex -> !"SEA".equals(hex.terrain))
                .allMatch(hex -> hex.discovered);
    }

    private void upgradeSettlementToCity(State state,
                                         PlayerState player,
                                         Integer vertexId,
                                         Map<String, Integer> cost,
                                         String eventType) {
        Vertex vertex = vertex(state, vertexId);
        if (player.remainingCities <= 0
                || !Objects.equals(vertex.ownerSeatNo, player.seatNo)
                || !"SETTLEMENT".equals(vertex.buildingType)) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        pay(player, cost);
        vertex.buildingType = "CITY";
        player.remainingSettlements++;
        player.remainingCities--;
        refreshVictoryPoints(state);
        addEvent(state, eventType, player.seatNo, vertex.id, null, 0);
        markPendingCamelPlacement(state);
        placeBarbarianAttackWave(state, vertex.id);
    }

    private void maritimeTrade(State state, int seatNo, TabletopGameRoomDto.ActionRequest request) {
        verifyPhase(state, "ACTION");
        verifyTurn(state, seatNo);
        String give = normalizeTradableCard(state, request == null ? null : request.getResourceType());
        String receive = normalizeTradableCard(state, request == null ? null : request.getTargetResourceType());
        if (give.equals(receive)) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        PlayerState player = player(state, seatNo);
        int ratio = bestTradeRatio(state, player, give);
        if (tradableCardCount(player, give) < ratio) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        if (RESOURCE_LABELS.containsKey(receive)) {
            verifyResourceBankAvailability(state, Map.of(receive, 1));
        }
        takeTradableCard(player, give, ratio);
        gainTradableCard(player, receive, 1);
        addEvent(state, "MARITIME_TRADE", seatNo, null, null, ratio);
    }

    private void proposeDomesticTrade(State state, int seatNo, TabletopGameRoomDto.ActionRequest request) {
        verifyPhase(state, "ACTION");
        verifyTurn(state, seatNo);
        if (request == null || request.getTargetSeatNo() == null || request.getTargetSeatNo() == seatNo) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        if (state.pendingDomesticTrade != null) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        PlayerState proposer = player(state, seatNo);
        PlayerState target = player(state, request.getTargetSeatNo());
        Map<String, Integer> offerResources = normalizeResourceCounts(request.getResources());
        Map<String, Integer> requestResources = normalizeResourceCounts(request.getTargetResources());
        if (resourceCountTotal(offerResources) <= 0 || resourceCountTotal(requestResources) <= 0) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        verifyResourceBundleAvailable(proposer, offerResources);

        DomesticTrade trade = new DomesticTrade();
        trade.tradeNo = state.events.size() + 1;
        trade.proposerSeatNo = proposer.seatNo;
        trade.targetSeatNo = target.seatNo;
        trade.offerResources = offerResources;
        trade.requestResources = requestResources;
        state.pendingDomesticTrade = trade;
        addEvent(state, "DOMESTIC_TRADE_PROPOSED", proposer.seatNo, null, null,
                resourceCountTotal(offerResources), null, target.seatNo, domesticTradeSummary(trade));
    }

    private void acceptDomesticTrade(State state, int seatNo) {
        verifyPhase(state, "ACTION");
        DomesticTrade trade = state.pendingDomesticTrade;
        if (trade == null || trade.targetSeatNo != seatNo) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        PlayerState proposer = player(state, trade.proposerSeatNo);
        PlayerState target = player(state, trade.targetSeatNo);
        verifyResourceBundleAvailable(proposer, trade.offerResources);
        verifyResourceBundleAvailable(target, trade.requestResources);
        transferResources(proposer, target, trade.offerResources);
        transferResources(target, proposer, trade.requestResources);
        state.pendingDomesticTrade = null;
        addEvent(state, "DOMESTIC_TRADE_ACCEPTED", proposer.seatNo, null, null,
                resourceCountTotal(trade.requestResources), null, target.seatNo, domesticTradeSummary(trade));
    }

    private void rejectDomesticTrade(State state, int seatNo) {
        verifyPhase(state, "ACTION");
        DomesticTrade trade = state.pendingDomesticTrade;
        if (trade == null || trade.targetSeatNo != seatNo) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        state.pendingDomesticTrade = null;
        addEvent(state, "DOMESTIC_TRADE_REJECTED", trade.proposerSeatNo, null, null, 0, null, seatNo, null);
    }

    private void cancelDomesticTrade(State state, int seatNo) {
        verifyPhase(state, "ACTION");
        DomesticTrade trade = state.pendingDomesticTrade;
        if (trade == null || trade.proposerSeatNo != seatNo) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        state.pendingDomesticTrade = null;
        addEvent(state, "DOMESTIC_TRADE_CANCELLED", seatNo, null, null, 0, null, trade.targetSeatNo, null);
    }

    private void endTurn(State state, int seatNo) {
        verifyPhase(state, "ACTION");
        verifyTurn(state, seatNo);
        if (state.citiesKnightsRule && progressHandSize(player(state, seatNo)) > 4) {
            state.pendingProgressDiscardSeatNos = new ArrayList<>(List.of(seatNo));
            state.pendingProgressDiscardOriginSeatNo = seatNo;
            state.postProgressDiscardPhase = "END_TURN";
            state.phase = "PROGRESS_DISCARD";
            addEvent(state, "PROGRESS_CARD_LIMIT", seatNo, null, null, progressHandSize(player(state, seatNo)));
            return;
        }
        completeEndTurn(state, seatNo);
    }

    private void completeEndTurn(State state, int seatNo) {
        if (startCamelBidIfNeeded(state, seatNo)) {
            return;
        }
        advanceTurnAfterEnd(state, seatNo);
    }

    private void advanceTurnAfterEnd(State state, int seatNo) {
        state.pendingDomesticTrade = null;
        clearMerchantFleet(state, seatNo);
        if (state.pairedTurnRule && seatNo == state.catanianOneSeatNo) {
            state.activeSeatNo = state.catanianTwoSeatNo;
            state.phase = "ACTION";
            state.turnNo++;
            addEvent(state, "END_TURN", seatNo, null, null, 0);
            return;
        }
        if (state.pairedTurnRule) {
            state.catanianOneSeatNo = nextSeat(state.catanianOneSeatNo, state.playerCount);
            state.catanianTwoSeatNo = nextSeat(state.catanianTwoSeatNo, state.playerCount);
            state.activeSeatNo = state.catanianOneSeatNo;
        } else {
            state.activeSeatNo = nextSeat(state.activeSeatNo, state.playerCount);
        }
        state.phase = "ROLL";
        state.dice = List.of();
        state.lastRoll = 0;
        state.turnNo++;
        addEvent(state, "END_TURN", seatNo, null, null, 0);
    }

    private Set<Integer> produceResources(State state, int roll) {
        Set<Integer> producedSeatNos = new HashSet<>();
        Map<String, Map<Integer, Integer>> pendingResourceAwards = new LinkedHashMap<>();
        for (Hex hex : state.hexes) {
            if (!hex.discovered || hex.numberToken == null || hex.numberToken != roll || hex.id == state.robberHexId) {
                continue;
            }
            if (hex.barbarianConquered) {
                continue;
            }
            if ("PIRATE_LAIR".equals(hex.missionType) && !hex.pirateLairCaptured) {
                continue;
            }
            if ("GOLD".equals(hex.terrain)) {
                for (Integer vertexId : hex.vertexIds) {
                    Vertex vertex = vertex(state, vertexId);
                    if (vertex.ownerSeatNo == null) {
                        continue;
                    }
                    int amount = "CITY".equals(vertex.buildingType) ? 2 : 1;
                    if (state.explorersPiratesRule) {
                        gainGold(player(state, vertex.ownerSeatNo), amount);
                        addEvent(state, "GAIN_GOLD", vertex.ownerSeatNo, null, null, amount, hex.id, null, "GOLD_FIELD");
                    } else {
                        addGoldChoice(state, vertex.ownerSeatNo, amount, hex.id);
                        producedSeatNos.add(vertex.ownerSeatNo);
                    }
                }
                continue;
            }
            String resource = RESOURCE_BY_TERRAIN.get(hex.terrain);
            if (resource == null) {
                continue;
            }
            for (Integer vertexId : hex.vertexIds) {
                Vertex vertex = vertex(state, vertexId);
                if (vertex.ownerSeatNo == null) {
                    continue;
                }
                PlayerState owner = player(state, vertex.ownerSeatNo);
                if (state.citiesKnightsRule && "CITY".equals(vertex.buildingType) && COMMODITY_BY_TERRAIN.containsKey(hex.terrain)) {
                    addPendingResourceAward(pendingResourceAwards, owner.seatNo, resource, 1);
                    gainCommodity(owner, COMMODITY_BY_TERRAIN.get(hex.terrain), 1);
                    producedSeatNos.add(owner.seatNo);
                } else {
                    int amount = "CITY".equals(vertex.buildingType) ? 2 : 1;
                    addPendingResourceAward(pendingResourceAwards, owner.seatNo, resource, amount);
                }
            }
        }
        applyPendingResourceAwards(state, pendingResourceAwards, producedSeatNos);
        if (state.explorersPiratesRule && roll != 7) {
            for (PlayerState player : state.players) {
                if (producedSeatNos.contains(player.seatNo)) {
                    continue;
                }
                gainGold(player, 1);
                addEvent(state, "GAIN_GOLD", player.seatNo, null, null, 1, null, null, "NO_RESOURCE_COMPENSATION");
            }
        }
        return producedSeatNos;
    }

    private void addPendingResourceAward(Map<String, Map<Integer, Integer>> pendingResourceAwards,
                                         int seatNo,
                                         String resource,
                                         int amount) {
        if (amount <= 0) {
            return;
        }
        pendingResourceAwards
                .computeIfAbsent(resource, key -> new LinkedHashMap<>())
                .merge(seatNo, amount, Integer::sum);
    }

    private void applyPendingResourceAwards(State state,
                                            Map<String, Map<Integer, Integer>> pendingResourceAwards,
                                            Set<Integer> producedSeatNos) {
        for (Map.Entry<String, Map<Integer, Integer>> resourceAwards : pendingResourceAwards.entrySet()) {
            String resource = resourceAwards.getKey();
            int required = resourceAwards.getValue().values().stream().mapToInt(Integer::intValue).sum();
            if (required > availableResourceCards(state, resource)) {
                addEvent(state, "RESOURCE_SUPPLY_SHORTAGE", state.activeSeatNo, null, null, required, null, null, resource);
                continue;
            }
            for (Map.Entry<Integer, Integer> seatAward : resourceAwards.getValue().entrySet()) {
                gainResource(player(state, seatAward.getKey()), resource, seatAward.getValue());
                producedSeatNos.add(seatAward.getKey());
            }
        }
    }

    private int availableResourceCards(State state, String resource) {
        int inHands = state.players.stream()
                .mapToInt(player -> player.resources.getOrDefault(resource, 0))
                .sum();
        return Math.max(0, RESOURCE_CARD_SUPPLY - inHands);
    }

    private void verifyResourceBankAvailability(State state, Map<String, Integer> resources) {
        for (Map.Entry<String, Integer> entry : resources.entrySet()) {
            if (availableResourceCards(state, entry.getKey()) < entry.getValue()) {
                throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
            }
        }
    }

    private void produceFishermenTokens(State state, int roll) {
        if (!state.fishermenRule) {
            return;
        }
        List<FishermenAward> awards = new ArrayList<>();
        for (FishingGround ground : state.fishingGrounds) {
            if (ground.numberToken != roll) {
                continue;
            }
            for (Integer vertexId : ground.vertexIds) {
                Vertex vertex = vertex(state, vertexId);
                if (vertex.ownerSeatNo == null) {
                    continue;
                }
                PlayerState owner = player(state, vertex.ownerSeatNo);
                int capacity = FISHERMEN_TOKEN_LIMIT - owner.fishermenFishTokenCount;
                if (capacity <= 0) {
                    continue;
                }
                int amount = "CITY".equals(vertex.buildingType) ? 2 : 1;
                awards.add(new FishermenAward(owner.seatNo, Math.min(amount, capacity), ground.id));
            }
        }
        int totalTokensNeeded = awards.stream().mapToInt(FishermenAward::amount).sum();
        if (totalTokensNeeded <= 0) {
            return;
        }
        if (fishermenAvailableTokens(state) < totalTokensNeeded) {
            addEvent(state, "FISHERMEN_EMPTY_SUPPLY", state.activeSeatNo, null, null, totalTokensNeeded);
            return;
        }
        for (FishermenAward award : awards) {
            drawFishermenTokens(state, player(state, award.seatNo()), award.amount(), award.groundId());
        }
    }

    private void produceClothFromVillages(State state, int roll) {
        if (!clothForCatanScenario(state)) {
            return;
        }
        for (ClothVillage village : state.clothVillages) {
            if (village.numberToken != roll || village.connectedSeatNos.isEmpty() || village.supply <= 0) {
                continue;
            }
            int needed = village.connectedSeatNos.size();
            if (village.supply + state.clothVillageGeneralSupply < needed) {
                continue;
            }
            int fromVillage = Math.min(village.supply, needed);
            int fromGeneral = needed - fromVillage;
            village.supply -= fromVillage;
            state.clothVillageGeneralSupply -= fromGeneral;
            for (Integer connectedSeatNo : village.connectedSeatNos) {
                PlayerState player = player(state, connectedSeatNo);
                player.clothBolts++;
                addEvent(state, "CLOTH_PRODUCTION", player.seatNo, village.vertexId, null, 1, null, null, "CLOTH");
            }
        }
        refreshVictoryPoints(state);
        finishIfAnyWinner(state);
        finishIfClothDepleted(state);
    }

    private void addAqueductChoicesIfNeeded(State state, Set<Integer> producedSeatNos) {
        if (!state.citiesKnightsRule || state.lastRoll == 7) {
            return;
        }
        for (PlayerState player : state.players) {
            if (player.cityImprovements.getOrDefault("SCIENCE", 0) < 3 || producedSeatNos.contains(player.seatNo)) {
                continue;
            }
            AqueductChoice choice = new AqueductChoice();
            choice.choiceNo = state.pendingAqueductChoices.size() + 1;
            choice.seatNo = player.seatNo;
            state.pendingAqueductChoices.add(choice);
            addEvent(state, "AQUEDUCT_AVAILABLE", player.seatNo, null, null, 1);
        }
    }

    private void grantStartingResources(State state, int seatNo, Vertex vertex) {
        PlayerState player = player(state, seatNo);
        for (Integer hexId : vertex.hexIds) {
            Hex hex = hex(state, hexId);
            if ("GOLD".equals(hex.terrain)) {
                addGoldChoice(state, seatNo, 1, hex.id);
                continue;
            }
            String resource = RESOURCE_BY_TERRAIN.get(hex.terrain);
            if (resource != null) {
                player.resources.put(resource, player.resources.getOrDefault(resource, 0) + 1);
            }
        }
    }

    private void grantStartingFishIfNeeded(State state, int seatNo, Vertex vertex) {
        if (!state.fishermenRule || !touchesFishingGround(state, vertex)) {
            return;
        }
        drawFishermenTokens(state, player(state, seatNo), 1, null);
    }

    private void addGoldChoice(State state, int seatNo, int amount, int hexId) {
        GoldChoice existing = state.pendingGoldChoices.stream()
                .filter(choice -> choice.seatNo == seatNo)
                .filter(choice -> choice.hexId == hexId)
                .findFirst()
                .orElse(null);
        if (existing != null) {
            existing.amount += amount;
            return;
        }
        GoldChoice choice = new GoldChoice();
        choice.choiceNo = state.pendingGoldChoices.size() + 1;
        choice.seatNo = seatNo;
        choice.amount = amount;
        choice.hexId = hexId;
        state.pendingGoldChoices.add(choice);
    }

    private void resolveCitiesKnightsEvent(State state) {
        if ("BARBARIAN_SHIP".equals(state.eventDie)) {
            advanceBarbarianIfNeeded(state);
            addEvent(state, "CATAN_EVENT_DIE", state.activeSeatNo, null, null, state.redDie, null, null, state.eventDie);
            finishIfAnyWinner(state);
            return;
        }
        String improvementType = state.eventDie;
        if (!CITY_IMPROVEMENT_LABELS.containsKey(improvementType)) {
            return;
        }
        for (PlayerState player : state.players) {
            int level = player.cityImprovements.getOrDefault(improvementType, 0);
            if (progressCardEligible(level, state.redDie)) {
                drawProgressCard(state, player, improvementType);
            }
        }
        addEvent(state, "CATAN_EVENT_DIE", state.activeSeatNo, null, null, state.redDie, null, null, improvementType);
        refreshVictoryPoints(state);
        finishIfAnyWinner(state);
    }

    private boolean progressCardEligible(int improvementLevel, int redDie) {
        if (improvementLevel <= 0) {
            return false;
        }
        if (improvementLevel >= 5) {
            return true;
        }
        return redDie <= improvementLevel + 1;
    }

    private void drawProgressCard(State state, PlayerState player, String improvementType) {
        List<ProgressCard> deck = state.progressDecksByType.computeIfAbsent(improvementType, key -> new ArrayList<>());
        if (deck.isEmpty()) {
            deck.addAll(state.progressDiscardsByType.getOrDefault(improvementType, List.of()));
            state.progressDiscardsByType.put(improvementType, new ArrayList<>());
            if (deck.isEmpty()) {
                return;
            }
            Collections.shuffle(deck);
        }
        ProgressCard card = deck.remove(0);
        card.drawnTurnNo = state.turnNo;
        player.progressCards.add(card);
        addEvent(state, "DRAW_PROGRESS_CARD", player.seatNo, null, null, 0, null, null, improvementType);
    }

    private void setProgressDiscardIfNeeded(State state, boolean includeActivePlayer, String nextPhase) {
        List<Integer> pending = state.players.stream()
                .filter(player -> includeActivePlayer || player.seatNo != state.activeSeatNo)
                .filter(player -> progressHandSize(player) > 4)
                .map(player -> player.seatNo)
                .collect(Collectors.toCollection(ArrayList::new));
        if (pending.isEmpty()) {
            return;
        }
        state.pendingProgressDiscardSeatNos = pending;
        state.pendingProgressDiscardOriginSeatNo = state.activeSeatNo;
        state.postProgressDiscardPhase = nextPhase;
        state.phase = "PROGRESS_DISCARD";
        addEvent(state, "PROGRESS_CARD_LIMIT", state.activeSeatNo, null, null, pending.size());
    }

    private int progressHandSize(PlayerState player) {
        return (int) player.progressCards.stream()
                .filter(card -> !isProgressVictoryPoint(card))
                .count();
    }

    private void verifyCitiesKnights(State state) {
        if (!state.citiesKnightsRule) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
    }

    private boolean hasCity(State state, int seatNo) {
        return state.vertices.stream()
                .anyMatch(vertex -> Objects.equals(vertex.ownerSeatNo, seatNo)
                        && ("CITY".equals(vertex.buildingType) || "METROPOLIS".equals(vertex.buildingType)));
    }

    private void updateMetropolis(State state, PlayerState player, String improvementType) {
        int level = player.cityImprovements.getOrDefault(improvementType, 0);
        if (level < 4) {
            return;
        }
        Integer currentHolder = state.metropolisSeatNosByType.get(improvementType);
        if (currentHolder != null && currentHolder == player.seatNo) {
            return;
        }
        if (currentHolder != null) {
            PlayerState holder = player(state, currentHolder);
            int holderLevel = holder.cityImprovements.getOrDefault(improvementType, 0);
            if (holderLevel >= level) {
                return;
            }
            holder.metropolisTypes.remove(improvementType);
        }
        state.metropolisSeatNosByType.put(improvementType, player.seatNo);
        if (!player.metropolisTypes.contains(improvementType)) {
            player.metropolisTypes.add(improvementType);
        }
    }

    private void advanceBarbarianIfNeeded(State state) {
        if (!state.citiesKnightsRule || "FINISHED".equals(state.phase)) {
            return;
        }
        state.barbarianPosition++;
        if (state.barbarianPosition >= state.barbarianTrackLength) {
            resolveBarbarianAttack(state);
        }
    }

    private void resolveBarbarianAttack(State state) {
        int barbarianStrength = barbarianStrength(state);
        int knightStrength = activeKnightStrength(state);
        if (knightStrength >= barbarianStrength) {
            rewardDefenders(state);
            addEvent(state, "BARBARIAN_DEFENDED", 0, null, null, knightStrength);
        } else {
            pillageWeakestCityOwners(state);
            addEvent(state, "BARBARIAN_RAID", 0, null, null, barbarianStrength);
        }
        deactivateAllKnights(state);
        state.barbarianPosition = 0;
        state.barbarianAttacks++;
        refreshVictoryPoints(state);
    }

    private int barbarianStrength(State state) {
        int cities = 0;
        for (Vertex vertex : state.vertices) {
            if ("CITY".equals(vertex.buildingType) || "METROPOLIS".equals(vertex.buildingType)) {
                cities++;
            }
        }
        return cities;
    }

    private int activeKnightStrength(State state) {
        return state.vertices.stream()
                .filter(vertex -> vertex.knightOwnerSeatNo != null && vertex.knightActive)
                .mapToInt(vertex -> vertex.knightLevel)
                .sum();
    }

    private void rewardDefenders(State state) {
        int best = state.players.stream().mapToInt(player -> activeKnightStrength(state, player.seatNo)).max().orElse(0);
        if (best <= 0) {
            return;
        }
        List<PlayerState> defenders = state.players.stream()
                .filter(player -> activeKnightStrength(state, player.seatNo) == best)
                .collect(Collectors.toList());
        if (defenders.size() == 1) {
            defenders.get(0).defenderPoints++;
        } else {
            state.pendingDefenderProgressSeatNos = orderedSeatNosFromActive(state, defenders.stream()
                    .map(player -> player.seatNo)
                    .collect(Collectors.toSet()));
            state.phase = "DEFENDER_PROGRESS_CHOICE";
            addEvent(state, "DEFENDER_PROGRESS_AVAILABLE", 0, null, null, defenders.size());
        }
    }

    private void chooseDefenderProgressCard(State state, int seatNo, String improvementType) {
        verifyPhase(state, "DEFENDER_PROGRESS_CHOICE");
        if (!state.pendingDefenderProgressSeatNos.contains(seatNo)) {
            throw new BusinessLogicException(ExceptionCode.ACCESS_DENIED);
        }
        PlayerState player = player(state, seatNo);
        String type = normalizeImprovementType(improvementType);
        drawProgressCard(state, player, type);
        state.pendingDefenderProgressSeatNos.remove(Integer.valueOf(seatNo));
        addEvent(state, "CHOOSE_DEFENDER_PROGRESS_CARD", seatNo, null, null, 0, null, null, type);
        if (!state.pendingDefenderProgressSeatNos.isEmpty()) {
            return;
        }
        setProgressDiscardIfNeeded(state, false, "ROLL_RESOLUTION");
        if (!"PROGRESS_DISCARD".equals(state.phase)) {
            resolvePippedDiceResult(state);
        }
    }

    private String chooseBotDefenderImprovement(State state, int seatNo) {
        PlayerState bot = player(state, seatNo);
        TabletopBotProfile profile = TabletopBotProfile.forSeat("CATAN", seatNo);
        return CITY_IMPROVEMENT_LABELS.keySet().stream()
                .max(Comparator.comparingDouble(type -> botDefenderImprovementScore(state, bot, type, profile)))
                .orElse("SCIENCE");
    }

    private double botDefenderImprovementScore(State state,
                                               PlayerState bot,
                                               String improvementType,
                                               TabletopBotProfile profile) {
        int level = bot.cityImprovements.getOrDefault(improvementType, 0);
        double score = profile.noise("defender-progress", state.turnNo, improvementType.hashCode()) * 0.25;
        score += level * (0.7 + profile.patience * 0.25);
        if ("SCIENCE".equals(improvementType)) {
            score += 0.5 + profile.patience * 0.4;
        } else if ("TRADE".equals(improvementType)) {
            score += 0.35 + profile.opportunism * 0.45;
        } else if ("POLITICS".equals(improvementType)) {
            score += 0.35 + profile.disruption * 0.45;
        }
        if (progressHandSize(bot) >= 4) {
            score -= 0.2;
        }
        return score;
    }

    private List<Integer> orderedSeatNosFromActive(State state, Set<Integer> seatNos) {
        List<Integer> ordered = new ArrayList<>();
        int seatNo = state.activeSeatNo;
        for (int i = 0; i < state.playerCount; i++) {
            if (seatNos.contains(seatNo)) {
                ordered.add(seatNo);
            }
            seatNo = nextSeat(seatNo, state.playerCount);
        }
        return ordered;
    }

    private int activeKnightStrength(State state, int seatNo) {
        return state.vertices.stream()
                .filter(vertex -> Objects.equals(vertex.knightOwnerSeatNo, seatNo) && vertex.knightActive)
                .mapToInt(vertex -> vertex.knightLevel)
                .sum();
    }

    private void pillageWeakestCityOwners(State state) {
        List<Integer> strengths = state.players.stream()
                .map(player -> activeKnightStrength(state, player.seatNo))
                .distinct()
                .sorted()
                .collect(Collectors.toList());
        for (Integer strength : strengths) {
            List<PlayerState> targets = state.players.stream()
                    .filter(player -> activeKnightStrength(state, player.seatNo) == strength)
                    .filter(player -> pillageableCityCount(state, player) > 0)
                    .collect(Collectors.toList());
            if (targets.isEmpty()) {
                continue;
            }
            targets.forEach(target -> pillageCity(state, target));
            return;
        }
    }

    private int pillageableCityCount(State state, PlayerState player) {
        int cityCount = (int) state.vertices.stream()
                .filter(vertex -> Objects.equals(vertex.ownerSeatNo, player.seatNo))
                .filter(vertex -> "CITY".equals(vertex.buildingType) || "METROPOLIS".equals(vertex.buildingType))
                .count();
        return Math.max(0, cityCount - player.metropolisTypes.size());
    }

    private void pillageCity(State state, PlayerState target) {
        Vertex city = state.vertices.stream()
                .filter(vertex -> Objects.equals(vertex.ownerSeatNo, target.seatNo))
                .filter(vertex -> "CITY".equals(vertex.buildingType))
                .findFirst()
                .orElse(null);
        if (city == null) {
            return;
        }
        if (city.cityWall) {
            city.cityWall = false;
            target.cityWallCount = Math.max(0, target.cityWallCount - 1);
        }
        city.buildingType = "SETTLEMENT";
        if (target.remainingSettlements > 0) {
            target.remainingSettlements--;
        }
        target.remainingCities++;
        addEvent(state, "BARBARIAN_CITY_PILLAGED", target.seatNo, city.id, null, 1);
    }

    private void deactivateAllKnights(State state) {
        for (Vertex vertex : state.vertices) {
            if (vertex.knightOwnerSeatNo != null) {
                vertex.knightActive = false;
            }
        }
    }

    private void activateAllKnights(State state, int seatNo) {
        for (Vertex vertex : state.vertices) {
            if (Objects.equals(vertex.knightOwnerSeatNo, seatNo)) {
                vertex.knightActive = true;
                vertex.knightActivatedTurnNo = state.turnNo;
            }
        }
    }

    private void smith(State state, int seatNo) {
        PlayerState player = player(state, seatNo);
        List<Vertex> candidates = state.vertices.stream()
                .filter(vertex -> Objects.equals(vertex.knightOwnerSeatNo, seatNo))
                .filter(vertex -> canPromoteKnight(player, vertex))
                .sorted(Comparator.comparingInt((Vertex vertex) -> vertex.knightLevel).thenComparingInt(vertex -> vertex.id))
                .limit(2)
                .collect(Collectors.toList());
        if (candidates.isEmpty()) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        for (Vertex vertex : candidates) {
            vertex.knightLevel++;
        }
        addEvent(state, "PROGRESS_SMITH", seatNo, candidates.get(0).id, null, candidates.size());
    }

    private boolean canPromoteKnight(PlayerState player, Vertex vertex) {
        if (vertex.knightLevel <= 0 || vertex.knightLevel >= 3) {
            return false;
        }
        return vertex.knightLevel < 2 || player.cityImprovements.getOrDefault("POLITICS", 0) >= 3;
    }

    private int productiveHexCount(State state, int seatNo, String terrain) {
        Set<Integer> hexIds = new HashSet<>();
        for (Vertex vertex : state.vertices) {
            if (!Objects.equals(vertex.ownerSeatNo, seatNo)) {
                continue;
            }
            for (Integer hexId : vertex.hexIds) {
                Hex hex = hex(state, hexId);
                if (terrain.equals(hex.terrain)) {
                    hexIds.add(hex.id);
                }
            }
        }
        return hexIds.size();
    }

    private boolean canBuildRoadAt(State state, int seatNo, Edge edge) {
        return canBuildRoadAt(state, seatNo, edge, Set.of());
    }

    private boolean canBuildRoadAt(State state, int seatNo, Edge edge, Set<Integer> plannedEdgeIds) {
        for (Integer vertexId : List.of(edge.vertexAId, edge.vertexBId)) {
            Vertex vertex = vertex(state, vertexId);
            if (Objects.equals(vertex.ownerSeatNo, seatNo)) {
                return true;
            }
            if (vertex.ownerSeatNo != null) {
                continue;
            }
            for (Integer nextEdgeId : vertex.edgeIds) {
                Edge next = edge(state, nextEdgeId);
                if (Objects.equals(next.ownerSeatNo, seatNo) && isRoadLike(next.routeType)) {
                    return true;
                }
                if (plannedEdgeIds.contains(next.id)) {
                    return true;
                }
            }
        }
        return false;
    }

    private boolean canBuildShipAt(State state, int seatNo, Edge edge) {
        if (!isWaterEdge(state, edge) || edge.hexIds.contains(state.pirateHexId)) {
            return false;
        }
        for (Integer vertexId : List.of(edge.vertexAId, edge.vertexBId)) {
            Vertex vertex = vertex(state, vertexId);
            if (Objects.equals(vertex.ownerSeatNo, seatNo)) {
                return true;
            }
            if (vertex.ownerSeatNo != null) {
                continue;
            }
            for (Integer nextEdgeId : vertex.edgeIds) {
                Edge next = edge(state, nextEdgeId);
                if (Objects.equals(next.ownerSeatNo, seatNo) && "SHIP".equals(next.routeType)) {
                    return true;
                }
            }
        }
        return false;
    }

    private boolean isRoadLike(String routeType) {
        return "ROAD".equals(routeType) || "BRIDGE".equals(routeType);
    }

    private boolean isCoastalVertex(State state, Vertex vertex) {
        return vertex.edgeIds.stream()
                .map(edgeId -> edge(state, edgeId))
                .anyMatch(edge -> isWaterEdge(state, edge));
    }

    private boolean touchesLandHex(State state, Vertex vertex) {
        return vertex.hexIds.stream()
                .map(hexId -> hex(state, hexId))
                .anyMatch(hex -> !"SEA".equals(hex.terrain));
    }

    private boolean touchesBuildableLandHex(State state, Vertex vertex) {
        return vertex.hexIds.stream()
                .map(hexId -> hex(state, hexId))
                .anyMatch(hex -> !"SEA".equals(hex.terrain) && !hex.forgottenTribeIsland);
    }

    private boolean edgeTouchesBuildableLandHex(State state, Edge edge) {
        if (edge.hexIds.isEmpty()) {
            return true;
        }
        return edge.hexIds.stream()
                .map(hexId -> hex(state, hexId))
                .anyMatch(hex -> !"SEA".equals(hex.terrain) && !hex.forgottenTribeIsland);
    }

    private boolean touchesForgottenTribeIsland(State state, Edge edge) {
        return edge.hexIds.stream()
                .map(hexId -> hex(state, hexId))
                .anyMatch(hex -> hex.forgottenTribeIsland);
    }

    private int foreignIslandIdAtVertex(State state, Vertex vertex) {
        return vertex.hexIds.stream()
                .map(hexId -> hex(state, hexId))
                .filter(hex -> Boolean.TRUE.equals(hex.foreignIsland))
                .map(hex -> hex.islandId)
                .filter(islandId -> islandId > 0)
                .findFirst()
                .orElse(0);
    }

    private int islandIdAtVertex(State state, Vertex vertex) {
        return vertex.hexIds.stream()
                .map(hexId -> hex(state, hexId))
                .filter(hex -> !"SEA".equals(hex.terrain))
                .map(hex -> hex.islandId)
                .filter(islandId -> islandId > 0)
                .findFirst()
                .orElse(0);
    }

    private void awardForeignIslandBonusIfNeeded(State state, PlayerState player, Vertex vertex) {
        if (!state.seafarersRule || state.explorersPiratesRule) {
            return;
        }
        int islandId = fourIslandsScenario(state) ? islandIdAtVertex(state, vertex) : foreignIslandIdAtVertex(state, vertex);
        if (islandId == 0 || player.settledForeignIslandIds.contains(islandId)) {
            return;
        }
        if (fourIslandsScenario(state) && player.homeIslandIds.contains(islandId)) {
            return;
        }
        player.settledForeignIslandIds.add(islandId);
        player.specialVictoryPoints += FOREIGN_ISLAND_BONUS_POINTS;
        addEvent(state, "FOREIGN_ISLAND_BONUS", player.seatNo, vertex.id, null, FOREIGN_ISLAND_BONUS_POINTS);
    }

    private boolean claimForgottenTribeGift(State state, int seatNo, Edge edge) {
        if (!forgottenTribeScenario(state)
                || edge.forgottenTribeGiftType == null
                || edge.forgottenTribeGiftClaimedSeatNo != null) {
            return false;
        }
        PlayerState player = player(state, seatNo);
        edge.forgottenTribeGiftClaimedSeatNo = seatNo;
        player.forgottenTribeGiftsClaimed++;
        if ("VICTORY_POINT".equals(edge.forgottenTribeGiftType)) {
            player.forgottenTribeVictoryPoints++;
            addEvent(state, "FORGOTTEN_TRIBE_GIFT", seatNo, null, edge.id, 1, null, null, "VICTORY_POINT");
            return true;
        }
        if ("DEVELOPMENT_CARD".equals(edge.forgottenTribeGiftType)) {
            if (!state.developmentDeck.isEmpty()) {
                DevelopmentCard card = state.developmentDeck.remove(0);
                card.purchasedTurnNo = state.turnNo;
                player.developmentCards.add(card);
            }
            addEvent(state, "FORGOTTEN_TRIBE_GIFT", seatNo, null, edge.id, 1, null, null, "DEVELOPMENT_CARD");
            return true;
        }
        if ("HARBOR".equals(edge.forgottenTribeGiftType)) {
            String portType = edge.forgottenTribeGiftPortType == null ? "ANY" : edge.forgottenTribeGiftPortType;
            if (!placeForgottenTribeHarbor(state, player, portType)) {
                player.pendingForgottenTribePortTypes.add(portType);
            }
            addEvent(state, "FORGOTTEN_TRIBE_GIFT", seatNo, null, edge.id, 1, null, null, portType);
            return true;
        }
        return false;
    }

    private boolean placeForgottenTribeHarbor(State state, PlayerState player, String portType) {
        Optional<Vertex> target = state.vertices.stream()
                .filter(vertex -> Objects.equals(vertex.ownerSeatNo, player.seatNo))
                .filter(vertex -> vertex.portType == null)
                .filter(vertex -> touchesBuildableLandHex(state, vertex))
                .filter(vertex -> isCoastalVertex(state, vertex))
                .min(Comparator.comparingInt((Vertex vertex) -> vertex.edgeIds.size()).thenComparingInt(vertex -> vertex.id));
        if (target.isEmpty()) {
            return false;
        }
        target.get().portType = portType;
        addEvent(state, "FORGOTTEN_TRIBE_HARBOR", player.seatNo, target.get().id, null, 1, null, null, portType);
        return true;
    }

    private void placePendingForgottenTribeHarbors(State state, PlayerState player) {
        if (!forgottenTribeScenario(state) || player.pendingForgottenTribePortTypes.isEmpty()) {
            return;
        }
        List<String> remaining = new ArrayList<>();
        for (String portType : player.pendingForgottenTribePortTypes) {
            if (!placeForgottenTribeHarbor(state, player, portType)) {
                remaining.add(portType);
            }
        }
        player.pendingForgottenTribePortTypes = remaining;
    }

    private boolean connectClothVillagesFromEdge(State state, int seatNo, Edge edge) {
        if (!clothForCatanScenario(state) || !"SHIP".equals(edge.routeType)) {
            return false;
        }
        boolean connected = false;
        for (Integer vertexId : List.of(edge.vertexAId, edge.vertexBId)) {
            Optional<ClothVillage> village = clothVillageAtVertex(state, vertexId);
            if (village.isEmpty()
                    || village.get().connectedSeatNos.contains(seatNo)
                    || !clothVillageConnectedToOwnSettlement(state, seatNo, vertexId)) {
                continue;
            }
            village.get().connectedSeatNos.add(seatNo);
            PlayerState player = player(state, seatNo);
            if (!player.connectedClothVillageIds.contains(village.get().id)) {
                player.connectedClothVillageIds.add(village.get().id);
            }
            player.clothVillagesConnected = player.connectedClothVillageIds.size();
            markClothRouteClosed(state, seatNo, vertexId);
            awardClothFromVillage(state, player, village.get(), "CLOTH_TRADE_START");
            connected = true;
        }
        if (connected) {
            refreshVictoryPoints(state);
            finishIfClothDepleted(state);
        }
        return connected;
    }

    private Optional<ClothVillage> clothVillageAtVertex(State state, int vertexId) {
        return state.clothVillages.stream()
                .filter(village -> village.vertexId == vertexId)
                .findFirst();
    }

    private boolean clothVillageConnectedToOwnSettlement(State state, int seatNo, int villageVertexId) {
        Set<Integer> visitedVertices = new HashSet<>();
        List<Integer> frontier = new ArrayList<>(List.of(villageVertexId));
        while (!frontier.isEmpty()) {
            int currentId = frontier.remove(0);
            if (!visitedVertices.add(currentId)) {
                continue;
            }
            Vertex current = vertex(state, currentId);
            if (Objects.equals(current.ownerSeatNo, seatNo)) {
                return true;
            }
            for (Integer edgeId : current.edgeIds) {
                Edge edge = edge(state, edgeId);
                if (!Objects.equals(edge.ownerSeatNo, seatNo) || !"SHIP".equals(edge.routeType)) {
                    continue;
                }
                int nextId = edge.vertexAId == currentId ? edge.vertexBId : edge.vertexAId;
                if (!visitedVertices.contains(nextId)) {
                    frontier.add(nextId);
                }
            }
        }
        return false;
    }

    private void markClothRouteClosed(State state, int seatNo, int villageVertexId) {
        Set<Integer> visitedVertices = new HashSet<>();
        Set<Integer> visitedEdges = new HashSet<>();
        List<Integer> frontier = new ArrayList<>(List.of(villageVertexId));
        while (!frontier.isEmpty()) {
            int currentId = frontier.remove(0);
            if (!visitedVertices.add(currentId)) {
                continue;
            }
            Vertex current = vertex(state, currentId);
            for (Integer edgeId : current.edgeIds) {
                if (!visitedEdges.add(edgeId)) {
                    continue;
                }
                Edge edge = edge(state, edgeId);
                if (!Objects.equals(edge.ownerSeatNo, seatNo) || !"SHIP".equals(edge.routeType)) {
                    continue;
                }
                edge.clothRouteClosed = true;
                int nextId = edge.vertexAId == currentId ? edge.vertexBId : edge.vertexAId;
                if (!visitedVertices.contains(nextId)) {
                    frontier.add(nextId);
                }
            }
        }
    }

    private void awardClothFromVillage(State state, PlayerState player, ClothVillage village, String eventType) {
        if (village.supply <= 0) {
            return;
        }
        village.supply--;
        player.clothBolts++;
        addEvent(state, eventType, player.seatNo, village.vertexId, null, 1, null, null, "CLOTH");
    }

    private void awardRiverGoldForSetup(State state, PlayerState player, Vertex vertex, Edge edge) {
        if (!state.riversRule) {
            return;
        }
        int gold = riverGoldForSettlement(state, vertex) + riverGoldForRoad(state, edge);
        if (gold <= 0) {
            return;
        }
        gainGold(player, gold);
        addEvent(state, "RIVER_GOLD", player.seatNo, vertex.id, edge.id, gold, null, null, "RIVER");
    }

    private void awardRiverGoldForSettlement(State state, PlayerState player, Vertex vertex) {
        int gold = riverGoldForSettlement(state, vertex);
        if (gold <= 0) {
            return;
        }
        gainGold(player, gold);
        addEvent(state, "RIVER_GOLD", player.seatNo, vertex.id, null, gold, null, null, "RIVER");
    }

    private void awardRiverGoldForRoad(State state, PlayerState player, Edge edge) {
        int gold = riverGoldForRoad(state, edge);
        if (gold <= 0) {
            return;
        }
        gainGold(player, gold);
        addEvent(state, "RIVER_GOLD", player.seatNo, null, edge.id, gold, null, null, "RIVER");
    }

    private int riverGoldForSettlement(State state, Vertex vertex) {
        return state.riversRule && touchesRiverHex(state, vertex) ? 1 : 0;
    }

    private int riverGoldForRoad(State state, Edge edge) {
        return state.riversRule && touchesRiverHex(state, edge) ? 1 : 0;
    }

    private boolean touchesRiverHex(State state, Vertex vertex) {
        return vertex.hexIds.stream()
                .map(hexId -> hex(state, hexId))
                .anyMatch(hex -> hex.riverTile);
    }

    private boolean touchesRiverHex(State state, Edge edge) {
        return edge.hexIds.stream()
                .map(hexId -> hex(state, hexId))
                .anyMatch(hex -> hex.riverTile);
    }

    private boolean touchesOwnRoad(State state, int seatNo, int vertexId) {
        Vertex vertex = vertex(state, vertexId);
        return vertex.edgeIds.stream()
                .map(edgeId -> edge(state, edgeId))
                .anyMatch(edge -> Objects.equals(edge.ownerSeatNo, seatNo));
    }

    private boolean isOpenRoad(State state, int seatNo, Edge road) {
        for (Integer vertexId : List.of(road.vertexAId, road.vertexBId)) {
            Vertex vertex = vertex(state, vertexId);
            if (Objects.equals(vertex.ownerSeatNo, seatNo)) {
                continue;
            }
            long ownRoads = vertex.edgeIds.stream()
                    .map(edgeId -> edge(state, edgeId))
                    .filter(edge -> Objects.equals(edge.ownerSeatNo, seatNo))
                    .filter(edge -> "ROAD".equals(edge.routeType))
                    .count();
            if (ownRoads <= 1) {
                return true;
            }
        }
        return false;
    }

    private boolean distanceRulePasses(State state, int vertexId) {
        Vertex vertex = vertex(state, vertexId);
        for (Integer neighborId : vertex.adjacentVertexIds) {
            Vertex neighbor = vertex(state, neighborId);
            if (neighbor.ownerSeatNo != null || neighbor.knightOwnerSeatNo != null) {
                return false;
            }
        }
        return true;
    }

    private void refreshVictoryPoints(State state) {
        refreshStrongestPorts(state);
        refreshExplorersPiratesMissions(state);
        refreshRiversAwards(state);
        refreshCaravanAwards(state);
        refreshBarbarianAttackAwards(state);
        for (PlayerState player : state.players) {
            int points = 0;
            for (Vertex vertex : state.vertices) {
                if (Objects.equals(vertex.ownerSeatNo, player.seatNo)) {
                    if (buildingSuppressedByBarbarians(state, vertex)) {
                        continue;
                    }
                    points += "CITY".equals(vertex.buildingType) || "HARBOR_SETTLEMENT".equals(vertex.buildingType) ? 2 : 1;
                }
            }
            if (!state.explorersPiratesRule && player.hasLongestRoad) {
                points += 2;
            }
            if (state.tradersBarbariansRule && player.hasStrongestPorts) {
                points += 2;
            }
            if (!state.citiesKnightsRule && !state.explorersPiratesRule && player.hasLargestArmy) {
                points += 2;
            }
            if (state.merchantSeatNo == player.seatNo) {
                points += 1;
            }
            if (player.richestSettler) {
                points += 1;
            }
            if (player.poorSettler) {
                points -= 2;
            }
            points += player.defenderPoints;
            points += player.caravanVictoryPoints;
            points += player.barbarianAttackVictoryPoints;
            points += player.missionVictoryPoints;
            points += player.specialVictoryPoints;
            points += player.forgottenTribeVictoryPoints;
            player.clothVictoryPoints = player.clothBolts / 2;
            points += player.clothVictoryPoints;
            points += player.metropolisTypes.size() * 2;
            points += (int) player.progressCards.stream()
                    .filter(this::isProgressVictoryPoint)
                    .count();
            player.developmentVictoryPoints = (int) player.developmentCards.stream()
                    .filter(card -> "VICTORY_POINT".equals(card.type))
                    .count();
            player.publicVictoryPoints = points;
            player.victoryPoints = points + player.developmentVictoryPoints;
        }
    }

    private void refreshExplorersPiratesMissions(State state) {
        if (!state.explorersPiratesRule) {
            return;
        }
        state.players.forEach(player -> {
            player.bestFisher = false;
            player.greatestSpiceMerchant = false;
            player.greatestPirateScourge = false;
            player.fishMissionVictoryPoints = Math.min(EXPLORERS_PIRATES_MISSION_TRACK_MAX, player.fishDelivered);
            player.spiceMissionVictoryPoints = Math.min(EXPLORERS_PIRATES_MISSION_TRACK_MAX, player.spiceDelivered);
            player.pirateMissionVictoryPoints = Math.min(EXPLORERS_PIRATES_MISSION_TRACK_MAX, player.pirateLairsCaptured);
        });
        uniqueMissionLeader(state, true).ifPresent(player -> player.bestFisher = true);
        uniqueMissionLeader(state, false).ifPresent(player -> player.greatestSpiceMerchant = true);
        uniquePirateMissionLeader(state).ifPresent(player -> player.greatestPirateScourge = true);
        state.players.forEach(player -> player.missionVictoryPoints = player.fishMissionVictoryPoints
                + player.spiceMissionVictoryPoints
                + player.pirateMissionVictoryPoints
                + (player.bestFisher ? 1 : 0)
                + (player.greatestSpiceMerchant ? 1 : 0)
                + (player.greatestPirateScourge ? 1 : 0));
    }

    private Optional<PlayerState> uniqueMissionLeader(State state, boolean fishMission) {
        int top = state.players.stream()
                .mapToInt(player -> fishMission ? player.fishDelivered : player.spiceDelivered)
                .max()
                .orElse(0);
        if (top <= 0) {
            return Optional.empty();
        }
        List<PlayerState> leaders = state.players.stream()
                .filter(player -> (fishMission ? player.fishDelivered : player.spiceDelivered) == top)
                .collect(Collectors.toList());
        return leaders.size() == 1 ? Optional.of(leaders.get(0)) : Optional.empty();
    }

    private Optional<PlayerState> uniquePirateMissionLeader(State state) {
        int top = state.players.stream()
                .mapToInt(player -> player.pirateLairsCaptured)
                .max()
                .orElse(0);
        if (top <= 0) {
            return Optional.empty();
        }
        List<PlayerState> leaders = state.players.stream()
                .filter(player -> player.pirateLairsCaptured == top)
                .collect(Collectors.toList());
        return leaders.size() == 1 ? Optional.of(leaders.get(0)) : Optional.empty();
    }

    private void finishIfWinner(State state, PlayerState player) {
        if (player.victoryPoints >= winningPointsFor(state, player)) {
            state.phase = "FINISHED";
            state.winnerSeatNo = player.seatNo;
        }
    }

    private int winningPointsFor(State state, PlayerState player) {
        return state.winningPoints + (state.fishermenRule && player.hasOldBoot ? 1 : 0);
    }

    private boolean isProgressVictoryPoint(ProgressCard card) {
        return card != null && ("PRINTER".equals(card.type) || "CONSTITUTION".equals(card.type));
    }

    private void finishIfAnyWinner(State state) {
        for (PlayerState player : state.players) {
            if (player.victoryPoints >= winningPointsFor(state, player)) {
                state.phase = "FINISHED";
                state.winnerSeatNo = player.seatNo;
                return;
            }
        }
    }

    private void finishIfClothDepleted(State state) {
        if (!clothForCatanScenario(state) || "FINISHED".equals(state.phase)) {
            return;
        }
        long villagesWithCloth = state.clothVillages.stream()
                .filter(village -> village.supply > 0)
                .count();
        if (villagesWithCloth > CLOTH_DEPLETION_ENDING_THRESHOLD) {
            return;
        }
        refreshVictoryPoints(state);
        state.players.stream()
                .max(Comparator.comparingInt((PlayerState player) -> player.victoryPoints)
                        .thenComparingInt(player -> player.clothBolts)
                        .thenComparingInt(player -> player.publicVictoryPoints))
                .ifPresent(winner -> {
                    state.phase = "FINISHED";
                    state.winnerSeatNo = winner.seatNo;
                    addEvent(state, "CLOTH_DEPLETION_FINISH", winner.seatNo, null, null, winner.victoryPoints);
                });
    }

    private void pay(PlayerState player, Map<String, Integer> cost) {
        for (Map.Entry<String, Integer> entry : cost.entrySet()) {
            if (player.resources.getOrDefault(entry.getKey(), 0) < entry.getValue()) {
                throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
            }
        }
        for (Map.Entry<String, Integer> entry : cost.entrySet()) {
            player.resources.put(entry.getKey(), player.resources.get(entry.getKey()) - entry.getValue());
        }
    }

    private void gainResource(PlayerState player, String resource, int amount) {
        player.resources.put(resource, player.resources.getOrDefault(resource, 0) + amount);
    }

    private void gainCommodity(PlayerState player, String commodity, int amount) {
        player.commodities.put(commodity, player.commodities.getOrDefault(commodity, 0) + amount);
    }

    private void gainGold(PlayerState player, int amount) {
        player.gold += amount;
    }

    private int resourceTotal(PlayerState player) {
        return player.resources.values().stream().mapToInt(Integer::intValue).sum();
    }

    private int commodityTotal(PlayerState player) {
        return player.commodities.values().stream().mapToInt(Integer::intValue).sum();
    }

    private int cardTotal(PlayerState player) {
        return resourceTotal(player) + commodityTotal(player);
    }

    private int discardLimit(PlayerState player) {
        return 7 + player.cityWallCount * 2;
    }

    private void verifyFishermenAction(State state, int seatNo) {
        verifyPhase(state, "ACTION");
        verifyTurn(state, seatNo);
        if (!state.fishermenRule) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
    }

    private void spendFishermenFish(State state, PlayerState player, int cost) {
        List<Integer> tokens = new ArrayList<>(player.fishermenTokens);
        int bestMask = 0;
        int bestTotal = Integer.MAX_VALUE;
        for (int mask = 1; mask < (1 << tokens.size()); mask++) {
            int total = 0;
            for (int index = 0; index < tokens.size(); index++) {
                if ((mask & (1 << index)) != 0) {
                    total += tokens.get(index);
                }
            }
            if (total >= cost && total < bestTotal) {
                bestTotal = total;
                bestMask = mask;
            }
        }
        if (bestMask == 0) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        List<Integer> spent = new ArrayList<>();
        for (int index = tokens.size() - 1; index >= 0; index--) {
            if ((bestMask & (1 << index)) != 0) {
                spent.add(player.fishermenTokens.remove(index));
            }
        }
        state.fishermenTokenDiscard.addAll(spent);
        refreshFishermenCounts(player);
    }

    private void drawFishermenTokens(State state, PlayerState player, int amount, Integer fishingGroundId) {
        for (int i = 0; i < amount; i++) {
            if (player.fishermenFishTokenCount >= FISHERMEN_TOKEN_LIMIT) {
                break;
            }
            if (state.fishermenTokenSupply.isEmpty()) {
                state.fishermenTokenSupply.addAll(state.fishermenTokenDiscard);
                state.fishermenTokenDiscard.clear();
                Collections.shuffle(state.fishermenTokenSupply);
            }
            if (state.fishermenTokenSupply.isEmpty()) {
                return;
            }
            int token = state.fishermenTokenSupply.remove(0);
            if (token == 0) {
                player.hasOldBoot = true;
                addEvent(state, "FISHERMEN_OLD_BOOT", player.seatNo, null, null, 0, fishingGroundId, null, "OLD_BOOT");
                continue;
            }
            player.fishermenTokens.add(token);
            refreshFishermenCounts(player);
            addEvent(state, "FISHERMEN_TOKEN", player.seatNo, null, null, token, fishingGroundId, null, "FISH");
        }
    }

    private int fishermenAvailableTokens(State state) {
        return state.fishermenTokenSupply.size() + state.fishermenTokenDiscard.size();
    }

    private void refreshFishermenCounts(PlayerState player) {
        player.fishermenFishTokenCount = player.fishermenTokens.size();
        player.fishermenFishTotal = player.fishermenTokens.stream().mapToInt(Integer::intValue).sum();
    }

    private boolean touchesFishingGround(State state, Vertex vertex) {
        return state.fishingGrounds.stream()
                .anyMatch(ground -> ground.vertexIds.contains(vertex.id));
    }

    private boolean playerHasSoloLead(State state, PlayerState player) {
        int top = state.players.stream()
                .mapToInt(candidate -> candidate.publicVictoryPoints)
                .max()
                .orElse(0);
        if (player.publicVictoryPoints < top) {
            return false;
        }
        return state.players.stream()
                .filter(candidate -> candidate.publicVictoryPoints == top)
                .count() == 1;
    }

    private Map<String, Integer> normalizeResourceCounts(Map<String, Integer> requestResources) {
        Map<String, Integer> counts = emptyResources();
        if (requestResources == null) {
            return counts;
        }
        for (Map.Entry<String, Integer> entry : requestResources.entrySet()) {
            String resource = normalizeResource(entry.getKey());
            int count = Optional.ofNullable(entry.getValue()).orElse(0);
            if (count < 0) {
                throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
            }
            counts.put(resource, count);
        }
        return counts;
    }

    private int resourceCountTotal(Map<String, Integer> resources) {
        if (resources == null) {
            return 0;
        }
        return resources.values().stream().mapToInt(value -> Math.max(0, Optional.ofNullable(value).orElse(0))).sum();
    }

    private void verifyResourceBundleAvailable(PlayerState player, Map<String, Integer> resources) {
        for (Map.Entry<String, Integer> entry : resources.entrySet()) {
            if (player.resources.getOrDefault(entry.getKey(), 0) < entry.getValue()) {
                throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
            }
        }
    }

    private void transferResources(PlayerState from, PlayerState to, Map<String, Integer> resources) {
        for (Map.Entry<String, Integer> entry : resources.entrySet()) {
            int amount = entry.getValue();
            if (amount <= 0) {
                continue;
            }
            from.resources.put(entry.getKey(), from.resources.getOrDefault(entry.getKey(), 0) - amount);
            to.resources.put(entry.getKey(), to.resources.getOrDefault(entry.getKey(), 0) + amount);
        }
    }

    private String domesticTradeSummary(DomesticTrade trade) {
        return resourceBundleSummary(trade.offerResources) + ">" + resourceBundleSummary(trade.requestResources);
    }

    private String resourceBundleSummary(Map<String, Integer> resources) {
        return resources.entrySet().stream()
                .filter(entry -> entry.getValue() != null && entry.getValue() > 0)
                .map(entry -> entry.getKey() + ":" + entry.getValue())
                .collect(Collectors.joining(","));
    }

    private Map<String, Integer> normalizeCommodityCounts(Map<String, Integer> requestCommodities) {
        Map<String, Integer> counts = emptyCommodities();
        if (requestCommodities == null) {
            return counts;
        }
        for (Map.Entry<String, Integer> entry : requestCommodities.entrySet()) {
            String commodity = normalizeCommodity(entry.getKey());
            int count = Optional.ofNullable(entry.getValue()).orElse(0);
            if (count < 0) {
                throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
            }
            counts.put(commodity, count);
        }
        return counts;
    }

    private void moveRobberAndSteal(State state, int seatNo, Integer hexId, Integer targetSeatNo) {
        Hex hex = hex(state, hexId);
        if ("SEA".equals(hex.terrain) || hex.id == state.robberHexId) {
            if (!state.friendlyRobberRule || !isFriendlyRobberDesertFallback(state, seatNo, hex)) {
                throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
            }
            state.robberHexId = hex.id;
            addEvent(state, "MOVE_ROBBER", seatNo, null, null, hex.id, hex.id, null, "FRIENDLY_ROBBER_DESERT");
            return;
        }
        if (state.friendlyRobberRule && isFriendlyRobberProtectedHex(state, seatNo, hex, false)) {
            if (hasFriendlyRobberValidNonDesertHex(state, seatNo)) {
                throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
            }
            state.robberHexId = desertHexId(state);
            addEvent(state, "MOVE_ROBBER", seatNo, null, null, state.robberHexId, state.robberHexId, null, "FRIENDLY_ROBBER_DESERT");
            return;
        }
        if (clothForCatanScenario(state) && hex.forgottenTribeIsland) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        verifyFriendlyRobberMove(state, seatNo, hex, false);
        List<Integer> eligibleTargets = robberTargets(state, seatNo, hex)
                .stream()
                .filter(target -> stealableTotal(state, player(state, target)) > 0)
                .collect(Collectors.toList());
        Integer actualTarget = null;
        String stolenResource = null;
        if (!eligibleTargets.isEmpty()) {
            if (targetSeatNo == null) {
                if (eligibleTargets.size() != 1) {
                    throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
                }
                actualTarget = eligibleTargets.get(0);
            } else if (eligibleTargets.contains(targetSeatNo)) {
                actualTarget = targetSeatNo;
            } else {
                throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
            }
            stolenResource = stealRandomResourceOrGold(state, player(state, actualTarget), player(state, seatNo));
        } else if (targetSeatNo != null) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        state.robberHexId = hex.id;
        addEvent(state, "MOVE_ROBBER", seatNo, null, null, hex.id, hex.id, actualTarget, stolenResource);
    }

    private void movePirateAndSteal(State state, int seatNo, Integer hexId, Integer targetSeatNo) {
        Hex hex = hex(state, hexId);
        if (!"SEA".equals(hex.terrain) || hex.id == state.pirateHexId) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        if (!validPirateDestination(state, hex)) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        if (clothForCatanScenario(state) && player(state, seatNo).clothVillagesConnected <= 0) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        verifyFriendlyRobberMove(state, seatNo, hex, true);
        List<Integer> eligibleTargets = pirateTargets(state, seatNo, hex)
                .stream()
                .filter(target -> pirateStealableTotal(state, player(state, target)) > 0)
                .collect(Collectors.toList());
        Integer actualTarget = null;
        String stolenResource = null;
        if (!eligibleTargets.isEmpty()) {
            if (targetSeatNo == null) {
                if (eligibleTargets.size() != 1) {
                    throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
                }
                actualTarget = eligibleTargets.get(0);
            } else if (eligibleTargets.contains(targetSeatNo)) {
                actualTarget = targetSeatNo;
            } else {
                throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
            }
            stolenResource = stealRandomResourceGoldOrCloth(state, player(state, actualTarget), player(state, seatNo));
        } else if (targetSeatNo != null) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        if (state.explorersPiratesRule && "FISH".equals(hex.missionType) && "FISH".equals(hex.cargoType)) {
            hex.cargoType = null;
            state.fishHaulsInSupply = Math.min(EXPLORERS_PIRATES_FISH_SUPPLY, state.fishHaulsInSupply + 1);
            addEvent(state, "PIRATE_REMOVED_FISH", seatNo, null, null, 1, hex.id, null, "FISH");
        }
        state.pirateHexId = hex.id;
        state.pirateOwnerSeatNo = seatNo;
        addEvent(state, "MOVE_PIRATE", seatNo, null, null, hex.id, hex.id, actualTarget, stolenResource);
    }

    private void verifyFriendlyRobberMove(State state, int seatNo, Hex hex, boolean pirate) {
        if (!state.friendlyRobberRule) {
            return;
        }
        if (isFriendlyRobberProtectedHex(state, seatNo, hex, pirate)) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
    }

    private boolean isFriendlyRobberDesertFallback(State state, int seatNo, Hex hex) {
        return "DESERT".equals(hex.terrain) && !hasFriendlyRobberValidNonDesertHex(state, seatNo);
    }

    private boolean hasFriendlyRobberValidNonDesertHex(State state, int seatNo) {
        return state.hexes.stream()
                .filter(hex -> !"SEA".equals(hex.terrain))
                .filter(hex -> !"DESERT".equals(hex.terrain))
                .filter(hex -> hex.id != state.robberHexId)
                .anyMatch(hex -> !isFriendlyRobberProtectedHex(state, seatNo, hex, false));
    }

    private boolean isFriendlyRobberProtectedHex(State state, int seatNo, Hex hex, boolean pirate) {
        List<Integer> affectedSeatNos = pirate ? pirateTargets(state, seatNo, hex) : robberTargets(state, seatNo, hex);
        return affectedSeatNos.stream()
                .map(targetSeatNo -> player(state, targetSeatNo))
                .anyMatch(target -> target.publicVictoryPoints <= 2);
    }

    private int desertHexId(State state) {
        return state.hexes.stream()
                .filter(hex -> "DESERT".equals(hex.terrain))
                .map(hex -> hex.id)
                .findFirst()
                .orElse(state.robberHexId);
    }

    private List<Integer> robberTargets(State state, int seatNo, Hex hex) {
        return hex.vertexIds.stream()
                .map(vertexId -> vertex(state, vertexId).ownerSeatNo)
                .filter(Objects::nonNull)
                .filter(ownerSeatNo -> ownerSeatNo != seatNo)
                .distinct()
                .collect(Collectors.toList());
    }

    private List<Integer> pirateTargets(State state, int seatNo, Hex hex) {
        return hex.edgeIds.stream()
                .map(edgeId -> edge(state, edgeId))
                .filter(edge -> "SHIP".equals(edge.routeType))
                .map(edge -> edge.ownerSeatNo)
                .filter(Objects::nonNull)
                .filter(ownerSeatNo -> ownerSeatNo != seatNo)
                .distinct()
                .collect(Collectors.toList());
    }

    private String stealRandomResource(PlayerState target, PlayerState receiver) {
        List<String> resourcePool = new ArrayList<>();
        for (Map.Entry<String, Integer> entry : target.resources.entrySet()) {
            for (int i = 0; i < entry.getValue(); i++) {
                resourcePool.add("R:" + entry.getKey());
            }
        }
        for (Map.Entry<String, Integer> entry : target.commodities.entrySet()) {
            for (int i = 0; i < entry.getValue(); i++) {
                resourcePool.add("C:" + entry.getKey());
            }
        }
        if (resourcePool.isEmpty()) {
            return null;
        }
        String card = resourcePool.get(ThreadLocalRandom.current().nextInt(resourcePool.size()));
        String type = card.substring(2);
        if (card.startsWith("R:")) {
            target.resources.put(type, target.resources.get(type) - 1);
            gainResource(receiver, type, 1);
        } else {
            target.commodities.put(type, target.commodities.get(type) - 1);
            gainCommodity(receiver, type, 1);
        }
        return type;
    }

    private String stealRandomResourceOrGold(State state, PlayerState target, PlayerState receiver) {
        String stolenResource = stealRandomResource(target, receiver);
        if (stolenResource != null || !state.explorersPiratesRule || target.gold <= 0) {
            return stolenResource;
        }
        target.gold--;
        receiver.gold++;
        return "GOLD";
    }

    private String stealRandomResourceGoldOrCloth(State state, PlayerState target, PlayerState receiver) {
        String stolenResource = stealRandomResourceOrGold(state, target, receiver);
        if (stolenResource != null || !clothForCatanScenario(state) || target.clothBolts <= 0) {
            return stolenResource;
        }
        target.clothBolts--;
        receiver.clothBolts++;
        return "CLOTH";
    }

    private int stealableTotal(State state, PlayerState player) {
        return cardTotal(player) + (state.explorersPiratesRule ? Math.max(0, player.gold) : 0);
    }

    private int pirateStealableTotal(State state, PlayerState player) {
        return stealableTotal(state, player) + (clothForCatanScenario(state) ? Math.max(0, player.clothBolts) : 0);
    }

    private void playRoadBuilding(State state, int seatNo, List<Integer> edgeIds) {
        if (edgeIds == null || edgeIds.isEmpty()) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        PlayerState player = player(state, seatNo);
        List<Integer> uniqueEdgeIds = edgeIds.stream()
                .filter(Objects::nonNull)
                .distinct()
                .limit(2)
                .collect(Collectors.toList());
        if (uniqueEdgeIds.isEmpty()) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        if (uniqueEdgeIds.size() > player.remainingRoads) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        Set<Integer> plannedEdgeIds = new HashSet<>();
        for (Integer edgeId : uniqueEdgeIds) {
            if (!canPlaceFreeRoadAt(state, seatNo, edge(state, edgeId), plannedEdgeIds)) {
                throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
            }
            plannedEdgeIds.add(edgeId);
        }
        for (Integer edgeId : uniqueEdgeIds) {
            placeFreeRoad(state, seatNo, edgeId);
        }
        refreshLongestRoad(state);
    }

    private boolean canPlaceFreeRoadAt(State state, int seatNo, Edge edge, Set<Integer> plannedEdgeIds) {
        PlayerState player = player(state, seatNo);
        if (player.remainingRoads <= plannedEdgeIds.size()
                || edge.ownerSeatNo != null
                || !edgeTouchesBuildableLandHex(state, edge)
                || (state.seafarersRule && isWaterEdge(state, edge))
                || (state.riversRule && edge.bridgeSite)) {
            return false;
        }
        return canBuildRoadAt(state, seatNo, edge, plannedEdgeIds);
    }

    private void placeFreeRoad(State state, int seatNo, Integer edgeId) {
        PlayerState player = player(state, seatNo);
        Edge edge = edge(state, edgeId);
        if (player.remainingRoads <= 0
                || edge.ownerSeatNo != null
                || !edgeTouchesBuildableLandHex(state, edge)
                || (state.seafarersRule && isWaterEdge(state, edge))
                || (state.riversRule && edge.bridgeSite)
                || !canBuildRoadAt(state, seatNo, edge)) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        edge.ownerSeatNo = seatNo;
        edge.routeType = "ROAD";
        edge.builtTurnNo = state.turnNo;
        player.remainingRoads--;
        discoverFogIslandsFromEdge(state, seatNo, edge);
        addEvent(state, "BUILD_ROAD", seatNo, null, edge.id, 0);
    }

    private void monopoly(State state, int seatNo, String resource) {
        PlayerState receiver = player(state, seatNo);
        for (PlayerState other : state.players) {
            if (other.seatNo == seatNo) {
                continue;
            }
            int amount = other.resources.getOrDefault(resource, 0);
            if (amount > 0) {
                other.resources.put(resource, 0);
                gainResource(receiver, resource, amount);
            }
        }
    }

    private void resourceMonopoly(State state, int seatNo, String resource, int maxPerPlayer) {
        PlayerState receiver = player(state, seatNo);
        for (PlayerState other : state.players) {
            if (other.seatNo == seatNo) {
                continue;
            }
            int amount = Math.min(maxPerPlayer, other.resources.getOrDefault(resource, 0));
            if (amount > 0) {
                other.resources.put(resource, other.resources.get(resource) - amount);
                gainResource(receiver, resource, amount);
            }
        }
    }

    private void commodityMonopoly(State state, int seatNo, String commodity, int maxPerPlayer) {
        PlayerState receiver = player(state, seatNo);
        for (PlayerState other : state.players) {
            if (other.seatNo == seatNo) {
                continue;
            }
            int amount = Math.min(maxPerPlayer, other.commodities.getOrDefault(commodity, 0));
            if (amount > 0) {
                other.commodities.put(commodity, other.commodities.get(commodity) - amount);
                gainCommodity(receiver, commodity, amount);
            }
        }
    }

    private void bishop(State state, int seatNo, Integer hexId) {
        verifyRobberCanMove(state);
        Hex hex = hex(state, hexId);
        if ("SEA".equals(hex.terrain) || hex.id == state.robberHexId) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        for (Integer targetSeatNo : robberTargets(state, seatNo, hex)) {
            PlayerState target = player(state, targetSeatNo);
            if (cardTotal(target) > 0) {
                stealRandomResource(target, player(state, seatNo));
            }
        }
        state.robberHexId = hex.id;
        addEvent(state, "PROGRESS_BISHOP", seatNo, null, null, 0, hex.id, null, null);
    }

    private void verifyRobberCanMove(State state) {
        if (robberLockedByCitiesKnights(state)) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
    }

    private boolean robberLockedByCitiesKnights(State state) {
        return state.citiesKnightsRule && state.barbarianAttacks <= 0;
    }

    private void commercialHarbor(State state, int seatNo, String offeredResource) {
        PlayerState player = player(state, seatNo);
        String resource = normalizeResource(offeredResource);
        List<Integer> targets = state.players.stream()
                .filter(target -> target.seatNo != seatNo)
                .filter(target -> commodityTotal(target) > 0)
                .map(target -> target.seatNo)
                .collect(Collectors.toCollection(ArrayList::new));
        if (targets.isEmpty()) {
            addEvent(state, "PROGRESS_COMMERCIAL_HARBOR", seatNo, null, null, 0, null, null, resource);
            return;
        }
        if (player.resources.getOrDefault(resource, 0) < targets.size()) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        state.pendingCommercialHarborSeatNo = seatNo;
        state.pendingCommercialHarborResourceType = resource;
        state.pendingCommercialHarborSeatNos = targets;
        state.phase = "COMMERCIAL_HARBOR";
        addEvent(state, "PROGRESS_COMMERCIAL_HARBOR", seatNo, null, null, targets.size(), null, null, resource);
    }

    private void respondCommercialHarbor(State state, int seatNo, String commodityType) {
        verifyPhase(state, "COMMERCIAL_HARBOR");
        if (!state.pendingCommercialHarborSeatNos.contains(seatNo)) {
            throw new BusinessLogicException(ExceptionCode.ACCESS_DENIED);
        }
        String commodity = normalizeCommodity(commodityType);
        PlayerState actor = player(state, state.pendingCommercialHarborSeatNo);
        PlayerState target = player(state, seatNo);
        String resource = state.pendingCommercialHarborResourceType;
        if (actor.resources.getOrDefault(resource, 0) <= 0 || target.commodities.getOrDefault(commodity, 0) <= 0) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        actor.resources.put(resource, actor.resources.get(resource) - 1);
        gainResource(target, resource, 1);
        target.commodities.put(commodity, target.commodities.get(commodity) - 1);
        gainCommodity(actor, commodity, 1);
        state.pendingCommercialHarborSeatNos.remove(Integer.valueOf(seatNo));
        addEvent(state, "COMMERCIAL_HARBOR_EXCHANGE", state.pendingCommercialHarborSeatNo, null, null, 0, null, seatNo, commodity);
        if (state.pendingCommercialHarborSeatNos.isEmpty()) {
            clearCommercialHarbor(state);
            state.phase = "ACTION";
        }
    }

    private String chooseBotCommercialHarborCommodity(State state, int seatNo) {
        PlayerState bot = player(state, seatNo);
        return COMMODITY_LABELS.keySet().stream()
                .filter(commodity -> bot.commodities.getOrDefault(commodity, 0) > 0)
                .min(Comparator.comparingDouble(commodity -> botCommodityKeepScore(state, bot, commodity)))
                .orElse(null);
    }

    private double botCommodityKeepScore(State state, PlayerState bot, String commodity) {
        String improvement = improvementForCommodity(commodity);
        TabletopBotProfile profile = TabletopBotProfile.forSeat("CATAN", bot.seatNo);
        double score = hasCity(state, bot.seatNo) ? 1.0 : 0.25;
        int level = improvement == null ? 0 : bot.cityImprovements.getOrDefault(improvement, 0);
        if (improvement != null && level < 5) {
            score += (5 - level) * (0.25 + profile.patience * 0.1);
        }
        score += bot.commodities.getOrDefault(commodity, 0) <= 1 ? 0.45 : 0.0;
        score += profile.noise("commodity-keep", state.turnNo, commodity.hashCode()) * 0.2;
        return score;
    }

    private String improvementForCommodity(String commodity) {
        return CITY_IMPROVEMENT_COMMODITY.entrySet().stream()
                .filter(entry -> Objects.equals(entry.getValue(), commodity))
                .map(Map.Entry::getKey)
                .findFirst()
                .orElse(null);
    }

    private void clearCommercialHarbor(State state) {
        state.pendingCommercialHarborSeatNo = 0;
        state.pendingCommercialHarborResourceType = null;
        state.pendingCommercialHarborSeatNos = new ArrayList<>();
    }

    private void deserter(State state, int seatNo, Integer targetSeatNo) {
        if (targetSeatNo == null || targetSeatNo == seatNo || knightsOf(state, targetSeatNo).isEmpty()) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        state.pendingDeserterAttackerSeatNo = seatNo;
        state.pendingDeserterTargetSeatNo = targetSeatNo;
        state.pendingDeserterKnightLevel = 0;
        state.pendingDeserterKnightActive = false;
        state.phase = "DESERTER_REMOVE";
        addEvent(state, "PROGRESS_DESERTER", seatNo, null, null, 0, null, targetSeatNo, null);
    }

    private void removeDeserterKnight(State state, int seatNo, Integer vertexId) {
        verifyPhase(state, "DESERTER_REMOVE");
        if (seatNo != state.pendingDeserterTargetSeatNo) {
            throw new BusinessLogicException(ExceptionCode.ACCESS_DENIED);
        }
        Vertex vertex = vertex(state, vertexId);
        if (!Objects.equals(vertex.knightOwnerSeatNo, seatNo)) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        int attackerSeatNo = state.pendingDeserterAttackerSeatNo;
        int knightLevel = vertex.knightLevel;
        boolean knightActive = vertex.knightActive;
        removeKnightFromVertex(state, vertex);
        player(state, seatNo).remainingKnights++;
        state.pendingDeserterKnightLevel = knightLevel;
        state.pendingDeserterKnightActive = knightActive;
        if (canPlacePendingDeserterKnight(state, attackerSeatNo, knightLevel)) {
            state.phase = "DESERTER_PLACE";
        } else {
            clearDeserter(state);
            state.phase = "ACTION";
        }
        addEvent(state, "DESERTER_REMOVE_KNIGHT", seatNo, vertex.id, null, knightLevel, null, attackerSeatNo, null);
    }

    private void placeDeserterKnight(State state, int seatNo, Integer vertexId) {
        verifyPhase(state, "DESERTER_PLACE");
        if (seatNo != state.pendingDeserterAttackerSeatNo) {
            throw new BusinessLogicException(ExceptionCode.ACCESS_DENIED);
        }
        PlayerState player = player(state, seatNo);
        Vertex vertex = vertex(state, vertexId);
        int knightLevel = state.pendingDeserterKnightLevel;
        if (knightLevel <= 0 || !canPlaceDeserterKnightAt(state, seatNo, vertex)) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        vertex.knightOwnerSeatNo = seatNo;
        vertex.knightLevel = knightLevel;
        vertex.knightActive = state.pendingDeserterKnightActive;
        vertex.knightBuiltTurnNo = state.turnNo;
        vertex.knightActivatedTurnNo = vertex.knightActive ? state.turnNo : 0;
        player.remainingKnights--;
        clearDeserter(state);
        state.phase = "ACTION";
        addEvent(state, "DESERTER_PLACE_KNIGHT", seatNo, vertex.id, null, knightLevel);
    }

    private List<Vertex> knightsOf(State state, int seatNo) {
        return state.vertices.stream()
                .filter(vertex -> Objects.equals(vertex.knightOwnerSeatNo, seatNo))
                .collect(Collectors.toList());
    }

    private void removeKnightFromVertex(State state, Vertex vertex) {
        vertex.knightOwnerSeatNo = null;
        vertex.knightLevel = 0;
        vertex.knightActive = false;
        vertex.knightBuiltTurnNo = 0;
        vertex.knightActivatedTurnNo = 0;
    }

    private boolean canPlacePendingDeserterKnight(State state, int seatNo, int knightLevel) {
        return knightLevel > 0
                && player(state, seatNo).remainingKnights > 0
                && state.vertices.stream().anyMatch(vertex -> canPlaceDeserterKnightAt(state, seatNo, vertex));
    }

    private boolean canPlaceDeserterKnightAt(State state, int seatNo, Vertex vertex) {
        return vertex.ownerSeatNo == null
                && vertex.knightOwnerSeatNo == null
                && touchesOwnRoad(state, seatNo, vertex.id);
    }

    private void clearDeserter(State state) {
        state.pendingDeserterAttackerSeatNo = 0;
        state.pendingDeserterTargetSeatNo = 0;
        state.pendingDeserterKnightLevel = 0;
        state.pendingDeserterKnightActive = false;
    }

    private void clearIntrigue(State state) {
        state.pendingIntrigueAttackerSeatNo = 0;
        state.pendingIntrigueTargetSeatNo = 0;
        state.pendingIntrigueSourceVertexId = 0;
        state.pendingIntrigueKnightLevel = 0;
        state.pendingIntrigueKnightActive = false;
    }

    private void clearDisplacedKnight(State state) {
        state.pendingDisplacedKnightAttackerSeatNo = 0;
        state.pendingDisplacedKnightTargetSeatNo = 0;
        state.pendingDisplacedKnightSourceVertexId = 0;
        state.pendingDisplacedKnightLevel = 0;
        state.pendingDisplacedKnightActive = false;
    }

    private void diplomat(State state, int seatNo, List<Integer> edgeIds) {
        if (edgeIds == null || edgeIds.isEmpty() || edgeIds.get(0) == null) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        Edge target = edge(state, edgeIds.get(0));
        Integer ownerSeatNo = target.ownerSeatNo;
        if (ownerSeatNo == null || !"ROAD".equals(target.routeType) || !isOpenRoad(state, ownerSeatNo, target)) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        target.ownerSeatNo = null;
        target.routeType = null;
        target.builtTurnNo = 0;
        player(state, ownerSeatNo).remainingRoads++;
        if (ownerSeatNo == seatNo && edgeIds.size() > 1 && edgeIds.get(1) != null) {
            placeFreeRoad(state, seatNo, edgeIds.get(1));
        }
        refreshLongestRoad(state);
        addEvent(state, "PROGRESS_DIPLOMAT", seatNo, null, target.id, 0);
    }

    private void masterMerchant(State state, int seatNo, Integer targetSeatNo) {
        if (targetSeatNo == null || targetSeatNo == seatNo) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        PlayerState receiver = player(state, seatNo);
        PlayerState target = player(state, targetSeatNo);
        if (target.victoryPoints <= receiver.victoryPoints || cardTotal(target) <= 0) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        state.pendingMasterMerchantAttackerSeatNo = seatNo;
        state.pendingMasterMerchantTargetSeatNo = targetSeatNo;
        state.pendingMasterMerchantCount = Math.min(2, cardTotal(target));
        state.phase = "MASTER_MERCHANT_CHOOSE";
        addEvent(state, "PROGRESS_MASTER_MERCHANT", seatNo, null, null, state.pendingMasterMerchantCount, null, targetSeatNo, null);
    }

    private void chooseMasterMerchantCards(State state, int seatNo, TabletopGameRoomDto.ActionRequest request) {
        verifyPhase(state, "MASTER_MERCHANT_CHOOSE");
        if (seatNo != state.pendingMasterMerchantAttackerSeatNo) {
            throw new BusinessLogicException(ExceptionCode.ACCESS_DENIED);
        }
        PlayerState receiver = player(state, state.pendingMasterMerchantAttackerSeatNo);
        PlayerState target = player(state, state.pendingMasterMerchantTargetSeatNo);
        Map<String, Integer> resources = normalizeResourceCounts(request == null ? null : request.getResources());
        Map<String, Integer> commodities = normalizeCommodityCounts(request == null ? null : request.getCommodities());
        int total = resources.values().stream().mapToInt(Integer::intValue).sum()
                + commodities.values().stream().mapToInt(Integer::intValue).sum();
        int required = Math.min(state.pendingMasterMerchantCount, cardTotal(target));
        if (total != required) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        for (Map.Entry<String, Integer> entry : resources.entrySet()) {
            if (target.resources.getOrDefault(entry.getKey(), 0) < entry.getValue()) {
                throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
            }
        }
        for (Map.Entry<String, Integer> entry : commodities.entrySet()) {
            if (target.commodities.getOrDefault(entry.getKey(), 0) < entry.getValue()) {
                throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
            }
        }
        for (Map.Entry<String, Integer> entry : resources.entrySet()) {
            target.resources.put(entry.getKey(), target.resources.get(entry.getKey()) - entry.getValue());
            gainResource(receiver, entry.getKey(), entry.getValue());
        }
        for (Map.Entry<String, Integer> entry : commodities.entrySet()) {
            target.commodities.put(entry.getKey(), target.commodities.get(entry.getKey()) - entry.getValue());
            gainCommodity(receiver, entry.getKey(), entry.getValue());
        }
        int targetSeatNo = state.pendingMasterMerchantTargetSeatNo;
        clearMasterMerchant(state);
        state.phase = "ACTION";
        addEvent(state, "MASTER_MERCHANT_TAKE", seatNo, null, null, total, null, targetSeatNo, null);
    }

    private void clearMasterMerchant(State state) {
        state.pendingMasterMerchantAttackerSeatNo = 0;
        state.pendingMasterMerchantTargetSeatNo = 0;
        state.pendingMasterMerchantCount = 0;
    }

    private void placeMerchant(State state, int seatNo, Integer hexId) {
        Hex hex = hex(state, hexId);
        String resource = RESOURCE_BY_TERRAIN.get(hex.terrain);
        if (resource == null) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        boolean adjacentOwnBuilding = hex.vertexIds.stream()
                .map(vertexId -> vertex(state, vertexId))
                .anyMatch(vertex -> Objects.equals(vertex.ownerSeatNo, seatNo));
        if (!adjacentOwnBuilding) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        state.merchantSeatNo = seatNo;
        state.merchantHexId = hex.id;
        state.merchantResourceType = resource;
        refreshVictoryPoints(state);
        addEvent(state, "PROGRESS_MERCHANT", seatNo, null, null, 0, hex.id, null, resource);
    }

    private void merchantFleet(State state, int seatNo, String requestedCardType) {
        String cardType = normalizeTradableCard(state, requestedCardType);
        state.merchantFleetSeatNo = seatNo;
        state.merchantFleetCardType = cardType;
        state.merchantFleetTurnNo = state.turnNo;
        addEvent(state, "PROGRESS_MERCHANT_FLEET", seatNo, null, null, 0, null, null, cardType);
    }

    private void spy(State state, int seatNo, Integer targetSeatNo, List<String> cardIds) {
        if (targetSeatNo == null || targetSeatNo == seatNo) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        PlayerState receiver = player(state, seatNo);
        PlayerState target = player(state, targetSeatNo);
        List<ProgressCard> stealableCards = stealableProgressCards(target);
        if (stealableCards.isEmpty()) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        if (cardIds != null && cardIds.size() > 1 && cardIds.get(1) != null) {
            stealSpyProgressCard(state, receiver, target, cardIds.get(1));
            return;
        }
        state.pendingSpyAttackerSeatNo = seatNo;
        state.pendingSpyTargetSeatNo = targetSeatNo;
        state.phase = "SPY_CHOOSE";
        addEvent(state, "PROGRESS_SPY_REVEAL", seatNo, null, null, stealableCards.size(), null, targetSeatNo, null);
    }

    private void chooseSpyProgressCard(State state, int seatNo, TabletopGameRoomDto.ActionRequest request) {
        verifyPhase(state, "SPY_CHOOSE");
        if (seatNo != state.pendingSpyAttackerSeatNo) {
            throw new BusinessLogicException(ExceptionCode.ACCESS_DENIED);
        }
        if (request == null || request.getCardIds() == null || request.getCardIds().isEmpty()) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        PlayerState receiver = player(state, state.pendingSpyAttackerSeatNo);
        PlayerState target = player(state, state.pendingSpyTargetSeatNo);
        stealSpyProgressCard(state, receiver, target, request.getCardIds().get(0));
        state.pendingSpyAttackerSeatNo = 0;
        state.pendingSpyTargetSeatNo = 0;
        state.phase = "ACTION";
        refreshVictoryPoints(state);
        finishIfWinner(state, receiver);
    }

    private void stealSpyProgressCard(State state, PlayerState receiver, PlayerState target, String cardId) {
        ProgressCard stolen = stealableProgressCards(target).stream()
                .filter(card -> Objects.equals(card.id, cardId))
                .findFirst()
                .orElseThrow(() -> new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE));
        target.progressCards.remove(stolen);
        receiver.progressCards.add(stolen);
        addEvent(state, "PROGRESS_SPY", receiver.seatNo, null, null, 1, null, target.seatNo, stolen.type);
    }

    private List<ProgressCard> stealableProgressCards(PlayerState target) {
        return target.progressCards.stream()
                .filter(card -> !isProgressVictoryPoint(card))
                .collect(Collectors.toList());
    }

    private void saboteur(State state, int seatNo) {
        PlayerState attacker = player(state, seatNo);
        state.pendingDiscardSeatNos = state.players.stream()
                .filter(target -> target.seatNo != seatNo)
                .filter(target -> target.victoryPoints >= attacker.victoryPoints)
                .filter(target -> cardTotal(target) / 2 > 0)
                .map(target -> target.seatNo)
                .collect(Collectors.toCollection(ArrayList::new));
        if (!state.pendingDiscardSeatNos.isEmpty()) {
            state.postDiscardPhase = "ACTION";
            state.phase = "DISCARD";
        }
        addEvent(state, "PROGRESS_SABOTEUR", seatNo, null, null, state.pendingDiscardSeatNos.size());
    }

    private void wedding(State state, int seatNo) {
        PlayerState receiver = player(state, seatNo);
        List<Integer> targets = state.players.stream()
                .filter(target -> target.seatNo != seatNo)
                .filter(target -> target.victoryPoints > receiver.victoryPoints)
                .filter(target -> cardTotal(target) > 0)
                .map(target -> target.seatNo)
                .collect(Collectors.toCollection(ArrayList::new));
        if (!targets.isEmpty()) {
            state.pendingWeddingAttackerSeatNo = seatNo;
            state.pendingWeddingSeatNos = targets;
            state.phase = "WEDDING_GIVE";
        }
        addEvent(state, "PROGRESS_WEDDING", seatNo, null, null, targets.size());
    }

    private void respondWeddingCards(State state, int seatNo, TabletopGameRoomDto.ActionRequest request) {
        verifyPhase(state, "WEDDING_GIVE");
        if (!state.pendingWeddingSeatNos.contains(seatNo)) {
            throw new BusinessLogicException(ExceptionCode.ACCESS_DENIED);
        }
        PlayerState receiver = player(state, state.pendingWeddingAttackerSeatNo);
        PlayerState giver = player(state, seatNo);
        Map<String, Integer> resources = normalizeResourceCounts(request == null ? null : request.getResources());
        Map<String, Integer> commodities = normalizeCommodityCounts(request == null ? null : request.getCommodities());
        int required = Math.min(2, cardTotal(giver));
        int total = resources.values().stream().mapToInt(Integer::intValue).sum()
                + commodities.values().stream().mapToInt(Integer::intValue).sum();
        if (total != required) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        for (Map.Entry<String, Integer> entry : resources.entrySet()) {
            if (giver.resources.getOrDefault(entry.getKey(), 0) < entry.getValue()) {
                throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
            }
        }
        for (Map.Entry<String, Integer> entry : commodities.entrySet()) {
            if (giver.commodities.getOrDefault(entry.getKey(), 0) < entry.getValue()) {
                throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
            }
        }
        for (Map.Entry<String, Integer> entry : resources.entrySet()) {
            giver.resources.put(entry.getKey(), giver.resources.get(entry.getKey()) - entry.getValue());
            gainResource(receiver, entry.getKey(), entry.getValue());
        }
        for (Map.Entry<String, Integer> entry : commodities.entrySet()) {
            giver.commodities.put(entry.getKey(), giver.commodities.get(entry.getKey()) - entry.getValue());
            gainCommodity(receiver, entry.getKey(), entry.getValue());
        }
        state.pendingWeddingSeatNos.remove(Integer.valueOf(seatNo));
        addEvent(state, "WEDDING_GIVE_CARDS", state.pendingWeddingAttackerSeatNo, null, null, total, null, seatNo, null);
        if (state.pendingWeddingSeatNos.isEmpty()) {
            clearWedding(state);
            state.phase = "ACTION";
        }
    }

    private TabletopGameRoomDto.ActionRequest botWeddingGiveRequest(State state, int seatNo) {
        PlayerState giver = player(state, seatNo);
        Map<String, Integer> resources = emptyResources();
        Map<String, Integer> commodities = emptyCommodities();
        int required = Math.min(2, cardTotal(giver));
        TabletopBotProfile profile = TabletopBotProfile.forSeat("CATAN", seatNo);
        for (int index = 0; index < required; index++) {
            String selected = null;
            boolean commodity = false;
            double bestScore = Double.MAX_VALUE;
            for (String resource : RESOURCE_LABELS.keySet()) {
                int available = giver.resources.getOrDefault(resource, 0) - resources.getOrDefault(resource, 0);
                if (available <= 0) {
                    continue;
                }
                double score = botCardKeepScore(resource, false)
                        + profile.noise("wedding-resource", state.turnNo, resource.hashCode()) * 0.2;
                if (score < bestScore) {
                    selected = resource;
                    commodity = false;
                    bestScore = score;
                }
            }
            for (String item : COMMODITY_LABELS.keySet()) {
                int available = giver.commodities.getOrDefault(item, 0) - commodities.getOrDefault(item, 0);
                if (available <= 0) {
                    continue;
                }
                double score = botCommodityKeepScore(state, giver, item)
                        + profile.noise("wedding-commodity", state.turnNo, item.hashCode()) * 0.2;
                if (score < bestScore) {
                    selected = item;
                    commodity = true;
                    bestScore = score;
                }
            }
            if (selected == null) {
                break;
            }
            if (commodity) {
                commodities.put(selected, commodities.getOrDefault(selected, 0) + 1);
            } else {
                resources.put(selected, resources.getOrDefault(selected, 0) + 1);
            }
        }
        return botFullRequest("RESPOND_WEDDING_CARDS", null, null, null, null, null, null, null, resources, commodities);
    }

    private Vertex chooseBotKnightDestination(State state, int seatNo, int sourceVertexId, String reason) {
        TabletopBotProfile profile = TabletopBotProfile.forSeat("CATAN", seatNo);
        return displacedKnightDestinations(state, sourceVertexId, seatNo).stream()
                .map(destinationId -> vertex(state, destinationId))
                .max(Comparator.comparingDouble(destination -> botKnightDestinationScore(state, seatNo, destination, reason, profile)))
                .orElse(null);
    }

    private double botKnightDestinationScore(State state,
                                             int seatNo,
                                             Vertex destination,
                                             String reason,
                                             TabletopBotProfile profile) {
        double score = vertexProductionScore(state, destination) * 0.35
                + profile.noise("knight-" + reason, state.turnNo, destination.id) * 0.35;
        long ownRoutes = destination.edgeIds.stream()
                .map(edgeId -> edge(state, edgeId))
                .filter(edge -> Objects.equals(edge.ownerSeatNo, seatNo))
                .count();
        long opponentRoutes = destination.edgeIds.stream()
                .map(edgeId -> edge(state, edgeId))
                .filter(edge -> edge.ownerSeatNo != null && !Objects.equals(edge.ownerSeatNo, seatNo))
                .count();
        score += ownRoutes * (1.1 + profile.opportunism * 0.25);
        score += opponentRoutes * (0.25 + profile.disruption * 0.25);
        for (Integer neighborId : destination.adjacentVertexIds) {
            Vertex neighbor = vertex(state, neighborId);
            if (Objects.equals(neighbor.ownerSeatNo, seatNo)) {
                score += "CITY".equals(neighbor.buildingType) || "METROPOLIS".equals(neighbor.buildingType) ? 1.1 : 0.65;
            } else if (neighbor.ownerSeatNo != null) {
                PlayerState opponent = player(state, neighbor.ownerSeatNo);
                score += 0.25 + Math.max(0, opponent.victoryPoints - player(state, seatNo).victoryPoints) * 0.18;
            }
        }
        if (destination.hexIds.contains(state.robberHexId)) {
            score += 0.45 + profile.disruption * 0.2;
        }
        return score;
    }

    private Vertex chooseBotDeserterKnightToRemove(State state, int seatNo) {
        TabletopBotProfile profile = TabletopBotProfile.forSeat("CATAN", seatNo);
        return knightsOf(state, seatNo).stream()
                .min(Comparator.comparingDouble(vertex -> botKnightKeepScore(state, seatNo, vertex, profile)))
                .orElse(null);
    }

    private double botKnightKeepScore(State state, int seatNo, Vertex knight, TabletopBotProfile profile) {
        double score = knight.knightLevel * (2.0 + profile.patience * 0.35)
                + (knight.knightActive ? 1.0 : 0.15)
                + vertexProductionScore(state, knight) * 0.2
                + profile.noise("knight-keep", state.turnNo, knight.id) * 0.2;
        long ownRoutes = knight.edgeIds.stream()
                .map(edgeId -> edge(state, edgeId))
                .filter(edge -> Objects.equals(edge.ownerSeatNo, seatNo))
                .count();
        score += ownRoutes * 0.55;
        if (knight.hexIds.contains(state.robberHexId)) {
            score += 0.3 + profile.disruption * 0.2;
        }
        return score;
    }

    private Vertex chooseBotDeserterPlacement(State state, int seatNo) {
        TabletopBotProfile profile = TabletopBotProfile.forSeat("CATAN", seatNo);
        return state.vertices.stream()
                .filter(vertex -> canPlaceDeserterKnightAt(state, seatNo, vertex))
                .max(Comparator.comparingDouble(vertex -> botDeserterPlacementScore(state, seatNo, vertex, profile)))
                .orElse(null);
    }

    private double botDeserterPlacementScore(State state, int seatNo, Vertex destination, TabletopBotProfile profile) {
        return botKnightDestinationScore(state, seatNo, destination, "deserter", profile)
                + state.pendingDeserterKnightLevel * 0.35
                + (state.pendingDeserterKnightActive ? 0.45 : 0.0);
    }

    private TabletopGameRoomDto.ActionRequest botMasterMerchantRequest(State state, int seatNo) {
        PlayerState target = player(state, state.pendingMasterMerchantTargetSeatNo);
        Map<String, Integer> resources = emptyResources();
        Map<String, Integer> commodities = emptyCommodities();
        Map<String, Integer> remainingResources = resourceSnapshot(target.resources);
        Map<String, Integer> remainingCommodities = commoditySnapshot(target.commodities);
        int required = Math.min(state.pendingMasterMerchantCount, cardTotal(target));
        TabletopBotProfile profile = TabletopBotProfile.forSeat("CATAN", seatNo);
        for (int index = 0; index < required; index++) {
            String selected = null;
            boolean commodity = false;
            double bestScore = Double.NEGATIVE_INFINITY;
            for (String resource : RESOURCE_LABELS.keySet()) {
                if (remainingResources.getOrDefault(resource, 0) <= 0) {
                    continue;
                }
                double score = botTakeCardScore(state, target, resource, false, profile, index);
                if (score > bestScore) {
                    selected = resource;
                    commodity = false;
                    bestScore = score;
                }
            }
            for (String item : COMMODITY_LABELS.keySet()) {
                if (remainingCommodities.getOrDefault(item, 0) <= 0) {
                    continue;
                }
                double score = botTakeCardScore(state, target, item, true, profile, index);
                if (score > bestScore) {
                    selected = item;
                    commodity = true;
                    bestScore = score;
                }
            }
            if (selected == null) {
                break;
            }
            if (commodity) {
                commodities.put(selected, commodities.getOrDefault(selected, 0) + 1);
                remainingCommodities.put(selected, remainingCommodities.getOrDefault(selected, 0) - 1);
            } else {
                resources.put(selected, resources.getOrDefault(selected, 0) + 1);
                remainingResources.put(selected, remainingResources.getOrDefault(selected, 0) - 1);
            }
        }
        return botFullRequest("CHOOSE_MASTER_MERCHANT_CARDS", null, null, null, null, null, null, null, resources, commodities);
    }

    private Map<String, Integer> commoditySnapshot(Map<String, Integer> source) {
        Map<String, Integer> snapshot = emptyCommodities();
        if (source == null) {
            return snapshot;
        }
        for (String commodity : COMMODITY_LABELS.keySet()) {
            snapshot.put(commodity, Math.max(0, source.getOrDefault(commodity, 0)));
        }
        return snapshot;
    }

    private double botTakeCardScore(State state,
                                    PlayerState target,
                                    String cardType,
                                    boolean commodity,
                                    TabletopBotProfile profile,
                                    int index) {
        double score = commodity
                ? botCommodityKeepScore(state, target, cardType)
                : botCardKeepScore(cardType, false);
        score += Math.max(target.victoryPoints, target.publicVictoryPoints) * 0.12;
        score += profile.noise("master-merchant", state.turnNo + index, cardType.hashCode()) * 0.18;
        if (commodity) {
            score += profile.patience * 0.2;
        } else if ("ORE".equals(cardType) || "GRAIN".equals(cardType)) {
            score += profile.patience * 0.18;
        } else if ("BRICK".equals(cardType) || "LUMBER".equals(cardType)) {
            score += profile.opportunism * 0.18;
        }
        return score;
    }

    private TabletopGameRoomDto.ActionRequest botSpyProgressRequest(State state, int seatNo) {
        PlayerState target = player(state, state.pendingSpyTargetSeatNo);
        TabletopBotProfile profile = TabletopBotProfile.forSeat("CATAN", seatNo);
        ProgressCard card = stealableProgressCards(target).stream()
                .max(Comparator.comparingDouble(item -> botProgressCardStealScore(state, seatNo, item, profile)))
                .orElse(null);
        if (card == null) {
            return null;
        }
        return botFullRequest("CHOOSE_SPY_PROGRESS_CARD", null, null, null, null, List.of(card.id), null, null, null, null);
    }

    private double botProgressCardStealScore(State state, int seatNo, ProgressCard card, TabletopBotProfile profile) {
        double score = profile.noise("spy-progress", state.turnNo, Objects.hashCode(card.id)) * 0.2;
        if ("SCIENCE".equals(card.deckType)) {
            score += 2.0 + profile.patience * 0.45;
        } else if ("TRADE".equals(card.deckType)) {
            score += 1.8 + profile.opportunism * 0.45;
        } else if ("POLITICS".equals(card.deckType)) {
            score += 1.7 + profile.disruption * 0.45;
        }
        if (Set.of("ALCHEMIST", "CRANE", "MEDICINE", "MINING", "IRRIGATION").contains(card.type)) {
            score += 0.75;
        } else if (Set.of("MASTER_MERCHANT", "COMMERCIAL_HARBOR", "RESOURCE_MONOPOLY", "TRADE_MONOPOLY").contains(card.type)) {
            score += 0.85 + profile.opportunism * 0.2;
        } else if (Set.of("DESERTER", "SPY", "SABOTEUR", "WEDDING", "BISHOP").contains(card.type)) {
            score += 0.8 + profile.disruption * 0.2;
        } else if ("SMITH".equals(card.type) && !knightsOf(state, seatNo).isEmpty()) {
            score += 0.55;
        }
        return score;
    }

    private void clearWedding(State state) {
        state.pendingWeddingAttackerSeatNo = 0;
        state.pendingWeddingSeatNos = new ArrayList<>();
    }

    private void stealUpToCards(PlayerState target, PlayerState receiver, int amount) {
        for (int i = 0; i < amount && cardTotal(target) > 0; i++) {
            stealRandomResource(target, receiver);
        }
    }

    private int bestTradeRatio(State state, PlayerState player, String giveResource) {
        int ratio = 4;
        if (state.merchantFleetSeatNo == player.seatNo && giveResource.equals(state.merchantFleetCardType)) {
            ratio = 2;
        }
        if (state.merchantSeatNo == player.seatNo && giveResource.equals(state.merchantResourceType)) {
            ratio = 2;
        }
        for (Vertex vertex : state.vertices) {
            if (!Objects.equals(vertex.ownerSeatNo, player.seatNo) || vertex.portType == null) {
                continue;
            }
            if ("ANY".equals(vertex.portType)) {
                ratio = Math.min(ratio, 3);
            } else if (giveResource.equals(vertex.portType)) {
                ratio = Math.min(ratio, 2);
            }
        }
        return ratio;
    }

    private void clearMerchantFleet(State state, int seatNo) {
        if (state.merchantFleetSeatNo != seatNo) {
            return;
        }
        state.merchantFleetSeatNo = 0;
        state.merchantFleetCardType = null;
        state.merchantFleetTurnNo = 0;
    }

    private void refreshLargestArmy(State state) {
        Optional<PlayerState> leader = state.players.stream()
                .filter(player -> player.playedKnightCount >= 3)
                .max(Comparator.comparingInt(player -> player.playedKnightCount));
        if (leader.isEmpty()) {
            state.currentLargestArmySeatNo = 0;
            state.players.forEach(player -> player.hasLargestArmy = false);
            return;
        }
        PlayerState candidate = leader.get();
        long sameCount = state.players.stream()
                .filter(player -> player.playedKnightCount == candidate.playedKnightCount)
                .count();
        if (sameCount > 1) {
            boolean currentHolderStillTied = state.currentLargestArmySeatNo != 0
                    && player(state, state.currentLargestArmySeatNo).playedKnightCount == candidate.playedKnightCount;
            if (currentHolderStillTied) {
                for (PlayerState player : state.players) {
                    player.hasLargestArmy = player.seatNo == state.currentLargestArmySeatNo;
                }
            } else {
                state.currentLargestArmySeatNo = 0;
                state.players.forEach(player -> player.hasLargestArmy = false);
            }
            return;
        }
        if (state.currentLargestArmySeatNo == 0
                || candidate.seatNo == state.currentLargestArmySeatNo
                || candidate.playedKnightCount > player(state, state.currentLargestArmySeatNo).playedKnightCount) {
            state.currentLargestArmySeatNo = candidate.seatNo;
            for (PlayerState player : state.players) {
                player.hasLargestArmy = player.seatNo == candidate.seatNo;
            }
        }
    }

    private void refreshLongestRoad(State state) {
        for (PlayerState player : state.players) {
            player.longestRoadLength = longestRoadLength(state, player.seatNo);
        }
        if (clothForCatanScenario(state)) {
            state.currentLongestRoadSeatNo = 0;
            state.players.forEach(player -> player.hasLongestRoad = false);
            return;
        }
        Optional<PlayerState> leader = state.players.stream()
                .filter(player -> player.longestRoadLength >= 5)
                .max(Comparator.comparingInt(player -> player.longestRoadLength));
        if (leader.isEmpty()) {
            state.currentLongestRoadSeatNo = 0;
            state.players.forEach(player -> player.hasLongestRoad = false);
            return;
        }
        PlayerState candidate = leader.get();
        long sameCount = state.players.stream()
                .filter(player -> player.longestRoadLength == candidate.longestRoadLength)
                .count();
        if (sameCount > 1) {
            boolean currentHolderStillTied = state.currentLongestRoadSeatNo != 0
                    && player(state, state.currentLongestRoadSeatNo).longestRoadLength == candidate.longestRoadLength;
            if (currentHolderStillTied) {
                for (PlayerState player : state.players) {
                    player.hasLongestRoad = player.seatNo == state.currentLongestRoadSeatNo;
                }
            } else {
                state.currentLongestRoadSeatNo = 0;
                state.players.forEach(player -> player.hasLongestRoad = false);
            }
            return;
        }
        if (state.currentLongestRoadSeatNo == 0
                || candidate.seatNo == state.currentLongestRoadSeatNo
                || candidate.longestRoadLength > player(state, state.currentLongestRoadSeatNo).longestRoadLength) {
            state.currentLongestRoadSeatNo = candidate.seatNo;
            for (PlayerState player : state.players) {
                player.hasLongestRoad = player.seatNo == candidate.seatNo;
            }
        }
    }

    private void refreshStrongestPorts(State state) {
        if (!state.tradersBarbariansRule) {
            return;
        }
        for (PlayerState player : state.players) {
            player.harborPoints = harborPointTotal(state, player.seatNo);
        }
        Optional<PlayerState> leader = state.players.stream()
                .filter(player -> player.harborPoints >= 3)
                .max(Comparator.comparingInt(player -> player.harborPoints));
        if (leader.isEmpty()) {
            state.currentStrongestPortsSeatNo = 0;
            state.players.forEach(player -> player.hasStrongestPorts = false);
            return;
        }
        PlayerState candidate = leader.get();
        long sameCount = state.players.stream()
                .filter(player -> player.harborPoints == candidate.harborPoints)
                .count();
        if (sameCount > 1 && state.currentStrongestPortsSeatNo != candidate.seatNo) {
            return;
        }
        if (state.currentStrongestPortsSeatNo == 0
                || candidate.seatNo == state.currentStrongestPortsSeatNo
                || candidate.harborPoints > player(state, state.currentStrongestPortsSeatNo).harborPoints) {
            state.currentStrongestPortsSeatNo = candidate.seatNo;
            for (PlayerState player : state.players) {
                player.hasStrongestPorts = player.seatNo == candidate.seatNo;
            }
        }
    }

    private void refreshRiversAwards(State state) {
        state.players.forEach(player -> {
            player.richestSettler = false;
            player.poorSettler = false;
        });
        state.currentRichestSettlerSeatNo = 0;
        if (!state.riversRule || "SETUP".equals(state.phase)) {
            return;
        }
        int leastGold = state.players.stream()
                .mapToInt(player -> player.gold)
                .min()
                .orElse(0);
        state.players.stream()
                .filter(player -> player.gold == leastGold)
                .forEach(player -> player.poorSettler = true);
        int mostGold = state.players.stream()
                .mapToInt(player -> player.gold)
                .max()
                .orElse(0);
        List<PlayerState> leaders = state.players.stream()
                .filter(player -> player.gold == mostGold)
                .collect(Collectors.toList());
        if (leaders.size() == 1) {
            PlayerState leader = leaders.get(0);
            leader.richestSettler = true;
            state.currentRichestSettlerSeatNo = leader.seatNo;
        }
    }

    private void refreshCaravanAwards(State state) {
        state.players.forEach(player -> player.caravanVictoryPoints = 0);
        if (!state.caravansRule) {
            return;
        }
        for (Vertex vertex : state.vertices) {
            if (vertex.ownerSeatNo == null) {
                continue;
            }
            long adjacentCamels = vertex.edgeIds.stream()
                    .map(edgeId -> edge(state, edgeId))
                    .filter(edge -> edge.camel)
                    .count();
            if (adjacentCamels >= 2) {
                player(state, vertex.ownerSeatNo).caravanVictoryPoints++;
            }
        }
    }

    private void refreshBarbarianAttackAwards(State state) {
        if (!state.barbarianAttackRule) {
            state.players.forEach(player -> player.barbarianAttackVictoryPoints = 0);
            return;
        }
        state.players.forEach(player -> player.barbarianAttackVictoryPoints = player.capturedBarbarians / 2);
    }

    private boolean buildingSuppressedByBarbarians(State state, Vertex vertex) {
        if (!state.barbarianAttackRule || vertex.ownerSeatNo == null) {
            return false;
        }
        List<Hex> adjacentLandHexes = vertex.hexIds.stream()
                .map(hexId -> hex(state, hexId))
                .filter(hex -> !"SEA".equals(hex.terrain))
                .collect(Collectors.toList());
        return !adjacentLandHexes.isEmpty() && adjacentLandHexes.stream().allMatch(hex -> hex.barbarianConquered);
    }

    private int harborPointTotal(State state, int seatNo) {
        int total = 0;
        for (Vertex vertex : state.vertices) {
            if (!Objects.equals(vertex.ownerSeatNo, seatNo) || vertex.portType == null) {
                continue;
            }
            if (buildingSuppressedByBarbarians(state, vertex)) {
                continue;
            }
            total += "CITY".equals(vertex.buildingType) ? 2 : 1;
        }
        return total;
    }

    private int longestRoadLength(State state, int seatNo) {
        int best = 0;
        for (Vertex vertex : state.vertices) {
            best = Math.max(best, dfsRoad(state, seatNo, vertex.id, new HashSet<>(), 0, null));
        }
        return best;
    }

    private int dfsRoad(State state, int seatNo, int vertexId, Set<Integer> usedEdges, int depth, String previousRouteType) {
        Vertex current = vertex(state, vertexId);
        if (depth > 0 && current.ownerSeatNo != null && current.ownerSeatNo != seatNo) {
            return depth;
        }
        int best = depth;
        for (Integer edgeId : current.edgeIds) {
            if (usedEdges.contains(edgeId)) {
                continue;
            }
            Edge edge = edge(state, edgeId);
            if (!Objects.equals(edge.ownerSeatNo, seatNo)) {
                continue;
            }
            String routeType = normalizedRouteType(edge.routeType);
            if (previousRouteType != null
                    && routeType != null
                    && !previousRouteType.equals(routeType)
                    && !Objects.equals(current.ownerSeatNo, seatNo)) {
                continue;
            }
            usedEdges.add(edgeId);
            int nextVertexId = edge.vertexAId == vertexId ? edge.vertexBId : edge.vertexAId;
            best = Math.max(best, dfsRoad(state, seatNo, nextVertexId, usedEdges, depth + roadLengthForLongestRoute(state, edge), routeType));
            usedEdges.remove(edgeId);
        }
        return best;
    }

    private int roadLengthForLongestRoute(State state, Edge edge) {
        return state.caravansRule && edge.camel ? 2 : 1;
    }

    private String normalizedRouteType(String routeType) {
        return "BRIDGE".equals(routeType) ? "ROAD" : routeType;
    }

    private void assignBaseNumberTokens(State state) {
        if (!"BASE".equals(state.variantCode)) {
            return;
        }
        List<Hex> numberedHexes = state.hexes.stream()
                .filter(hex -> !"SEA".equals(hex.terrain))
                .filter(hex -> !"DESERT".equals(hex.terrain))
                .collect(Collectors.toList());
        if (numberedHexes.size() != BASE_NUMBERS.size()) {
            return;
        }
        List<Integer> tokens = new ArrayList<>(BASE_NUMBERS);
        Collections.shuffle(tokens);
        List<Integer> assigned = new ArrayList<>(Collections.nCopies(numberedHexes.size(), null));
        Map<Integer, Integer> indexByHexId = new HashMap<>();
        for (int index = 0; index < numberedHexes.size(); index++) {
            indexByHexId.put(numberedHexes.get(index).id, index);
        }
        Map<Integer, Set<Integer>> neighborIndexes = numberedHexNeighborIndexes(state, numberedHexes, indexByHexId);
        if (!assignNumberTokensBacktracking(tokens, assigned, neighborIndexes, 0)) {
            assigned = new ArrayList<>(BASE_NUMBERS);
        }
        for (int index = 0; index < numberedHexes.size(); index++) {
            numberedHexes.get(index).numberToken = assigned.get(index);
        }
    }

    private Map<Integer, Set<Integer>> numberedHexNeighborIndexes(State state,
                                                                  List<Hex> numberedHexes,
                                                                  Map<Integer, Integer> indexByHexId) {
        Map<Integer, Set<Integer>> neighbors = new HashMap<>();
        for (int index = 0; index < numberedHexes.size(); index++) {
            Hex hex = numberedHexes.get(index);
            Set<Integer> indexes = new HashSet<>();
            for (Integer edgeId : hex.edgeIds) {
                Edge edge = edge(state, edgeId);
                for (Integer neighborHexId : edge.hexIds) {
                    Integer neighborIndex = indexByHexId.get(neighborHexId);
                    if (neighborIndex != null && neighborIndex != index) {
                        indexes.add(neighborIndex);
                    }
                }
            }
            neighbors.put(index, indexes);
        }
        return neighbors;
    }

    private boolean assignNumberTokensBacktracking(List<Integer> remaining,
                                                   List<Integer> assigned,
                                                   Map<Integer, Set<Integer>> neighborIndexes,
                                                   int index) {
        if (index >= assigned.size()) {
            return true;
        }
        Set<Integer> tried = new HashSet<>();
        for (int candidateIndex = 0; candidateIndex < remaining.size(); candidateIndex++) {
            int token = remaining.get(candidateIndex);
            if (!tried.add(token) || redNumberTouchesAssignedRed(token, assigned, neighborIndexes.getOrDefault(index, Set.of()))) {
                continue;
            }
            assigned.set(index, token);
            remaining.remove(candidateIndex);
            if (assignNumberTokensBacktracking(remaining, assigned, neighborIndexes, index + 1)) {
                return true;
            }
            remaining.add(candidateIndex, token);
            assigned.set(index, null);
        }
        return false;
    }

    private boolean redNumberTouchesAssignedRed(int token, List<Integer> assigned, Set<Integer> neighborIndexes) {
        if (!isRedNumber(token)) {
            return false;
        }
        return neighborIndexes.stream()
                .map(assigned::get)
                .filter(Objects::nonNull)
                .anyMatch(this::isRedNumber);
    }

    private boolean isRedNumber(int token) {
        return token == 6 || token == 8;
    }

    private boolean isOpenShip(State state, int seatNo, Edge ship) {
        if (clothForCatanScenario(state) && ship.clothRouteClosed) {
            return false;
        }
        for (Integer vertexId : List.of(ship.vertexAId, ship.vertexBId)) {
            Vertex vertex = vertex(state, vertexId);
            if (Objects.equals(vertex.ownerSeatNo, seatNo)) {
                continue;
            }
            long ownShips = vertex.edgeIds.stream()
                    .map(edgeId -> edge(state, edgeId))
                    .filter(edge -> Objects.equals(edge.ownerSeatNo, seatNo))
                    .filter(edge -> "SHIP".equals(edge.routeType))
                    .count();
            if (ownShips <= 1) {
                return true;
            }
        }
        return false;
    }

    private void generateBoard(State state, int radius) {
        List<Axial> coords = axialCoords(radius);
        List<String> terrains = terrainsFor(radius, state);
        int numberCount = (int) terrains.stream()
                .filter(terrain -> !"DESERT".equals(terrain))
                .filter(terrain -> !"SEA".equals(terrain))
                .count();
        List<Integer> numbers = numbersFor(radius, numberCount);
        int numberIndex = 0;
        Map<String, Integer> vertexIdsByKey = new LinkedHashMap<>();
        Map<String, Integer> edgeIdsByKey = new LinkedHashMap<>();
        for (int i = 0; i < coords.size(); i++) {
            Axial coord = coords.get(i);
            String terrain = terrains.get(i);
            Hex hex = new Hex();
            hex.id = i + 1;
            hex.q = coord.q;
            hex.r = coord.r;
            hex.x = centerX(coord.q, coord.r);
            hex.y = centerY(coord.r);
            hex.terrain = terrain;
            if ("SEA".equals(terrain)) {
                if ((state.seafarersRule || state.explorersPiratesRule) && state.pirateHexId == 0) {
                    state.pirateHexId = hex.id;
                }
            } else if (!"DESERT".equals(terrain)) {
                hex.numberToken = numbers.get(numberIndex++);
            } else {
                state.robberHexId = hex.id;
            }
            List<Integer> vertexIds = new ArrayList<>();
            for (int corner = 0; corner < 6; corner++) {
                double[] point = cornerPoint(hex.x, hex.y, corner);
                String vertexKey = key(point[0], point[1]);
                Integer vertexId = vertexIdsByKey.get(vertexKey);
                if (vertexId == null) {
                    Vertex vertex = new Vertex();
                    vertex.id = state.vertices.size() + 1;
                    vertex.x = point[0];
                    vertex.y = point[1];
                    state.vertices.add(vertex);
                    vertexIdsByKey.put(vertexKey, vertex.id);
                    vertexId = vertex.id;
                }
                vertexIds.add(vertexId);
                Vertex vertex = vertex(state, vertexId);
                if (!vertex.hexIds.contains(hex.id)) {
                    vertex.hexIds.add(hex.id);
                }
            }
            hex.vertexIds = vertexIds;
            for (int corner = 0; corner < 6; corner++) {
                int a = vertexIds.get(corner);
                int b = vertexIds.get((corner + 1) % 6);
                String edgeKey = Math.min(a, b) + ":" + Math.max(a, b);
                Integer edgeId = edgeIdsByKey.get(edgeKey);
                if (edgeId == null) {
                    Edge edge = new Edge();
                    edge.id = state.edges.size() + 1;
                    edge.vertexAId = a;
                    edge.vertexBId = b;
                    Vertex va = vertex(state, a);
                    Vertex vb = vertex(state, b);
                    edge.x = (va.x + vb.x) / 2.0;
                    edge.y = (va.y + vb.y) / 2.0;
                    state.edges.add(edge);
                    edgeIdsByKey.put(edgeKey, edge.id);
                    edgeId = edge.id;
                    va.edgeIds.add(edge.id);
                    vb.edgeIds.add(edge.id);
                    va.adjacentVertexIds.add(b);
                    vb.adjacentVertexIds.add(a);
                }
                Edge edge = edge(state, edgeId);
                if (!edge.hexIds.contains(hex.id)) {
                    edge.hexIds.add(hex.id);
                }
                hex.edgeIds.add(edgeId);
            }
            state.hexes.add(hex);
        }
        assignBaseNumberTokens(state);
        assignIslandMetadata(state);
        assignFogIslands(state);
        assignThroughDesert(state);
        assignForgottenTribe(state);
        assignClothForCatan(state);
        assignRivers(state);
        assignCaravans(state);
        assignBarbarianAttack(state);
        assignRobberForScenario(state);
        assignPorts(state);
        assignFishingGrounds(state);
        assignExplorersPiratesMissions(state);
        normalizeBoardCoordinates(state);
    }

    private void assignRivers(State state) {
        if (!state.riversRule) {
            return;
        }
        List<Hex> riverHexes = state.hexes.stream()
                .filter(hex -> !"SEA".equals(hex.terrain))
                .filter(hex -> !"DESERT".equals(hex.terrain))
                .sorted(Comparator
                        .comparingInt((Hex hex) -> Math.abs(hex.q))
                        .thenComparingInt(hex -> Math.abs(hex.r))
                        .thenComparingInt(hex -> hex.r)
                        .thenComparingInt(hex -> hex.id))
                .limit(7)
                .collect(Collectors.toList());
        riverHexes.forEach(hex -> hex.riverTile = true);
        for (Edge edge : state.edges) {
            edge.riverEdge = touchesRiverHex(state, edge);
        }
        List<Edge> bridgeSites = state.edges.stream()
                .filter(edge -> edge.riverEdge)
                .filter(edge -> edge.hexIds.stream().map(hexId -> hex(state, hexId)).filter(hex -> hex.riverTile).count() >= 2)
                .sorted(Comparator.comparingDouble((Edge edge) -> edge.y).thenComparingDouble(edge -> edge.x))
                .limit(6)
                .collect(Collectors.toList());
        if (bridgeSites.isEmpty()) {
            bridgeSites = state.edges.stream()
                    .filter(edge -> edge.riverEdge)
                    .sorted(Comparator.comparingDouble((Edge edge) -> edge.y).thenComparingDouble(edge -> edge.x))
                    .limit(6)
                    .collect(Collectors.toList());
        }
        bridgeSites.forEach(edge -> edge.bridgeSite = true);
        for (Vertex vertex : state.vertices) {
            vertex.riverVertex = touchesRiverHex(state, vertex);
        }
    }

    private void assignCaravans(State state) {
        if (!state.caravansRule) {
            return;
        }
        Hex oasis = state.hexes.stream()
                .filter(hex -> !"SEA".equals(hex.terrain))
                .min(Comparator
                        .comparingInt((Hex hex) -> Math.abs(hex.q) + Math.abs(hex.r))
                        .thenComparingInt(hex -> hex.id))
                .orElseThrow(() -> new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE));
        if (!"DESERT".equals(oasis.terrain)) {
            Hex desert = state.robberHexId == 0 ? null : hex(state, state.robberHexId);
            if (desert != null && desert.id != oasis.id) {
                desert.terrain = oasis.terrain;
                desert.numberToken = oasis.numberToken;
            }
            oasis.terrain = "DESERT";
            oasis.numberToken = null;
        }
        oasis.oasis = true;
        state.oasisHexId = oasis.id;
        state.robberHexId = oasis.id;
        state.camelStartEdgeIds = oasis.edgeIds.stream()
                .filter(Objects::nonNull)
                .limit(6)
                .filter(edgeId -> oasis.edgeIds.indexOf(edgeId) % 2 == 0)
                .collect(Collectors.toList());
        if (state.camelStartEdgeIds.isEmpty()) {
            state.camelStartEdgeIds = oasis.edgeIds.stream().limit(3).collect(Collectors.toList());
        }
    }

    private void assignBarbarianAttack(State state) {
        if (!state.barbarianAttackRule) {
            return;
        }
        state.hexes.stream()
                .filter(hex -> !"SEA".equals(hex.terrain))
                .filter(hex -> !"DESERT".equals(hex.terrain))
                .filter(hex -> Math.max(Math.abs(hex.q), Math.max(Math.abs(hex.r), Math.abs(-hex.q - hex.r))) >= BASE_RADIUS)
                .forEach(hex -> hex.barbarianCoastal = true);
    }

    private void assignFogIslands(State state) {
        if (!fogIslandsScenario(state)) {
            return;
        }
        for (Hex hex : state.hexes) {
            hex.discovered = !isSeafarersFogCoord(hex.q, hex.r);
        }
        if (state.pirateHexId != 0 && !hex(state, state.pirateHexId).discovered) {
            state.hexes.stream()
                    .filter(hex -> hex.discovered)
                    .filter(hex -> "SEA".equals(hex.terrain))
                    .findFirst()
                    .ifPresent(hex -> state.pirateHexId = hex.id);
        }
    }

    private void assignThroughDesert(State state) {
        if (!throughDesertScenario(state)) {
            return;
        }
        Set<Integer> foreignAreaIds = new HashSet<>();
        for (Hex hex : state.hexes) {
            int areaId = throughDesertForeignAreaId(hex.q, hex.r);
            if (areaId <= 0) {
                continue;
            }
            hex.foreignIsland = true;
            hex.islandId = areaId;
            foreignAreaIds.add(areaId);
        }
        state.foreignIslandCount = foreignAreaIds.size();
    }

    private void assignForgottenTribe(State state) {
        if (!forgottenTribeScenario(state)) {
            return;
        }
        for (Hex hex : state.hexes) {
            if (!isForgottenTribeIslandCoord(hex.q, hex.r)) {
                continue;
            }
            hex.forgottenTribeIsland = true;
            hex.foreignIsland = false;
            hex.numberToken = null;
        }
        List<Edge> giftEdges = state.edges.stream()
                .filter(edge -> edge.hexIds.stream().anyMatch(hexId -> "SEA".equals(hex(state, hexId).terrain)))
                .filter(edge -> touchesForgottenTribeIsland(state, edge))
                .sorted(Comparator.comparingDouble((Edge edge) -> edge.y).thenComparingDouble(edge -> edge.x))
                .collect(Collectors.toList());
        int portGiftIndex = 0;
        for (int index = 0; index < Math.min(giftEdges.size(), FORGOTTEN_TRIBE_GIFTS.size()); index++) {
            Edge edge = giftEdges.get(index);
            String giftType = FORGOTTEN_TRIBE_GIFTS.get(index);
            edge.forgottenTribeGiftType = giftType;
            if ("HARBOR".equals(giftType)) {
                edge.forgottenTribeGiftPortType = FORGOTTEN_TRIBE_PORT_GIFTS.get(portGiftIndex % FORGOTTEN_TRIBE_PORT_GIFTS.size());
                portGiftIndex++;
            }
        }
        state.foreignIslandCount = 0;
    }

    private void assignClothForCatan(State state) {
        if (!clothForCatanScenario(state)) {
            return;
        }
        for (Hex hex : state.hexes) {
            if (!isClothTribeIslandCoord(hex.q, hex.r)) {
                continue;
            }
            hex.forgottenTribeIsland = true;
            hex.foreignIsland = false;
            hex.numberToken = null;
        }
        state.clothVillageGeneralSupply = CLOTH_GENERAL_SUPPLY;
        List<Integer> villageNumbers = new ArrayList<>(List.of(2, 3, 4, 5, 6, 8, 9, 10));
        List<Vertex> villageVertices = state.vertices.stream()
                .filter(vertex -> vertex.hexIds.stream().map(hexId -> hex(state, hexId)).anyMatch(hex -> hex.forgottenTribeIsland))
                .filter(vertex -> vertex.hexIds.stream()
                        .map(hexId -> hex(state, hexId))
                        .noneMatch(hex -> !"SEA".equals(hex.terrain) && !hex.forgottenTribeIsland))
                .filter(vertex -> vertex.edgeIds.stream().map(edgeId -> edge(state, edgeId)).anyMatch(edge -> isWaterEdge(state, edge)))
                .sorted(Comparator.comparingDouble((Vertex vertex) -> vertex.y).thenComparingDouble(vertex -> vertex.x))
                .limit(villageNumbers.size())
                .collect(Collectors.toList());
        for (int index = 0; index < villageVertices.size(); index++) {
            Vertex vertex = villageVertices.get(index);
            ClothVillage village = new ClothVillage();
            village.id = state.clothVillages.size() + 1;
            village.vertexId = vertex.id;
            village.numberToken = villageNumbers.get(index);
            village.supply = CLOTH_VILLAGE_STARTING_SUPPLY;
            village.x = vertex.x;
            village.y = vertex.y;
            state.clothVillages.add(village);
        }
        state.foreignIslandCount = 0;
    }

    private void assignRobberForScenario(State state) {
        if (state.robberHexId != 0 || state.explorersPiratesRule) {
            return;
        }
        state.hexes.stream()
                .filter(hex -> !"SEA".equals(hex.terrain))
                .filter(hex -> Objects.equals(hex.numberToken, 12))
                .findFirst()
                .or(() -> state.hexes.stream().filter(hex -> !"SEA".equals(hex.terrain)).findFirst())
                .ifPresent(hex -> state.robberHexId = hex.id);
    }

    private void assignIslandMetadata(State state) {
        Map<Integer, List<Hex>> components = new LinkedHashMap<>();
        Set<Integer> visited = new HashSet<>();
        int islandId = 0;
        for (Hex start : state.hexes) {
            if ("SEA".equals(start.terrain) || !visited.add(start.id)) {
                continue;
            }
            islandId++;
            List<Hex> component = new ArrayList<>();
            List<Hex> frontier = new ArrayList<>();
            frontier.add(start);
            while (!frontier.isEmpty()) {
                Hex current = frontier.remove(0);
                current.islandId = islandId;
                component.add(current);
                for (Integer edgeId : current.edgeIds) {
                    Edge edge = edge(state, edgeId);
                    for (Integer neighborHexId : edge.hexIds) {
                        if (Objects.equals(neighborHexId, current.id)) {
                            continue;
                        }
                        Hex neighbor = hex(state, neighborHexId);
                        if (!"SEA".equals(neighbor.terrain) && visited.add(neighbor.id)) {
                            frontier.add(neighbor);
                        }
                    }
                }
            }
            components.put(islandId, component);
        }
        if (components.isEmpty()) {
            return;
        }
        int mainIslandId = components.entrySet().stream()
                .max(Comparator.comparingInt(entry -> entry.getValue().size()))
                .map(Map.Entry::getKey)
                .orElse(1);
        state.mainIslandId = mainIslandId;
        state.foreignIslandCount = 0;
        for (Map.Entry<Integer, List<Hex>> entry : components.entrySet()) {
            boolean foreign = (newShoresScenario(state) || state.explorersPiratesRule) && entry.getKey() != mainIslandId;
            if (foreign) {
                state.foreignIslandCount++;
            }
            for (Hex hex : entry.getValue()) {
                hex.foreignIsland = foreign;
            }
        }
    }

    private void assignExplorersPiratesMissions(State state) {
        if (!state.explorersPiratesRule) {
            return;
        }
        state.fishHaulsInSupply = EXPLORERS_PIRATES_FISH_SUPPLY;
        List<Hex> fishShoals = state.hexes.stream()
                .filter(hex -> "SEA".equals(hex.terrain))
                .filter(hex -> !touchesMainIsland(state, hex))
                .sorted(Comparator.comparingDouble((Hex hex) -> hex.y).thenComparingDouble(hex -> hex.x))
                .limit(6)
                .collect(Collectors.toList());
        for (int index = 0; index < fishShoals.size(); index++) {
            Hex hex = fishShoals.get(index);
            hex.missionType = "FISH";
            hex.numberToken = index + 1;
        }

        state.hexes.stream()
                .filter(hex -> !"SEA".equals(hex.terrain))
                .filter(hex -> hex.islandId != 0 && hex.islandId != state.mainIslandId)
                .filter(hex -> !"GOLD".equals(hex.terrain))
                .sorted(Comparator.comparingDouble((Hex hex) -> hex.x).thenComparingDouble(hex -> hex.y))
                .limit(6)
                .collect(Collectors.toList())
                .forEach(hex -> {
                    int index = (int) state.hexes.stream()
                            .filter(candidate -> "SPICE".equals(candidate.missionType))
                            .count();
                    hex.missionType = "SPICE";
                    hex.cargoType = "SPICE";
                    hex.spiceAdvantageType = EXPLORERS_PIRATES_SPICE_ADVANTAGES.get(index % EXPLORERS_PIRATES_SPICE_ADVANTAGES.size());
                });

        state.hexes.stream()
                .filter(hex -> "GOLD".equals(hex.terrain))
                .filter(hex -> hex.islandId != 0 && hex.islandId != state.mainIslandId)
                .sorted(Comparator.comparingDouble((Hex hex) -> hex.y).thenComparingDouble(hex -> hex.x))
                .limit(3)
                .forEach(hex -> {
                    hex.missionType = "PIRATE_LAIR";
                    hex.pirateLairCaptured = false;
                });

        state.councilDockEdgeIds = state.edges.stream()
                .filter(edge -> edge.hexIds.stream().anyMatch(hexId -> {
                    Hex hex = hex(state, hexId);
                    return "SEA".equals(hex.terrain);
                }))
                .filter(edge -> edge.hexIds.stream().anyMatch(hexId -> {
                    Hex hex = hex(state, hexId);
                    return !"SEA".equals(hex.terrain) && hex.islandId == state.mainIslandId;
                }))
                .sorted(Comparator.comparingDouble((Edge edge) -> -edge.x).thenComparingDouble(edge -> edge.y))
                .limit(2)
                .map(edge -> edge.id)
                .collect(Collectors.toList());
        initializeExplorersPiratesDiscovery(state);
    }

    private void initializeExplorersPiratesDiscovery(State state) {
        for (Hex hex : state.hexes) {
            hex.discovered = hex.islandId == state.mainIslandId || touchesMainIsland(state, hex);
        }
    }

    private boolean touchesMainIsland(State state, Hex source) {
        return source.edgeIds.stream()
                .map(edgeId -> edge(state, edgeId))
                .flatMap(edge -> edge.hexIds.stream())
                .map(hexId -> hex(state, hexId))
                .anyMatch(hex -> !"SEA".equals(hex.terrain) && hex.islandId == state.mainIslandId);
    }

    private boolean validPirateDestination(State state, Hex hex) {
        return !state.explorersPiratesRule || (hex.discovered && !touchesMainIsland(state, hex));
    }

    private void assignPorts(State state) {
        List<Edge> coastline = state.edges.stream()
                .filter(edge -> state.seafarersRule
                        ? edge.hexIds.stream().anyMatch(hexId -> "SEA".equals(hex(state, hexId).terrain))
                        && edge.hexIds.stream().anyMatch(hexId -> !"SEA".equals(hex(state, hexId).terrain))
                        : edge.hexIds.size() == 1)
                .filter(edge -> !forgottenTribeScenario(state) || !touchesForgottenTribeIsland(state, edge))
                .filter(edge -> !fogIslandsScenario(state)
                        || edge.hexIds.stream().map(hexId -> hex(state, hexId)).allMatch(hex -> hex.discovered))
                .sorted(Comparator.comparingDouble((Edge edge) -> edge.y).thenComparingDouble(edge -> edge.x))
                .collect(Collectors.toList());
        if (coastline.isEmpty()) {
            return;
        }
        int step = Math.max(1, coastline.size() / BASE_PORT_TYPES.size());
        Set<Integer> usedEdges = new HashSet<>();
        for (int i = 0; i < BASE_PORT_TYPES.size(); i++) {
            Edge edge = coastline.get(Math.min(coastline.size() - 1, i * step));
            while (usedEdges.contains(edge.id) && usedEdges.size() < coastline.size()) {
                edge = coastline.get((coastline.indexOf(edge) + 1) % coastline.size());
            }
            usedEdges.add(edge.id);
            Port port = new Port();
            port.id = state.ports.size() + 1;
            port.edgeId = edge.id;
            port.vertexIds = List.of(edge.vertexAId, edge.vertexBId);
            port.portType = BASE_PORT_TYPES.get(i);
            port.ratio = "ANY".equals(port.portType) ? 3 : 2;
            state.ports.add(port);
            vertex(state, edge.vertexAId).portType = port.portType;
            vertex(state, edge.vertexBId).portType = port.portType;
        }
    }

    private void assignFishingGrounds(State state) {
        if (!state.fishermenRule) {
            return;
        }
        List<Edge> coastline = state.edges.stream()
                .filter(edge -> edge.hexIds.size() == 1)
                .sorted(Comparator.comparingDouble((Edge edge) -> edge.y).thenComparingDouble(edge -> edge.x))
                .collect(Collectors.toList());
        if (coastline.isEmpty()) {
            return;
        }
        List<Integer> numbers = new ArrayList<>(FISHERMEN_NUMBERS);
        Collections.shuffle(numbers);
        int step = Math.max(1, coastline.size() / numbers.size());
        Set<Integer> usedEdges = new HashSet<>();
        for (int index = 0; index < numbers.size(); index++) {
            Edge edge = coastline.get(Math.min(coastline.size() - 1, index * step));
            while (usedEdges.contains(edge.id) && usedEdges.size() < coastline.size()) {
                edge = coastline.get((coastline.indexOf(edge) + 1) % coastline.size());
            }
            usedEdges.add(edge.id);
            FishingGround ground = new FishingGround();
            ground.id = state.fishingGrounds.size() + 1;
            ground.edgeId = edge.id;
            ground.vertexIds = List.of(edge.vertexAId, edge.vertexBId);
            ground.numberToken = numbers.get(index);
            ground.x = edge.x;
            ground.y = edge.y;
            state.fishingGrounds.add(ground);
        }
    }

    private List<Integer> fishermenTokenBag() {
        List<Integer> tokens = new ArrayList<>(FISHERMEN_TOKEN_BAG);
        Collections.shuffle(tokens);
        return tokens;
    }

    private List<DevelopmentCard> developmentDeck() {
        List<String> types = new ArrayList<>();
        addCards(types, "KNIGHT", 14);
        addCards(types, "VICTORY_POINT", 5);
        addCards(types, "ROAD_BUILDING", 2);
        addCards(types, "YEAR_OF_PLENTY", 2);
        addCards(types, "MONOPOLY", 2);
        Collections.shuffle(types);
        List<DevelopmentCard> deck = new ArrayList<>();
        for (int i = 0; i < types.size(); i++) {
            DevelopmentCard card = new DevelopmentCard();
            card.id = "DEV-" + (i + 1);
            card.type = types.get(i);
            deck.add(card);
        }
        return deck;
    }

    private Map<String, List<ProgressCard>> progressDecks() {
        Map<String, List<ProgressCard>> decks = new LinkedHashMap<>();
        decks.put("SCIENCE", progressDeck("SCIENCE", List.of(
                "ALCHEMIST", "ALCHEMIST",
                "CRANE", "CRANE",
                "ENGINEER",
                "INVENTOR", "INVENTOR",
                "IRRIGATION", "IRRIGATION",
                "MEDICINE", "MEDICINE",
                "MINING", "MINING",
                "PRINTER",
                "ROAD_BUILDING", "ROAD_BUILDING",
                "SMITH", "SMITH"
        )));
        decks.put("TRADE", progressDeck("TRADE", List.of(
                "COMMERCIAL_HARBOR", "COMMERCIAL_HARBOR",
                "MASTER_MERCHANT", "MASTER_MERCHANT",
                "MERCHANT", "MERCHANT", "MERCHANT", "MERCHANT", "MERCHANT", "MERCHANT",
                "MERCHANT_FLEET", "MERCHANT_FLEET",
                "RESOURCE_MONOPOLY", "RESOURCE_MONOPOLY", "RESOURCE_MONOPOLY", "RESOURCE_MONOPOLY",
                "TRADE_MONOPOLY", "TRADE_MONOPOLY"
        )));
        decks.put("POLITICS", progressDeck("POLITICS", List.of(
                "BISHOP", "BISHOP",
                "CONSTITUTION",
                "DESERTER", "DESERTER",
                "DIPLOMAT", "DIPLOMAT",
                "INTRIGUE", "INTRIGUE",
                "SABOTEUR", "SABOTEUR",
                "SPY", "SPY", "SPY",
                "WARLORD", "WARLORD",
                "WEDDING", "WEDDING"
        )));
        return decks;
    }

    private List<ProgressCard> progressDeck(String deckType, List<String> cardTypes) {
        List<String> shuffledTypes = new ArrayList<>(cardTypes);
        Collections.shuffle(shuffledTypes);
        List<ProgressCard> cards = new ArrayList<>();
        for (int i = 0; i < shuffledTypes.size(); i++) {
            ProgressCard card = new ProgressCard();
            card.id = deckType + "-" + (i + 1);
            card.deckType = deckType;
            card.type = shuffledTypes.get(i);
            card.title = PROGRESS_CARD_LABELS.getOrDefault(card.type, card.type);
            cards.add(card);
        }
        return cards;
    }

    private void addCards(List<String> types, String type, int count) {
        for (int i = 0; i < count; i++) {
            types.add(type);
        }
    }

    private List<Axial> axialCoords(int radius) {
        List<Axial> coords = new ArrayList<>();
        for (int q = -radius; q <= radius; q++) {
            int r1 = Math.max(-radius, -q - radius);
            int r2 = Math.min(radius, -q + radius);
            for (int r = r1; r <= r2; r++) {
                coords.add(new Axial(q, r));
            }
        }
        coords.sort(Comparator.comparingInt((Axial axial) -> axial.r).thenComparingInt(axial -> axial.q));
        return coords;
    }

    private List<String> terrainsFor(int radius, State state) {
        if (state.seafarersRule) {
            if (fourIslandsScenario(state)) {
                return fourIslandsTerrains(radius);
            }
            if (fogIslandsScenario(state)) {
                return fogIslandsTerrains(radius);
            }
            if (throughDesertScenario(state)) {
                return throughDesertTerrains(radius);
            }
            if (forgottenTribeScenario(state)) {
                return forgottenTribeTerrains(radius);
            }
            if (clothForCatanScenario(state)) {
                return clothForCatanTerrains(radius);
            }
            List<String> mainIslandTerrains = new ArrayList<>(List.of(
                    "FOREST", "FOREST", "FOREST",
                    "PASTURE", "PASTURE", "PASTURE",
                    "FIELD", "FIELD", "FIELD", "FIELD",
                    "HILL", "HILL", "HILL",
                    "MOUNTAIN", "MOUNTAIN", "MOUNTAIN",
                    "GOLD", "GOLD",
                    "DESERT"
            ));
            List<String> foreignIslandTerrains = new ArrayList<>(List.of(
                    "GOLD", "GOLD",
                    "FOREST", "FOREST",
                    "PASTURE", "PASTURE",
                    "FIELD", "FIELD",
                    "HILL", "HILL",
                    "MOUNTAIN", "MOUNTAIN"
            ));
            Collections.shuffle(mainIslandTerrains);
            Collections.shuffle(foreignIslandTerrains);
            List<String> terrains = new ArrayList<>();
            int mainIndex = 0;
            int foreignIndex = 0;
            for (Axial coord : axialCoords(radius)) {
                int distance = Math.max(Math.abs(coord.q), Math.max(Math.abs(coord.r), Math.abs(-coord.q - coord.r)));
                if (radius >= SEAFARERS_RADIUS && distance <= BASE_RADIUS) {
                    terrains.add(mainIslandTerrains.get(mainIndex++));
                } else if (radius >= SEAFARERS_RADIUS && isSeafarersForeignIslandCoord(coord)) {
                    terrains.add(foreignIslandTerrains.get(foreignIndex++));
                } else if (radius < SEAFARERS_RADIUS && distance <= BASE_RADIUS) {
                    terrains.add(mainIslandTerrains.get(mainIndex++));
                } else {
                    terrains.add("SEA");
                }
            }
            return terrains;
        }
        if (radius == LARGE_RADIUS && state.pairedTurnRule) {
            return fiveSixTerrains(radius);
        }
        List<String> terrains = new ArrayList<>(BASE_TERRAINS);
        if (radius > BASE_RADIUS) {
            terrains.addAll(List.of(
                    "FOREST", "PASTURE", "FIELD", "HILL", "MOUNTAIN",
                    "FOREST", "PASTURE", "FIELD", "HILL", "MOUNTAIN",
                    "DESERT", "FOREST", "PASTURE", "FIELD", "MOUNTAIN",
                    "HILL", "FIELD", "PASTURE"
            ));
        }
        Collections.shuffle(terrains);
        return terrains;
    }

    private List<String> fiveSixTerrains(int radius) {
        List<String> landTerrains = new ArrayList<>(BASE_TERRAINS);
        landTerrains.addAll(FIVE_SIX_EXTENSION_TERRAINS);
        Collections.shuffle(landTerrains);
        List<String> terrains = new ArrayList<>();
        int landIndex = 0;
        for (Axial coord : axialCoords(radius)) {
            int distance = Math.max(Math.abs(coord.q), Math.max(Math.abs(coord.r), Math.abs(-coord.q - coord.r)));
            if (distance <= BASE_RADIUS || FIVE_SIX_EXTENSION_COORDS.contains(coord.q + ":" + coord.r)) {
                terrains.add(landTerrains.get(landIndex++));
            } else {
                terrains.add("SEA");
            }
        }
        return terrains;
    }

    private List<String> fourIslandsTerrains(int radius) {
        List<String> islandTerrains = new ArrayList<>(List.of(
                "FOREST", "FOREST", "FOREST", "FOREST", "FOREST", "FOREST",
                "PASTURE", "PASTURE", "PASTURE", "PASTURE", "PASTURE",
                "FIELD", "FIELD", "FIELD", "FIELD", "FIELD",
                "HILL", "HILL", "HILL", "HILL",
                "MOUNTAIN", "MOUNTAIN", "MOUNTAIN", "MOUNTAIN"
        ));
        Collections.shuffle(islandTerrains);
        List<String> terrains = new ArrayList<>();
        int islandIndex = 0;
        for (Axial coord : axialCoords(radius)) {
            if (isFourIslandsLandCoord(coord)) {
                terrains.add(islandTerrains.get(islandIndex++));
            } else {
                terrains.add("SEA");
            }
        }
        return terrains;
    }

    private List<String> fogIslandsTerrains(int radius) {
        List<String> visibleTerrains = new ArrayList<>(BASE_TERRAINS);
        List<String> fogTerrains = new ArrayList<>(List.of(
                "SEA", "SEA",
                "GOLD", "GOLD",
                "FIELD", "FIELD",
                "HILL", "HILL",
                "MOUNTAIN", "MOUNTAIN",
                "PASTURE", "FOREST"
        ));
        Collections.shuffle(visibleTerrains);
        Collections.shuffle(fogTerrains);
        List<String> terrains = new ArrayList<>();
        int visibleIndex = 0;
        int fogIndex = 0;
        for (Axial coord : axialCoords(radius)) {
            int distance = Math.max(Math.abs(coord.q), Math.max(Math.abs(coord.r), Math.abs(-coord.q - coord.r)));
            if (distance <= BASE_RADIUS) {
                terrains.add(visibleTerrains.get(visibleIndex++));
            } else if (isSeafarersFogCoord(coord.q, coord.r)) {
                terrains.add(fogTerrains.get(fogIndex++));
            } else {
                terrains.add("SEA");
            }
        }
        return terrains;
    }

    private List<String> throughDesertTerrains(int radius) {
        List<String> mainTerrains = new ArrayList<>(List.of(
                "FOREST", "FOREST", "FOREST", "FOREST",
                "PASTURE", "PASTURE", "PASTURE", "PASTURE",
                "FIELD", "FIELD", "FIELD", "FIELD",
                "HILL", "HILL", "HILL",
                "MOUNTAIN", "MOUNTAIN", "MOUNTAIN"
        ));
        List<String> stripTerrains = new ArrayList<>(List.of("FIELD", "MOUNTAIN", "GOLD"));
        List<String> foreignTerrains = new ArrayList<>(List.of(
                "GOLD", "GOLD",
                "MOUNTAIN", "MOUNTAIN",
                "FIELD", "HILL"
        ));
        Collections.shuffle(mainTerrains);
        Collections.shuffle(stripTerrains);
        Collections.shuffle(foreignTerrains);
        List<String> terrains = new ArrayList<>();
        int mainIndex = 0;
        int stripIndex = 0;
        int foreignIndex = 0;
        for (Axial coord : axialCoords(radius)) {
            int distance = Math.max(Math.abs(coord.q), Math.max(Math.abs(coord.r), Math.abs(-coord.q - coord.r)));
            if (isThroughDesertStripCoord(coord.q, coord.r)) {
                terrains.add(stripTerrains.get(stripIndex++));
            } else if (throughDesertForeignAreaId(coord.q, coord.r) > 0) {
                terrains.add(foreignTerrains.get(foreignIndex++));
            } else if (isThroughDesertDesertCoord(coord.q, coord.r)) {
                terrains.add("DESERT");
            } else if (distance <= BASE_RADIUS) {
                terrains.add(mainTerrains.get(mainIndex++));
            } else {
                terrains.add("SEA");
            }
        }
        return terrains;
    }

    private List<String> forgottenTribeTerrains(int radius) {
        List<String> mainTerrains = new ArrayList<>(BASE_TERRAINS);
        List<String> tribeTerrains = new ArrayList<>(List.of(
                "FOREST", "PASTURE",
                "FIELD", "HILL",
                "MOUNTAIN", "GOLD",
                "HILL", "MOUNTAIN"
        ));
        Collections.shuffle(mainTerrains);
        Collections.shuffle(tribeTerrains);
        List<String> terrains = new ArrayList<>();
        int mainIndex = 0;
        int tribeIndex = 0;
        for (Axial coord : axialCoords(radius)) {
            int distance = Math.max(Math.abs(coord.q), Math.max(Math.abs(coord.r), Math.abs(-coord.q - coord.r)));
            if (distance <= BASE_RADIUS) {
                terrains.add(mainTerrains.get(mainIndex++));
            } else if (isForgottenTribeIslandCoord(coord.q, coord.r)) {
                terrains.add(tribeTerrains.get(tribeIndex++));
            } else {
                terrains.add("SEA");
            }
        }
        return terrains;
    }

    private List<String> clothForCatanTerrains(int radius) {
        List<String> landTerrains = new ArrayList<>(List.of(
                "FOREST", "FOREST", "FOREST", "FOREST",
                "PASTURE", "PASTURE", "PASTURE", "PASTURE",
                "FIELD", "FIELD", "FIELD", "FIELD", "FIELD",
                "HILL", "HILL", "HILL",
                "MOUNTAIN", "MOUNTAIN", "MOUNTAIN", "MOUNTAIN",
                "GOLD", "GOLD",
                "DESERT", "DESERT"
        ));
        Collections.shuffle(landTerrains);
        List<String> terrains = new ArrayList<>();
        int landIndex = 0;
        for (Axial coord : axialCoords(radius)) {
            if (isClothMainIslandCoord(coord.q, coord.r) || isClothTribeIslandCoord(coord.q, coord.r)) {
                terrains.add(landTerrains.get(landIndex++));
            } else {
                terrains.add("SEA");
            }
        }
        return terrains;
    }

    private boolean isSeafarersForeignIslandCoord(Axial coord) {
        return Set.of(
                "-4:1", "-4:2",
                "-2:-2", "-1:-3",
                "1:-4", "2:-4",
                "4:-2", "4:-1",
                "3:1", "2:2",
                "-1:4", "-2:4"
        ).contains(coord.q + ":" + coord.r);
    }

    private boolean isSeafarersFogCoord(int q, int r) {
        return Set.of(
                "-4:1", "-4:2",
                "-2:-2", "-1:-3",
                "1:-4", "2:-4",
                "4:-2", "4:-1",
                "3:1", "2:2",
                "-1:4", "-2:4"
        ).contains(q + ":" + r);
    }

    private boolean isForgottenTribeIslandCoord(int q, int r) {
        return Set.of(
                "-4:1", "-4:2",
                "-2:-2", "-1:-3",
                "3:1", "2:2",
                "-1:4", "-2:4"
        ).contains(q + ":" + r);
    }

    private boolean isClothMainIslandCoord(int q, int r) {
        return Set.of(
                "-4:0", "-4:1", "-3:-1", "-3:0", "-3:1", "-2:-2", "-2:-1", "-2:0",
                "2:0", "2:1", "2:2", "3:-1", "3:0", "3:1", "4:-1", "4:0"
        ).contains(q + ":" + r);
    }

    private boolean isClothTribeIslandCoord(int q, int r) {
        return Set.of(
                "-1:-1", "0:-1",
                "1:-1", "1:0",
                "0:1", "1:1",
                "-1:0", "-1:1"
        ).contains(q + ":" + r);
    }

    private boolean isThroughDesertDesertCoord(int q, int r) {
        return Set.of("2:-2", "2:-3", "3:-3").contains(q + ":" + r);
    }

    private boolean isThroughDesertStripCoord(int q, int r) {
        return Set.of("3:-4", "4:-4", "4:-3").contains(q + ":" + r);
    }

    private int throughDesertForeignAreaId(int q, int r) {
        String key = q + ":" + r;
        if (isThroughDesertStripCoord(q, r)) {
            return 101;
        }
        if (Set.of("-4:1", "-4:2").contains(key)) {
            return 201;
        }
        if (Set.of("-2:-2", "-1:-3").contains(key)) {
            return 202;
        }
        if (Set.of("3:1", "2:2").contains(key)) {
            return 203;
        }
        return 0;
    }

    private boolean isFourIslandsLandCoord(Axial coord) {
        return Set.of(
                "-3:0", "-3:1", "-2:-1", "-2:0", "-1:-1", "-1:0",
                "1:-3", "1:-2", "2:-3", "2:-2", "3:-4", "3:-3",
                "-3:3", "-3:4", "-2:2", "-2:3", "-1:2", "-1:3",
                "1:1", "1:2", "2:0", "2:1", "3:0", "3:1"
        ).contains(coord.q + ":" + coord.r);
    }

    private List<Integer> numbersFor(int radius, int count) {
        List<Integer> numbers = new ArrayList<>(BASE_NUMBERS);
        if (radius == LARGE_RADIUS && count == BASE_NUMBERS.size() + FIVE_SIX_EXTENSION_NUMBERS.size()) {
            numbers.addAll(FIVE_SIX_EXTENSION_NUMBERS);
            Collections.shuffle(numbers);
            return numbers;
        }
        if (radius > BASE_RADIUS) {
            numbers.addAll(List.of(2, 3, 4, 5, 6, 8, 9, 10, 11, 12, 3, 4, 5, 6, 8, 9, 10, 11));
        }
        while (numbers.size() < count) {
            numbers.addAll(BASE_NUMBERS);
        }
        Collections.shuffle(numbers);
        return numbers.subList(0, count);
    }

    private List<Integer> setupOrder(int playerCount) {
        List<Integer> order = new ArrayList<>();
        for (int seatNo = 1; seatNo <= playerCount; seatNo++) {
            order.add(seatNo);
        }
        for (int seatNo = playerCount; seatNo >= 1; seatNo--) {
            order.add(seatNo);
        }
        return order;
    }

    private List<Integer> clothSetupOrder(int playerCount) {
        List<Integer> order = setupOrder(playerCount);
        for (int seatNo = 1; seatNo <= playerCount; seatNo++) {
            order.add(seatNo);
        }
        return order;
    }

    private int nextSeat(int seatNo, int playerCount) {
        return seatNo % playerCount + 1;
    }

    private int thirdPlayerToLeft(int seatNo, int playerCount) {
        return ((seatNo + 2) % playerCount) + 1;
    }

    private Map<String, Integer> emptyResources() {
        Map<String, Integer> resources = new LinkedHashMap<>();
        for (String resource : List.of("BRICK", "LUMBER", "WOOL", "GRAIN", "ORE")) {
            resources.put(resource, 0);
        }
        return resources;
    }

    private Map<String, Integer> emptyCommodities() {
        Map<String, Integer> commodities = new LinkedHashMap<>();
        for (String commodity : List.of("PAPER", "CLOTH", "COIN")) {
            commodities.put(commodity, 0);
        }
        return commodities;
    }

    private Map<String, Integer> emptyCityImprovements() {
        Map<String, Integer> improvements = new LinkedHashMap<>();
        for (String improvement : List.of("SCIENCE", "TRADE", "POLITICS")) {
            improvements.put(improvement, 0);
        }
        return improvements;
    }

    private void normalizeBoardCoordinates(State state) {
        double minX = state.vertices.stream().mapToDouble(vertex -> vertex.x).min().orElse(0);
        double minY = state.vertices.stream().mapToDouble(vertex -> vertex.y).min().orElse(0);
        double maxX = state.vertices.stream().mapToDouble(vertex -> vertex.x).max().orElse(1);
        double maxY = state.vertices.stream().mapToDouble(vertex -> vertex.y).max().orElse(1);
        double width = Math.max(1.0, maxX - minX);
        double height = Math.max(1.0, maxY - minY);
        for (Hex hex : state.hexes) {
            hex.x = ((hex.x - minX) / width) * 100;
            hex.y = ((hex.y - minY) / height) * 100;
        }
        for (Vertex vertex : state.vertices) {
            vertex.x = ((vertex.x - minX) / width) * 100;
            vertex.y = ((vertex.y - minY) / height) * 100;
        }
        for (Edge edge : state.edges) {
            edge.x = ((edge.x - minX) / width) * 100;
            edge.y = ((edge.y - minY) / height) * 100;
        }
        for (FishingGround ground : state.fishingGrounds) {
            ground.x = ((ground.x - minX) / width) * 100;
            ground.y = ((ground.y - minY) / height) * 100;
        }
        for (ClothVillage village : state.clothVillages) {
            village.x = ((village.x - minX) / width) * 100;
            village.y = ((village.y - minY) / height) * 100;
        }
    }

    private double centerX(int q, int r) {
        return Math.sqrt(3) * (q + r / 2.0);
    }

    private double centerY(int r) {
        return 1.5 * r;
    }

    private double[] cornerPoint(double cx, double cy, int corner) {
        double angle = Math.toRadians(60 * corner - 30);
        return new double[]{cx + Math.cos(angle), cy + Math.sin(angle)};
    }

    private String key(double x, double y) {
        return Math.round(x * 1000) + ":" + Math.round(y * 1000);
    }

    private int roll() {
        int value = dieSupplier.getAsInt();
        validateDieValue(value);
        return value;
    }

    private void validateDieValue(Integer value) {
        if (value == null || value < 1 || value > 6) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
    }

    private String eventDie(int value) {
        if (value <= 3) {
            return "BARBARIAN_SHIP";
        }
        if (value == 4) {
            return "SCIENCE";
        }
        if (value == 5) {
            return "TRADE";
        }
        return "POLITICS";
    }

    private String normalizeResource(String value) {
        String normalized = value == null ? "" : value.trim().toUpperCase();
        if (!RESOURCE_LABELS.containsKey(normalized)) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        return normalized;
    }

    private String normalizeTradableCard(State state, String value) {
        String normalized = value == null ? "" : value.trim().toUpperCase();
        if (RESOURCE_LABELS.containsKey(normalized)) {
            return normalized;
        }
        if (state.citiesKnightsRule && COMMODITY_LABELS.containsKey(normalized)) {
            return normalized;
        }
        throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
    }

    private int tradableCardCount(PlayerState player, String cardType) {
        if (RESOURCE_LABELS.containsKey(cardType)) {
            return player.resources.getOrDefault(cardType, 0);
        }
        return player.commodities.getOrDefault(cardType, 0);
    }

    private void takeTradableCard(PlayerState player, String cardType, int amount) {
        if (RESOURCE_LABELS.containsKey(cardType)) {
            player.resources.put(cardType, player.resources.get(cardType) - amount);
            return;
        }
        player.commodities.put(cardType, player.commodities.get(cardType) - amount);
    }

    private void gainTradableCard(PlayerState player, String cardType, int amount) {
        if (RESOURCE_LABELS.containsKey(cardType)) {
            gainResource(player, cardType, amount);
            return;
        }
        gainCommodity(player, cardType, amount);
    }

    private String normalizeCommodity(String value) {
        String normalized = value == null ? "" : value.trim().toUpperCase();
        if (!COMMODITY_LABELS.containsKey(normalized)) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        return normalized;
    }

    private String normalizeImprovementType(String value) {
        String normalized = value == null ? "" : value.trim().toUpperCase();
        if (!CITY_IMPROVEMENT_LABELS.containsKey(normalized)) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        return normalized;
    }

    private boolean edgeContainsVertex(Edge edge, int vertexId) {
        return edge.vertexAId == vertexId || edge.vertexBId == vertexId;
    }

    private boolean validCargoTypes(List<String> cargoTypes) {
        return cargoTypes.stream().allMatch(EXPLORERS_PIRATES_CARGO_TYPES::contains)
                && cargoTypes.stream().filter(EXPLORERS_PIRATES_LARGE_CARGO_TYPES::contains).count() <= 1
                && (cargoTypes.stream().noneMatch(EXPLORERS_PIRATES_LARGE_CARGO_TYPES::contains) || cargoTypes.size() == 1)
                && cargoTypes.size() <= 2;
    }

    private boolean canAddCargo(List<String> currentCargoTypes, String cargoType) {
        if (!EXPLORERS_PIRATES_CARGO_TYPES.contains(cargoType) || !validCargoTypes(currentCargoTypes)) {
            return false;
        }
        if (EXPLORERS_PIRATES_LARGE_CARGO_TYPES.contains(cargoType)) {
            return currentCargoTypes.isEmpty();
        }
        return EXPLORERS_PIRATES_SMALL_CARGO_TYPES.contains(cargoType)
                && currentCargoTypes.stream().noneMatch(EXPLORERS_PIRATES_LARGE_CARGO_TYPES::contains)
                && currentCargoTypes.size() < 2;
    }

    private List<String> edgeCargoTypes(Edge edge) {
        if (edge.cargoTypes == null) {
            edge.cargoTypes = new ArrayList<>();
        }
        if (edge.cargoTypes.isEmpty() && edge.cargoType != null) {
            edge.cargoTypes.add(edge.cargoType);
        }
        syncEdgeCargoType(edge);
        return edge.cargoTypes;
    }

    private List<String> vertexCargoTypes(Vertex vertex) {
        if (vertex.cargoTypes == null) {
            vertex.cargoTypes = new ArrayList<>();
        }
        if (vertex.cargoTypes.isEmpty() && vertex.cargoType != null) {
            vertex.cargoTypes.add(vertex.cargoType);
        }
        syncVertexCargoType(vertex);
        return vertex.cargoTypes;
    }

    private boolean canAddEdgeCargo(Edge edge, String cargoType) {
        return canAddCargo(edgeCargoTypes(edge), cargoType);
    }

    private boolean canAddVertexCargo(Vertex vertex, String cargoType) {
        return canAddCargo(vertexCargoTypes(vertex), cargoType);
    }

    private void addEdgeCargo(Edge edge, String cargoType) {
        if (!canAddEdgeCargo(edge, cargoType)) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        edge.cargoTypes.add(cargoType);
        syncEdgeCargoType(edge);
    }

    private void addVertexCargo(Vertex vertex, String cargoType) {
        if (!canAddVertexCargo(vertex, cargoType)) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        vertex.cargoTypes.add(cargoType);
        syncVertexCargoType(vertex);
    }

    private void removeEdgeCargo(Edge edge, String cargoType) {
        if (!edgeCargoTypes(edge).remove(cargoType)) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        syncEdgeCargoType(edge);
    }

    private void removeVertexCargo(Vertex vertex, String cargoType) {
        if (!vertexCargoTypes(vertex).remove(cargoType)) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        syncVertexCargoType(vertex);
    }

    private void clearEdgeCargo(Edge edge) {
        edgeCargoTypes(edge).clear();
        syncEdgeCargoType(edge);
    }

    private void setEdgeCargo(Edge edge, List<String> cargoTypes) {
        if (!validCargoTypes(cargoTypes)) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        edge.cargoTypes = new ArrayList<>(cargoTypes);
        syncEdgeCargoType(edge);
    }

    private void setVertexCargo(Vertex vertex, List<String> cargoTypes) {
        if (!validCargoTypes(cargoTypes)) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        vertex.cargoTypes = new ArrayList<>(cargoTypes);
        syncVertexCargoType(vertex);
    }

    private void syncEdgeCargoType(Edge edge) {
        edge.cargoType = edge.cargoTypes == null || edge.cargoTypes.isEmpty() ? null : edge.cargoTypes.get(0);
    }

    private void syncVertexCargoType(Vertex vertex) {
        vertex.cargoType = vertex.cargoTypes == null || vertex.cargoTypes.isEmpty() ? null : vertex.cargoTypes.get(0);
    }

    private String firstCargoType(List<String> first, List<String> second) {
        if (!first.isEmpty()) {
            return first.get(0);
        }
        return second.isEmpty() ? null : second.get(0);
    }

    private String normalizeDeliverableCargo(String requestedCargoType, List<String> cargoTypes) {
        List<String> deliverable = cargoTypes.stream()
                .filter(cargoType -> "FISH".equals(cargoType) || "SPICE".equals(cargoType))
                .collect(Collectors.toList());
        if (deliverable.isEmpty()) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        if (requestedCargoType == null || requestedCargoType.isBlank()) {
            return deliverable.get(0);
        }
        String normalized = requestedCargoType.trim().toUpperCase();
        if (!deliverable.contains(normalized)) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        return normalized;
    }

    private boolean edgesShareVertex(Edge first, Edge second) {
        return first.vertexAId == second.vertexAId
                || first.vertexAId == second.vertexBId
                || first.vertexBId == second.vertexAId
                || first.vertexBId == second.vertexBId;
    }

    private boolean touchesCouncilDock(State state, Edge ship, int seatNo) {
        if (state.councilDockEdgeIds != null && !state.councilDockEdgeIds.isEmpty()) {
            return state.councilDockEdgeIds.stream()
                    .map(edgeId -> edge(state, edgeId))
                    .anyMatch(dock -> dock.id == ship.id || edgesShareVertex(dock, ship));
        }
        return List.of(vertex(state, ship.vertexAId), vertex(state, ship.vertexBId)).stream()
                .anyMatch(vertex -> Objects.equals(vertex.ownerSeatNo, seatNo)
                        && "HARBOR_SETTLEMENT".equals(vertex.buildingType));
    }

    private boolean touchesOwnedHarborSettlement(State state, Edge ship, int seatNo) {
        return List.of(vertex(state, ship.vertexAId), vertex(state, ship.vertexBId)).stream()
                .anyMatch(vertex -> Objects.equals(vertex.ownerSeatNo, seatNo)
                        && "HARBOR_SETTLEMENT".equals(vertex.buildingType));
    }

    private int spiceAdvantageCount(State state, int seatNo, String advantageType) {
        return (int) state.hexes.stream()
                .filter(hex -> "SPICE".equals(hex.missionType))
                .filter(hex -> advantageType.equals(hex.spiceAdvantageType))
                .filter(hex -> hex.crewSeatNos.contains(seatNo))
                .count();
    }

    private boolean playerShipTouchesHex(State state, int seatNo, int hexId) {
        return state.edges.stream()
                .filter(edge -> Objects.equals(edge.ownerSeatNo, seatNo))
                .filter(edge -> "SHIP".equals(edge.routeType))
                .anyMatch(edge -> edge.hexIds.contains(hexId));
    }

    private boolean hasUndiscoveredAdjacentHex(State state, Edge ship) {
        return adjacentHexesToShip(state, ship).stream().anyMatch(hex -> !hex.discovered);
    }

    private void discoverFromShip(State state, int seatNo, Edge ship) {
        List<Hex> discoveredHexes = adjacentHexesToShip(state, ship).stream()
                .filter(hex -> !hex.discovered)
                .collect(Collectors.toList());
        if (discoveredHexes.isEmpty()) {
            return;
        }
        PlayerState player = player(state, seatNo);
        for (Hex hex : discoveredHexes) {
            hex.discovered = true;
            gainGold(player, 2);
            addEvent(state, "DISCOVER_HEX", seatNo, null, ship.id, 2, hex.id, null, discoveryEventType(hex));
        }
    }

    private void discoverFogIslandsFromEdge(State state, int seatNo, Edge edge) {
        if (!fogIslandsScenario(state)) {
            return;
        }
        List<Hex> discoveredHexes = adjacentFogHexesToEdge(state, edge).stream()
                .filter(hex -> !hex.discovered)
                .collect(Collectors.toList());
        if (discoveredHexes.isEmpty()) {
            return;
        }
        PlayerState player = player(state, seatNo);
        for (Hex hex : discoveredHexes) {
            hex.discovered = true;
            String rewardResource = RESOURCE_BY_TERRAIN.get(hex.terrain);
            if (rewardResource != null) {
                gainResource(player, rewardResource, 1);
                addEvent(state, "DISCOVER_HEX", seatNo, null, edge.id, 1, hex.id, null, hex.terrain);
            } else if ("GOLD".equals(hex.terrain)) {
                addGoldChoice(state, seatNo, 1, hex.id);
                addEvent(state, "DISCOVER_HEX", seatNo, null, edge.id, 1, hex.id, null, "GOLD");
            } else {
                addEvent(state, "DISCOVER_HEX", seatNo, null, edge.id, 0, hex.id, null, hex.terrain);
            }
        }
        if (!state.pendingGoldChoices.isEmpty() && "ACTION".equals(state.phase)) {
            state.phase = "GOLD_CHOICE";
            state.postGoldChoicePhase = "ACTION";
        }
    }

    private List<Hex> adjacentFogHexesToEdge(State state, Edge edge) {
        Set<Integer> hexIds = new HashSet<>(edge.hexIds);
        hexIds.addAll(vertex(state, edge.vertexAId).hexIds);
        hexIds.addAll(vertex(state, edge.vertexBId).hexIds);
        return hexIds.stream()
                .map(hexId -> hex(state, hexId))
                .filter(hex -> isSeafarersFogCoord(hex.q, hex.r))
                .collect(Collectors.toList());
    }

    private String discoveryEventType(Hex hex) {
        if (hex.missionType != null && !hex.missionType.isBlank()) {
            return hex.missionType;
        }
        return hex.terrain;
    }

    private List<Hex> adjacentHexesToShip(State state, Edge ship) {
        Set<Integer> hexIds = new HashSet<>(ship.hexIds);
        hexIds.addAll(vertex(state, ship.vertexAId).hexIds);
        hexIds.addAll(vertex(state, ship.vertexBId).hexIds);
        return hexIds.stream()
                .map(hexId -> hex(state, hexId))
                .filter(hex -> state.explorersPiratesRule)
                .filter(hex -> hex.islandId != state.mainIslandId)
                .collect(Collectors.toList());
    }

    private boolean isWaterEdge(State state, Edge edge) {
        return edge.hexIds.stream().map(hexId -> hex(state, hexId)).anyMatch(hex -> "SEA".equals(hex.terrain));
    }

    private boolean largeVariant(TabletopGameVariant variant) {
        return "FIVE_SIX".equals(variant.getCode())
                || "TRADERS_BARBARIANS_FIVE_SIX".equals(variant.getCode())
                || "SEAFARERS".equals(variant.getCode())
                || "SEAFARERS_FOG_ISLANDS".equals(variant.getCode())
                || "SEAFARERS_THROUGH_DESERT".equals(variant.getCode())
                || "SEAFARERS_FORGOTTEN_TRIBE".equals(variant.getCode())
                || "SEAFARERS_CLOTH".equals(variant.getCode())
                || "EXPLORERS_PIRATES".equals(variant.getCode());
    }

    private boolean seafarersVariant(TabletopGameVariant variant) {
        return "SEAFARERS".equals(variant.getCode())
                || "SEAFARERS_FOUR_ISLANDS".equals(variant.getCode())
                || "SEAFARERS_FOG_ISLANDS".equals(variant.getCode())
                || "SEAFARERS_THROUGH_DESERT".equals(variant.getCode())
                || "SEAFARERS_FORGOTTEN_TRIBE".equals(variant.getCode())
                || "SEAFARERS_CLOTH".equals(variant.getCode())
                || "EXPLORERS_PIRATES".equals(variant.getCode());
    }

    private String seafarersScenarioCode(TabletopGameVariant variant) {
        if ("SEAFARERS_CLOTH".equals(variant.getCode())) {
            return "CLOTH";
        }
        if ("SEAFARERS_FORGOTTEN_TRIBE".equals(variant.getCode())) {
            return "FORGOTTEN_TRIBE";
        }
        if ("SEAFARERS_THROUGH_DESERT".equals(variant.getCode())) {
            return "THROUGH_DESERT";
        }
        if ("SEAFARERS_FOG_ISLANDS".equals(variant.getCode())) {
            return "FOG_ISLANDS";
        }
        if ("SEAFARERS_FOUR_ISLANDS".equals(variant.getCode())) {
            return "FOUR_ISLANDS";
        }
        if ("SEAFARERS".equals(variant.getCode())) {
            return "NEW_SHORES";
        }
        return "";
    }

    private boolean newShoresScenario(State state) {
        return state.seafarersRule && !state.explorersPiratesRule && "NEW_SHORES".equals(state.seafarersScenarioCode);
    }

    private boolean fourIslandsScenario(State state) {
        return state.seafarersRule && !state.explorersPiratesRule && "FOUR_ISLANDS".equals(state.seafarersScenarioCode);
    }

    private boolean fogIslandsScenario(State state) {
        return state.seafarersRule && !state.explorersPiratesRule && "FOG_ISLANDS".equals(state.seafarersScenarioCode);
    }

    private boolean throughDesertScenario(State state) {
        return state.seafarersRule && !state.explorersPiratesRule && "THROUGH_DESERT".equals(state.seafarersScenarioCode);
    }

    private boolean forgottenTribeScenario(State state) {
        return state.seafarersRule && !state.explorersPiratesRule && "FORGOTTEN_TRIBE".equals(state.seafarersScenarioCode);
    }

    private boolean clothForCatanScenario(State state) {
        return state.seafarersRule && !state.explorersPiratesRule && "CLOTH".equals(state.seafarersScenarioCode);
    }

    private boolean citiesKnightsVariant(TabletopGameVariant variant) {
        return "CITIES_KNIGHTS".equals(variant.getCode());
    }

    private boolean tradersBarbariansVariant(TabletopGameVariant variant) {
        return "TRADERS_BARBARIANS".equals(variant.getCode())
                || "TRADERS_BARBARIANS_FIVE_SIX".equals(variant.getCode());
    }

    private boolean friendlyRobberVariant(TabletopGameVariant variant) {
        return "TRADERS_BARBARIANS_FRIENDLY_ROBBER".equals(variant.getCode());
    }

    private boolean fishermenVariant(TabletopGameVariant variant) {
        return "TRADERS_BARBARIANS_FISHERMEN".equals(variant.getCode());
    }

    private boolean riversVariant(TabletopGameVariant variant) {
        return "TRADERS_BARBARIANS_RIVERS".equals(variant.getCode());
    }

    private boolean caravansVariant(TabletopGameVariant variant) {
        return "TRADERS_BARBARIANS_CARAVANS".equals(variant.getCode());
    }

    private boolean barbarianAttackVariant(TabletopGameVariant variant) {
        return "TRADERS_BARBARIANS_BARBARIAN_ATTACK".equals(variant.getCode());
    }

    private boolean explorersPiratesVariant(TabletopGameVariant variant) {
        return "EXPLORERS_PIRATES".equals(variant.getCode());
    }

    private String colorForSeat(int seatNo) {
        List<String> colors = List.of("RED", "BLUE", "WHITE", "ORANGE", "GREEN", "BROWN");
        return colors.get((seatNo - 1) % colors.size());
    }

    private void verifyPhase(State state, String phase) {
        if (!phase.equals(state.phase)) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
    }

    private void verifyTurn(State state, int seatNo) {
        if (state.activeSeatNo != seatNo) {
            throw new BusinessLogicException(ExceptionCode.ACCESS_DENIED);
        }
    }

    private PlayerState player(State state, int seatNo) {
        return state.players.stream()
                .filter(player -> player.seatNo == seatNo)
                .findFirst()
                .orElseThrow(() -> new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE));
    }

    private Hex hex(State state, Integer hexId) {
        if (hexId == null) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        return state.hexes.stream()
                .filter(hex -> hex.id == hexId)
                .findFirst()
                .orElseThrow(() -> new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE));
    }

    private Vertex vertex(State state, Integer vertexId) {
        if (vertexId == null) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        return state.vertices.stream()
                .filter(vertex -> vertex.id == vertexId)
                .findFirst()
                .orElseThrow(() -> new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE));
    }

    private Edge edge(State state, Integer edgeId) {
        if (edgeId == null) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        return state.edges.stream()
                .filter(edge -> edge.id == edgeId)
                .findFirst()
                .orElseThrow(() -> new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE));
    }

    private void addEvent(State state, String eventType, int seatNo, Integer vertexId, Integer edgeId, int value) {
        addEvent(state, eventType, seatNo, vertexId, edgeId, value, null, null, null);
    }

    private void addEvent(State state,
                          String eventType,
                          int seatNo,
                          Integer vertexId,
                          Integer edgeId,
                          int value,
                          Integer hexId,
                          Integer targetSeatNo,
                          String resourceType) {
        Event event = new Event();
        event.eventNo = state.events.size() + 1;
        event.eventType = eventType;
        event.seatNo = seatNo;
        event.vertexId = vertexId;
        event.edgeId = edgeId;
        event.hexId = hexId;
        event.targetSeatNo = targetSeatNo;
        event.resourceType = resourceType;
        event.value = value;
        state.events.add(event);
    }

    public static class State {
        public String game;
        public String variantCode;
        public String variantName;
        public int playerCount;
        public List<Integer> botSeatNos = new ArrayList<>();
        public List<TabletopBotProfile.Snapshot> botProfiles = new ArrayList<>();
        public String phase;
        public int activeSeatNo;
        public int turnNo;
        public boolean pairedTurnRule;
        public boolean seafarersRule;
        public boolean citiesKnightsRule;
        public boolean tradersBarbariansRule;
        public boolean fishermenRule;
        public boolean riversRule;
        public boolean caravansRule;
        public boolean barbarianAttackRule;
        public boolean explorersPiratesRule;
        public boolean friendlyRobberRule;
        public String seafarersScenarioCode;
        public String postGoldChoicePhase;
        public String postDiscardPhase;
        public String postProgressDiscardPhase;
        public int pendingProgressDiscardOriginSeatNo;
        public int catanianOneSeatNo;
        public int catanianTwoSeatNo;
        public int winningPoints;
        public int winnerSeatNo;
        public int robberHexId;
        public int pirateHexId;
        public int pirateOwnerSeatNo;
        public int mainIslandId;
        public int foreignIslandCount;
        public int fishHaulRolledTurnNo = -1;
        public int fishHaulDie;
        public int fishHaulsInSupply;
        public int clothVillageGeneralSupply;
        public int barbarianPosition;
        public int barbarianTrackLength = 7;
        public int barbarianAttacks;
        public int merchantSeatNo;
        public int merchantHexId;
        public String merchantResourceType;
        public int merchantFleetSeatNo;
        public String merchantFleetCardType;
        public int merchantFleetTurnNo;
        public int pendingDeserterAttackerSeatNo;
        public int pendingDeserterTargetSeatNo;
        public int pendingDeserterKnightLevel;
        public boolean pendingDeserterKnightActive;
        public int pendingIntrigueAttackerSeatNo;
        public int pendingIntrigueTargetSeatNo;
        public int pendingIntrigueSourceVertexId;
        public int pendingIntrigueKnightLevel;
        public boolean pendingIntrigueKnightActive;
        public int pendingDisplacedKnightAttackerSeatNo;
        public int pendingDisplacedKnightTargetSeatNo;
        public int pendingDisplacedKnightSourceVertexId;
        public int pendingDisplacedKnightLevel;
        public boolean pendingDisplacedKnightActive;
        public int pendingCommercialHarborSeatNo;
        public String pendingCommercialHarborResourceType;
        public int pendingMasterMerchantAttackerSeatNo;
        public int pendingMasterMerchantTargetSeatNo;
        public int pendingMasterMerchantCount;
        public int pendingSpyAttackerSeatNo;
        public int pendingSpyTargetSeatNo;
        public int pendingWeddingAttackerSeatNo;
        public List<Integer> pendingDefenderProgressSeatNos = new ArrayList<>();
        public List<Integer> pendingCommercialHarborSeatNos = new ArrayList<>();
        public List<Integer> pendingWeddingSeatNos = new ArrayList<>();
        public DomesticTrade pendingDomesticTrade;
        public int lastRoll;
        public int redDie;
        public String eventDie;
        public int setupStepIndex;
        public int currentLongestRoadSeatNo;
        public int currentLargestArmySeatNo;
        public int currentStrongestPortsSeatNo;
        public int currentRichestSettlerSeatNo;
        public int oasisHexId;
        public int camelSupply;
        public int pendingCamelPlacements;
        public int camelPlacementTurnSeatNo;
        public int camelBidStarterSeatNo;
        public int camelBidCurrentSeatNo;
        public int camelPlacerSeatNo;
        public int barbarianAttackSupply;
        public List<Integer> setupOrder = new ArrayList<>();
        public List<Integer> pendingDiscardSeatNos = new ArrayList<>();
        public List<Integer> pendingProgressDiscardSeatNos = new ArrayList<>();
        public List<GoldChoice> pendingGoldChoices = new ArrayList<>();
        public List<AqueductChoice> pendingAqueductChoices = new ArrayList<>();
        public List<Integer> councilDockEdgeIds = new ArrayList<>();
        public List<Integer> camelStartEdgeIds = new ArrayList<>();
        public List<Integer> dice = new ArrayList<>();
        public List<Integer> fishermenTokenSupply = new ArrayList<>();
        public List<Integer> fishermenTokenDiscard = new ArrayList<>();
        public Map<String, String> resourceLabels = new LinkedHashMap<>();
        public Map<String, String> commodityLabels = new LinkedHashMap<>();
        public Map<String, String> cityImprovementLabels = new LinkedHashMap<>();
        public Map<String, String> developmentCardLabels = new LinkedHashMap<>();
        public Map<String, String> progressCardLabels = new LinkedHashMap<>();
        public Map<String, Integer> resourceBank = new LinkedHashMap<>();
        public Map<String, Integer> metropolisSeatNosByType = new LinkedHashMap<>();
        public List<Hex> hexes = new ArrayList<>();
        public List<Vertex> vertices = new ArrayList<>();
        public List<Edge> edges = new ArrayList<>();
        public List<Port> ports = new ArrayList<>();
        public List<FishingGround> fishingGrounds = new ArrayList<>();
        public List<ClothVillage> clothVillages = new ArrayList<>();
        public List<DevelopmentCard> developmentDeck = new ArrayList<>();
        public List<DevelopmentCard> developmentDiscard = new ArrayList<>();
        public Map<String, List<ProgressCard>> progressDecksByType = new LinkedHashMap<>();
        public Map<String, List<ProgressCard>> progressDiscardsByType = new LinkedHashMap<>();
        public List<PlayerState> players = new ArrayList<>();
        public List<CamelBid> camelBids = new ArrayList<>();
        public List<Event> events = new ArrayList<>();
    }

    public static class Hex {
        public int id;
        public int q;
        public int r;
        public double x;
        public double y;
        public String terrain;
        public Integer numberToken;
        public int islandId;
        public boolean foreignIsland;
        public boolean forgottenTribeIsland;
        public boolean riverTile;
        public boolean oasis;
        public boolean barbarianCoastal;
        public int barbarianCount;
        public boolean barbarianConquered;
        public boolean discovered = true;
        public String missionType;
        public String cargoType;
        public String spiceAdvantageType;
        public boolean pirateLairCaptured;
        public List<Integer> crewSeatNos = new ArrayList<>();
        public List<Integer> vertexIds = new ArrayList<>();
        public List<Integer> edgeIds = new ArrayList<>();
    }

    public static class Vertex {
        public int id;
        public double x;
        public double y;
        public Integer ownerSeatNo;
        public String buildingType;
        public String portType;
        public String cargoType;
        public List<String> cargoTypes = new ArrayList<>();
        public boolean cityWall;
        public Integer knightOwnerSeatNo;
        public int knightLevel;
        public boolean knightActive;
        public int knightBuiltTurnNo;
        public int knightActivatedTurnNo;
        public List<Integer> hexIds = new ArrayList<>();
        public List<Integer> edgeIds = new ArrayList<>();
        public List<Integer> adjacentVertexIds = new ArrayList<>();
        public boolean riverVertex;
    }

    public static class Edge {
        public int id;
        public double x;
        public double y;
        public int vertexAId;
        public int vertexBId;
        public Integer ownerSeatNo;
        public String routeType;
        public String cargoType;
        public List<String> cargoTypes = new ArrayList<>();
        public int builtTurnNo;
        public int movedTurnNo;
        public boolean riverEdge;
        public boolean bridgeSite;
        public boolean camel;
        public int camelOrder;
        public boolean clothRouteClosed;
        public Integer barbarianKnightOwnerSeatNo;
        public String forgottenTribeGiftType;
        public String forgottenTribeGiftPortType;
        public Integer forgottenTribeGiftClaimedSeatNo;
        public List<Integer> hexIds = new ArrayList<>();
    }

    public static class PlayerState {
        public int seatNo;
        public String color;
        public int victoryPoints;
        public int publicVictoryPoints;
        public int developmentVictoryPoints;
        public int resourceCount;
        public int commodityCount;
        public int developmentCardCount;
        public int progressCardCount;
        public int setupSettlements;
        public int remainingRoads = 15;
        public int remainingSettlements = 5;
        public int remainingCities = 4;
        public int remainingShips;
        public int remainingHarborSettlements;
        public int remainingKnights;
        public int remainingBridges;
        public int remainingBarbarianKnights;
        public int remainingSettlers;
        public int remainingCrews;
        public int gold;
        public int missionVictoryPoints;
        public int fishDelivered;
        public int spiceDelivered;
        public int pirateLairsCaptured;
        public int fishMissionVictoryPoints;
        public int spiceMissionVictoryPoints;
        public int pirateMissionVictoryPoints;
        public int specialVictoryPoints;
        public int forgottenTribeVictoryPoints;
        public int forgottenTribeGiftsClaimed;
        public int clothBolts;
        public int clothVictoryPoints;
        public int clothVillagesConnected;
        public int playedKnightCount;
        public int longestRoadLength;
        public int devCardPlayedTurnNo;
        public int shipMovedTurnNo;
        public int knightPromotedTurnNo;
        public int fastGoldSalesTurnNo = -1;
        public int fastGoldSalesThisTurn;
        public int riverGoldTradeTurnNo = -1;
        public int riverGoldTradesThisTurn;
        public int cityWallCount;
        public int defenderPoints;
        public int harborPoints;
        public int caravanVictoryPoints;
        public int capturedBarbarians;
        public int barbarianAttackVictoryPoints;
        public int fishermenFishTokenCount;
        public int fishermenFishTotal;
        public boolean hasLargestArmy;
        public boolean hasLongestRoad;
        public boolean hasStrongestPorts;
        public boolean richestSettler;
        public boolean poorSettler;
        public boolean hasOldBoot;
        public boolean bestFisher;
        public boolean greatestSpiceMerchant;
        public boolean greatestPirateScourge;
        public Map<String, Integer> resources = new LinkedHashMap<>();
        public Map<String, Integer> commodities = new LinkedHashMap<>();
        public Map<String, Integer> cityImprovements = new LinkedHashMap<>();
        public List<String> metropolisTypes = new ArrayList<>();
        public List<Integer> homeIslandIds = new ArrayList<>();
        public List<Integer> settledForeignIslandIds = new ArrayList<>();
        public List<String> pendingForgottenTribePortTypes = new ArrayList<>();
        public List<Integer> connectedClothVillageIds = new ArrayList<>();
        public List<Integer> fishermenTokens = new ArrayList<>();
        public List<DevelopmentCard> developmentCards = new ArrayList<>();
        public List<ProgressCard> progressCards = new ArrayList<>();
    }

    public static class FishingGround {
        public int id;
        public int edgeId;
        public int numberToken;
        public double x;
        public double y;
        public List<Integer> vertexIds = new ArrayList<>();
    }

    public static class ClothVillage {
        public int id;
        public int vertexId;
        public int numberToken;
        public int supply;
        public double x;
        public double y;
        public List<Integer> connectedSeatNos = new ArrayList<>();
    }

    public static class Port {
        public int id;
        public int edgeId;
        public List<Integer> vertexIds = new ArrayList<>();
        public String portType;
        public int ratio;
    }

    public static class GoldChoice {
        public int choiceNo;
        public int seatNo;
        public int amount;
        public int hexId;
    }

    public static class AqueductChoice {
        public int choiceNo;
        public int seatNo;
    }

    public static class DomesticTrade {
        public int tradeNo;
        public int proposerSeatNo;
        public int targetSeatNo;
        public Map<String, Integer> offerResources = new LinkedHashMap<>();
        public Map<String, Integer> requestResources = new LinkedHashMap<>();
    }

    public static class CamelBid {
        public int seatNo;
        public int wool;
        public int grain;
        public int total;
    }

    public static class DevelopmentCard {
        public String id;
        public String type;
        public int purchasedTurnNo;
        public int playedTurnNo;
    }

    public static class ProgressCard {
        public String id;
        public String deckType;
        public String type;
        public String title;
        public int drawnTurnNo;
        public int playedTurnNo;
    }

    public static class Event {
        public int eventNo;
        public String eventType;
        public int seatNo;
        public Integer vertexId;
        public Integer edgeId;
        public Integer hexId;
        public Integer targetSeatNo;
        public String resourceType;
        public int value;
    }

    private static class SetupChoice {
        private int vertexId;
        private int edgeId;
        private double score;
    }

    private static class CatanDiscardChoice {
        private Map<String, Integer> resources = new LinkedHashMap<>();
        private Map<String, Integer> commodities = new LinkedHashMap<>();
    }

    private static class FishermenAward {
        private final int seatNo;
        private final int amount;
        private final int groundId;

        private FishermenAward(int seatNo, int amount, int groundId) {
            this.seatNo = seatNo;
            this.amount = amount;
            this.groundId = groundId;
        }

        private int seatNo() {
            return seatNo;
        }

        private int amount() {
            return amount;
        }

        private int groundId() {
            return groundId;
        }
    }

    private static class Axial {
        private final int q;
        private final int r;

        private Axial(int q, int r) {
            this.q = q;
            this.r = r;
        }
    }
}

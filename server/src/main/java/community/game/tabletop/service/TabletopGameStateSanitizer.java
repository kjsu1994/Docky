package community.game.tabletop.service;

import community.game.tabletop.entity.TabletopGameRoom;
import community.game.tabletop.entity.TabletopGameRoomMember;
import community.game.tabletop.repository.TabletopGameRoomMemberRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 보드게임별 비공개 정보(손패·비밀 자원·미탐험 타일 등)를 조회자 좌석 기준으로 마스킹하는 Sanitizer.
 */
@Component
@RequiredArgsConstructor
public class TabletopGameStateSanitizer {
    private static final Set<String> CATAN_PRIVATE_EVENT_RESOURCE_TYPES = Set.of(
            "MOVE_ROBBER",
            "MOVE_PIRATE",
            "SPEND_FISH_STEAL_RESOURCE",
            "PROGRESS_SPY"
    );

    private final TabletopGameRoomMemberRepository roomMemberRepository;
    private final CitadelsRules citadelsRules;
    private final SixNimmtRules sixNimmtRules;
    private final TelestrationsRules telestrationsRules;
    private final MafiaRules mafiaRules;
    private final PokerRules pokerRules;
    private final SplendorRules splendorRules;

    public CatanRules.State sanitizeCatanState(TabletopGameRoom room,
                                               CatanRules.State source,
                                               Long viewerMemberId) {
        Integer viewerSeatNo = resolveViewerSeatNo(room, viewerMemberId);
        CatanRules.State target = new CatanRules.State();
        target.game = source.game;
        target.variantCode = source.variantCode;
        target.variantName = source.variantName;
        target.playerCount = source.playerCount;
        target.botSeatNos = new ArrayList<>(source.botSeatNos == null ? List.of() : source.botSeatNos);
        target.botProfiles = TabletopBotProfile.copySnapshots(source.botProfiles, "CATAN", target.botSeatNos);
        target.phase = source.phase;
        target.activeSeatNo = source.activeSeatNo;
        target.turnNo = source.turnNo;
        target.pairedTurnRule = source.pairedTurnRule;
        target.seafarersRule = source.seafarersRule;
        target.citiesKnightsRule = source.citiesKnightsRule;
        target.tradersBarbariansRule = source.tradersBarbariansRule;
        target.fishermenRule = source.fishermenRule;
        target.riversRule = source.riversRule;
        target.caravansRule = source.caravansRule;
        target.barbarianAttackRule = source.barbarianAttackRule;
        target.explorersPiratesRule = source.explorersPiratesRule;
        target.friendlyRobberRule = source.friendlyRobberRule;
        target.seafarersScenarioCode = source.seafarersScenarioCode;
        target.postGoldChoicePhase = source.postGoldChoicePhase;
        target.postDiscardPhase = source.postDiscardPhase;
        target.postProgressDiscardPhase = source.postProgressDiscardPhase;
        target.pendingProgressDiscardOriginSeatNo = source.pendingProgressDiscardOriginSeatNo;
        target.catanianOneSeatNo = source.catanianOneSeatNo;
        target.catanianTwoSeatNo = source.catanianTwoSeatNo;
        target.winningPoints = source.winningPoints;
        target.winnerSeatNo = source.winnerSeatNo;
        target.robberHexId = source.robberHexId;
        target.pirateHexId = source.pirateHexId;
        target.pirateOwnerSeatNo = source.pirateOwnerSeatNo;
        target.mainIslandId = source.mainIslandId;
        target.foreignIslandCount = source.foreignIslandCount;
        target.fishHaulRolledTurnNo = source.fishHaulRolledTurnNo;
        target.fishHaulDie = source.fishHaulDie;
        target.fishHaulsInSupply = source.fishHaulsInSupply;
        target.clothVillageGeneralSupply = source.clothVillageGeneralSupply;
        target.barbarianPosition = source.barbarianPosition;
        target.barbarianTrackLength = source.barbarianTrackLength;
        target.barbarianAttacks = source.barbarianAttacks;
        target.merchantSeatNo = source.merchantSeatNo;
        target.merchantHexId = source.merchantHexId;
        target.merchantResourceType = source.merchantResourceType;
        target.merchantFleetSeatNo = source.merchantFleetSeatNo;
        target.merchantFleetCardType = source.merchantFleetCardType;
        target.merchantFleetTurnNo = source.merchantFleetTurnNo;
        target.pendingDeserterAttackerSeatNo = source.pendingDeserterAttackerSeatNo;
        target.pendingDeserterTargetSeatNo = source.pendingDeserterTargetSeatNo;
        target.pendingDeserterKnightLevel = source.pendingDeserterKnightLevel;
        target.pendingDeserterKnightActive = source.pendingDeserterKnightActive;
        target.pendingIntrigueAttackerSeatNo = source.pendingIntrigueAttackerSeatNo;
        target.pendingIntrigueTargetSeatNo = source.pendingIntrigueTargetSeatNo;
        target.pendingIntrigueSourceVertexId = source.pendingIntrigueSourceVertexId;
        target.pendingIntrigueKnightLevel = source.pendingIntrigueKnightLevel;
        target.pendingIntrigueKnightActive = source.pendingIntrigueKnightActive;
        target.pendingCommercialHarborSeatNo = source.pendingCommercialHarborSeatNo;
        target.pendingCommercialHarborResourceType = source.pendingCommercialHarborResourceType;
        target.pendingMasterMerchantAttackerSeatNo = source.pendingMasterMerchantAttackerSeatNo;
        target.pendingMasterMerchantTargetSeatNo = source.pendingMasterMerchantTargetSeatNo;
        target.pendingMasterMerchantCount = source.pendingMasterMerchantCount;
        target.pendingSpyAttackerSeatNo = source.pendingSpyAttackerSeatNo;
        target.pendingSpyTargetSeatNo = source.pendingSpyTargetSeatNo;
        target.pendingWeddingAttackerSeatNo = source.pendingWeddingAttackerSeatNo;
        target.pendingCommercialHarborSeatNos = source.pendingCommercialHarborSeatNos;
        target.pendingWeddingSeatNos = source.pendingWeddingSeatNos;
        target.pendingDomesticTrade = source.pendingDomesticTrade;
        target.lastRoll = source.lastRoll;
        target.redDie = source.redDie;
        target.eventDie = source.eventDie;
        target.setupStepIndex = source.setupStepIndex;
        target.currentLongestRoadSeatNo = source.currentLongestRoadSeatNo;
        target.currentLargestArmySeatNo = source.currentLargestArmySeatNo;
        target.currentStrongestPortsSeatNo = source.currentStrongestPortsSeatNo;
        target.currentRichestSettlerSeatNo = source.currentRichestSettlerSeatNo;
        target.oasisHexId = source.oasisHexId;
        target.camelSupply = source.camelSupply;
        target.pendingCamelPlacements = source.pendingCamelPlacements;
        target.camelPlacementTurnSeatNo = source.camelPlacementTurnSeatNo;
        target.camelBidStarterSeatNo = source.camelBidStarterSeatNo;
        target.camelBidCurrentSeatNo = source.camelBidCurrentSeatNo;
        target.camelPlacerSeatNo = source.camelPlacerSeatNo;
        target.barbarianAttackSupply = source.barbarianAttackSupply;
        target.setupOrder = source.setupOrder;
        target.pendingDiscardSeatNos = source.pendingDiscardSeatNos;
        target.pendingProgressDiscardSeatNos = source.pendingProgressDiscardSeatNos;
        target.pendingGoldChoices = source.pendingGoldChoices;
        target.pendingAqueductChoices = source.pendingAqueductChoices;
        target.councilDockEdgeIds = source.councilDockEdgeIds;
        target.camelStartEdgeIds = source.camelStartEdgeIds;
        target.dice = source.dice;
        target.fishermenTokenSupply = List.of();
        target.fishermenTokenDiscard = List.of();
        target.resourceLabels = source.resourceLabels;
        target.commodityLabels = source.commodityLabels;
        target.cityImprovementLabels = source.cityImprovementLabels;
        target.developmentCardLabels = source.developmentCardLabels;
        target.progressCardLabels = source.progressCardLabels;
        target.resourceBank = catanResourceBank(source);
        target.metropolisSeatNosByType = source.metropolisSeatNosByType;
        target.hexes = sanitizeCatanHexes(source);
        target.vertices = source.vertices;
        target.edges = source.edges;
        target.ports = source.ports;
        target.fishingGrounds = source.fishingGrounds;
        target.clothVillages = source.clothVillages;
        target.camelBids = source.camelBids;
        target.events = source.events.stream()
                .map(event -> sanitizeCatanEvent(event, viewerSeatNo))
                .collect(Collectors.toList());
        for (CatanRules.PlayerState player : source.players) {
            CatanRules.PlayerState nextPlayer = new CatanRules.PlayerState();
            nextPlayer.seatNo = player.seatNo;
            nextPlayer.color = player.color;
            nextPlayer.publicVictoryPoints = player.publicVictoryPoints;
            nextPlayer.developmentVictoryPoints = viewerSeatNo != null && viewerSeatNo == player.seatNo ? player.developmentVictoryPoints : 0;
            nextPlayer.victoryPoints = viewerSeatNo != null && viewerSeatNo == player.seatNo ? player.victoryPoints : player.publicVictoryPoints;
            nextPlayer.resourceCount = player.resources.values().stream().mapToInt(Integer::intValue).sum();
            nextPlayer.commodityCount = player.commodities.values().stream().mapToInt(Integer::intValue).sum();
            nextPlayer.developmentCardCount = player.developmentCards.size();
            nextPlayer.progressCardCount = player.progressCards.size();
            nextPlayer.setupSettlements = player.setupSettlements;
            nextPlayer.remainingRoads = player.remainingRoads;
            nextPlayer.remainingSettlements = player.remainingSettlements;
            nextPlayer.remainingCities = player.remainingCities;
            nextPlayer.remainingShips = player.remainingShips;
            nextPlayer.remainingHarborSettlements = player.remainingHarborSettlements;
            nextPlayer.remainingKnights = player.remainingKnights;
            nextPlayer.remainingBridges = player.remainingBridges;
            nextPlayer.remainingBarbarianKnights = player.remainingBarbarianKnights;
            nextPlayer.remainingSettlers = player.remainingSettlers;
            nextPlayer.remainingCrews = player.remainingCrews;
            nextPlayer.gold = player.gold;
            nextPlayer.missionVictoryPoints = player.missionVictoryPoints;
            nextPlayer.fishDelivered = player.fishDelivered;
            nextPlayer.spiceDelivered = player.spiceDelivered;
            nextPlayer.pirateLairsCaptured = player.pirateLairsCaptured;
            nextPlayer.fishMissionVictoryPoints = player.fishMissionVictoryPoints;
            nextPlayer.spiceMissionVictoryPoints = player.spiceMissionVictoryPoints;
            nextPlayer.pirateMissionVictoryPoints = player.pirateMissionVictoryPoints;
            nextPlayer.specialVictoryPoints = player.specialVictoryPoints;
            nextPlayer.forgottenTribeVictoryPoints = player.forgottenTribeVictoryPoints;
            nextPlayer.forgottenTribeGiftsClaimed = player.forgottenTribeGiftsClaimed;
            nextPlayer.clothBolts = player.clothBolts;
            nextPlayer.clothVictoryPoints = player.clothVictoryPoints;
            nextPlayer.clothVillagesConnected = player.clothVillagesConnected;
            nextPlayer.playedKnightCount = player.playedKnightCount;
            nextPlayer.longestRoadLength = player.longestRoadLength;
            nextPlayer.devCardPlayedTurnNo = player.devCardPlayedTurnNo;
            nextPlayer.shipMovedTurnNo = player.shipMovedTurnNo;
            nextPlayer.knightPromotedTurnNo = player.knightPromotedTurnNo;
            nextPlayer.fastGoldSalesTurnNo = player.fastGoldSalesTurnNo;
            nextPlayer.fastGoldSalesThisTurn = player.fastGoldSalesThisTurn;
            nextPlayer.riverGoldTradeTurnNo = player.riverGoldTradeTurnNo;
            nextPlayer.riverGoldTradesThisTurn = player.riverGoldTradesThisTurn;
            nextPlayer.cityWallCount = player.cityWallCount;
            nextPlayer.defenderPoints = player.defenderPoints;
            nextPlayer.harborPoints = player.harborPoints;
            nextPlayer.caravanVictoryPoints = player.caravanVictoryPoints;
            nextPlayer.capturedBarbarians = player.capturedBarbarians;
            nextPlayer.barbarianAttackVictoryPoints = player.barbarianAttackVictoryPoints;
            nextPlayer.fishermenFishTokenCount = player.fishermenTokens.size();
            nextPlayer.fishermenFishTotal = player.fishermenTokens.stream().mapToInt(Integer::intValue).sum();
            nextPlayer.hasLargestArmy = player.hasLargestArmy;
            nextPlayer.hasLongestRoad = player.hasLongestRoad;
            nextPlayer.hasStrongestPorts = player.hasStrongestPorts;
            nextPlayer.richestSettler = player.richestSettler;
            nextPlayer.poorSettler = player.poorSettler;
            nextPlayer.hasOldBoot = player.hasOldBoot;
            nextPlayer.bestFisher = player.bestFisher;
            nextPlayer.greatestSpiceMerchant = player.greatestSpiceMerchant;
            nextPlayer.greatestPirateScourge = player.greatestPirateScourge;
            nextPlayer.cityImprovements = player.cityImprovements;
            nextPlayer.metropolisTypes = player.metropolisTypes;
            nextPlayer.homeIslandIds = player.homeIslandIds;
            nextPlayer.settledForeignIslandIds = player.settledForeignIslandIds;
            nextPlayer.pendingForgottenTribePortTypes = player.pendingForgottenTribePortTypes;
            nextPlayer.connectedClothVillageIds = player.connectedClothVillageIds;
            if (viewerSeatNo != null && viewerSeatNo == player.seatNo) {
                nextPlayer.resources = player.resources;
                nextPlayer.commodities = player.commodities;
                nextPlayer.fishermenTokens = player.fishermenTokens;
                nextPlayer.developmentCards = player.developmentCards;
                nextPlayer.progressCards = player.progressCards;
            } else if (viewerSeatNo != null
                    && viewerSeatNo == source.pendingMasterMerchantAttackerSeatNo
                    && player.seatNo == source.pendingMasterMerchantTargetSeatNo
                    && "MASTER_MERCHANT_CHOOSE".equals(source.phase)) {
                nextPlayer.resources = player.resources;
                nextPlayer.commodities = player.commodities;
            } else if (viewerSeatNo != null
                    && viewerSeatNo == source.pendingSpyAttackerSeatNo
                    && player.seatNo == source.pendingSpyTargetSeatNo
                    && "SPY_CHOOSE".equals(source.phase)) {
                nextPlayer.progressCards = player.progressCards.stream()
                        .filter(card -> !isCatanProgressVictoryPoint(card))
                        .collect(Collectors.toList());
            }
            target.players.add(nextPlayer);
        }
        return target;
    }

    public DalmutiRules.State sanitizeDalmutiState(TabletopGameRoom room,
                                                   DalmutiRules.State source,
                                                   Long viewerMemberId) {
        Integer viewerSeatNo = resolveViewerSeatNo(room, viewerMemberId);
        DalmutiRules.State target = new DalmutiRules.State();
        target.game = source.game;
        target.variantCode = source.variantCode;
        target.variantName = source.variantName;
        target.strippedDeckRule = source.strippedDeckRule;
        target.firstDealRevolutionRule = source.firstDealRevolutionRule;
        target.removedRanks = source.removedRanks;
        target.playerCount = source.playerCount;
        target.botSeatNos = new ArrayList<>(source.botSeatNos == null ? List.of() : source.botSeatNos);
        target.botProfiles = TabletopBotProfile.copySnapshots(source.botProfiles, "DALMUTI", target.botSeatNos);
        target.roundNo = source.roundNo;
        target.phase = source.phase;
        target.activeSeatNo = source.activeSeatNo;
        target.leadSeatNo = source.leadSeatNo;
        target.currentTrick = source.currentTrick;
        target.revolutionDeclared = source.revolutionDeclared;
        target.greaterRevolution = source.greaterRevolution;
        target.revolutionSeatNo = source.revolutionSeatNo;
        target.revolutionEligibleSeatNos = source.revolutionEligibleSeatNos;
        target.revolutionDeclinedSeatNos = source.revolutionDeclinedSeatNos;
        target.consecutivePassSeatNos = source.consecutivePassSeatNos;
        target.outSeatNos = source.outSeatNos;
        target.turnOrderSeatNos = source.turnOrderSeatNos;
        target.nextTurnOrderSeatNos = source.nextTurnOrderSeatNos;
        target.playPile = source.playPile;
        target.events = source.events.stream()
                .map(event -> sanitizeDalmutiEvent(event, viewerSeatNo))
                .collect(Collectors.toList());
        for (DalmutiRules.PlayerState player : source.players) {
            DalmutiRules.PlayerState nextPlayer = new DalmutiRules.PlayerState();
            nextPlayer.seatNo = player.seatNo;
            nextPlayer.role = player.role;
            nextPlayer.nextRole = player.nextRole;
            nextPlayer.outOrder = player.outOrder;
            nextPlayer.score = player.score;
            nextPlayer.roundScore = player.roundScore;
            nextPlayer.handCount = player.hand.size();
            if (viewerSeatNo != null && viewerSeatNo == player.seatNo) {
                nextPlayer.hand = player.hand;
            }
            target.players.add(nextPlayer);
        }
        for (DalmutiRules.TaxExchange exchange : source.taxExchanges) {
            DalmutiRules.TaxExchange nextExchange = new DalmutiRules.TaxExchange();
            nextExchange.dalmutiSeatNo = exchange.dalmutiSeatNo;
            nextExchange.peonSeatNo = exchange.peonSeatNo;
            nextExchange.count = exchange.count;
            nextExchange.completed = exchange.completed;
            if (viewerSeatNo != null && viewerSeatNo == exchange.dalmutiSeatNo) {
                nextExchange.dalmutiReturnCardIds = exchange.dalmutiReturnCardIds;
            }
            target.taxExchanges.add(nextExchange);
        }
        return target;
    }

    public CitadelsRules.State sanitizeCitadelsState(TabletopGameRoom room,
                                                     CitadelsRules.State source,
                                                     Long viewerMemberId) {
        return citadelsRules.sanitize(source, resolveViewerSeatNo(room, viewerMemberId));
    }

    public SixNimmtRules.State sanitizeSixNimmtState(TabletopGameRoom room,
                                                     SixNimmtRules.State source,
                                                     Long viewerMemberId) {
        return sixNimmtRules.sanitize(source, resolveViewerSeatNo(room, viewerMemberId));
    }

    public TelestrationsRules.State sanitizeTelestrationsState(TabletopGameRoom room,
                                                               TelestrationsRules.State source,
                                                               Long viewerMemberId) {
        return telestrationsRules.sanitize(source, resolveViewerSeatNo(room, viewerMemberId));
    }

    public PokerRules.State sanitizePokerState(TabletopGameRoom room,
                                               PokerRules.State source,
                                               Long viewerMemberId) {
        return pokerRules.sanitize(source, resolveViewerSeatNo(room, viewerMemberId));
    }

    public MafiaRules.State sanitizeMafiaState(TabletopGameRoom room,
                                               MafiaRules.State source,
                                               Long viewerMemberId) {
        return mafiaRules.sanitize(source, resolveViewerSeatNo(room, viewerMemberId));
    }

    public SplendorRules.State sanitizeSplendorState(TabletopGameRoom room,
                                                     SplendorRules.State source,
                                                     Long viewerMemberId) {
        return splendorRules.sanitize(source, resolveViewerSeatNo(room, viewerMemberId));
    }

    private Integer resolveViewerSeatNo(TabletopGameRoom room, Long viewerMemberId) {
        if (viewerMemberId == null) {
            return null;
        }
        return roomMemberRepository
                .findByRoomTabletopGameRoomIdAndMemberMemberId(room.getTabletopGameRoomId(), viewerMemberId)
                .map(TabletopGameRoomMember::getSeatNo)
                .orElse(null);
    }

    private Map<String, Integer> catanResourceBank(CatanRules.State source) {
        Map<String, Integer> bank = new LinkedHashMap<>();
        List<String> resources = List.of("BRICK", "LUMBER", "WOOL", "GRAIN", "ORE");
        for (String resource : resources) {
            int inHands = source.players.stream()
                    .mapToInt(player -> player.resources.getOrDefault(resource, 0))
                    .sum();
            bank.put(resource, Math.max(0, CatanRules.RESOURCE_CARD_SUPPLY - inHands));
        }
        return bank;
    }

    private List<CatanRules.Hex> sanitizeCatanHexes(CatanRules.State source) {
        return source.hexes.stream()
                .map(hex -> sanitizeCatanHex(source, hex))
                .collect(Collectors.toList());
    }

    private CatanRules.Hex sanitizeCatanHex(CatanRules.State source, CatanRules.Hex hex) {
        CatanRules.Hex nextHex = new CatanRules.Hex();
        nextHex.id = hex.id;
        nextHex.q = hex.q;
        nextHex.r = hex.r;
        nextHex.x = hex.x;
        nextHex.y = hex.y;
        nextHex.vertexIds = hex.vertexIds;
        nextHex.edgeIds = hex.edgeIds;
        nextHex.discovered = hex.discovered;
        if ((source.explorersPiratesRule || "FOG_ISLANDS".equals(source.seafarersScenarioCode)) && !hex.discovered) {
            nextHex.terrain = "UNEXPLORED";
            nextHex.islandId = 0;
            nextHex.foreignIsland = false;
            nextHex.forgottenTribeIsland = false;
            nextHex.riverTile = false;
            nextHex.oasis = false;
            nextHex.barbarianCoastal = false;
            nextHex.barbarianCount = 0;
            nextHex.barbarianConquered = false;
            return nextHex;
        }
        nextHex.terrain = hex.terrain;
        nextHex.numberToken = hex.numberToken;
        nextHex.islandId = hex.islandId;
        nextHex.foreignIsland = hex.foreignIsland;
        nextHex.forgottenTribeIsland = hex.forgottenTribeIsland;
        nextHex.riverTile = hex.riverTile;
        nextHex.oasis = hex.oasis;
        nextHex.barbarianCoastal = hex.barbarianCoastal;
        nextHex.barbarianCount = hex.barbarianCount;
        nextHex.barbarianConquered = hex.barbarianConquered;
        nextHex.missionType = hex.missionType;
        nextHex.cargoType = hex.cargoType;
        nextHex.spiceAdvantageType = hex.spiceAdvantageType;
        nextHex.pirateLairCaptured = hex.pirateLairCaptured;
        nextHex.crewSeatNos = hex.crewSeatNos;
        return nextHex;
    }

    private boolean isCatanProgressVictoryPoint(CatanRules.ProgressCard card) {
        return card != null && ("PRINTER".equals(card.type) || "CONSTITUTION".equals(card.type));
    }

    private CatanRules.Event sanitizeCatanEvent(CatanRules.Event source, Integer viewerSeatNo) {
        CatanRules.Event target = new CatanRules.Event();
        target.eventNo = source.eventNo;
        target.eventType = source.eventType;
        target.seatNo = source.seatNo;
        target.vertexId = source.vertexId;
        target.edgeId = source.edgeId;
        target.hexId = source.hexId;
        target.targetSeatNo = source.targetSeatNo;
        target.value = source.value;
        if (!isPrivateCatanEventResource(source, viewerSeatNo)) {
            target.resourceType = source.resourceType;
        }
        return target;
    }

    private boolean isPrivateCatanEventResource(CatanRules.Event event, Integer viewerSeatNo) {
        if (event == null
                || event.resourceType == null
                || !CATAN_PRIVATE_EVENT_RESOURCE_TYPES.contains(event.eventType)) {
            return false;
        }
        return viewerSeatNo == null
                || (viewerSeatNo != event.seatNo && !Objects.equals(viewerSeatNo, event.targetSeatNo));
    }

    private DalmutiRules.Event sanitizeDalmutiEvent(DalmutiRules.Event source, Integer viewerSeatNo) {
        DalmutiRules.Event target = new DalmutiRules.Event();
        target.eventNo = source.eventNo;
        target.eventType = source.eventType;
        target.seatNo = source.seatNo;
        target.count = source.count;
        target.rank = source.rank;
        if (!"RETURN_TAX".equals(source.eventType) || (viewerSeatNo != null && viewerSeatNo == source.seatNo)) {
            target.cardIds = source.cardIds;
        }
        return target;
    }
}

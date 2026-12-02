package community.game.tabletop.service;

import community.exception.BusinessLogicException;
import community.game.tabletop.dto.TabletopGameRoomDto;
import community.game.tabletop.entity.TabletopGameVariant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

class CatanRulesTest {

    @ParameterizedTest(name = "{0} initializes with target {1}")
    @CsvSource(delimiter = '|', value = {
            "CATAN_BASE|10|NONE",
            "CATAN_FIVE_SIX|10|NONE",
            "CATAN_SEAFARERS|14|NEW_SHORES",
            "CATAN_SEAFARERS_FOUR_ISLANDS|13|FOUR_ISLANDS",
            "CATAN_SEAFARERS_FOG_ISLANDS|12|FOG_ISLANDS",
            "CATAN_SEAFARERS_THROUGH_DESERT|14|THROUGH_DESERT",
            "CATAN_SEAFARERS_FORGOTTEN_TRIBE|13|FORGOTTEN_TRIBE",
            "CATAN_SEAFARERS_CLOTH|14|CLOTH",
            "CATAN_CITIES_KNIGHTS|13|NONE",
            "CATAN_TRADERS_BARBARIANS|11|NONE",
            "CATAN_TRADERS_BARBARIANS_FIVE_SIX|11|NONE",
            "CATAN_TRADERS_BARBARIANS_FRIENDLY_ROBBER|10|NONE",
            "CATAN_TRADERS_BARBARIANS_FISHERMEN|10|NONE",
            "CATAN_TRADERS_BARBARIANS_RIVERS|10|NONE",
            "CATAN_TRADERS_BARBARIANS_CARAVANS|12|NONE",
            "CATAN_TRADERS_BARBARIANS_BARBARIAN_ATTACK|12|NONE",
            "CATAN_EXPLORERS_PIRATES|17|NONE"
    })
    void catanVariantsInitializeWithExpectedTargetAndScenario(String variantName,
                                                              int expectedWinningPoints,
                                                              String expectedScenarioCode) {
        CatanRules rules = fixedDiceRules(3, 4);
        TabletopGameVariant variant = TabletopGameVariant.valueOf(variantName);

        CatanRules.State state = rules.newGame(variant, variant.getMinPlayers());

        assertThat(state.game).isEqualTo("CATAN");
        assertThat(state.variantCode).isEqualTo(variant.getCode());
        assertThat(state.players).hasSize(variant.getMinPlayers());
        assertThat(state.hexes).isNotEmpty();
        assertThat(state.winningPoints).isEqualTo(expectedWinningPoints);
        assertThat(state.seafarersScenarioCode).isEqualTo("NONE".equals(expectedScenarioCode) ? "" : expectedScenarioCode);
        assertThat(state.pairedTurnRule).isEqualTo(variant.getMinPlayers() > 4);
    }

    @Test
    void setupBuildFollowsSnakeOrderAndSecondSettlementGrantsResources() {
        CatanRules rules = fixedDiceRules(3, 4);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_BASE, 3);

        setupAtFirstLegalSpot(rules, state, 1);
        setupAtFirstLegalSpot(rules, state, 2);
        setupAtFirstLegalSpot(rules, state, 3);
        setupAtFirstLegalSpot(rules, state, 3);

        assertThat(state.activeSeatNo).isEqualTo(2);
        assertThat(player(state, 3).resources.values().stream().mapToInt(Integer::intValue).sum()).isGreaterThan(0);
    }

    @Test
    void fullInitialSetupCompletesIntoSeatOneRollPhase() {
        CatanRules rules = fixedDiceRules(3, 4);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_BASE, 3);

        while ("SETUP".equals(state.phase)) {
            setupAtFirstLegalSpot(rules, state, state.activeSeatNo);
        }

        assertThat(state.phase).isEqualTo("ROLL");
        assertThat(state.activeSeatNo).isEqualTo(1);
        assertThat(state.turnNo).isEqualTo(1);
        assertThat(state.players).extracting(player -> player.setupSettlements).containsExactly(2, 2, 2);
        assertThat(state.players).extracting(player -> player.remainingSettlements).containsExactly(3, 3, 3);
        assertThat(state.players).extracting(player -> player.remainingRoads).containsExactly(13, 13, 13);
        assertThat(state.players)
                .allMatch(player -> player.resources.values().stream().mapToInt(Integer::intValue).sum() > 0);
    }

    @Test
    void botSetupRunsUntilTheNextHumanSetupStep() {
        CatanRules rules = fixedDiceRules(2, 3);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_BASE, 3, List.of(2, 3));

        setupAtFirstLegalSpot(rules, state, 1);

        assertThat(state.phase).isEqualTo("SETUP");
        assertThat(state.activeSeatNo).isEqualTo(1);
        assertThat(state.setupStepIndex).isEqualTo(5);
        assertThat(player(state, 1).setupSettlements).isEqualTo(1);
        assertThat(player(state, 2).setupSettlements).isEqualTo(2);
        assertThat(player(state, 3).setupSettlements).isEqualTo(2);

        setupAtFirstLegalSpot(rules, state, 1);

        assertThat(state.phase).isEqualTo("ROLL");
        assertThat(state.activeSeatNo).isEqualTo(1);
    }

    @Test
    void botTurnsRollActAndReturnToTheHumanRollPhase() {
        CatanRules rules = fixedDiceRules(2, 3);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_BASE, 3, List.of(2, 3));
        setupAtFirstLegalSpot(rules, state, 1);
        setupAtFirstLegalSpot(rules, state, 1);

        rules.applyAction(state, 1, action("ROLL_DICE", null, null, null, null, null));
        rules.applyAction(state, 1, action("END_TURN", null, null, null, null, null));

        assertThat(state.phase).isEqualTo("ROLL");
        assertThat(state.activeSeatNo).isEqualTo(1);
        assertThat(state.events).anySatisfy(event -> {
            assertThat(event.eventType).isEqualTo("END_TURN");
            assertThat(event.seatNo).isEqualTo(2);
        });
        assertThat(state.events).anySatisfy(event -> {
            assertThat(event.eventType).isEqualTo("END_TURN");
            assertThat(event.seatNo).isEqualTo(3);
        });
    }

    @Test
    void botPrioritizesCityUpgradeBeforeRoadExpansionWhenItCanAffordBoth() {
        CatanRules rules = fixedDiceRules(1, 1);
        CatanRules.State state = actionBaseGame(3);
        state.botSeatNos = new ArrayList<>(List.of(2));
        CatanRules.Edge ownedRoad = state.edges.stream()
                .filter(edge -> edge.hexIds.stream().anyMatch(hexId -> !"SEA".equals(hex(state, hexId).terrain)))
                .findFirst()
                .orElseThrow();
        CatanRules.Vertex settlement = landVertexOnEdge(state, ownedRoad);
        settlement.ownerSeatNo = 2;
        settlement.buildingType = "SETTLEMENT";
        ownedRoad.ownerSeatNo = 2;
        ownedRoad.routeType = "ROAD";
        state.hexes.stream()
                .filter(hex -> hex.numberToken != null)
                .forEach(hex -> hex.numberToken = 11);
        CatanRules.PlayerState bot = player(state, 2);
        bot.remainingSettlements = 4;
        bot.resources.replaceAll((resource, count) -> 0);
        bot.resources.put("GRAIN", 2);
        bot.resources.put("ORE", 3);
        bot.resources.put("BRICK", 1);
        bot.resources.put("LUMBER", 1);

        rules.applyAction(state, 1, action("END_TURN", null, null, null, null, null));

        assertThat(settlement.buildingType).isEqualTo("CITY");
        assertThat(bot.resources).containsEntry("GRAIN", 0)
                .containsEntry("ORE", 0)
                .containsEntry("BRICK", 1)
                .containsEntry("LUMBER", 1);
        assertThat(state.events).anySatisfy(event -> {
            assertThat(event.eventType).isEqualTo("BUILD_CITY");
            assertThat(event.seatNo).isEqualTo(2);
            assertThat(event.vertexId).isEqualTo(settlement.id);
        });
    }

    @Test
    void botAqueductChoosesResourceThatCompletesReachableSettlement() {
        CatanRules rules = fixedDiceRules(1, 1);
        CatanRules.State state = actionBaseGame(3);
        state.botSeatNos = new ArrayList<>(List.of(2));
        addBotSettlementTarget(state, 2, List.of("FIELD"), List.of(5));
        CatanRules.PlayerState bot = player(state, 2);
        bot.resources.replaceAll((resource, count) -> 0);
        bot.resources.put("BRICK", 1);
        bot.resources.put("LUMBER", 1);
        bot.resources.put("WOOL", 1);
        bot.resources.put("GRAIN", 0);
        bot.resources.put("ORE", 0);
        state.phase = "AQUEDUCT_CHOICE";
        state.activeSeatNo = 1;
        state.pendingAqueductChoices.clear();
        addAqueductChoice(state, 1);
        addAqueductChoice(state, 2);

        rules.applyAction(state, 1, action("CHOOSE_AQUEDUCT_RESOURCE", null, null, null, "ORE", null));

        assertThat(bot.resources).containsEntry("GRAIN", 1)
                .containsEntry("ORE", 0);
        assertThat(state.events).anySatisfy(event -> {
            assertThat(event.eventType).isEqualTo("CHOOSE_AQUEDUCT_RESOURCE");
            assertThat(event.seatNo).isEqualTo(2);
            assertThat(event.resourceType).isEqualTo("GRAIN");
        });
        assertThat(state.phase).isEqualTo("ACTION");
        assertThat(state.activeSeatNo).isEqualTo(1);
    }

    @Test
    void botSettlementTargetsMissingProductionOverDuplicateHighPips() {
        CatanRules rules = fixedDiceRules(1, 1);
        CatanRules.State state = actionBaseGame(3);
        state.botSeatNos = new ArrayList<>(List.of(2));
        addOwnedProductionVertex(state, 2, List.of("FOREST", "PASTURE", "HILL"), List.of(6, 8, 5));
        CatanRules.Vertex duplicateProduction = addBotSettlementTarget(state, 2, List.of("FOREST", "PASTURE"), List.of(6, 8));
        CatanRules.Vertex missingProduction = addBotSettlementTarget(state, 2, List.of("FIELD", "MOUNTAIN"), List.of(5, 9));
        CatanRules.PlayerState bot = player(state, 2);
        bot.remainingSettlements = 4;
        bot.resources.replaceAll((resource, count) -> 0);
        bot.resources.put("BRICK", 1);
        bot.resources.put("LUMBER", 1);
        bot.resources.put("WOOL", 1);
        bot.resources.put("GRAIN", 1);

        rules.applyAction(state, 1, action("END_TURN", null, null, null, null, null));

        assertThat(missingProduction.ownerSeatNo).isEqualTo(2);
        assertThat(missingProduction.buildingType).isEqualTo("SETTLEMENT");
        assertThat(duplicateProduction.ownerSeatNo).isNull();
        assertThat(state.events).anySatisfy(event -> {
            assertThat(event.eventType).isEqualTo("BUILD_SETTLEMENT");
            assertThat(event.seatNo).isEqualTo(2);
            assertThat(event.vertexId).isEqualTo(missingProduction.id);
        });
    }

    @Test
    void settlementDistanceRuleRejectsAdjacentSetup() {
        CatanRules rules = fixedDiceRules(3, 4);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_BASE, 3);
        CatanRules.Vertex first = state.vertices.get(0);
        Integer edgeId = first.edgeIds.get(0);
        rules.applyAction(state, 1, action("SETUP_BUILD", first.id, edgeId, null, null, null));
        CatanRules.Edge edge = edge(state, edgeId);
        int adjacentVertex = edge.vertexAId == first.id ? edge.vertexBId : edge.vertexAId;
        Integer nextEdge = vertex(state, adjacentVertex).edgeIds.stream()
                .filter(id -> state.edges.stream().anyMatch(item -> item.id == id && item.ownerSeatNo == null))
                .findFirst()
                .orElseThrow();

        assertThrows(BusinessLogicException.class, () -> rules.applyAction(state, 2, action("SETUP_BUILD", adjacentVertex, nextEdge, null, null, null)));
    }

    @Test
    void rollProducesResourcesForAdjacentSettlements() {
        CatanRules rules = fixedDiceRules(3, 4);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_BASE, 3);
        CatanRules.Hex target = state.hexes.stream()
                .filter(hex -> hex.numberToken != null && !"DESERT".equals(hex.terrain))
                .filter(hex -> hex.id != state.robberHexId)
                .filter(hex -> hex.numberToken >= 4 && hex.numberToken <= 9)
                .findFirst()
                .orElseThrow();
        state.hexes.stream()
                .filter(hex -> hex.numberToken != null)
                .forEach(hex -> hex.numberToken = 11);
        target.numberToken = 5;
        CatanRules.Vertex vertex = state.vertices.stream()
                .filter(item -> item.hexIds.contains(target.id))
                .findFirst()
                .orElseThrow();
        vertex.ownerSeatNo = 1;
        vertex.buildingType = "SETTLEMENT";
        state.phase = "ROLL";
        state.activeSeatNo = 1;
        CatanRules.PlayerState player = player(state, 1);
        player.resources.replaceAll((key, value) -> 0);
        CatanRules rollRules = fixedDiceRules(2, 3);

        rollRules.applyAction(state, 1, action("ROLL_DICE", null, null, null, null, null));

        assertThat(player.resources.values().stream().mapToInt(Integer::intValue).sum()).isEqualTo(1);
        assertThat(state.phase).isEqualTo("ACTION");
    }

    @Test
    void rollProducesTwoResourcesForAdjacentCities() {
        CatanRules rules = fixedDiceRules(3, 4);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_BASE, 3);
        CatanRules.Hex target = state.hexes.stream()
                .filter(hex -> hex.numberToken != null && !"DESERT".equals(hex.terrain))
                .filter(hex -> hex.id != state.robberHexId)
                .filter(hex -> hex.numberToken >= 4 && hex.numberToken <= 9)
                .findFirst()
                .orElseThrow();
        state.hexes.stream()
                .filter(hex -> hex.numberToken != null)
                .forEach(hex -> hex.numberToken = 11);
        target.numberToken = 5;
        CatanRules.Vertex vertex = state.vertices.stream()
                .filter(item -> item.hexIds.contains(target.id))
                .findFirst()
                .orElseThrow();
        vertex.ownerSeatNo = 1;
        vertex.buildingType = "CITY";
        state.phase = "ROLL";
        state.activeSeatNo = 1;
        CatanRules.PlayerState player = player(state, 1);
        player.resources.replaceAll((key, value) -> 0);
        CatanRules rollRules = fixedDiceRules(2, 3);

        rollRules.applyAction(state, 1, action("ROLL_DICE", null, null, null, null, null));

        assertThat(player.resources.values().stream().mapToInt(Integer::intValue).sum()).isEqualTo(2);
        assertThat(state.phase).isEqualTo("ACTION");
    }

    @Test
    void resourceProductionPaysEveryoneWhenBankHasEnoughCards() {
        CatanRules rules = fixedDiceRules(2, 3);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_BASE, 3);
        state.hexes.forEach(hex -> {
            if (hex.numberToken != null) {
                hex.numberToken = 9;
            }
        });
        CatanRules.Hex hill = landHexByTerrain(state, "HILL");
        hill.numberToken = 5;
        CatanRules.Vertex first = vertex(state, hill.vertexIds.get(0));
        CatanRules.Vertex second = vertex(state, hill.vertexIds.get(1));
        first.ownerSeatNo = 1;
        first.buildingType = "SETTLEMENT";
        second.ownerSeatNo = 2;
        second.buildingType = "SETTLEMENT";
        player(state, 1).resources.put("BRICK", 17);
        state.phase = "ROLL";
        state.activeSeatNo = 1;

        rules.applyAction(state, 1, action("ROLL_DICE", null, null, null, null, null));

        assertThat(player(state, 1).resources.get("BRICK")).isEqualTo(18);
        assertThat(player(state, 2).resources.get("BRICK")).isEqualTo(1);
        assertThat(state.events).extracting(event -> event.eventType)
                .doesNotContain("RESOURCE_SUPPLY_SHORTAGE");
    }

    @Test
    void resourceProductionSkipsAResourceWhenBankCannotPayEveryAward() {
        CatanRules rules = fixedDiceRules(2, 3);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_BASE, 3);
        state.hexes.forEach(hex -> {
            if (hex.numberToken != null) {
                hex.numberToken = 9;
            }
        });
        CatanRules.Hex hill = landHexByTerrain(state, "HILL");
        hill.numberToken = 5;
        CatanRules.Vertex first = vertex(state, hill.vertexIds.get(0));
        CatanRules.Vertex second = vertex(state, hill.vertexIds.get(1));
        first.ownerSeatNo = 1;
        first.buildingType = "SETTLEMENT";
        second.ownerSeatNo = 2;
        second.buildingType = "SETTLEMENT";
        player(state, 1).resources.put("BRICK", 18);
        state.phase = "ROLL";
        state.activeSeatNo = 1;

        rules.applyAction(state, 1, action("ROLL_DICE", null, null, null, null, null));

        assertThat(player(state, 1).resources.get("BRICK")).isEqualTo(18);
        assertThat(player(state, 2).resources.get("BRICK")).isZero();
        assertThat(state.events).extracting(event -> event.eventType)
                .contains("RESOURCE_SUPPLY_SHORTAGE");
    }

    @Test
    void resourceProductionShortageIsResolvedPerResourceType() {
        CatanRules rules = fixedDiceRules(2, 3);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_BASE, 3);
        state.hexes.forEach(hex -> {
            if (hex.numberToken != null) {
                hex.numberToken = 9;
            }
        });
        CatanRules.Hex hill = landHexByTerrain(state, "HILL");
        CatanRules.Hex field = landHexByTerrain(state, "FIELD");
        hill.numberToken = 5;
        field.numberToken = 5;
        CatanRules.Vertex first = vertex(state, hill.vertexIds.get(0));
        CatanRules.Vertex second = vertex(state, hill.vertexIds.get(1));
        Integer grainVertexId = field.vertexIds.stream()
                .filter(vertexId -> !hill.vertexIds.contains(vertexId))
                .findFirst()
                .orElse(field.vertexIds.get(0));
        CatanRules.Vertex third = vertex(state, grainVertexId);
        first.ownerSeatNo = 1;
        first.buildingType = "SETTLEMENT";
        second.ownerSeatNo = 2;
        second.buildingType = "SETTLEMENT";
        third.ownerSeatNo = 3;
        third.buildingType = "SETTLEMENT";
        player(state, 1).resources.put("BRICK", 18);
        state.phase = "ROLL";
        state.activeSeatNo = 1;

        rules.applyAction(state, 1, action("ROLL_DICE", null, null, null, null, null));

        assertThat(player(state, 1).resources.get("BRICK")).isEqualTo(18);
        assertThat(player(state, 2).resources.get("BRICK")).isZero();
        assertThat(player(state, 3).resources.get("GRAIN")).isEqualTo(1);
        assertThat(state.events)
                .filteredOn(event -> "RESOURCE_SUPPLY_SHORTAGE".equals(event.eventType))
                .extracting(event -> event.resourceType)
                .containsExactly("BRICK");
    }

    @Test
    void maritimeTradeIsFourToOne() {
        CatanRules rules = fixedDiceRules(3, 4);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_BASE, 3);
        state.phase = "ACTION";
        state.activeSeatNo = 1;
        CatanRules.PlayerState player = player(state, 1);
        player.resources.put("BRICK", 4);
        player.resources.put("ORE", 0);

        rules.applyAction(state, 1, action("MARITIME_TRADE", null, null, null, "BRICK", "ORE"));

        assertThat(player.resources.getOrDefault("BRICK", 0)).isZero();
        assertThat(player.resources.get("ORE")).isEqualTo(1);
    }

    @Test
    void maritimeTradeUsesAnyPortAtThreeToOne() {
        CatanRules rules = fixedDiceRules(3, 4);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_BASE, 3);
        state.phase = "ACTION";
        state.activeSeatNo = 1;
        CatanRules.Vertex anyPort = portVertex(state, "ANY");
        anyPort.ownerSeatNo = 1;
        anyPort.buildingType = "SETTLEMENT";
        CatanRules.PlayerState player = player(state, 1);
        player.resources.put("LUMBER", 3);
        player.resources.put("ORE", 0);

        rules.applyAction(state, 1, action("MARITIME_TRADE", null, null, null, "LUMBER", "ORE"));

        assertThat(player.resources.get("LUMBER")).isZero();
        assertThat(player.resources.get("ORE")).isEqualTo(1);
    }

    @Test
    void maritimeTradeUsesMatchingResourcePortAtTwoToOneOnlyForThatResource() {
        CatanRules rules = fixedDiceRules(3, 4);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_BASE, 3);
        state.phase = "ACTION";
        state.activeSeatNo = 1;
        CatanRules.Vertex brickPort = portVertex(state, "BRICK");
        brickPort.ownerSeatNo = 1;
        brickPort.buildingType = "SETTLEMENT";
        CatanRules.PlayerState player = player(state, 1);
        player.resources.put("BRICK", 2);
        player.resources.put("LUMBER", 3);
        player.resources.put("ORE", 0);

        rules.applyAction(state, 1, action("MARITIME_TRADE", null, null, null, "BRICK", "ORE"));

        assertThat(player.resources.getOrDefault("BRICK", 0)).isZero();
        assertThat(player.resources.get("ORE")).isEqualTo(1);
        assertThrows(BusinessLogicException.class,
                () -> rules.applyAction(state, 1, action("MARITIME_TRADE", null, null, null, "LUMBER", "ORE")));
        assertThat(player.resources.get("LUMBER")).isEqualTo(3);
    }

    @Test
    void maritimeTradeRejectsWhenBankHasNoRequestedResource() {
        CatanRules rules = fixedDiceRules(3, 4);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_BASE, 3);
        state.phase = "ACTION";
        state.activeSeatNo = 1;
        CatanRules.PlayerState player = player(state, 1);
        player.resources.put("BRICK", 4);
        player(state, 2).resources.put("ORE", 19);

        assertThrows(BusinessLogicException.class,
                () -> rules.applyAction(state, 1, action("MARITIME_TRADE", null, null, null, "BRICK", "ORE")));

        assertThat(player.resources.get("BRICK")).isEqualTo(4);
        assertThat(player.resources.get("ORE")).isZero();
        assertThat(player(state, 2).resources.get("ORE")).isEqualTo(19);
    }

    @Test
    void domesticTradeProposalAndAcceptanceExchangeResources() {
        CatanRules rules = fixedDiceRules(3, 4);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_BASE, 3);
        state.phase = "ACTION";
        state.activeSeatNo = 1;
        player(state, 1).resources.put("BRICK", 2);
        player(state, 2).resources.put("ORE", 1);

        rules.applyAction(state, 1, domesticTrade(2, Map.of("BRICK", 2), Map.of("ORE", 1)));

        assertThat(state.pendingDomesticTrade).isNotNull();
        assertThat(state.pendingDomesticTrade.proposerSeatNo).isEqualTo(1);
        assertThat(state.pendingDomesticTrade.targetSeatNo).isEqualTo(2);

        rules.applyAction(state, 2, action("ACCEPT_TRADE", null, null, null, null, null));

        assertThat(state.pendingDomesticTrade).isNull();
        assertThat(player(state, 1).resources.get("BRICK")).isZero();
        assertThat(player(state, 1).resources.get("ORE")).isEqualTo(1);
        assertThat(player(state, 2).resources.get("BRICK")).isEqualTo(2);
        assertThat(player(state, 2).resources.get("ORE")).isZero();
        assertThat(state.events).extracting(event -> event.eventType)
                .contains("DOMESTIC_TRADE_PROPOSED", "DOMESTIC_TRADE_ACCEPTED");
    }

    @Test
    void botDomesticTradeAcceptsOfferThatCompletesCityPlan() {
        CatanRules rules = fixedDiceRules(3, 4);
        CatanRules.State state = actionBaseGame(3);
        state.botSeatNos = new ArrayList<>(List.of(2));
        CatanRules.Vertex settlement = state.vertices.stream()
                .filter(vertex -> vertex.hexIds.stream().anyMatch(hexId -> !"SEA".equals(hex(state, hexId).terrain)))
                .findFirst()
                .orElseThrow();
        settlement.ownerSeatNo = 2;
        settlement.buildingType = "SETTLEMENT";
        CatanRules.PlayerState proposer = player(state, 1);
        proposer.resources.replaceAll((resource, count) -> 0);
        proposer.resources.put("GRAIN", 1);
        CatanRules.PlayerState bot = player(state, 2);
        bot.resources.replaceAll((resource, count) -> 0);
        bot.resources.put("GRAIN", 1);
        bot.resources.put("ORE", 3);
        bot.resources.put("BRICK", 1);

        rules.applyAction(state, 1, domesticTrade(2, Map.of("GRAIN", 1), Map.of("BRICK", 1)));

        assertThat(state.pendingDomesticTrade).isNull();
        assertThat(bot.resources).containsEntry("GRAIN", 2)
                .containsEntry("ORE", 3)
                .containsEntry("BRICK", 0);
        assertThat(proposer.resources).containsEntry("GRAIN", 0)
                .containsEntry("BRICK", 1);
        assertThat(state.events).extracting(event -> event.eventType)
                .containsSubsequence("DOMESTIC_TRADE_PROPOSED", "DOMESTIC_TRADE_ACCEPTED");
    }

    @Test
    void botDomesticTradeRejectsOfferThatBreaksCityPlan() {
        CatanRules rules = fixedDiceRules(3, 4);
        CatanRules.State state = actionBaseGame(3);
        state.botSeatNos = new ArrayList<>(List.of(2));
        CatanRules.Vertex settlement = state.vertices.stream()
                .filter(vertex -> vertex.hexIds.stream().anyMatch(hexId -> !"SEA".equals(hex(state, hexId).terrain)))
                .findFirst()
                .orElseThrow();
        settlement.ownerSeatNo = 2;
        settlement.buildingType = "SETTLEMENT";
        CatanRules.PlayerState proposer = player(state, 1);
        proposer.resources.replaceAll((resource, count) -> 0);
        proposer.resources.put("BRICK", 1);
        CatanRules.PlayerState bot = player(state, 2);
        bot.resources.replaceAll((resource, count) -> 0);
        bot.resources.put("GRAIN", 2);
        bot.resources.put("ORE", 3);

        rules.applyAction(state, 1, domesticTrade(2, Map.of("BRICK", 1), Map.of("GRAIN", 2)));

        assertThat(state.pendingDomesticTrade).isNull();
        assertThat(bot.resources).containsEntry("GRAIN", 2)
                .containsEntry("ORE", 3)
                .containsEntry("BRICK", 0);
        assertThat(proposer.resources).containsEntry("BRICK", 1)
                .containsEntry("GRAIN", 0);
        assertThat(state.events).extracting(event -> event.eventType)
                .containsSubsequence("DOMESTIC_TRADE_PROPOSED", "DOMESTIC_TRADE_REJECTED");
    }

    @Test
    void domesticTradeRejectsSecondProposalWhileOneIsPending() {
        CatanRules rules = fixedDiceRules(3, 4);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_BASE, 3);
        state.phase = "ACTION";
        state.activeSeatNo = 1;
        player(state, 1).resources.put("BRICK", 2);
        player(state, 1).resources.put("LUMBER", 1);
        player(state, 2).resources.put("ORE", 1);
        player(state, 3).resources.put("WOOL", 1);

        rules.applyAction(state, 1, domesticTrade(2, Map.of("BRICK", 1), Map.of("ORE", 1)));

        assertThrows(BusinessLogicException.class,
                () -> rules.applyAction(state, 1, domesticTrade(3, Map.of("LUMBER", 1), Map.of("WOOL", 1))));
        assertThat(state.pendingDomesticTrade.targetSeatNo).isEqualTo(2);
        assertThat(state.pendingDomesticTrade.offerResources).containsEntry("BRICK", 1);
        assertThat(state.pendingDomesticTrade.requestResources).containsEntry("ORE", 1);
    }

    @Test
    void domesticTradeAcceptRechecksBothPlayersStillHaveResources() {
        CatanRules rules = fixedDiceRules(3, 4);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_BASE, 3);
        state.phase = "ACTION";
        state.activeSeatNo = 1;
        player(state, 1).resources.put("BRICK", 1);
        player(state, 2).resources.put("ORE", 1);

        rules.applyAction(state, 1, domesticTrade(2, Map.of("BRICK", 1), Map.of("ORE", 1)));
        player(state, 2).resources.put("ORE", 0);

        assertThrows(BusinessLogicException.class,
                () -> rules.applyAction(state, 2, action("ACCEPT_TRADE", null, null, null, null, null)));
        assertThat(state.pendingDomesticTrade).isNotNull();
        assertThat(player(state, 1).resources.get("BRICK")).isEqualTo(1);
        assertThat(player(state, 2).resources.get("ORE")).isZero();
    }

    @Test
    void domesticTradeAcceptRechecksProposerStillHasOfferedResources() {
        CatanRules rules = fixedDiceRules(3, 4);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_BASE, 3);
        state.phase = "ACTION";
        state.activeSeatNo = 1;
        player(state, 1).resources.put("BRICK", 1);
        player(state, 2).resources.put("ORE", 1);

        rules.applyAction(state, 1, domesticTrade(2, Map.of("BRICK", 1), Map.of("ORE", 1)));
        player(state, 1).resources.put("BRICK", 0);
        int eventCount = state.events.size();

        assertThrows(BusinessLogicException.class,
                () -> rules.applyAction(state, 2, action("ACCEPT_TRADE", null, null, null, null, null)));

        assertThat(state.pendingDomesticTrade).isNotNull();
        assertThat(player(state, 1).resources.get("BRICK")).isZero();
        assertThat(player(state, 1).resources.getOrDefault("ORE", 0)).isZero();
        assertThat(player(state, 2).resources.getOrDefault("BRICK", 0)).isZero();
        assertThat(player(state, 2).resources.get("ORE")).isEqualTo(1);
        assertThat(state.events).hasSize(eventCount);
    }

    @Test
    void domesticTradeWrongResponderCannotAcceptOrRejectPendingTrade() {
        CatanRules rules = fixedDiceRules(3, 4);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_BASE, 3);
        state.phase = "ACTION";
        state.activeSeatNo = 1;
        player(state, 1).resources.put("BRICK", 1);
        player(state, 2).resources.put("ORE", 1);

        rules.applyAction(state, 1, domesticTrade(2, Map.of("BRICK", 1), Map.of("ORE", 1)));
        int eventCount = state.events.size();

        assertThrows(BusinessLogicException.class,
                () -> rules.applyAction(state, 3, action("ACCEPT_TRADE", null, null, null, null, null)));
        assertThrows(BusinessLogicException.class,
                () -> rules.applyAction(state, 3, action("REJECT_TRADE", null, null, null, null, null)));

        assertThat(state.pendingDomesticTrade).isNotNull();
        assertThat(state.pendingDomesticTrade.targetSeatNo).isEqualTo(2);
        assertThat(player(state, 1).resources.get("BRICK")).isEqualTo(1);
        assertThat(player(state, 2).resources.get("ORE")).isEqualTo(1);
        assertThat(state.events).hasSize(eventCount);
    }

    @Test
    void domesticTradeRejectAndCancelClearOnlyThePendingOffer() {
        CatanRules rules = fixedDiceRules(3, 4);
        CatanRules.State rejected = rules.newGame(TabletopGameVariant.CATAN_BASE, 3);
        rejected.phase = "ACTION";
        rejected.activeSeatNo = 1;
        player(rejected, 1).resources.put("BRICK", 1);
        player(rejected, 2).resources.put("ORE", 1);

        rules.applyAction(rejected, 1, domesticTrade(2, Map.of("BRICK", 1), Map.of("ORE", 1)));
        rules.applyAction(rejected, 2, action("REJECT_TRADE", null, null, null, null, null));

        assertThat(rejected.pendingDomesticTrade).isNull();
        assertThat(player(rejected, 1).resources.get("BRICK")).isEqualTo(1);
        assertThat(player(rejected, 2).resources.get("ORE")).isEqualTo(1);
        assertThat(rejected.events).extracting(event -> event.eventType)
                .containsSubsequence("DOMESTIC_TRADE_PROPOSED", "DOMESTIC_TRADE_REJECTED");

        CatanRules.State cancelled = rules.newGame(TabletopGameVariant.CATAN_BASE, 3);
        cancelled.phase = "ACTION";
        cancelled.activeSeatNo = 1;
        player(cancelled, 1).resources.put("BRICK", 1);
        player(cancelled, 2).resources.put("ORE", 1);

        rules.applyAction(cancelled, 1, domesticTrade(2, Map.of("BRICK", 1), Map.of("ORE", 1)));
        rules.applyAction(cancelled, 1, action("CANCEL_TRADE", null, null, null, null, null));

        assertThat(cancelled.pendingDomesticTrade).isNull();
        assertThat(player(cancelled, 1).resources.get("BRICK")).isEqualTo(1);
        assertThat(player(cancelled, 2).resources.get("ORE")).isEqualTo(1);
        assertThat(cancelled.events).extracting(event -> event.eventType)
                .containsSubsequence("DOMESTIC_TRADE_PROPOSED", "DOMESTIC_TRADE_CANCELLED");
    }

    @Test
    void sevenRequiresLargeHandsToDiscardBeforeRobberMove() {
        CatanRules rules = fixedDiceRules(3, 4);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_BASE, 3);
        state.phase = "ROLL";
        state.activeSeatNo = 1;
        player(state, 2).resources.put("BRICK", 8);

        rules.applyAction(state, 1, action("ROLL_DICE", null, null, null, null, null));

        assertThat(state.phase).isEqualTo("DISCARD");
        assertThat(state.pendingDiscardSeatNos).containsExactly(2);

        rules.applyAction(state, 2, discard(Map.of("BRICK", 4)));

        assertThat(state.phase).isEqualTo("ROBBER");
        assertThat(player(state, 2).resources.get("BRICK")).isEqualTo(4);
    }

    @Test
    void sevenDiscardRoundsDownForOddResourceHandsAndRejectsTooManyCards() {
        CatanRules rules = fixedDiceRules(3, 4);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_BASE, 3);
        state.phase = "ROLL";
        state.activeSeatNo = 1;
        player(state, 2).resources.put("BRICK", 9);

        rules.applyAction(state, 1, action("ROLL_DICE", null, null, null, null, null));

        assertThat(state.phase).isEqualTo("DISCARD");
        assertThat(state.pendingDiscardSeatNos).containsExactly(2);

        assertThrows(BusinessLogicException.class, () -> rules.applyAction(state, 2, discard(Map.of("BRICK", 5))));

        assertThat(state.phase).isEqualTo("DISCARD");
        assertThat(state.pendingDiscardSeatNos).containsExactly(2);
        assertThat(player(state, 2).resources.get("BRICK")).isEqualTo(9);

        rules.applyAction(state, 2, discard(Map.of("BRICK", 4)));

        assertThat(state.phase).isEqualTo("ROBBER");
        assertThat(player(state, 2).resources.get("BRICK")).isEqualTo(5);
    }

    @Test
    void robberMoveStealsOneRandomResourceFromSelectedAdjacentPlayer() {
        CatanRules rules = fixedDiceRules(3, 4);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_BASE, 3);
        CatanRules.Hex target = state.hexes.stream()
                .filter(hex -> hex.id != state.robberHexId)
                .findFirst()
                .orElseThrow();
        CatanRules.Vertex vertex = vertex(state, target.vertexIds.get(0));
        vertex.ownerSeatNo = 2;
        vertex.buildingType = "SETTLEMENT";
        player(state, 2).resources.put("ORE", 1);
        state.phase = "ROBBER";
        state.activeSeatNo = 1;

        rules.applyAction(state, 1, robber(target.id, 2));

        assertThat(state.robberHexId).isEqualTo(target.id);
        assertThat(player(state, 2).resources.get("ORE")).isZero();
        assertThat(player(state, 1).resources.get("ORE")).isEqualTo(1);
    }

    @Test
    void robberMoveRejectsCurrentHex() {
        CatanRules rules = fixedDiceRules(3, 4);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_BASE, 3);
        int originalRobberHexId = state.robberHexId;
        state.phase = "ROBBER";
        state.activeSeatNo = 1;

        assertThrows(BusinessLogicException.class, () -> rules.applyAction(state, 1, robber(originalRobberHexId, null)));

        assertThat(state.robberHexId).isEqualTo(originalRobberHexId);
        assertThat(state.phase).isEqualTo("ROBBER");
    }

    @Test
    void robberMoveRejectsNonAdjacentTargetSeat() {
        CatanRules rules = fixedDiceRules(3, 4);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_BASE, 3);
        CatanRules.Hex target = landHexOtherThanRobber(state);
        CatanRules.Vertex adjacentVictim = vertex(state, target.vertexIds.get(0));
        adjacentVictim.ownerSeatNo = 2;
        adjacentVictim.buildingType = "SETTLEMENT";
        player(state, 2).resources.put("ORE", 1);
        player(state, 3).resources.put("ORE", 1);
        int originalRobberHexId = state.robberHexId;
        state.phase = "ROBBER";
        state.activeSeatNo = 1;

        assertThrows(BusinessLogicException.class, () -> rules.applyAction(state, 1, robber(target.id, 3)));

        assertThat(state.robberHexId).isEqualTo(originalRobberHexId);
        assertThat(player(state, 2).resources.get("ORE")).isEqualTo(1);
        assertThat(player(state, 3).resources.get("ORE")).isEqualTo(1);
    }

    @Test
    void robberMoveRequiresTargetWhenMultipleAdjacentPlayersHaveCards() {
        CatanRules rules = fixedDiceRules(3, 4);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_BASE, 3);
        CatanRules.Hex target = landHexOtherThanRobber(state);
        CatanRules.Vertex firstVictim = vertex(state, target.vertexIds.get(0));
        CatanRules.Vertex secondVictim = vertex(state, target.vertexIds.get(1));
        firstVictim.ownerSeatNo = 2;
        firstVictim.buildingType = "SETTLEMENT";
        secondVictim.ownerSeatNo = 3;
        secondVictim.buildingType = "SETTLEMENT";
        player(state, 2).resources.put("ORE", 1);
        player(state, 3).resources.put("BRICK", 1);
        int originalRobberHexId = state.robberHexId;
        state.phase = "ROBBER";
        state.activeSeatNo = 1;

        assertThrows(BusinessLogicException.class, () -> rules.applyAction(state, 1, robber(target.id, null)));

        assertThat(state.robberHexId).isEqualTo(originalRobberHexId);
        assertThat(player(state, 2).resources.get("ORE")).isEqualTo(1);
        assertThat(player(state, 3).resources.get("BRICK")).isEqualTo(1);
    }

    @Test
    void developmentCardsCannotBePlayedOnPurchaseTurn() {
        CatanRules rules = fixedDiceRules(3, 4);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_BASE, 3);
        state.phase = "ACTION";
        state.activeSeatNo = 1;
        state.turnNo = 3;
        CatanRules.PlayerState player = player(state, 1);
        player.resources.put("GRAIN", 1);
        player.resources.put("WOOL", 1);
        player.resources.put("ORE", 1);
        CatanRules.DevelopmentCard card = new CatanRules.DevelopmentCard();
        card.id = "T-KNIGHT";
        card.type = "KNIGHT";
        state.developmentDeck = new java.util.ArrayList<>(List.of(card));

        rules.applyAction(state, 1, action("BUY_DEVELOPMENT_CARD", null, null, null, null, null));

        assertThat(player.developmentCards).hasSize(1);
        int eventCount = state.events.size();
        assertThrows(BusinessLogicException.class, () -> rules.applyAction(state, 1, playDev("T-KNIGHT", state.hexes.get(0).id, null, null, null, null)));

        assertThat(player.developmentCards).extracting(item -> item.id).containsExactly("T-KNIGHT");
        assertThat(state.developmentDiscard).isEmpty();
        assertThat(player.devCardPlayedTurnNo).isZero();
        assertThat(state.events).hasSize(eventCount);
    }

    @Test
    void developmentCardPurchaseRejectsEmptyDeckWithoutSpendingResources() {
        CatanRules rules = new CatanRules();
        CatanRules.State state = actionStateWithPlayers(3);
        CatanRules.PlayerState player = player(state, 1);
        player.resources.put("GRAIN", 1);
        player.resources.put("WOOL", 1);
        player.resources.put("ORE", 1);
        state.developmentDeck.clear();

        assertThrows(BusinessLogicException.class,
                () -> rules.applyAction(state, 1, action("BUY_DEVELOPMENT_CARD", null, null, null, null, null)));

        assertThat(player.resources).containsEntry("GRAIN", 1)
                .containsEntry("WOOL", 1)
                .containsEntry("ORE", 1);
        assertThat(player.developmentCards).isEmpty();
        assertThat(state.developmentDeck).isEmpty();
        assertThat(state.events).isEmpty();
    }

    @Test
    void developmentCardPurchaseRejectsInsufficientResourcesWithoutDrawingCard() {
        CatanRules rules = new CatanRules();
        CatanRules.State state = actionStateWithPlayers(3);
        CatanRules.PlayerState player = player(state, 1);
        player.resources.put("GRAIN", 1);
        player.resources.put("WOOL", 1);
        player.resources.put("ORE", 0);
        state.developmentDeck = new ArrayList<>(List.of(dev("T-KNIGHT", "KNIGHT", 0)));

        assertThrows(BusinessLogicException.class,
                () -> rules.applyAction(state, 1, action("BUY_DEVELOPMENT_CARD", null, null, null, null, null)));

        assertThat(player.resources).containsEntry("GRAIN", 1)
                .containsEntry("WOOL", 1)
                .containsEntry("ORE", 0);
        assertThat(player.developmentCards).isEmpty();
        assertThat(state.developmentDeck).extracting(item -> item.id).containsExactly("T-KNIGHT");
        assertThat(state.events).isEmpty();
    }

    @Test
    void developmentCardsCanBePlayedBeforeRollingDice() {
        CatanRules rules = new CatanRules();
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_BASE, 3);
        state.phase = "ROLL";
        state.activeSeatNo = 1;
        state.turnNo = 4;
        CatanRules.PlayerState player = player(state, 1);
        player.developmentCards.add(dev("YOP", "YEAR_OF_PLENTY", 1));

        rules.applyAction(state, 1, playDev("YOP", null, null, null, "BRICK", "ORE"));

        assertThat(state.phase).isEqualTo("ROLL");
        assertThat(player.resources.get("BRICK")).isEqualTo(1);
        assertThat(player.resources.get("ORE")).isEqualTo(1);
        assertThat(player.developmentCards).isEmpty();
        assertThat(state.developmentDiscard).extracting(card -> card.type).containsExactly("YEAR_OF_PLENTY");
    }

    @Test
    void knightCardsCanAwardLargestArmy() {
        CatanRules rules = fixedDiceRules(3, 4);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_BASE, 3);
        state.phase = "ACTION";
        state.activeSeatNo = 1;
        state.turnNo = 4;
        CatanRules.PlayerState player = player(state, 1);
        player.developmentCards.add(dev("K1", "KNIGHT", 1));
        player.developmentCards.add(dev("K2", "KNIGHT", 1));
        player.developmentCards.add(dev("K3", "KNIGHT", 1));
        List<Integer> robberTargets = state.hexes.stream()
                .filter(hex -> hex.id != state.robberHexId)
                .limit(3)
                .map(hex -> hex.id)
                .toList();

        rules.applyAction(state, 1, playDev("K1", robberTargets.get(0), null, null, null, null));
        state.turnNo++;
        rules.applyAction(state, 1, playDev("K2", robberTargets.get(1), null, null, null, null));
        state.turnNo++;
        rules.applyAction(state, 1, playDev("K3", robberTargets.get(2), null, null, null, null));

        assertThat(player.playedKnightCount).isEqualTo(3);
        assertThat(player.hasLargestArmy).isTrue();
        assertThat(player.publicVictoryPoints).isEqualTo(2);
    }

    @Test
    void yearOfPlentyGrantsTwoSelectedResources() {
        CatanRules rules = new CatanRules();
        CatanRules.State state = actionStateWithPlayers(3);
        CatanRules.PlayerState player = player(state, 1);
        player.developmentCards.add(dev("YOP", "YEAR_OF_PLENTY", 0));

        rules.applyAction(state, 1, playDev("YOP", null, null, null, "BRICK", "ORE"));

        assertThat(player.resources.get("BRICK")).isEqualTo(1);
        assertThat(player.resources.get("ORE")).isEqualTo(1);
        assertThat(player.developmentCards).isEmpty();
        assertThat(state.developmentDiscard).extracting(card -> card.type).containsExactly("YEAR_OF_PLENTY");
    }

    @Test
    void yearOfPlentyRejectsWhenBankCannotSupplyBothResources() {
        CatanRules rules = new CatanRules();
        CatanRules.State state = actionStateWithPlayers(3);
        CatanRules.PlayerState player = player(state, 1);
        player.developmentCards.add(dev("YOP", "YEAR_OF_PLENTY", 0));
        player(state, 2).resources.put("BRICK", 18);

        assertThrows(BusinessLogicException.class,
                () -> rules.applyAction(state, 1, playDev("YOP", null, null, null, "BRICK", "BRICK")));

        assertThat(player.resources.getOrDefault("BRICK", 0)).isZero();
        assertThat(player.developmentCards).hasSize(1);
        assertThat(state.developmentDiscard).isEmpty();
        assertThat(player(state, 2).resources.get("BRICK")).isEqualTo(18);
    }

    @Test
    void monopolyCollectsNamedResourceFromAllOpponents() {
        CatanRules rules = new CatanRules();
        CatanRules.State state = actionStateWithPlayers(3);
        CatanRules.PlayerState player = player(state, 1);
        player.developmentCards.add(dev("MONO", "MONOPOLY", 0));
        player(state, 2).resources.put("ORE", 2);
        player(state, 3).resources.put("ORE", 1);
        player(state, 3).resources.put("BRICK", 3);

        rules.applyAction(state, 1, playDev("MONO", null, null, null, "ORE", null));

        assertThat(player.resources.get("ORE")).isEqualTo(3);
        assertThat(player(state, 2).resources.get("ORE")).isZero();
        assertThat(player(state, 3).resources.get("ORE")).isZero();
        assertThat(player(state, 3).resources.get("BRICK")).isEqualTo(3);
    }

    @Test
    void roadBuildingPlacesTwoFreeRoads() {
        CatanRules rules = new CatanRules();
        CatanRules.State state = actionStateWithPlayers(3);
        addOwnedRoadPath(state, 1, 1, 1);
        addOpenEdge(state, 2, 3);
        addOpenEdge(state, 3, 4);
        CatanRules.PlayerState player = player(state, 1);
        player.developmentCards.add(dev("ROAD", "ROAD_BUILDING", 0));

        rules.applyAction(state, 1, playDev("ROAD", null, null, List.of(2, 3), null, null));

        assertThat(edge(state, 2).ownerSeatNo).isEqualTo(1);
        assertThat(edge(state, 3).ownerSeatNo).isEqualTo(1);
        assertThat(player.remainingRoads).isEqualTo(13);
        assertThat(player.longestRoadLength).isEqualTo(3);
    }

    @Test
    void roadBuildingRejectsInvalidSecondRoadWithoutPlacingFirstRoadOrDiscardingCard() {
        CatanRules rules = new CatanRules();
        CatanRules.State state = actionStateWithPlayers(3);
        addOwnedRoadPath(state, 1, 1, 1);
        addOpenEdge(state, 2, 3);
        addOpenEdge(state, 10, 11);
        CatanRules.PlayerState player = player(state, 1);
        player.developmentCards.add(dev("ROAD", "ROAD_BUILDING", 0));

        assertThrows(BusinessLogicException.class,
                () -> rules.applyAction(state, 1, playDev("ROAD", null, null, List.of(2, 3), null, null)));

        assertThat(edge(state, 2).ownerSeatNo).isNull();
        assertThat(edge(state, 3).ownerSeatNo).isNull();
        assertThat(player.remainingRoads).isEqualTo(15);
        assertThat(player.developmentCards).hasSize(1);
        assertThat(state.developmentDiscard).isEmpty();
        assertThat(state.events).isEmpty();
    }

    @Test
    void roadBuildingRejectsPureSeaEdgeOnFiveSixBoardWithoutDiscardingCard() {
        CatanRules rules = fixedDiceRules(3, 3);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_FIVE_SIX, 5);
        state.phase = "ACTION";
        state.activeSeatNo = 1;
        state.turnNo = 1;
        CatanRules.Edge pureSeaEdge = pureSeaEdgeWithAdjacentOwnedRoad(state, 1);
        CatanRules.PlayerState player = player(state, 1);
        player.developmentCards.add(dev("ROAD", "ROAD_BUILDING", 0));

        assertThrows(BusinessLogicException.class,
                () -> rules.applyAction(state, 1, playDev("ROAD", null, null, List.of(pureSeaEdge.id), null, null)));

        assertThat(pureSeaEdge.ownerSeatNo).isNull();
        assertThat(player.developmentCards).hasSize(1);
        assertThat(state.developmentDiscard).isEmpty();
    }

    @Test
    void victoryPointDevelopmentCardCannotBePlayedManually() {
        CatanRules rules = new CatanRules();
        CatanRules.State state = actionStateWithPlayers(3);
        CatanRules.PlayerState player = player(state, 1);
        player.developmentCards.add(dev("VP", "VICTORY_POINT", 0));

        assertThrows(BusinessLogicException.class,
                () -> rules.applyAction(state, 1, playDev("VP", null, null, null, null, null)));

        assertThat(player.developmentCards).hasSize(1);
        assertThat(state.developmentDiscard).isEmpty();
    }

    @Test
    void baseBoardKeepsSixAndEightTokensApart() {
        CatanRules.State state = new CatanRules().newGame(TabletopGameVariant.CATAN_BASE, 4);

        assertThat(adjacentRedNumberPairs(state)).isEmpty();
    }

    @Test
    void longestRoadClearsWhenCurrentHolderIsNoLongerAmongTiedLeaders() throws Exception {
        CatanRules rules = new CatanRules();
        CatanRules.State state = emptyCatanStateWithPlayers(3);
        addOwnedRoadPath(state, 1, 1, 4);
        addOwnedRoadPath(state, 2, 20, 5);
        addOwnedRoadPath(state, 3, 40, 5);
        state.currentLongestRoadSeatNo = 1;
        player(state, 1).hasLongestRoad = true;

        invokeRefreshLongestRoad(rules, state);

        assertThat(state.currentLongestRoadSeatNo).isZero();
        assertThat(state.players).noneMatch(player -> player.hasLongestRoad);
        assertThat(player(state, 1).longestRoadLength).isEqualTo(4);
        assertThat(player(state, 2).longestRoadLength).isEqualTo(5);
        assertThat(player(state, 3).longestRoadLength).isEqualTo(5);
    }

    @Test
    void longestRoadStopsAtOpponentBuilding() throws Exception {
        CatanRules rules = new CatanRules();
        CatanRules.State state = emptyCatanStateWithPlayers(2);
        addOwnedRoadPath(state, 1, 1, 6);
        CatanRules.Vertex blockingSettlement = vertex(state, 4);
        blockingSettlement.ownerSeatNo = 2;
        blockingSettlement.buildingType = "SETTLEMENT";

        invokeRefreshLongestRoad(rules, state);

        assertThat(player(state, 1).longestRoadLength).isEqualTo(3);
        assertThat(player(state, 1).hasLongestRoad).isFalse();
        assertThat(state.currentLongestRoadSeatNo).isZero();
    }

    @Test
    void longestRoadContinuesThroughOwnBuilding() throws Exception {
        CatanRules rules = new CatanRules();
        CatanRules.State state = emptyCatanStateWithPlayers(2);
        addOwnedRoadPath(state, 1, 1, 6);
        CatanRules.Vertex ownSettlement = vertex(state, 4);
        ownSettlement.ownerSeatNo = 1;
        ownSettlement.buildingType = "SETTLEMENT";

        invokeRefreshLongestRoad(rules, state);

        assertThat(player(state, 1).longestRoadLength).isEqualTo(6);
        assertThat(player(state, 1).hasLongestRoad).isTrue();
        assertThat(state.currentLongestRoadSeatNo).isEqualTo(1);
    }

    @Test
    void roadBuildCannotExtendThroughOpponentBuilding() {
        CatanRules rules = new CatanRules();
        CatanRules.State state = actionStateWithPlayers(2);
        addOwnedRoadPath(state, 1, 1, 1);
        addOpenEdge(state, 2, 3);
        CatanRules.Vertex blockingSettlement = vertex(state, 2);
        blockingSettlement.ownerSeatNo = 2;
        blockingSettlement.buildingType = "SETTLEMENT";
        player(state, 1).resources.put("BRICK", 1);
        player(state, 1).resources.put("LUMBER", 1);

        assertThrows(BusinessLogicException.class,
                () -> rules.applyAction(state, 1, action("BUILD_ROAD", null, 2, null, null, null)));

        assertThat(edge(state, 2).ownerSeatNo).isNull();
    }

    @Test
    void roadBuildRejectsDisconnectedEdgeWithoutSpendingResources() {
        CatanRules rules = new CatanRules();
        CatanRules.State state = actionBaseGame(3);
        CatanRules.Edge disconnected = state.edges.stream()
                .filter(edge -> edge.ownerSeatNo == null)
                .filter(edge -> List.of(vertex(state, edge.vertexAId), vertex(state, edge.vertexBId)).stream()
                        .noneMatch(vertex -> Objects.equals(vertex.ownerSeatNo, 1)))
                .findFirst()
                .orElseThrow();
        CatanRules.PlayerState player = player(state, 1);
        player.resources.put("BRICK", 1);
        player.resources.put("LUMBER", 1);
        int remainingRoads = player.remainingRoads;

        assertThrows(BusinessLogicException.class,
                () -> rules.applyAction(state, 1, action("BUILD_ROAD", null, disconnected.id, null, null, null)));

        assertThat(disconnected.ownerSeatNo).isNull();
        assertThat(disconnected.routeType).isNull();
        assertThat(player.remainingRoads).isEqualTo(remainingRoads);
        assertThat(player.resources).containsEntry("BRICK", 1)
                .containsEntry("LUMBER", 1);
    }

    @Test
    void roadBuildRejectsOccupiedEdgeWithoutSpendingResources() {
        CatanRules rules = new CatanRules();
        CatanRules.State state = actionStateWithPlayers(2);
        addOwnedRoadPath(state, 1, 1, 1);
        CatanRules.Edge occupied = edge(state, 1);
        CatanRules.PlayerState player = player(state, 1);
        player.resources.put("BRICK", 1);
        player.resources.put("LUMBER", 1);
        int remainingRoads = player.remainingRoads;

        assertThrows(BusinessLogicException.class,
                () -> rules.applyAction(state, 1, action("BUILD_ROAD", null, occupied.id, null, null, null)));

        assertThat(occupied.ownerSeatNo).isEqualTo(1);
        assertThat(occupied.routeType).isEqualTo("ROAD");
        assertThat(player.remainingRoads).isEqualTo(remainingRoads);
        assertThat(player.resources).containsEntry("BRICK", 1)
                .containsEntry("LUMBER", 1);
    }

    @Test
    void roadBuildCanExtendThroughOwnBuilding() {
        CatanRules rules = new CatanRules();
        CatanRules.State state = actionStateWithPlayers(2);
        addOwnedRoadPath(state, 1, 1, 1);
        addOpenEdge(state, 2, 3);
        CatanRules.Vertex ownSettlement = vertex(state, 2);
        ownSettlement.ownerSeatNo = 1;
        ownSettlement.buildingType = "SETTLEMENT";
        player(state, 1).resources.put("BRICK", 1);
        player(state, 1).resources.put("LUMBER", 1);

        rules.applyAction(state, 1, action("BUILD_ROAD", null, 2, null, null, null));

        assertThat(edge(state, 2).ownerSeatNo).isEqualTo(1);
        assertThat(player(state, 1).longestRoadLength).isEqualTo(2);
    }

    @Test
    void settlementBuildConsumesResourcesAndAwardsOnePoint() {
        CatanRules rules = new CatanRules();
        CatanRules.State state = actionBaseGame(3);
        CatanRules.Edge road = state.edges.stream().findFirst().orElseThrow();
        road.ownerSeatNo = 1;
        road.routeType = "ROAD";
        CatanRules.Vertex site = landVertexOnEdge(state, road);
        CatanRules.PlayerState player = player(state, 1);
        player.resources.put("BRICK", 1);
        player.resources.put("LUMBER", 1);
        player.resources.put("WOOL", 1);
        player.resources.put("GRAIN", 1);

        rules.applyAction(state, 1, action("BUILD_SETTLEMENT", site.id, null, null, null, null));

        assertThat(site.ownerSeatNo).isEqualTo(1);
        assertThat(site.buildingType).isEqualTo("SETTLEMENT");
        assertThat(player.remainingSettlements).isEqualTo(4);
        assertThat(player.resources).containsEntry("BRICK", 0)
                .containsEntry("LUMBER", 0)
                .containsEntry("WOOL", 0)
                .containsEntry("GRAIN", 0);
        assertThat(player.publicVictoryPoints).isEqualTo(1);
    }

    @Test
    void settlementBuildRejectsDisconnectedSiteWithoutSpendingResources() {
        CatanRules rules = new CatanRules();
        CatanRules.State state = actionBaseGame(3);
        CatanRules.Vertex site = state.vertices.stream()
                .filter(vertex -> vertex.ownerSeatNo == null)
                .filter(vertex -> vertex.hexIds.stream()
                        .map(hexId -> hex(state, hexId))
                        .anyMatch(hex -> !"SEA".equals(hex.terrain)))
                .findFirst()
                .orElseThrow();
        CatanRules.PlayerState player = player(state, 1);
        player.resources.put("BRICK", 1);
        player.resources.put("LUMBER", 1);
        player.resources.put("WOOL", 1);
        player.resources.put("GRAIN", 1);
        int remainingSettlements = player.remainingSettlements;

        assertThrows(BusinessLogicException.class,
                () -> rules.applyAction(state, 1, action("BUILD_SETTLEMENT", site.id, null, null, null, null)));

        assertThat(site.ownerSeatNo).isNull();
        assertThat(site.buildingType).isNull();
        assertThat(player.remainingSettlements).isEqualTo(remainingSettlements);
        assertThat(player.resources).containsEntry("BRICK", 1)
                .containsEntry("LUMBER", 1)
                .containsEntry("WOOL", 1)
                .containsEntry("GRAIN", 1);
        assertThat(player.publicVictoryPoints).isZero();
    }

    @Test
    void settlementBuildRejectsAdjacentOccupiedVertexWithoutSpendingResources() {
        CatanRules rules = new CatanRules();
        CatanRules.State state = actionBaseGame(3);
        CatanRules.Edge road = state.edges.stream()
                .filter(edge -> List.of(vertex(state, edge.vertexAId), vertex(state, edge.vertexBId)).stream()
                        .allMatch(vertex -> vertex.hexIds.stream()
                                .map(hexId -> hex(state, hexId))
                                .anyMatch(hex -> !"SEA".equals(hex.terrain))))
                .findFirst()
                .orElseThrow();
        road.ownerSeatNo = 1;
        road.routeType = "ROAD";
        CatanRules.Vertex site = vertex(state, road.vertexAId);
        CatanRules.Vertex adjacent = vertex(state, road.vertexBId);
        adjacent.ownerSeatNo = 2;
        adjacent.buildingType = "SETTLEMENT";
        CatanRules.PlayerState player = player(state, 1);
        player.resources.put("BRICK", 1);
        player.resources.put("LUMBER", 1);
        player.resources.put("WOOL", 1);
        player.resources.put("GRAIN", 1);
        int remainingSettlements = player.remainingSettlements;

        assertThrows(BusinessLogicException.class,
                () -> rules.applyAction(state, 1, action("BUILD_SETTLEMENT", site.id, null, null, null, null)));

        assertThat(site.ownerSeatNo).isNull();
        assertThat(site.buildingType).isNull();
        assertThat(player.remainingSettlements).isEqualTo(remainingSettlements);
        assertThat(player.resources).containsEntry("BRICK", 1)
                .containsEntry("LUMBER", 1)
                .containsEntry("WOOL", 1)
                .containsEntry("GRAIN", 1);
        assertThat(player.publicVictoryPoints).isZero();
    }

    @Test
    void cityBuildUpgradesOwnedSettlementAndReturnsSettlementPiece() {
        CatanRules rules = new CatanRules();
        CatanRules.State state = actionBaseGame(3);
        CatanRules.Vertex settlement = landVertexOnEdge(state, state.edges.get(0));
        settlement.ownerSeatNo = 1;
        settlement.buildingType = "SETTLEMENT";
        CatanRules.PlayerState player = player(state, 1);
        player.remainingSettlements = 4;
        player.resources.put("GRAIN", 2);
        player.resources.put("ORE", 3);

        rules.applyAction(state, 1, action("BUILD_CITY", settlement.id, null, null, null, null));

        assertThat(settlement.buildingType).isEqualTo("CITY");
        assertThat(player.remainingSettlements).isEqualTo(5);
        assertThat(player.remainingCities).isEqualTo(3);
        assertThat(player.resources).containsEntry("GRAIN", 0)
                .containsEntry("ORE", 0);
        assertThat(player.publicVictoryPoints).isEqualTo(2);
    }

    @Test
    void cityBuildRejectsOpponentSettlementWithoutSpendingResources() {
        CatanRules rules = new CatanRules();
        CatanRules.State state = actionBaseGame(3);
        CatanRules.Vertex settlement = landVertexOnEdge(state, state.edges.get(0));
        settlement.ownerSeatNo = 2;
        settlement.buildingType = "SETTLEMENT";
        CatanRules.PlayerState player = player(state, 1);
        player.resources.put("GRAIN", 2);
        player.resources.put("ORE", 3);
        int remainingCities = player.remainingCities;

        assertThrows(BusinessLogicException.class,
                () -> rules.applyAction(state, 1, action("BUILD_CITY", settlement.id, null, null, null, null)));

        assertThat(settlement.ownerSeatNo).isEqualTo(2);
        assertThat(settlement.buildingType).isEqualTo("SETTLEMENT");
        assertThat(player.remainingCities).isEqualTo(remainingCities);
        assertThat(player.resources).containsEntry("GRAIN", 2)
                .containsEntry("ORE", 3);
        assertThat(player.publicVictoryPoints).isZero();
    }

    @Test
    void cityBuildRejectsAlreadyUpgradedCityWithoutSpendingResources() {
        CatanRules rules = new CatanRules();
        CatanRules.State state = actionBaseGame(3);
        CatanRules.Vertex city = landVertexOnEdge(state, state.edges.get(0));
        city.ownerSeatNo = 1;
        city.buildingType = "CITY";
        CatanRules.PlayerState player = player(state, 1);
        player.resources.put("GRAIN", 2);
        player.resources.put("ORE", 3);
        int remainingCities = player.remainingCities;

        assertThrows(BusinessLogicException.class,
                () -> rules.applyAction(state, 1, action("BUILD_CITY", city.id, null, null, null, null)));

        assertThat(city.ownerSeatNo).isEqualTo(1);
        assertThat(city.buildingType).isEqualTo("CITY");
        assertThat(player.remainingCities).isEqualTo(remainingCities);
        assertThat(player.resources).containsEntry("GRAIN", 2)
                .containsEntry("ORE", 3);
    }

    @Test
    void endTurnAdvancesToNextPlayerRollPhaseAndClearsDomesticTrade() {
        CatanRules rules = new CatanRules();
        CatanRules.State state = actionStateWithPlayers(3);
        state.dice = List.of(3, 4);
        state.lastRoll = 7;
        CatanRules.DomesticTrade trade = new CatanRules.DomesticTrade();
        trade.proposerSeatNo = 1;
        trade.targetSeatNo = 2;
        state.pendingDomesticTrade = trade;

        rules.applyAction(state, 1, action("END_TURN", null, null, null, null, null));

        assertThat(state.activeSeatNo).isEqualTo(2);
        assertThat(state.phase).isEqualTo("ROLL");
        assertThat(state.turnNo).isEqualTo(2);
        assertThat(state.dice).isEmpty();
        assertThat(state.lastRoll).isZero();
        assertThat(state.pendingDomesticTrade).isNull();
    }

    @Test
    void largestArmyClearsWhenCurrentHolderIsNoLongerAmongTiedLeaders() throws Exception {
        CatanRules rules = new CatanRules();
        CatanRules.State state = emptyCatanStateWithPlayers(3);
        player(state, 1).playedKnightCount = 3;
        player(state, 2).playedKnightCount = 4;
        player(state, 3).playedKnightCount = 4;
        state.currentLargestArmySeatNo = 1;
        player(state, 1).hasLargestArmy = true;

        invokeRefreshLargestArmy(rules, state);

        assertThat(state.currentLargestArmySeatNo).isZero();
        assertThat(state.players).noneMatch(player -> player.hasLargestArmy);
    }

    @Test
    void fiveSixUsesPairedPlayerTurnRule() {
        CatanRules rules = fixedDiceRules(3, 3);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_FIVE_SIX, 5);
        state.phase = "ROLL";
        state.turnNo = 1;
        state.catanianOneSeatNo = 1;
        state.catanianTwoSeatNo = 4;
        state.activeSeatNo = 1;

        rules.applyAction(state, 1, action("ROLL_DICE", null, null, null, null, null));
        rules.applyAction(state, 1, action("END_TURN", null, null, null, null, null));

        assertThat(state.phase).isEqualTo("ACTION");
        assertThat(state.activeSeatNo).isEqualTo(4);
        assertThat(state.catanianOneSeatNo).isEqualTo(1);
        assertThat(state.catanianTwoSeatNo).isEqualTo(4);

        rules.applyAction(state, 4, action("END_TURN", null, null, null, null, null));

        assertThat(state.phase).isEqualTo("ROLL");
        assertThat(state.catanianOneSeatNo).isEqualTo(2);
        assertThat(state.catanianTwoSeatNo).isEqualTo(5);
        assertThat(state.activeSeatNo).isEqualTo(2);
    }

    @Test
    void fiveSixKeepsBaseResourceTradeAndDevelopmentCardActions() {
        CatanRules rules = fixedDiceRules(3, 3);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_FIVE_SIX, 5);
        state.phase = "ACTION";
        state.turnNo = 4;
        state.activeSeatNo = 1;
        CatanRules.PlayerState proposer = player(state, 1);
        CatanRules.PlayerState target = player(state, 4);
        proposer.resources.put("BRICK", 2);
        proposer.resources.put("GRAIN", 1);
        proposer.resources.put("WOOL", 1);
        target.resources.put("ORE", 2);
        int deckSize = state.developmentDeck.size();

        rules.applyAction(state, 1, domesticTrade(4, Map.of("BRICK", 2), Map.of("ORE", 1)));
        rules.applyAction(state, 4, action("ACCEPT_TRADE", null, null, null, null, null));
        rules.applyAction(state, 1, action("BUY_DEVELOPMENT_CARD", null, null, null, null, null));

        assertThat(state.pairedTurnRule).isTrue();
        assertThat(proposer.resources).containsEntry("BRICK", 0)
                .containsEntry("GRAIN", 0)
                .containsEntry("WOOL", 0)
                .containsEntry("ORE", 0);
        assertThat(target.resources).containsEntry("BRICK", 2)
                .containsEntry("ORE", 1);
        assertThat(proposer.developmentCards).hasSize(1);
        assertThat(state.developmentDeck).hasSize(deckSize - 1);
        assertThat(state.events).extracting(event -> event.eventType)
                .contains("DOMESTIC_TRADE_PROPOSED", "DOMESTIC_TRADE_ACCEPTED", "BUY_DEVELOPMENT_CARD");
    }

    @Test
    void fiveSixBoardUsesOfficialExtensionTerrainCountAndSeaFrame() {
        CatanRules rules = fixedDiceRules(3, 3);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_FIVE_SIX, 6);

        assertThat(state.hexes).hasSize(37);
        assertThat(state.hexes).filteredOn(hex -> !"SEA".equals(hex.terrain)).hasSize(30);
        assertThat(state.hexes).filteredOn(hex -> "SEA".equals(hex.terrain)).hasSize(7);
        assertThat(state.hexes).filteredOn(hex -> "DESERT".equals(hex.terrain)).hasSize(2);
        assertThat(state.hexes).filteredOn(hex -> !"SEA".equals(hex.terrain) && !"DESERT".equals(hex.terrain)).hasSize(28);
        assertThat(state.hexes).filteredOn(hex -> hex.numberToken != null && hex.numberToken > 0).hasSize(28);
        assertThat(state.hexes).filteredOn(hex -> "FOREST".equals(hex.terrain)).hasSize(6);
        assertThat(state.hexes).filteredOn(hex -> "PASTURE".equals(hex.terrain)).hasSize(6);
        assertThat(state.hexes).filteredOn(hex -> "FIELD".equals(hex.terrain)).hasSize(6);
        assertThat(state.hexes).filteredOn(hex -> "HILL".equals(hex.terrain)).hasSize(5);
        assertThat(state.hexes).filteredOn(hex -> "MOUNTAIN".equals(hex.terrain)).hasSize(5);
        assertThat(state.pirateHexId).isZero();
        assertThat(state.ports).hasSize(9);
    }

    @Test
    void fiveSixSupportsSixPlayersWithPairedPlayerTurnRule() {
        CatanRules rules = fixedDiceRules(3, 3);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_FIVE_SIX, 6);
        state.phase = "ROLL";
        state.turnNo = 1;
        state.activeSeatNo = state.catanianOneSeatNo;

        assertThat(state.playerCount).isEqualTo(6);
        assertThat(state.players).extracting(player -> player.seatNo).containsExactly(1, 2, 3, 4, 5, 6);
        assertThat(state.pairedTurnRule).isTrue();
        assertThat(state.catanianOneSeatNo).isEqualTo(1);
        assertThat(state.catanianTwoSeatNo).isEqualTo(4);
        assertThat(state.winningPoints).isEqualTo(10);

        rules.applyAction(state, 1, action("ROLL_DICE", null, null, null, null, null));
        rules.applyAction(state, 1, action("END_TURN", null, null, null, null, null));

        assertThat(state.phase).isEqualTo("ACTION");
        assertThat(state.activeSeatNo).isEqualTo(4);
        assertThat(state.catanianOneSeatNo).isEqualTo(1);
        assertThat(state.catanianTwoSeatNo).isEqualTo(4);

        rules.applyAction(state, 4, action("END_TURN", null, null, null, null, null));

        assertThat(state.phase).isEqualTo("ROLL");
        assertThat(state.activeSeatNo).isEqualTo(2);
        assertThat(state.catanianOneSeatNo).isEqualTo(2);
        assertThat(state.catanianTwoSeatNo).isEqualTo(5);
    }

    @Test
    void tradersBarbariansFiveSixCombinesHarbormasterAndPairedTurnRule() {
        CatanRules rules = fixedDiceRules(3, 3);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_TRADERS_BARBARIANS_FIVE_SIX, 5);
        assertThat(state.tradersBarbariansRule).isTrue();
        assertThat(state.pairedTurnRule).isTrue();
        assertThat(state.winningPoints).isEqualTo(11);

        List<Integer> harborVertexIds = state.ports.stream()
                .flatMap(port -> port.vertexIds.stream())
                .distinct()
                .limit(2)
                .toList();
        CatanRules.Vertex firstHarbor = vertex(state, harborVertexIds.get(0));
        CatanRules.Vertex secondHarbor = vertex(state, harborVertexIds.get(1));
        firstHarbor.ownerSeatNo = 1;
        firstHarbor.buildingType = "SETTLEMENT";
        secondHarbor.ownerSeatNo = 1;
        secondHarbor.buildingType = "SETTLEMENT";
        state.phase = "ROLL";
        state.turnNo = 1;
        state.catanianOneSeatNo = 1;
        state.catanianTwoSeatNo = 4;
        state.activeSeatNo = 1;
        player(state, 1).resources.put("GRAIN", 2);
        player(state, 1).resources.put("ORE", 6);

        rules.applyAction(state, 1, action("ROLL_DICE", null, null, null, null, null));
        rules.applyAction(state, 1, action("BUILD_CITY", firstHarbor.id, null, null, null, null));
        assertThat(player(state, 1).hasStrongestPorts).isTrue();
        assertThat(player(state, 1).harborPoints).isEqualTo(3);
        assertThat(player(state, 1).publicVictoryPoints).isEqualTo(5);

        rules.applyAction(state, 1, action("END_TURN", null, null, null, null, null));

        assertThat(state.phase).isEqualTo("ACTION");
        assertThat(state.activeSeatNo).isEqualTo(4);
    }

    @Test
    void tradersBarbariansStrongestPortsAwardsTwoPointsAtThreeHarborPoints() {
        CatanRules rules = fixedDiceRules(3, 4);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_TRADERS_BARBARIANS, 3);
        List<Integer> harborVertexIds = state.ports.stream()
                .flatMap(port -> port.vertexIds.stream())
                .distinct()
                .limit(2)
                .toList();
        CatanRules.Vertex firstHarbor = vertex(state, harborVertexIds.get(0));
        CatanRules.Vertex secondHarbor = vertex(state, harborVertexIds.get(1));
        firstHarbor.ownerSeatNo = 1;
        firstHarbor.buildingType = "SETTLEMENT";
        secondHarbor.ownerSeatNo = 1;
        secondHarbor.buildingType = "SETTLEMENT";
        state.phase = "ACTION";
        state.activeSeatNo = 1;
        CatanRules.PlayerState player = player(state, 1);
        player.resources.put("GRAIN", 2);
        player.resources.put("ORE", 3);

        rules.applyAction(state, 1, action("BUILD_CITY", secondHarbor.id, null, null, null, null));

        assertThat(state.tradersBarbariansRule).isTrue();
        assertThat(state.winningPoints).isEqualTo(11);
        assertThat(state.currentStrongestPortsSeatNo).isEqualTo(1);
        assertThat(player.harborPoints).isEqualTo(3);
        assertThat(player.hasStrongestPorts).isTrue();
        assertThat(player.publicVictoryPoints).isEqualTo(5);
    }

    @Test
    void tradersBarbariansFriendlyRobberProtectsTwoPointPlayers() {
        CatanRules rules = fixedDiceRules(3, 4);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_TRADERS_BARBARIANS_FRIENDLY_ROBBER, 3);
        CatanRules.Hex targetHex = landHexOtherThanRobber(state);
        CatanRules.Vertex targetVertex = vertex(state, targetHex.vertexIds.get(0));
        targetVertex.ownerSeatNo = 2;
        targetVertex.buildingType = "SETTLEMENT";
        player(state, 2).publicVictoryPoints = 2;
        player(state, 2).resources.put("BRICK", 1);
        state.phase = "ROBBER";
        state.activeSeatNo = 1;

        assertThat(state.friendlyRobberRule).isTrue();
        assertThat(state.tradersBarbariansRule).isFalse();
        assertThat(state.winningPoints).isEqualTo(10);
        assertThrows(BusinessLogicException.class,
                () -> rules.applyAction(state, 1, robber(targetHex.id, null)));
    }

    @Test
    void tradersBarbariansFriendlyRobberAllowsRobbingPlayersAboveTwoPoints() {
        CatanRules rules = fixedDiceRules(3, 4);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_TRADERS_BARBARIANS_FRIENDLY_ROBBER, 3);
        CatanRules.Hex targetHex = landHexOtherThanRobber(state);
        CatanRules.Vertex targetVertex = vertex(state, targetHex.vertexIds.get(0));
        targetVertex.ownerSeatNo = 2;
        targetVertex.buildingType = "CITY";
        player(state, 2).publicVictoryPoints = 3;
        player(state, 2).resources.put("BRICK", 1);
        state.phase = "ROBBER";
        state.activeSeatNo = 1;

        rules.applyAction(state, 1, robber(targetHex.id, 2));

        assertThat(state.robberHexId).isEqualTo(targetHex.id);
        assertThat(player(state, 1).resources.get("BRICK")).isEqualTo(1);
        assertThat(player(state, 2).resources.get("BRICK")).isZero();
    }

    @Test
    void tradersBarbariansFriendlyRobberFallsBackToDesertWhenNoLegalHexExists() {
        CatanRules rules = fixedDiceRules(3, 4);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_TRADERS_BARBARIANS_FRIENDLY_ROBBER, 3);
        CatanRules.Hex targetHex = landHexOtherThanRobber(state);
        for (CatanRules.Hex hex : state.hexes) {
            if ("SEA".equals(hex.terrain) || "DESERT".equals(hex.terrain) || hex.id == state.robberHexId) {
                continue;
            }
            CatanRules.Vertex vertex = vertex(state, hex.vertexIds.get(0));
            vertex.ownerSeatNo = 2;
            vertex.buildingType = "SETTLEMENT";
        }
        player(state, 2).publicVictoryPoints = 2;
        player(state, 2).resources.put("BRICK", 1);
        state.phase = "ROBBER";
        state.activeSeatNo = 1;

        rules.applyAction(state, 1, robber(targetHex.id, null));

        assertThat(state.robberHexId).isEqualTo(desertHex(state).id);
        assertThat(player(state, 1).resources.get("BRICK")).isZero();
        assertThat(player(state, 2).resources.get("BRICK")).isEqualTo(1);
        assertThat(state.events).anyMatch(event -> "FRIENDLY_ROBBER_DESERT".equals(event.resourceType));
    }

    @Test
    void tradersBarbariansFishermenProduceFishTokensFromFishingGrounds() {
        CatanRules rules = fixedDiceRules(3, 3);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_TRADERS_BARBARIANS_FISHERMEN, 3);
        CatanRules.FishingGround ground = state.fishingGrounds.get(0);
        ground.numberToken = 6;
        CatanRules.Vertex fisheryVertex = vertex(state, ground.vertexIds.get(0));
        fisheryVertex.ownerSeatNo = 1;
        fisheryVertex.buildingType = "CITY";
        state.fishermenTokenSupply = new ArrayList<>(List.of(1, 2, 3, 0));
        state.phase = "ROLL";
        state.turnNo = 1;
        state.activeSeatNo = 1;

        rules.applyAction(state, 1, action("ROLL_DICE", null, null, null, null, null));

        assertThat(state.fishermenRule).isTrue();
        assertThat(state.fishingGrounds).hasSize(6);
        assertThat(player(state, 1).fishermenTokens).containsExactly(1, 2);
        assertThat(player(state, 1).fishermenFishTokenCount).isEqualTo(2);
        assertThat(player(state, 1).fishermenFishTotal).isEqualTo(3);
    }

    @Test
    void tradersBarbariansFishermenSpendFishForMarketRewards() {
        CatanRules rules = fixedDiceRules(3, 4);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_TRADERS_BARBARIANS_FISHERMEN, 3);
        CatanRules.PlayerState player = player(state, 1);
        CatanRules.Vertex settlement = vertex(state, state.fishingGrounds.get(0).vertexIds.get(0));
        CatanRules.Edge roadSpot = edge(state, settlement.edgeIds.get(0));
        settlement.ownerSeatNo = 1;
        settlement.buildingType = "SETTLEMENT";
        state.phase = "ACTION";
        state.turnNo = 1;
        state.activeSeatNo = 1;

        player.fishermenTokens = new ArrayList<>(List.of(2, 2));
        rules.applyAction(state, 1, action("SPEND_FISH_TAKE_RESOURCE", null, null, null, "ORE", null));
        assertThat(player.resources.get("ORE")).isEqualTo(1);
        assertThat(player.fishermenTokens).isEmpty();

        player.fishermenTokens = new ArrayList<>(List.of(2, 3));
        rules.applyAction(state, 1, action("SPEND_FISH_BUILD_ROAD", null, roadSpot.id, null, null, null));
        assertThat(roadSpot.ownerSeatNo).isEqualTo(1);
        assertThat(roadSpot.routeType).isEqualTo("ROAD");
        assertThat(player.remainingRoads).isEqualTo(14);

        player.fishermenTokens = new ArrayList<>(List.of(3, 3, 1));
        int deckSize = state.developmentDeck.size();
        rules.applyAction(state, 1, action("SPEND_FISH_DRAW_DEVELOPMENT", null, null, null, null, null));
        assertThat(player.developmentCards).hasSize(1);
        assertThat(state.developmentDeck).hasSize(deckSize - 1);
    }

    @Test
    void tradersBarbariansFishermenCanStealAndGiveOldBootToTiedOrLeadingPlayer() {
        CatanRules rules = fixedDiceRules(3, 4);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_TRADERS_BARBARIANS_FISHERMEN, 3);
        state.phase = "ACTION";
        state.turnNo = 1;
        state.activeSeatNo = 1;
        CatanRules.PlayerState player = player(state, 1);
        CatanRules.PlayerState target = player(state, 2);
        player.fishermenTokens = new ArrayList<>(List.of(1, 2));
        target.resources.put("BRICK", 1);

        rules.applyAction(state, 1, actionWithTargetSeat("SPEND_FISH_STEAL_RESOURCE", null, null, null, 2, null, null));

        assertThat(target.resources.get("BRICK")).isZero();
        assertThat(player.resources.get("BRICK")).isEqualTo(1);
        assertThat(player.fishermenTokens).isEmpty();

        player.hasOldBoot = true;
        player.publicVictoryPoints = 4;
        target.publicVictoryPoints = 4;
        rules.applyAction(state, 1, actionWithTargetSeat("GIVE_OLD_BOOT", null, null, null, 2, null, null));

        assertThat(player.hasOldBoot).isFalse();
        assertThat(target.hasOldBoot).isTrue();
    }

    @Test
    void tradersBarbariansRiversMarksRiverBuildSites() {
        CatanRules rules = fixedDiceRules(3, 4);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_TRADERS_BARBARIANS_RIVERS, 3);

        assertThat(state.riversRule).isTrue();
        assertThat(state.tradersBarbariansRule).isFalse();
        assertThat(state.winningPoints).isEqualTo(10);
        assertThat(state.hexes).filteredOn(hex -> hex.riverTile).hasSize(7);
        assertThat(state.edges).anyMatch(edge -> edge.riverEdge);
        assertThat(state.edges).anyMatch(edge -> edge.bridgeSite);
        assertThat(state.vertices).anyMatch(vertex -> vertex.riverVertex);
        assertThat(player(state, 1).remainingBridges).isEqualTo(3);
    }

    @Test
    void tradersBarbariansRiversAwardsGoldAndRichestPoorSettlerPoints() {
        CatanRules rules = fixedDiceRules(3, 4);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_TRADERS_BARBARIANS_RIVERS, 3);
        CatanRules.Edge riverEdge = state.edges.stream()
                .filter(edge -> edge.riverEdge)
                .findFirst()
                .orElseThrow();
        CatanRules.Vertex anchor = vertex(state, riverEdge.vertexAId);
        anchor.ownerSeatNo = 1;
        anchor.buildingType = "SETTLEMENT";
        state.phase = "ACTION";
        state.activeSeatNo = 1;
        CatanRules.PlayerState player = player(state, 1);
        player.resources.put("BRICK", 1);
        player.resources.put("LUMBER", 1);

        rules.applyAction(state, 1, action("BUILD_ROAD", null, riverEdge.id, null, null, null));

        assertThat(player.gold).isEqualTo(1);
        assertThat(player.richestSettler).isTrue();
        assertThat(player.publicVictoryPoints).isEqualTo(2);
        assertThat(player(state, 2).poorSettler).isTrue();
        assertThat(state.currentRichestSettlerSeatNo).isEqualTo(1);
        assertThat(state.events).anyMatch(event -> "RIVER_GOLD".equals(event.eventType) && event.value == 1);
    }

    @Test
    void tradersBarbariansRiversAllowsTwoGoldTradesPerTurn() {
        CatanRules rules = fixedDiceRules(3, 4);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_TRADERS_BARBARIANS_RIVERS, 3);
        state.phase = "ACTION";
        state.turnNo = 3;
        state.activeSeatNo = 1;
        CatanRules.PlayerState player = player(state, 1);
        player.gold = 4;

        rules.applyAction(state, 1, action("SPEND_GOLD_FOR_RESOURCE", null, null, null, "ORE", null));
        rules.applyAction(state, 1, action("SPEND_GOLD_FOR_RESOURCE", null, null, null, "GRAIN", null));

        assertThat(player.gold).isZero();
        assertThat(player.resources.get("ORE")).isEqualTo(1);
        assertThat(player.resources.get("GRAIN")).isEqualTo(1);
        assertThat(player.riverGoldTradesThisTurn).isEqualTo(2);
        assertThrows(BusinessLogicException.class,
                () -> rules.applyAction(state, 1, action("SPEND_GOLD_FOR_RESOURCE", null, null, null, "BRICK", null)));
    }

    @Test
    void tradersBarbariansRiversBuildsBridgesOnBridgeSites() {
        CatanRules rules = fixedDiceRules(3, 4);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_TRADERS_BARBARIANS_RIVERS, 3);
        CatanRules.Edge bridgeSite = state.edges.stream()
                .filter(edge -> edge.bridgeSite)
                .findFirst()
                .orElseThrow();
        CatanRules.Vertex anchor = vertex(state, bridgeSite.vertexAId);
        anchor.ownerSeatNo = 1;
        anchor.buildingType = "SETTLEMENT";
        state.phase = "ACTION";
        state.activeSeatNo = 1;
        CatanRules.PlayerState player = player(state, 1);
        player.resources.put("BRICK", 3);
        player.resources.put("LUMBER", 2);

        assertThrows(BusinessLogicException.class,
                () -> rules.applyAction(state, 1, action("BUILD_ROAD", null, bridgeSite.id, null, null, null)));

        rules.applyAction(state, 1, action("BUILD_BRIDGE", null, bridgeSite.id, null, null, null));

        assertThat(bridgeSite.ownerSeatNo).isEqualTo(1);
        assertThat(bridgeSite.routeType).isEqualTo("BRIDGE");
        assertThat(player.remainingBridges).isEqualTo(2);
        assertThat(player.remainingRoads).isEqualTo(15);
        assertThat(player.resources.get("BRICK")).isEqualTo(1);
        assertThat(player.resources.get("LUMBER")).isEqualTo(1);
        assertThat(player.gold).isEqualTo(2);
        assertThat(player.publicVictoryPoints).isEqualTo(2);
    }

    @Test
    void tradersBarbariansCaravansBidAndPlaceCamelAfterSettlementOrCityBuild() {
        CatanRules rules = fixedDiceRules(3, 4);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_TRADERS_BARBARIANS_CARAVANS, 3);

        assertThat(state.caravansRule).isTrue();
        assertThat(state.winningPoints).isEqualTo(12);
        assertThat(state.camelSupply).isEqualTo(22);
        assertThat(state.oasisHexId).isPositive();
        assertThat(hex(state, state.oasisHexId).oasis).isTrue();
        assertThat(state.camelStartEdgeIds).hasSize(3);

        CatanRules.Edge road = edge(state, state.camelStartEdgeIds.get(0));
        CatanRules.Vertex settlementSite = vertex(state, road.vertexAId);
        road.ownerSeatNo = 1;
        road.routeType = "ROAD";
        state.phase = "ACTION";
        state.activeSeatNo = 1;
        player(state, 1).resources.put("BRICK", 1);
        player(state, 1).resources.put("LUMBER", 1);
        player(state, 1).resources.put("WOOL", 3);
        player(state, 1).resources.put("GRAIN", 1);
        player(state, 2).resources.put("GRAIN", 1);

        rules.applyAction(state, 1, action("BUILD_SETTLEMENT", settlementSite.id, null, null, null, null));
        rules.applyAction(state, 1, action("END_TURN", null, null, null, null, null));

        assertThat(state.phase).isEqualTo("CAMEL_BID");
        assertThat(state.activeSeatNo).isEqualTo(1);

        rules.applyAction(state, 1, camelBid(Map.of("WOOL", 1)));
        rules.applyAction(state, 2, camelBid(Map.of("GRAIN", 1)));
        rules.applyAction(state, 3, camelBid(Map.of()));

        assertThat(state.phase).isEqualTo("PLACE_CAMEL");
        assertThat(state.activeSeatNo).isEqualTo(1);
        assertThat(player(state, 1).resources.get("WOOL")).isEqualTo(1);
        assertThat(player(state, 2).resources.get("GRAIN")).isZero();

        rules.applyAction(state, 1, action("PLACE_CAMEL", null, road.id, null, null, null));

        assertThat(road.camel).isTrue();
        assertThat(road.camelOrder).isEqualTo(1);
        assertThat(state.camelSupply).isEqualTo(21);
        assertThat(player(state, 1).longestRoadLength).isEqualTo(2);
        assertThat(state.phase).isEqualTo("ROLL");
        assertThat(state.activeSeatNo).isEqualTo(2);
    }

    @Test
    void tradersBarbariansCaravansBotsBidAndPlaceCamelAfterHumanPasses() {
        CatanRules rules = fixedDiceRules(3, 4);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_TRADERS_BARBARIANS_CARAVANS, 3);
        state.botSeatNos = new ArrayList<>(List.of(2, 3));
        state.hexes.stream()
                .filter(hex -> hex.numberToken != null)
                .forEach(hex -> hex.numberToken = 11);
        CatanRules.Edge road = edge(state, state.camelStartEdgeIds.get(0));
        CatanRules.Vertex settlementSite = vertex(state, road.vertexAId);
        road.ownerSeatNo = 1;
        road.routeType = "ROAD";
        state.phase = "ACTION";
        state.activeSeatNo = 1;
        player(state, 1).resources.put("BRICK", 1);
        player(state, 1).resources.put("LUMBER", 1);
        player(state, 1).resources.put("WOOL", 1);
        player(state, 1).resources.put("GRAIN", 1);
        player(state, 2).resources.put("WOOL", 1);

        rules.applyAction(state, 1, action("BUILD_SETTLEMENT", settlementSite.id, null, null, null, null));
        rules.applyAction(state, 1, action("END_TURN", null, null, null, null, null));

        assertThat(state.phase).isEqualTo("CAMEL_BID");
        assertThat(state.activeSeatNo).isEqualTo(1);

        rules.applyAction(state, 1, camelBid(Map.of()));

        assertThat(state.phase).isEqualTo("ROLL");
        assertThat(state.activeSeatNo).isEqualTo(1);
        assertThat(state.camelSupply).isEqualTo(21);
        assertThat(state.edges).filteredOn(edge -> edge.camel).hasSize(1);
        assertThat(player(state, 2).resources.get("WOOL")).isZero();
        assertThat(state.events).extracting(event -> event.eventType)
                .contains("BID_CAMEL", "CAMEL_PLACER", "PLACE_CAMEL");
        assertThat(state.events).anySatisfy(event -> {
            assertThat(event.eventType).isEqualTo("BID_CAMEL");
            assertThat(event.seatNo).isEqualTo(2);
            assertThat(event.value).isEqualTo(1);
        });
    }

    @Test
    void tradersBarbariansCaravanBetweenTwoCamelsAddsBuildingVictoryPoint() {
        CatanRules rules = fixedDiceRules(3, 4);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_TRADERS_BARBARIANS_CARAVANS, 3);
        CatanRules.Edge firstCamel = edge(state, state.camelStartEdgeIds.get(0));
        firstCamel.camel = true;
        firstCamel.camelOrder = 1;
        state.camelSupply = 21;
        CatanRules.Edge nextCamel = state.edges.stream()
                .filter(edge -> edge.id != firstCamel.id)
                .filter(edge -> sharesVertex(edge, firstCamel))
                .findFirst()
                .orElseThrow();
        int sharedVertexId = firstCamel.vertexAId == nextCamel.vertexAId || firstCamel.vertexAId == nextCamel.vertexBId
                ? firstCamel.vertexAId
                : firstCamel.vertexBId;
        CatanRules.Vertex settlement = vertex(state, sharedVertexId);
        settlement.ownerSeatNo = 1;
        settlement.buildingType = "SETTLEMENT";
        nextCamel.ownerSeatNo = 1;
        nextCamel.routeType = "ROAD";
        state.phase = "PLACE_CAMEL";
        state.activeSeatNo = 1;
        state.camelPlacerSeatNo = 1;
        state.camelPlacementTurnSeatNo = 1;
        state.pendingCamelPlacements = 1;

        rules.applyAction(state, 1, action("PLACE_CAMEL", null, nextCamel.id, null, null, null));

        assertThat(nextCamel.camel).isTrue();
        assertThat(player(state, 1).caravanVictoryPoints).isEqualTo(1);
        assertThat(player(state, 1).publicVictoryPoints).isEqualTo(2);
        assertThat(player(state, 1).longestRoadLength).isEqualTo(2);
    }

    @Test
    void tradersBarbariansBarbarianAttackPlacesCoastalBarbariansAfterBuilds() {
        CatanRules rules = fixedDiceRules(3, 4);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_TRADERS_BARBARIANS_BARBARIAN_ATTACK, 3);
        CatanRules.Hex coastal = state.hexes.stream()
                .filter(hex -> hex.barbarianCoastal)
                .findFirst()
                .orElseThrow();
        CatanRules.Vertex site = state.vertices.stream()
                .filter(vertex -> vertex.hexIds.contains(coastal.id))
                .findFirst()
                .orElseThrow();
        CatanRules.Edge road = site.edgeIds.stream().map(edgeId -> edge(state, edgeId)).findFirst().orElseThrow();
        road.ownerSeatNo = 1;
        road.routeType = "ROAD";
        state.phase = "ACTION";
        state.activeSeatNo = 1;
        player(state, 1).resources.put("BRICK", 1);
        player(state, 1).resources.put("LUMBER", 1);
        player(state, 1).resources.put("WOOL", 1);
        player(state, 1).resources.put("GRAIN", 1);

        rules.applyAction(state, 1, action("BUILD_SETTLEMENT", site.id, null, null, null, null));

        assertThat(state.barbarianAttackRule).isTrue();
        assertThat(state.winningPoints).isEqualTo(12);
        assertThat(state.barbarianAttackSupply).isEqualTo(33);
        assertThat(state.hexes.stream().mapToInt(hex -> hex.barbarianCount).sum()).isEqualTo(3);
    }

    @Test
    void tradersBarbariansBarbarianAttackRecruitsKnightAndExpelsBarbariansForHalfPointPairs() {
        CatanRules rules = fixedDiceRules(3, 4);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_TRADERS_BARBARIANS_BARBARIAN_ATTACK, 3);
        CatanRules.Hex target = state.hexes.stream()
                .filter(hex -> hex.barbarianCoastal)
                .findFirst()
                .orElseThrow();
        target.barbarianCount = 2;
        target.barbarianConquered = false;
        CatanRules.Edge first = target.edgeIds.stream().map(edgeId -> edge(state, edgeId)).findFirst().orElseThrow();
        CatanRules.Edge second = target.edgeIds.stream()
                .map(edgeId -> edge(state, edgeId))
                .filter(edge -> edge.id != first.id)
                .findFirst()
                .orElseThrow();
        CatanRules.Edge third = target.edgeIds.stream()
                .map(edgeId -> edge(state, edgeId))
                .filter(edge -> edge.id != first.id && edge.id != second.id)
                .findFirst()
                .orElseThrow();
        state.phase = "ACTION";
        state.activeSeatNo = 1;
        state.turnNo = 2;
        player(state, 1).developmentCards.add(dev("k-old", "KNIGHT", 1));

        rules.applyAction(state, 1, actionWithCardAndEdge("RECRUIT_BARBARIAN_KNIGHT", "k-old", first.id));

        assertThat(first.barbarianKnightOwnerSeatNo).isEqualTo(1);
        assertThat(player(state, 1).remainingBarbarianKnights).isEqualTo(5);
        assertThat(player(state, 1).developmentCards).isEmpty();

        second.barbarianKnightOwnerSeatNo = 1;
        third.barbarianKnightOwnerSeatNo = 1;

        rules.applyAction(state, 1, action("EXPEL_BARBARIANS", null, null, target.id, null, null));

        assertThat(target.barbarianCount).isZero();
        assertThat(player(state, 1).capturedBarbarians).isEqualTo(2);
        assertThat(player(state, 1).barbarianAttackVictoryPoints).isEqualTo(1);
        assertThat(player(state, 1).publicVictoryPoints).isEqualTo(1);
    }

    @Test
    void tradersBarbariansBarbarianAttackConqueredHexStopsProductionAndBuildingPoint() {
        CatanRules rules = fixedDiceRules(3, 4);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_TRADERS_BARBARIANS_BARBARIAN_ATTACK, 3);
        CatanRules.Hex target = state.hexes.stream()
                .filter(hex -> hex.numberToken != null && hex.barbarianCoastal)
                .findFirst()
                .orElseThrow();
        state.hexes.stream()
                .filter(hex -> hex.numberToken != null)
                .forEach(hex -> hex.numberToken = 11);
        target.numberToken = 5;
        target.barbarianCount = 3;
        target.barbarianConquered = true;
        CatanRules.Vertex vertex = state.vertices.stream()
                .filter(item -> item.hexIds.size() == 1)
                .filter(item -> item.hexIds.contains(target.id))
                .findFirst()
                .orElseGet(() -> state.vertices.stream().filter(item -> item.hexIds.contains(target.id)).findFirst().orElseThrow());
        vertex.ownerSeatNo = 1;
        vertex.buildingType = "SETTLEMENT";
        vertex.hexIds.stream().map(hexId -> hex(state, hexId)).forEach(hex -> {
            hex.barbarianCount = 3;
            hex.barbarianConquered = true;
        });
        state.phase = "ROLL";
        state.activeSeatNo = 1;
        player(state, 1).resources.replaceAll((key, value) -> 0);
        CatanRules rollRules = fixedDiceRules(2, 3);

        rollRules.applyAction(state, 1, action("ROLL_DICE", null, null, null, null, null));

        assertThat(player(state, 1).resources.values().stream().mapToInt(Integer::intValue).sum()).isZero();
        assertThat(player(state, 1).publicVictoryPoints).isZero();
    }

    @Test
    void seafarersBoardHasSeaHexesAndBuildsShipsOnWaterEdges() {
        CatanRules rules = fixedDiceRules(3, 4);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_SEAFARERS, 3);
        CatanRules.Edge waterEdge = waterEdge(state);
        state.phase = "ACTION";
        state.activeSeatNo = 1;
        state.turnNo = 2;
        CatanRules.Vertex harbor = vertex(state, waterEdge.vertexAId);
        harbor.ownerSeatNo = 1;
        harbor.buildingType = "SETTLEMENT";
        CatanRules.PlayerState player = player(state, 1);
        player.resources.put("LUMBER", 1);
        player.resources.put("WOOL", 1);

        rules.applyAction(state, 1, action("BUILD_SHIP", null, waterEdge.id, null, null, null));

        assertThat(state.hexes).anyMatch(hex -> "SEA".equals(hex.terrain));
        assertThat(waterEdge.ownerSeatNo).isEqualTo(1);
        assertThat(waterEdge.routeType).isEqualTo("SHIP");
        assertThat(player.remainingShips).isEqualTo(14);
    }

    @Test
    void seafarersNewShoresHasForeignIslandsAndFourteenPointTarget() {
        CatanRules rules = fixedDiceRules(3, 4);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_SEAFARERS, 3);

        assertThat(state.winningPoints).isEqualTo(14);
        assertThat(state.foreignIslandCount).isGreaterThan(0);
        assertThat(state.hexes).anyMatch(hex -> hex.foreignIsland && hex.islandId != state.mainIslandId);
        assertThat(state.hexes).anyMatch(hex -> "SEA".equals(hex.terrain));
    }

    @Test
    void seafarersInitialSetupMustStayOnMainIsland() {
        CatanRules rules = fixedDiceRules(3, 4);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_SEAFARERS, 3);
        CatanRules.Vertex foreignVertex = foreignIslandVertex(state);
        CatanRules.Edge edge = foreignVertex.edgeIds.stream()
                .map(edgeId -> edge(state, edgeId))
                .filter(item -> item.ownerSeatNo == null)
                .findFirst()
                .orElseThrow();

        assertThrows(BusinessLogicException.class,
                () -> rules.applyAction(state, state.activeSeatNo, action("SETUP_BUILD", foreignVertex.id, edge.id, null, null, null)));
    }

    @Test
    void seafarersForeignIslandSettlementGrantsSpecialVictoryPointsOncePerIsland() {
        CatanRules rules = fixedDiceRules(3, 4);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_SEAFARERS, 3);
        CatanRules.Vertex foreignVertex = foreignIslandVertex(state);
        CatanRules.Edge approach = foreignVertex.edgeIds.stream()
                .map(edgeId -> edge(state, edgeId))
                .filter(edge -> edge.ownerSeatNo == null)
                .findFirst()
                .orElseThrow();
        approach.ownerSeatNo = 1;
        approach.routeType = "SHIP";
        CatanRules.PlayerState player = player(state, 1);
        player.resources.put("BRICK", 1);
        player.resources.put("LUMBER", 1);
        player.resources.put("WOOL", 1);
        player.resources.put("GRAIN", 1);
        state.phase = "ACTION";
        state.activeSeatNo = 1;
        state.turnNo = 2;

        rules.applyAction(state, 1, action("BUILD_SETTLEMENT", foreignVertex.id, null, null, null, null));

        assertThat(player.specialVictoryPoints).isEqualTo(2);
        assertThat(player.settledForeignIslandIds).containsExactly(foreignIslandId(state, foreignVertex));
        assertThat(player.publicVictoryPoints).isEqualTo(3);
        assertThat(state.events).anyMatch(event -> "FOREIGN_ISLAND_BONUS".equals(event.eventType) && event.value == 2);

        player.resources.put("GRAIN", 2);
        player.resources.put("ORE", 3);
        rules.applyAction(state, 1, action("BUILD_CITY", foreignVertex.id, null, null, null, null));

        assertThat(player.specialVictoryPoints).isEqualTo(2);
        assertThat(player.publicVictoryPoints).isEqualTo(4);
    }

    @Test
    void seafarersFourIslandsIsSelectableWithHomeIslandScoring() {
        CatanRules rules = fixedDiceRules(3, 4);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_SEAFARERS_FOUR_ISLANDS, 3);

        assertThat(state.seafarersScenarioCode).isEqualTo("FOUR_ISLANDS");
        assertThat(state.winningPoints).isEqualTo(13);
        assertThat(state.hexes.stream()
                .filter(hex -> !"SEA".equals(hex.terrain))
                .map(hex -> hex.islandId)
                .distinct()
                .count()).isEqualTo(4);
    }

    @Test
    void seafarersFourIslandsSetupRecordsHomeIslandAndForeignIslandBonusUsesPlayerHome() {
        CatanRules rules = fixedDiceRules(3, 4);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_SEAFARERS_FOUR_ISLANDS, 3);
        CatanRules.Vertex home = islandVertex(state, 1);
        CatanRules.Edge homeEdge = home.edgeIds.stream()
                .map(edgeId -> edge(state, edgeId))
                .filter(edge -> !edge.hexIds.contains(state.pirateHexId))
                .findFirst()
                .orElseThrow();

        rules.applyAction(state, 1, action("SETUP_BUILD", home.id, homeEdge.id, null, null, null));

        CatanRules.PlayerState player = player(state, 1);
        assertThat(player.homeIslandIds).contains(foreignIslandId(state, home));

        CatanRules.Vertex foreign = islandVertex(state, 2);
        CatanRules.Edge approach = edge(state, foreign.edgeIds.get(0));
        approach.ownerSeatNo = 1;
        approach.routeType = "SHIP";
        player.resources.put("BRICK", 1);
        player.resources.put("LUMBER", 1);
        player.resources.put("WOOL", 1);
        player.resources.put("GRAIN", 1);
        state.phase = "ACTION";
        state.activeSeatNo = 1;
        state.turnNo = 2;

        rules.applyAction(state, 1, action("BUILD_SETTLEMENT", foreign.id, null, null, null, null));

        assertThat(player.specialVictoryPoints).isEqualTo(2);
        assertThat(player.settledForeignIslandIds).containsExactly(2);
        assertThat(player.publicVictoryPoints).isEqualTo(4);
    }

    @Test
    void seafarersFogIslandsStartsWithHiddenFogAndTwelvePointTarget() {
        CatanRules rules = fixedDiceRules(3, 4);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_SEAFARERS_FOG_ISLANDS, 3);

        assertThat(state.seafarersScenarioCode).isEqualTo("FOG_ISLANDS");
        assertThat(state.winningPoints).isEqualTo(12);
        assertThat(state.hexes.stream().filter(hex -> !hex.discovered).count()).isEqualTo(12);
        assertThat(state.foreignIslandCount).isZero();
    }

    @Test
    void seafarersFogIslandsShipDiscoversFogHexAndAwardsTerrainResource() {
        CatanRules rules = fixedDiceRules(3, 4);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_SEAFARERS_FOG_ISLANDS, 3);
        CatanRules.Hex hidden = state.hexes.stream()
                .filter(hex -> !hex.discovered)
                .filter(hex -> !"SEA".equals(hex.terrain))
                .filter(hex -> hex.edgeIds.stream()
                        .map(edgeId -> edge(state, edgeId))
                        .anyMatch(edge -> edge.hexIds.stream().map(hexId -> hex(state, hexId)).anyMatch(adjacent -> "SEA".equals(adjacent.terrain))))
                .findFirst()
                .orElseThrow();
        hidden.terrain = "FOREST";
        hidden.numberToken = 5;
        CatanRules.Edge approach = hidden.edgeIds.stream()
                .map(edgeId -> edge(state, edgeId))
                .filter(edge -> edge.ownerSeatNo == null)
                .filter(edge -> !edge.hexIds.contains(state.pirateHexId))
                .filter(edge -> edge.hexIds.stream().map(hexId -> hex(state, hexId)).anyMatch(adjacent -> "SEA".equals(adjacent.terrain)))
                .findFirst()
                .orElseThrow();
        state.hexes.stream()
                .filter(hex -> hex.id != hidden.id)
                .filter(hex -> !hex.discovered)
                .filter(hex -> edgeFacesHex(state, approach, hex.id))
                .forEach(hex -> {
                    hex.terrain = "SEA";
                    hex.numberToken = null;
                });
        CatanRules.Vertex harbor = vertex(state, approach.vertexAId);
        harbor.ownerSeatNo = 1;
        harbor.buildingType = "SETTLEMENT";
        state.phase = "ACTION";
        state.activeSeatNo = 1;
        state.turnNo = 2;
        CatanRules.PlayerState player = player(state, 1);
        player.resources.put("LUMBER", 1);
        player.resources.put("WOOL", 1);

        rules.applyAction(state, 1, action("BUILD_SHIP", null, approach.id, null, null, null));

        assertThat(hidden.discovered).isTrue();
        assertThat(approach.ownerSeatNo).isEqualTo(1);
        assertThat(player.resources.get("LUMBER")).isEqualTo(1);
        assertThat(player.resources.get("WOOL")).isZero();
        assertThat(state.events).anyMatch(event -> "DISCOVER_HEX".equals(event.eventType)
                && Objects.equals(event.hexId, hidden.id)
                && event.value == 1
                && "FOREST".equals(event.resourceType));
    }

    @Test
    void seafarersThroughDesertHasForeignAreasAndFourteenPointTarget() {
        CatanRules rules = fixedDiceRules(3, 4);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_SEAFARERS_THROUGH_DESERT, 3);

        assertThat(state.seafarersScenarioCode).isEqualTo("THROUGH_DESERT");
        assertThat(state.winningPoints).isEqualTo(14);
        assertThat(state.hexes.stream().filter(hex -> "DESERT".equals(hex.terrain)).count()).isEqualTo(3);
        assertThat(state.foreignIslandCount).isEqualTo(4);
        assertThat(state.hexes.stream()
                .filter(hex -> hex.foreignIsland)
                .map(hex -> hex.islandId)
                .distinct()
                .count()).isEqualTo(4);
        assertThat(state.hexes).anyMatch(hex -> hex.foreignIsland && "GOLD".equals(hex.terrain));
    }

    @Test
    void seafarersThroughDesertSetupRejectsForeignAreaAndAwardsForeignAreaBonus() {
        CatanRules rules = fixedDiceRules(3, 4);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_SEAFARERS_THROUGH_DESERT, 3);
        CatanRules.Vertex foreign = foreignIslandVertex(state);
        CatanRules.Edge setupEdge = foreign.edgeIds.stream()
                .map(edgeId -> edge(state, edgeId))
                .filter(edge -> edge.ownerSeatNo == null)
                .findFirst()
                .orElseThrow();

        assertThrows(BusinessLogicException.class,
                () -> rules.applyAction(state, state.activeSeatNo, action("SETUP_BUILD", foreign.id, setupEdge.id, null, null, null)));

        int foreignAreaId = foreign.hexIds.stream()
                .map(hexId -> hex(state, hexId))
                .filter(hex -> hex.foreignIsland)
                .map(hex -> hex.islandId)
                .findFirst()
                .orElseThrow();
        setupEdge.ownerSeatNo = 1;
        setupEdge.routeType = "SHIP";
        CatanRules.PlayerState player = player(state, 1);
        player.resources.put("BRICK", 1);
        player.resources.put("LUMBER", 1);
        player.resources.put("WOOL", 1);
        player.resources.put("GRAIN", 1);
        state.phase = "ACTION";
        state.activeSeatNo = 1;
        state.turnNo = 2;

        rules.applyAction(state, 1, action("BUILD_SETTLEMENT", foreign.id, null, null, null, null));

        assertThat(player.specialVictoryPoints).isEqualTo(2);
        assertThat(player.settledForeignIslandIds).containsExactly(foreignAreaId);
        assertThat(player.publicVictoryPoints).isEqualTo(3);
        assertThat(state.events).anyMatch(event -> "FOREIGN_ISLAND_BONUS".equals(event.eventType)
                && Objects.equals(event.vertexId, foreign.id)
                && event.value == 2);
    }

    @Test
    void seafarersForgottenTribeHasGiftIslandsAndThirteenPointTarget() {
        CatanRules rules = fixedDiceRules(3, 4);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_SEAFARERS_FORGOTTEN_TRIBE, 3);

        assertThat(state.seafarersScenarioCode).isEqualTo("FORGOTTEN_TRIBE");
        assertThat(state.winningPoints).isEqualTo(13);
        assertThat(state.foreignIslandCount).isZero();
        assertThat(state.hexes)
                .anyMatch(hex -> hex.forgottenTribeIsland && hex.numberToken == null && !hex.foreignIsland);
        assertThat(state.edges)
                .anyMatch(edge -> edge.forgottenTribeGiftType != null && edge.forgottenTribeGiftClaimedSeatNo == null);
    }

    @Test
    void seafarersForgottenTribeRejectsSettlementsOnGiftIslandsAndClaimsVictoryGift() {
        CatanRules rules = fixedDiceRules(3, 4);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_SEAFARERS_FORGOTTEN_TRIBE, 3);
        CatanRules.Vertex tribeVertex = forgottenTribeVertex(state);
        CatanRules.Edge setupEdge = tribeVertex.edgeIds.stream()
                .map(edgeId -> edge(state, edgeId))
                .filter(edge -> edge.ownerSeatNo == null)
                .findFirst()
                .orElseThrow();

        assertThrows(BusinessLogicException.class,
                () -> rules.applyAction(state, state.activeSeatNo, action("SETUP_BUILD", tribeVertex.id, setupEdge.id, null, null, null)));

        CatanRules.Edge giftEdge = forgottenTribeGiftEdge(state, "VICTORY_POINT");
        CatanRules.Edge source = adjacentWaterEdge(state, giftEdge);
        source.ownerSeatNo = 1;
        source.routeType = "SHIP";
        source.builtTurnNo = 1;
        CatanRules.PlayerState player = player(state, 1);
        player.resources.put("LUMBER", 1);
        player.resources.put("WOOL", 1);
        state.phase = "ACTION";
        state.activeSeatNo = 1;
        state.turnNo = 2;

        rules.applyAction(state, 1, action("BUILD_SHIP", null, giftEdge.id, null, null, null));

        assertThat(giftEdge.ownerSeatNo).isEqualTo(1);
        assertThat(giftEdge.forgottenTribeGiftClaimedSeatNo).isEqualTo(1);
        assertThat(player.forgottenTribeGiftsClaimed).isEqualTo(1);
        assertThat(player.forgottenTribeVictoryPoints).isEqualTo(1);
        assertThat(player.publicVictoryPoints).isEqualTo(1);
        assertThat(state.events).anyMatch(event -> "FORGOTTEN_TRIBE_GIFT".equals(event.eventType)
                && Objects.equals(event.edgeId, giftEdge.id)
                && "VICTORY_POINT".equals(event.resourceType));
    }

    @Test
    void seafarersForgottenTribeDevelopmentAndHarborGiftsAreApplied() {
        CatanRules rules = fixedDiceRules(3, 4);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_SEAFARERS_FORGOTTEN_TRIBE, 3);
        CatanRules.Edge developmentGift = forgottenTribeGiftEdge(state, "DEVELOPMENT_CARD");
        CatanRules.Edge developmentSource = adjacentWaterEdge(state, developmentGift);
        developmentSource.ownerSeatNo = 1;
        developmentSource.routeType = "SHIP";
        developmentSource.builtTurnNo = 1;
        CatanRules.PlayerState player = player(state, 1);
        int deckSize = state.developmentDeck.size();
        player.resources.put("LUMBER", 2);
        player.resources.put("WOOL", 2);
        state.phase = "ACTION";
        state.activeSeatNo = 1;
        state.turnNo = 2;

        rules.applyAction(state, 1, action("BUILD_SHIP", null, developmentGift.id, null, null, null));

        assertThat(player.developmentCards).hasSize(1);
        assertThat(state.developmentDeck).hasSize(deckSize - 1);
        assertThat(developmentGift.forgottenTribeGiftClaimedSeatNo).isEqualTo(1);

        CatanRules.Edge harborGift = forgottenTribeGiftEdge(state, "HARBOR");
        harborGift.forgottenTribeGiftPortType = "ANY";
        CatanRules.Edge harborSource = adjacentWaterEdge(state, harborGift);
        harborSource.ownerSeatNo = 1;
        harborSource.routeType = "SHIP";
        harborSource.builtTurnNo = 1;
        CatanRules.Vertex harborSettlement = mainCoastalVertexWithoutPort(state);
        harborSettlement.ownerSeatNo = 1;
        harborSettlement.buildingType = "SETTLEMENT";
        player.resources.put("LUMBER", player.resources.get("LUMBER") + 1);
        player.resources.put("WOOL", player.resources.get("WOOL") + 1);

        rules.applyAction(state, 1, action("BUILD_SHIP", null, harborGift.id, null, null, null));

        assertThat(harborGift.forgottenTribeGiftClaimedSeatNo).isEqualTo(1);
        assertThat(harborSettlement.portType).isEqualTo("ANY");
        assertThat(player.pendingForgottenTribePortTypes).isEmpty();
        assertThat(state.events).anyMatch(event -> "FORGOTTEN_TRIBE_HARBOR".equals(event.eventType)
                && Objects.equals(event.vertexId, harborSettlement.id)
                && "ANY".equals(event.resourceType));
    }

    @Test
    void seafarersClothScenarioCreatesVillagesAndFourteenPointTarget() {
        CatanRules rules = fixedDiceRules(3, 4);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_SEAFARERS_CLOTH, 3);

        assertThat(state.seafarersScenarioCode).isEqualTo("CLOTH");
        assertThat(state.winningPoints).isEqualTo(14);
        assertThat(state.clothVillageGeneralSupply).isEqualTo(10);
        assertThat(state.clothVillages)
                .isNotEmpty()
                .allSatisfy(village -> {
                    assertThat(village.vertexId).isPositive();
                    assertThat(village.numberToken).isGreaterThan(0);
                    assertThat(village.supply).isEqualTo(5);
                    assertThat(village.connectedSeatNos).isEmpty();
                });
    }

    @Test
    void seafarersClothProductionAddsBoltsAndVictoryPoints() {
        CatanRules setupRules = fixedDiceRules(3, 4);
        CatanRules.State state = setupRules.newGame(TabletopGameVariant.CATAN_SEAFARERS_CLOTH, 3);
        CatanRules.ClothVillage village = state.clothVillages.get(0);
        village.numberToken = 5;
        village.supply = 2;
        village.connectedSeatNos.add(1);
        state.phase = "ROLL";
        state.activeSeatNo = 1;
        state.turnNo = 2;
        CatanRules rules = fixedDiceRules(2, 3, 2, 3);

        rules.applyAction(state, 1, action("ROLL_DICE", null, null, null, null, null));
        state.phase = "ROLL";
        state.activeSeatNo = 1;
        state.turnNo++;
        rules.applyAction(state, 1, action("ROLL_DICE", null, null, null, null, null));

        assertThat(village.supply).isZero();
        assertThat(player(state, 1).clothBolts).isEqualTo(2);
        assertThat(player(state, 1).clothVictoryPoints).isEqualTo(1);
        assertThat(player(state, 1).publicVictoryPoints).isEqualTo(1);
        assertThat(state.events).extracting(event -> event.eventType).contains("CLOTH_PRODUCTION");
    }

    @Test
    void seafarersClothShipConnectionAwardsFirstTradeClothAndClosesRoute() {
        CatanRules rules = fixedDiceRules(3, 4);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_SEAFARERS_CLOTH, 3);
        CatanRules.ClothVillage village = state.clothVillages.get(0);
        CatanRules.Edge approach = state.edges.stream()
                .filter(edge -> edge.ownerSeatNo == null)
                .filter(edge -> edge.vertexAId == village.vertexId || edge.vertexBId == village.vertexId)
                .filter(edge -> !edge.hexIds.contains(state.pirateHexId))
                .filter(edge -> edge.hexIds.stream().map(hexId -> hex(state, hexId)).anyMatch(hex -> "SEA".equals(hex.terrain)))
                .findFirst()
                .orElseThrow();
        int anchorVertexId = approach.vertexAId == village.vertexId ? approach.vertexBId : approach.vertexAId;
        CatanRules.Vertex anchor = vertex(state, anchorVertexId);
        anchor.ownerSeatNo = 1;
        anchor.buildingType = "SETTLEMENT";
        CatanRules.PlayerState player = player(state, 1);
        player.resources.put("LUMBER", 1);
        player.resources.put("WOOL", 1);
        state.phase = "ACTION";
        state.activeSeatNo = 1;
        state.turnNo = 2;

        rules.applyAction(state, 1, action("BUILD_SHIP", null, approach.id, null, null, null));

        assertThat(approach.ownerSeatNo).isEqualTo(1);
        assertThat(approach.routeType).isEqualTo("SHIP");
        assertThat(approach.clothRouteClosed).isTrue();
        assertThat(village.connectedSeatNos).containsExactly(1);
        assertThat(village.supply).isEqualTo(4);
        assertThat(player.clothBolts).isEqualTo(1);
        assertThat(player.clothVillagesConnected).isEqualTo(1);
        assertThat(player.connectedClothVillageIds).containsExactly(village.id);
        assertThat(state.events).anyMatch(event -> "CLOTH_TRADE_START".equals(event.eventType)
                && Objects.equals(event.vertexId, village.vertexId)
                && "CLOTH".equals(event.resourceType));
    }

    @Test
    void seafarersClothDepletionEndsWithHighestScoreThenClothTieBreaker() {
        CatanRules setupRules = fixedDiceRules(3, 4);
        CatanRules.State state = setupRules.newGame(TabletopGameVariant.CATAN_SEAFARERS_CLOTH, 3);
        state.clothVillages.forEach(village -> village.supply = 0);
        CatanRules.ClothVillage village = state.clothVillages.get(0);
        village.numberToken = 5;
        village.supply = 1;
        village.connectedSeatNos.add(2);
        state.clothVillageGeneralSupply = 0;
        player(state, 1).clothBolts = 0;
        state.phase = "ROLL";
        state.activeSeatNo = 1;
        state.turnNo = 2;
        CatanRules rules = fixedDiceRules(2, 3);

        rules.applyAction(state, 1, action("ROLL_DICE", null, null, null, null, null));

        assertThat(state.phase).isEqualTo("FINISHED");
        assertThat(state.winnerSeatNo).isEqualTo(2);
        assertThat(player(state, 2).clothBolts).isEqualTo(1);
        assertThat(state.events).extracting(event -> event.eventType).contains("CLOTH_DEPLETION_FINISH");
    }

    @Test
    void seafarersGoldFieldProductionWaitsForResourceChoice() {
        CatanRules rollRules = fixedDiceRules(3, 4);
        CatanRules.State state = rollRules.newGame(TabletopGameVariant.CATAN_SEAFARERS, 3);
        CatanRules.Hex gold = state.hexes.stream()
                .filter(hex -> "GOLD".equals(hex.terrain))
                .filter(hex -> !"PIRATE_LAIR".equals(hex.missionType))
                .findFirst()
                .orElseThrow();
        gold.discovered = true;
        state.hexes.stream()
                .filter(hex -> hex.numberToken != null)
                .forEach(hex -> hex.numberToken = 11);
        gold.numberToken = 8;
        CatanRules.Vertex vertex = vertex(state, gold.vertexIds.get(0));
        vertex.ownerSeatNo = 1;
        vertex.buildingType = "CITY";
        state.phase = "ROLL";
        state.activeSeatNo = 1;
        state.turnNo = 2;
        CatanRules rules = fixedDiceRules(3, 5);

        rules.applyAction(state, 1, action("ROLL_DICE", null, null, null, null, null));

        assertThat(state.phase).isEqualTo("GOLD_CHOICE");
        assertThat(state.pendingGoldChoices).hasSize(1);
        assertThat(state.pendingGoldChoices.get(0).amount).isEqualTo(2);

        rules.applyAction(state, 1, goldChoice(Map.of("ORE", 1, "WOOL", 1)));

        assertThat(state.phase).isEqualTo("ACTION");
        assertThat(player(state, 1).resources.get("ORE")).isEqualTo(1);
        assertThat(player(state, 1).resources.get("WOOL")).isEqualTo(1);
    }

    @Test
    void goldFieldChoiceRejectsWhenBankCannotSupplyRequestedResources() {
        CatanRules rollRules = fixedDiceRules(3, 4);
        CatanRules.State state = rollRules.newGame(TabletopGameVariant.CATAN_SEAFARERS, 3);
        CatanRules.Hex gold = state.hexes.stream()
                .filter(hex -> "GOLD".equals(hex.terrain))
                .filter(hex -> !"PIRATE_LAIR".equals(hex.missionType))
                .findFirst()
                .orElseThrow();
        gold.discovered = true;
        state.hexes.stream()
                .filter(hex -> hex.numberToken != null)
                .forEach(hex -> hex.numberToken = 11);
        gold.numberToken = 8;
        CatanRules.Vertex vertex = vertex(state, gold.vertexIds.get(0));
        vertex.ownerSeatNo = 1;
        vertex.buildingType = "CITY";
        state.phase = "ROLL";
        state.activeSeatNo = 1;
        state.turnNo = 2;
        CatanRules rules = fixedDiceRules(3, 5);

        rules.applyAction(state, 1, action("ROLL_DICE", null, null, null, null, null));
        player(state, 2).resources.put("ORE", 19);

        assertThrows(BusinessLogicException.class,
                () -> rules.applyAction(state, 1, goldChoice(Map.of("ORE", 2))));

        assertThat(state.phase).isEqualTo("GOLD_CHOICE");
        assertThat(state.pendingGoldChoices).hasSize(1);
        assertThat(player(state, 1).resources.get("ORE")).isZero();
        assertThat(player(state, 2).resources.get("ORE")).isEqualTo(19);
    }

    @Test
    void explorersPiratesUsesHarborSettlementsGoldAndNoDevelopmentDeck() {
        CatanRules rules = fixedDiceRules(3, 4);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_EXPLORERS_PIRATES, 3);
        CatanRules.Edge waterEdge = waterEdge(state);
        CatanRules.Vertex coast = vertex(state, waterEdge.vertexAId);
        CatanRules.PlayerState player = player(state, 1);
        coast.ownerSeatNo = 1;
        coast.buildingType = "SETTLEMENT";
        state.phase = "ACTION";
        state.activeSeatNo = 1;
        player.resources.put("GRAIN", 2);
        player.resources.put("ORE", 2);

        rules.applyAction(state, 1, action("BUILD_HARBOR_SETTLEMENT", coast.id, null, null, null, null));

        assertThat(state.explorersPiratesRule).isTrue();
        assertThat(state.winningPoints).isEqualTo(17);
        assertThat(state.developmentDeck).isEmpty();
        assertThat(player.gold).isEqualTo(2);
        assertThat(player.remainingShips).isEqualTo(3);
        assertThat(player.remainingHarborSettlements).isEqualTo(3);
        assertThat(coast.buildingType).isEqualTo("HARBOR_SETTLEMENT");
        assertThat(player.publicVictoryPoints).isEqualTo(2);
        assertThrows(BusinessLogicException.class, () -> rules.applyAction(state, 1, action("BUY_DEVELOPMENT_CARD", null, null, null, null, null)));
        assertThrows(BusinessLogicException.class, () -> rules.applyAction(state, 1, action("BUILD_CITY", coast.id, null, null, null, null)));
    }

    @Test
    void explorersPiratesSetupUsesHarborThenLandRoadSettlement() {
        CatanRules rules = fixedDiceRules(3, 4);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_EXPLORERS_PIRATES, 3);
        CatanRules.Edge waterEdge = waterEdge(state);
        CatanRules.Vertex coast = vertex(state, waterEdge.vertexAId);

        rules.applyAction(state, state.activeSeatNo, action("SETUP_BUILD", coast.id, waterEdge.id, null, null, null));

        assertThat(coast.buildingType).isEqualTo("HARBOR_SETTLEMENT");
        assertThat(waterEdge.routeType).isEqualTo("SHIP");
        state.setupStepIndex = state.playerCount;
        state.activeSeatNo = 1;
        assertThrows(BusinessLogicException.class, () -> rules.applyAction(state, 1, action("SETUP_BUILD", coast.adjacentVertexIds.get(0), waterEdge.id, null, null, null)));
    }

    @Test
    void explorersPiratesGoldFieldsAndNoResourceRollGrantGoldCoins() {
        CatanRules setupRules = fixedDiceRules(3, 4);
        CatanRules.State state = setupRules.newGame(TabletopGameVariant.CATAN_EXPLORERS_PIRATES, 3);
        CatanRules.Hex gold = state.hexes.stream()
                .filter(hex -> "GOLD".equals(hex.terrain))
                .filter(hex -> !"PIRATE_LAIR".equals(hex.missionType))
                .findFirst()
                .orElseThrow();
        state.hexes.stream()
                .filter(hex -> hex.numberToken != null)
                .forEach(hex -> hex.numberToken = 11);
        gold.numberToken = 8;
        CatanRules.Vertex harbor = vertex(state, gold.vertexIds.get(0));
        harbor.ownerSeatNo = 1;
        harbor.buildingType = "HARBOR_SETTLEMENT";
        state.phase = "ROLL";
        state.activeSeatNo = 1;
        state.turnNo = 2;
        CatanRules rules = fixedDiceRules(3, 5);

        rules.applyAction(state, 1, action("ROLL_DICE", null, null, null, null, null));

        assertThat(state.phase).isEqualTo("ACTION");
        assertThat(state.pendingGoldChoices).isEmpty();
        assertThat(player(state, 1).gold).isEqualTo(4);
        assertThat(player(state, 2).gold).isEqualTo(3);
        assertThat(player(state, 3).gold).isEqualTo(3);
    }

    @Test
    void explorersPiratesShipMovesAsPathAndPaysPirateTribute() {
        CatanRules rules = fixedDiceRules(3, 4);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_EXPLORERS_PIRATES, 3);
        CatanRules.Edge from = waterEdge(state);
        CatanRules.Edge to = adjacentWaterEdge(state, from);
        state.hexes.forEach(hex -> hex.discovered = true);
        from.ownerSeatNo = 1;
        from.routeType = "SHIP";
        from.builtTurnNo = 1;
        state.phase = "ACTION";
        state.activeSeatNo = 1;
        state.turnNo = 2;
        Integer pirateHexId = to.hexIds.stream()
                .filter(hexId -> "SEA".equals(hex(state, hexId).terrain))
                .findFirst()
                .orElseThrow();
        state.pirateHexId = pirateHexId;
        state.pirateOwnerSeatNo = 2;

        rules.applyAction(state, 1, shipMove(from.id, to.id));

        assertThat(player(state, 1).gold).isEqualTo(1);
        assertThat(from.ownerSeatNo).isNull();
        assertThat(to.ownerSeatNo).isEqualTo(1);
        assertThat(to.routeType).isEqualTo("SHIP");
        assertThat(to.builtTurnNo).isEqualTo(1);
        assertThat(to.movedTurnNo).isEqualTo(2);
    }

    @Test
    void explorersPiratesShipCannotCrossOpponentPirateWithoutGold() {
        CatanRules rules = fixedDiceRules(3, 4);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_EXPLORERS_PIRATES, 3);
        CatanRules.Edge from = waterEdge(state);
        CatanRules.Edge to = adjacentWaterEdge(state, from);
        from.ownerSeatNo = 1;
        from.routeType = "SHIP";
        from.builtTurnNo = 1;
        state.phase = "ACTION";
        state.activeSeatNo = 1;
        state.turnNo = 2;
        player(state, 1).gold = 0;
        state.pirateHexId = to.hexIds.stream()
                .filter(hexId -> "SEA".equals(hex(state, hexId).terrain))
                .findFirst()
                .orElseThrow();
        state.pirateOwnerSeatNo = 2;

        assertThrows(BusinessLogicException.class, () -> rules.applyAction(state, 1, shipMove(from.id, to.id)));
    }

    @Test
    void explorersPiratesForeignHexesStartHiddenAndRevealFromShipMove() {
        CatanRules rules = fixedDiceRules(3, 4);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_EXPLORERS_PIRATES, 3);
        CatanRules.Hex hiddenHex = state.hexes.stream()
                .filter(hex -> !hex.discovered)
                .findFirst()
                .orElseThrow();
        CatanRules.Edge to = state.edges.stream()
                .filter(edge -> edge.ownerSeatNo == null)
                .filter(edge -> isWaterEdge(state, edge))
                .filter(edge -> edgeFacesHex(state, edge, hiddenHex.id))
                .findFirst()
                .orElseThrow();
        CatanRules.Edge from = state.edges.stream()
                .filter(edge -> edge.id != to.id)
                .filter(edge -> edge.ownerSeatNo == null)
                .filter(edge -> isWaterEdge(state, edge))
                .filter(edge -> sharesVertex(edge, to))
                .findFirst()
                .orElseThrow();
        from.ownerSeatNo = 1;
        from.routeType = "SHIP";
        from.builtTurnNo = 1;
        player(state, 1).gold = 0;
        state.phase = "ACTION";
        state.activeSeatNo = 1;
        state.turnNo = 2;

        rules.applyAction(state, 1, shipMove(from.id, to.id));

        assertThat(hiddenHex.discovered).isTrue();
        assertThat(player(state, 1).gold).isGreaterThanOrEqualTo(2);
        assertThat(state.events).anyMatch(event -> "DISCOVER_HEX".equals(event.eventType) && event.hexId == hiddenHex.id);
    }

    @Test
    void explorersPiratesSevenUsesPirateInsteadOfRobber() {
        CatanRules rules = fixedDiceRules(3, 4);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_EXPLORERS_PIRATES, 3);
        CatanRules.Hex land = state.hexes.stream()
                .filter(hex -> !"SEA".equals(hex.terrain))
                .filter(hex -> hex.id != state.robberHexId)
                .findFirst()
                .orElseThrow();
        CatanRules.Hex sea = foreignSeaHex(state);
        sea.discovered = true;
        state.phase = "ROBBER";
        state.activeSeatNo = 1;

        assertThrows(BusinessLogicException.class, () -> rules.applyAction(state, 1, robber(land.id, null)));

        rules.applyAction(state, 1, action("MOVE_PIRATE", null, null, sea.id, null, null));

        assertThat(state.pirateHexId).isEqualTo(sea.id);
        assertThat(state.phase).isEqualTo("ACTION");
    }

    @Test
    void explorersPiratesPirateCannotMoveToStartingIslandSea() {
        CatanRules rules = fixedDiceRules(3, 4);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_EXPLORERS_PIRATES, 3);
        CatanRules.Hex startingSea = state.hexes.stream()
                .filter(hex -> "SEA".equals(hex.terrain))
                .filter(hex -> hex.id != state.pirateHexId)
                .filter(hex -> seaTouchesMainIsland(state, hex))
                .findFirst()
                .orElseThrow();
        state.phase = "ROBBER";
        state.activeSeatNo = 1;

        assertThrows(BusinessLogicException.class,
                () -> rules.applyAction(state, 1, action("MOVE_PIRATE", null, null, startingSea.id, null, null)));
    }

    @Test
    void explorersPiratesBuildsSettlerCargoAndFoundsSettlementFromShip() {
        CatanRules rules = fixedDiceRules(3, 4);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_EXPLORERS_PIRATES, 3);
        CatanRules.Edge ship = coastalWaterEdge(state);
        CatanRules.Vertex destination = landVertexOnEdge(state, ship);
        state.hexes.forEach(hex -> hex.discovered = true);
        ship.ownerSeatNo = 1;
        ship.routeType = "SHIP";
        ship.builtTurnNo = 1;
        state.phase = "ACTION";
        state.activeSeatNo = 1;
        state.turnNo = 2;
        CatanRules.PlayerState player = player(state, 1);
        player.resources.put("BRICK", 1);
        player.resources.put("LUMBER", 1);
        player.resources.put("WOOL", 1);
        player.resources.put("GRAIN", 1);

        rules.applyAction(state, 1, action("BUILD_SETTLER", null, ship.id, null, null, null));

        assertThat(ship.cargoType).isEqualTo("SETTLER");
        assertThat(player.remainingSettlers).isEqualTo(1);

        rules.applyAction(state, 1, action("FOUND_SETTLEMENT_FROM_SHIP", destination.id, ship.id, null, null, null));

        assertThat(ship.cargoType).isNull();
        assertThat(destination.ownerSeatNo).isEqualTo(1);
        assertThat(destination.buildingType).isEqualTo("SETTLEMENT");
        assertThat(player.remainingSettlements).isEqualTo(4);
        assertThat(player.remainingSettlers).isEqualTo(2);
        assertThat(player.publicVictoryPoints).isEqualTo(1);
    }

    @Test
    void explorersPiratesLoadsSettlerFromHarborSettlementToAdjacentShip() {
        CatanRules rules = fixedDiceRules(3, 4);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_EXPLORERS_PIRATES, 3);
        CatanRules.Edge ship = waterEdge(state);
        CatanRules.Vertex harbor = vertex(state, ship.vertexAId);
        harbor.ownerSeatNo = 1;
        harbor.buildingType = "HARBOR_SETTLEMENT";
        harbor.cargoType = "SETTLER";
        ship.ownerSeatNo = 1;
        ship.routeType = "SHIP";
        state.phase = "ACTION";
        state.activeSeatNo = 1;

        rules.applyAction(state, 1, action("LOAD_SETTLER", harbor.id, ship.id, null, null, null));

        assertThat(harbor.cargoType).isNull();
        assertThat(ship.cargoType).isEqualTo("SETTLER");
    }

    @Test
    void explorersPiratesFishHaulCanBeRolledCaughtAndDelivered() {
        CatanRules rules = fixedDiceRules(3);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_EXPLORERS_PIRATES, 3);
        CatanRules.Hex fishHex = state.hexes.stream()
                .filter(hex -> "FISH".equals(hex.missionType))
                .filter(hex -> Objects.equals(hex.numberToken, 3))
                .findFirst()
                .orElseThrow();
        fishHex.discovered = true;
        CatanRules.Edge fishingShip = missionWaterEdge(state, fishHex);
        fishingShip.ownerSeatNo = 1;
        fishingShip.routeType = "SHIP";
        fishingShip.builtTurnNo = 1;
        state.phase = "ACTION";
        state.activeSeatNo = 1;
        state.turnNo = 2;

        rules.applyAction(state, 1, action("ROLL_FISH_HAUL", null, null, null, null, null));
        rules.applyAction(state, 1, action("CATCH_FISH", null, fishingShip.id, fishHex.id, null, null));

        assertThat(fishHex.cargoType).isNull();
        assertThat(fishingShip.cargoType).isEqualTo("FISH");
        assertThat(state.fishHaulsInSupply).isEqualTo(5);

        fishingShip.cargoType = null;
        CatanRules.Edge deliveryShip = councilDockEdge(state);
        deliveryShip.ownerSeatNo = 1;
        deliveryShip.routeType = "SHIP";
        deliveryShip.cargoType = "FISH";

        rules.applyAction(state, 1, action("DELIVER_CARGO", null, deliveryShip.id, null, null, null));

        assertThat(deliveryShip.cargoType).isNull();
        assertThat(player(state, 1).fishDelivered).isEqualTo(1);
        assertThat(player(state, 1).fishMissionVictoryPoints).isEqualTo(1);
        assertThat(player(state, 1).bestFisher).isTrue();
        assertThat(player(state, 1).missionVictoryPoints).isEqualTo(2);
        assertThat(state.fishHaulsInSupply).isEqualTo(6);
    }

    @Test
    void explorersPiratesSpiceCanBeCollectedDeliveredAndScored() {
        CatanRules rules = fixedDiceRules(3, 4);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_EXPLORERS_PIRATES, 3);
        CatanRules.Hex spiceHex = missionHex(state, "SPICE");
        CatanRules.Edge spiceShip = missionWaterEdge(state, spiceHex);
        spiceShip.ownerSeatNo = 1;
        spiceShip.routeType = "SHIP";
        spiceShip.cargoType = "CREW";
        state.phase = "ACTION";
        state.activeSeatNo = 1;
        state.turnNo = 2;

        rules.applyAction(state, 1, action("COLLECT_SPICE", null, spiceShip.id, spiceHex.id, null, null));

        assertThat(spiceHex.cargoType).isNull();
        assertThat(spiceHex.crewSeatNos).containsExactly(1);
        assertThat(spiceShip.cargoType).isEqualTo("SPICE");

        spiceShip.cargoType = null;
        CatanRules.Edge deliveryShip = councilDockEdge(state);
        deliveryShip.ownerSeatNo = 1;
        deliveryShip.routeType = "SHIP";
        deliveryShip.cargoType = "SPICE";

        rules.applyAction(state, 1, action("DELIVER_CARGO", null, deliveryShip.id, null, null, null));

        assertThat(player(state, 1).spiceDelivered).isEqualTo(1);
        assertThat(player(state, 1).spiceMissionVictoryPoints).isEqualTo(1);
        assertThat(player(state, 1).greatestSpiceMerchant).isTrue();
        assertThat(player(state, 1).missionVictoryPoints).isEqualTo(2);
    }

    @Test
    void explorersPiratesSmallCargoCanUseTwoSlotsButLargeCargoCannotShare() {
        CatanRules rules = fixedDiceRules(3, 4);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_EXPLORERS_PIRATES, 3);
        CatanRules.Hex spiceHex = missionHex(state, "SPICE");
        CatanRules.Edge spiceShip = missionWaterEdge(state, spiceHex);
        spiceShip.ownerSeatNo = 1;
        spiceShip.routeType = "SHIP";
        spiceShip.cargoType = "SPICE";
        spiceShip.cargoTypes.addAll(List.of("SPICE", "CREW"));
        state.phase = "ACTION";
        state.activeSeatNo = 1;
        state.turnNo = 2;

        rules.applyAction(state, 1, action("COLLECT_SPICE", null, spiceShip.id, spiceHex.id, null, null));

        assertThat(spiceShip.cargoTypes).containsExactly("SPICE", "SPICE");
        assertThat(spiceShip.cargoType).isEqualTo("SPICE");

        spiceHex.cargoType = "SPICE";
        CatanRules.Edge duplicateCrewShip = missionWaterEdge(state, spiceHex);
        duplicateCrewShip.ownerSeatNo = 1;
        duplicateCrewShip.routeType = "SHIP";
        duplicateCrewShip.cargoTypes.clear();
        duplicateCrewShip.cargoType = "CREW";
        assertThrows(BusinessLogicException.class, () -> rules.applyAction(state, 1, action("COLLECT_SPICE", null, duplicateCrewShip.id, spiceHex.id, null, null)));

        CatanRules.Edge largeCargoShip = missionWaterEdge(state, missionHex(state, "FISH"));
        largeCargoShip.ownerSeatNo = 1;
        largeCargoShip.routeType = "SHIP";
        largeCargoShip.cargoType = "FISH";
        assertThrows(BusinessLogicException.class, () -> rules.applyAction(state, 1, action("COLLECT_SPICE", null, largeCargoShip.id, spiceHex.id, null, null)));
    }

    @Test
    void explorersPiratesSpiceCrewUnlocksFastGoldSale() {
        CatanRules rules = fixedDiceRules(3, 4);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_EXPLORERS_PIRATES, 3);
        CatanRules.Hex fastGoldHex = spiceAdvantageHex(state, "FAST_GOLD");
        CatanRules.Edge spiceShip = missionWaterEdge(state, fastGoldHex);
        spiceShip.ownerSeatNo = 1;
        spiceShip.routeType = "SHIP";
        spiceShip.cargoType = "CREW";
        state.phase = "ACTION";
        state.activeSeatNo = 1;
        state.turnNo = 2;

        rules.applyAction(state, 1, action("COLLECT_SPICE", null, spiceShip.id, fastGoldHex.id, null, null));
        player(state, 1).resources.put("BRICK", 1);
        rules.applyAction(state, 1, action("SELL_RESOURCE_FOR_GOLD", null, null, null, "BRICK", null));

        assertThat(player(state, 1).resources.get("BRICK")).isZero();
        assertThat(player(state, 1).gold).isEqualTo(3);
        assertThat(player(state, 1).fastGoldSalesThisTurn).isEqualTo(1);
        player(state, 1).resources.put("LUMBER", 1);
        assertThrows(BusinessLogicException.class, () -> rules.applyAction(state, 1, action("SELL_RESOURCE_FOR_GOLD", null, null, null, "LUMBER", null)));
    }

    @Test
    void explorersPiratesSwiftVoyageExtendsShipMovement() {
        CatanRules rules = fixedDiceRules(3, 4);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_EXPLORERS_PIRATES, 3);
        spiceAdvantageHex(state, "SWIFT_VOYAGE").crewSeatNos.add(1);
        CatanRules.Edge from = waterEdge(state);
        List<CatanRules.Edge> path = waterPath(state, from, 6);
        state.hexes.forEach(hex -> hex.discovered = true);
        from.ownerSeatNo = 1;
        from.routeType = "SHIP";
        from.builtTurnNo = 1;
        state.phase = "ACTION";
        state.activeSeatNo = 1;
        state.turnNo = 2;

        rules.applyAction(state, 1, shipMovePath(path.stream().map(edge -> edge.id).toList()));

        assertThat(from.ownerSeatNo).isNull();
        assertThat(path.get(path.size() - 1).ownerSeatNo).isEqualTo(1);
        assertThat(path.get(path.size() - 1).movedTurnNo).isEqualTo(2);
    }

    @Test
    void explorersPiratesPirateBonusCanChaseAwayPirate() {
        CatanRules rules = fixedDiceRules(5);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_EXPLORERS_PIRATES, 3);
        spiceAdvantageHex(state, "PIRATE_BONUS").crewSeatNos.add(1);
        CatanRules.Edge ship = waterEdge(state);
        ship.ownerSeatNo = 1;
        ship.routeType = "SHIP";
        Integer pirateStartHexId = ship.hexIds.stream()
                .filter(hexId -> "SEA".equals(hex(state, hexId).terrain))
                .findFirst()
                .orElseThrow();
        CatanRules.Hex targetSea = state.hexes.stream()
                .filter(hex -> "SEA".equals(hex.terrain))
                .filter(hex -> hex.id != pirateStartHexId)
                .filter(hex -> !seaTouchesMainIsland(state, hex))
                .findFirst()
                .orElseThrow();
        targetSea.discovered = true;
        state.pirateHexId = pirateStartHexId;
        state.pirateOwnerSeatNo = 2;
        state.phase = "ACTION";
        state.activeSeatNo = 1;
        state.turnNo = 2;

        rules.applyAction(state, 1, action("CHASE_AWAY_PIRATE", null, null, targetSea.id, null, null));

        assertThat(state.pirateHexId).isEqualTo(targetSea.id);
        assertThat(state.pirateOwnerSeatNo).isEqualTo(1);
    }

    @Test
    void explorersPiratesBuildsCrewAsSmallCargo() {
        CatanRules rules = fixedDiceRules(3, 4);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_EXPLORERS_PIRATES, 3);
        CatanRules.Edge ship = waterEdge(state);
        CatanRules.Vertex harbor = vertex(state, ship.vertexAId);
        harbor.ownerSeatNo = 1;
        harbor.buildingType = "HARBOR_SETTLEMENT";
        ship.ownerSeatNo = 1;
        ship.routeType = "SHIP";
        ship.cargoType = "SPICE";
        state.phase = "ACTION";
        state.activeSeatNo = 1;
        CatanRules.PlayerState player = player(state, 1);
        player.resources.put("ORE", 1);
        player.resources.put("WOOL", 1);

        rules.applyAction(state, 1, action("BUILD_CREW", null, ship.id, null, null, null));

        assertThat(ship.cargoTypes).containsExactly("SPICE", "CREW");
        assertThat(player.remainingCrews).isEqualTo(8);
        assertThat(player.resources.get("ORE")).isZero();
        assertThat(player.resources.get("WOOL")).isZero();
    }

    @Test
    void explorersPiratesCapturesPirateLairWithThirdCrewAndScoresMission() {
        CatanRules rules = fixedDiceRules(6, 1);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_EXPLORERS_PIRATES, 3);
        CatanRules.Hex lair = missionHex(state, "PIRATE_LAIR");
        CatanRules.Edge ship = missionWaterEdge(state, lair);
        ship.ownerSeatNo = 1;
        ship.routeType = "SHIP";
        ship.cargoType = "CREW";
        lair.crewSeatNos.addAll(List.of(1, 2));
        state.phase = "ACTION";
        state.activeSeatNo = 1;
        state.turnNo = 2;

        rules.applyAction(state, 1, action("UNLOAD_CREW_TO_PIRATE_LAIR", null, ship.id, lair.id, null, null));

        assertThat(ship.cargoTypes).isEmpty();
        assertThat(lair.pirateLairCaptured).isTrue();
        assertThat(lair.crewSeatNos).containsExactly(2, 1);
        assertThat(player(state, 1).gold).isEqualTo(4);
        assertThat(player(state, 2).gold).isEqualTo(4);
        assertThat(player(state, 1).pirateLairsCaptured).isEqualTo(2);
        assertThat(player(state, 2).pirateLairsCaptured).isEqualTo(1);
        assertThat(player(state, 1).greatestPirateScourge).isTrue();
        assertThat(player(state, 1).missionVictoryPoints).isEqualTo(3);
    }

    @Test
    void pirateBlocksShipBuildingOnAdjacentSeaHex() {
        CatanRules rules = fixedDiceRules(3, 4);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_SEAFARERS, 3);
        CatanRules.Edge waterEdge = waterEdge(state);
        Integer pirateHexId = waterEdge.hexIds.stream()
                .filter(hexId -> "SEA".equals(hex(state, hexId).terrain))
                .findFirst()
                .orElseThrow();
        state.pirateHexId = pirateHexId;
        state.phase = "ACTION";
        state.activeSeatNo = 1;
        CatanRules.Vertex harbor = vertex(state, waterEdge.vertexAId);
        harbor.ownerSeatNo = 1;
        harbor.buildingType = "SETTLEMENT";
        player(state, 1).resources.put("LUMBER", 1);
        player(state, 1).resources.put("WOOL", 1);

        assertThrows(BusinessLogicException.class, () -> rules.applyAction(state, 1, action("BUILD_SHIP", null, waterEdge.id, null, null, null)));
    }

    @Test
    void seafarersSetupShipBlockedByPirateDoesNotMutateRejectedPlacement() {
        CatanRules rules = fixedDiceRules(3, 4);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_SEAFARERS, 3);
        CatanRules.Edge setupEdge = state.edges.stream()
                .filter(edge -> edge.ownerSeatNo == null)
                .filter(edge -> edge.hexIds.stream().anyMatch(hexId -> "SEA".equals(hex(state, hexId).terrain)))
                .filter(edge -> edge.hexIds.stream().map(hexId -> hex(state, hexId)).anyMatch(hex -> !"SEA".equals(hex.terrain) && !hex.foreignIsland))
                .findFirst()
                .orElseThrow();
        CatanRules.Vertex setupVertex = List.of(vertex(state, setupEdge.vertexAId), vertex(state, setupEdge.vertexBId)).stream()
                .filter(vertex -> vertex.ownerSeatNo == null)
                .filter(vertex -> vertex.hexIds.stream().map(hexId -> hex(state, hexId)).anyMatch(hex -> !"SEA".equals(hex.terrain) && !hex.foreignIsland))
                .findFirst()
                .orElseThrow();
        Integer pirateHexId = setupEdge.hexIds.stream()
                .filter(hexId -> "SEA".equals(hex(state, hexId).terrain))
                .findFirst()
                .orElseThrow();
        state.pirateHexId = pirateHexId;
        CatanRules.PlayerState player = player(state, 1);
        int shipsBefore = player.remainingShips;
        int roadsBefore = player.remainingRoads;
        int settlementsBefore = player.remainingSettlements;

        assertThrows(BusinessLogicException.class,
                () -> rules.applyAction(state, 1, action("SETUP_BUILD", setupVertex.id, setupEdge.id, null, null, null)));

        assertThat(setupVertex.ownerSeatNo).isNull();
        assertThat(setupVertex.buildingType).isNull();
        assertThat(setupEdge.ownerSeatNo).isNull();
        assertThat(setupEdge.routeType).isNull();
        assertThat(setupEdge.builtTurnNo).isZero();
        assertThat(player.remainingShips).isEqualTo(shipsBefore);
        assertThat(player.remainingRoads).isEqualTo(roadsBefore);
        assertThat(player.remainingSettlements).isEqualTo(settlementsBefore);
        assertThat(state.setupStepIndex).isZero();
        assertThat(state.activeSeatNo).isEqualTo(1);
    }

    @Test
    void openShipCanMoveOncePerTurn() {
        CatanRules rules = fixedDiceRules(3, 4);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_SEAFARERS, 3);
        CatanRules.Edge from = waterEdge(state);
        CatanRules.Vertex harbor = vertex(state, from.vertexAId);
        CatanRules.Edge to = harbor.edgeIds.stream()
                .map(edgeId -> edge(state, edgeId))
                .filter(edge -> edge.id != from.id)
                .filter(edge -> edge.hexIds.stream().anyMatch(hexId -> "SEA".equals(hex(state, hexId).terrain)))
                .filter(edge -> !edge.hexIds.contains(state.pirateHexId))
                .findFirst()
                .orElseThrow();
        harbor.ownerSeatNo = 1;
        harbor.buildingType = "SETTLEMENT";
        from.ownerSeatNo = 1;
        from.routeType = "SHIP";
        from.builtTurnNo = 1;
        state.phase = "ACTION";
        state.activeSeatNo = 1;
        state.turnNo = 2;

        rules.applyAction(state, 1, shipMove(from.id, to.id));

        assertThat(from.ownerSeatNo).isNull();
        assertThat(to.ownerSeatNo).isEqualTo(1);
        assertThat(to.routeType).isEqualTo("SHIP");
        assertThrows(BusinessLogicException.class, () -> rules.applyAction(state, 1, shipMove(to.id, from.id)));
    }

    @Test
    void citiesKnightsCityProducesResourceAndCommodity() {
        CatanRules baseRules = fixedDiceRules(3, 4);
        CatanRules.State state = baseRules.newGame(TabletopGameVariant.CATAN_CITIES_KNIGHTS, 3);
        CatanRules.Hex forest = state.hexes.stream()
                .filter(hex -> "FOREST".equals(hex.terrain))
                .findFirst()
                .orElseThrow();
        state.hexes.stream()
                .filter(hex -> hex.numberToken != null)
                .forEach(hex -> hex.numberToken = 11);
        forest.numberToken = 8;
        CatanRules.Vertex vertex = vertex(state, forest.vertexIds.get(0));
        vertex.ownerSeatNo = 1;
        vertex.buildingType = "CITY";
        state.phase = "ROLL";
        state.activeSeatNo = 1;
        CatanRules.PlayerState player = player(state, 1);
        player.resources.replaceAll((key, value) -> 0);
        player.commodities.replaceAll((key, value) -> 0);
        CatanRules rules = fixedDiceRules(3, 5, 4);

        rules.applyAction(state, 1, action("ROLL_DICE", null, null, null, null, null));

        assertThat(player.resources.get("LUMBER")).isEqualTo(1);
        assertThat(player.commodities.get("PAPER")).isEqualTo(1);
    }

    @Test
    void citiesKnightsEventDieDrawsProgressCardFromMatchingImprovement() {
        CatanRules rules = fixedDiceRules(1, 4, 4);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_CITIES_KNIGHTS, 3);
        state.phase = "ROLL";
        state.activeSeatNo = 1;
        state.turnNo = 2;
        CatanRules.PlayerState player = player(state, 1);
        player.cityImprovements.put("SCIENCE", 1);

        rules.applyAction(state, 1, action("ROLL_DICE", null, null, null, null, null));

        assertThat(state.redDie).isEqualTo(1);
        assertThat(state.eventDie).isEqualTo("SCIENCE");
        assertThat(player.progressCards).hasSize(1);
        assertThat(player.progressCards.get(0).deckType).isEqualTo("SCIENCE");
    }

    @Test
    void progressAlchemistChoosesProductionDiceBeforeRoll() {
        CatanRules rules = fixedDiceRules(4);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_CITIES_KNIGHTS, 3);
        CatanRules.Hex forest = state.hexes.stream()
                .filter(hex -> "FOREST".equals(hex.terrain))
                .findFirst()
                .orElseThrow();
        state.hexes.stream()
                .filter(hex -> hex.numberToken != null)
                .forEach(hex -> hex.numberToken = 11);
        forest.numberToken = 9;
        CatanRules.Vertex city = vertex(state, forest.vertexIds.get(0));
        city.ownerSeatNo = 1;
        city.buildingType = "CITY";
        state.phase = "ROLL";
        state.activeSeatNo = 1;
        state.turnNo = 2;
        CatanRules.PlayerState player = player(state, 1);
        player.resources.replaceAll((key, value) -> 0);
        player.commodities.replaceAll((key, value) -> 0);
        player.progressCards.add(progress("P-ALCHEMIST", "SCIENCE", "ALCHEMIST"));

        rules.applyAction(state, 1, playProgressDice("P-ALCHEMIST", 5, 4));

        assertThat(state.dice).containsExactly(5, 4);
        assertThat(state.redDie).isEqualTo(5);
        assertThat(state.lastRoll).isEqualTo(9);
        assertThat(state.phase).isEqualTo("ACTION");
        assertThat(player.resources.get("LUMBER")).isEqualTo(1);
        assertThat(player.commodities.get("PAPER")).isEqualTo(1);
        assertThat(player.progressCards).isEmpty();
    }

    @Test
    void progressAlchemistIsOnlyPlayableBeforeRoll() {
        CatanRules rules = fixedDiceRules(4);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_CITIES_KNIGHTS, 3);
        state.phase = "ACTION";
        state.activeSeatNo = 1;
        player(state, 1).progressCards.add(progress("P-ALCHEMIST", "SCIENCE", "ALCHEMIST"));

        assertThrows(BusinessLogicException.class,
                () -> rules.applyAction(state, 1, playProgressDice("P-ALCHEMIST", 5, 4)));
    }

    @Test
    void offTurnFifthProgressCardMustBeDiscardedBeforeProductionResolves() {
        CatanRules rules = fixedDiceRules(1, 4, 4);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_CITIES_KNIGHTS, 3);
        CatanRules.Hex forest = state.hexes.stream()
                .filter(hex -> "FOREST".equals(hex.terrain))
                .findFirst()
                .orElseThrow();
        state.hexes.stream()
                .filter(hex -> hex.numberToken != null)
                .forEach(hex -> hex.numberToken = 11);
        forest.numberToken = 5;
        CatanRules.Vertex city = vertex(state, forest.vertexIds.get(0));
        city.ownerSeatNo = 1;
        city.buildingType = "CITY";
        state.phase = "ROLL";
        state.activeSeatNo = 1;
        state.turnNo = 2;
        CatanRules.PlayerState roller = player(state, 1);
        roller.resources.replaceAll((key, value) -> 0);
        roller.commodities.replaceAll((key, value) -> 0);
        CatanRules.PlayerState offTurn = player(state, 2);
        offTurn.cityImprovements.put("SCIENCE", 1);
        offTurn.progressCards.add(progress("P-ONE", "SCIENCE", "ENGINEER"));
        offTurn.progressCards.add(progress("P-TWO", "SCIENCE", "IRRIGATION"));
        offTurn.progressCards.add(progress("P-THREE", "SCIENCE", "MINING"));
        offTurn.progressCards.add(progress("P-FOUR", "SCIENCE", "ROAD_BUILDING"));
        state.progressDecksByType.put("SCIENCE", new java.util.ArrayList<>(List.of(progress("P-DRAWN", "SCIENCE", "ENGINEER"))));

        rules.applyAction(state, 1, action("ROLL_DICE", null, null, null, null, null));

        assertThat(state.phase).isEqualTo("PROGRESS_DISCARD");
        assertThat(state.pendingProgressDiscardSeatNos).containsExactly(2);
        assertThat(roller.resources.get("LUMBER")).isZero();

        rules.applyAction(state, 2, discardProgress("P-ONE"));

        assertThat(state.phase).isEqualTo("ACTION");
        assertThat(offTurn.progressCards).hasSize(4);
        assertThat(roller.resources.get("LUMBER")).isEqualTo(1);
        assertThat(roller.commodities.get("PAPER")).isEqualTo(1);
    }

    @Test
    void activePlayerDiscardsSurplusProgressCardsBeforeEndingTurn() {
        CatanRules rules = fixedDiceRules(3, 4, 4);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_CITIES_KNIGHTS, 3);
        state.phase = "ACTION";
        state.activeSeatNo = 1;
        CatanRules.PlayerState player = player(state, 1);
        player.progressCards.add(progress("P-ONE", "SCIENCE", "ENGINEER"));
        player.progressCards.add(progress("P-TWO", "SCIENCE", "IRRIGATION"));
        player.progressCards.add(progress("P-THREE", "SCIENCE", "MINING"));
        player.progressCards.add(progress("P-FOUR", "SCIENCE", "ROAD_BUILDING"));
        player.progressCards.add(progress("P-FIVE", "TRADE", "MERCHANT_FLEET"));

        rules.applyAction(state, 1, action("END_TURN", null, null, null, null, null));

        assertThat(state.phase).isEqualTo("PROGRESS_DISCARD");
        assertThat(state.pendingProgressDiscardSeatNos).containsExactly(1);

        rules.applyAction(state, 1, discardProgress("P-FIVE"));

        assertThat(state.phase).isEqualTo("ROLL");
        assertThat(state.activeSeatNo).isEqualTo(2);
        assertThat(player.progressCards).hasSize(4);
    }

    @Test
    void aqueductChoiceGrantsOneResourceWhenSciencePlayerGetsNoProduction() {
        CatanRules rules = fixedDiceRules(3, 5, 4);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_CITIES_KNIGHTS, 3);
        CatanRules.Hex hill = state.hexes.stream()
                .filter(hex -> "HILL".equals(hex.terrain))
                .findFirst()
                .orElseThrow();
        state.hexes.stream()
                .filter(hex -> hex.numberToken != null)
                .forEach(hex -> hex.numberToken = 11);
        hill.numberToken = 8;
        CatanRules.Vertex settlement = vertex(state, hill.vertexIds.get(0));
        settlement.ownerSeatNo = 1;
        settlement.buildingType = "SETTLEMENT";
        state.phase = "ROLL";
        state.activeSeatNo = 1;
        state.turnNo = 2;
        player(state, 1).resources.replaceAll((key, value) -> 0);
        CatanRules.PlayerState aqueductOwner = player(state, 2);
        aqueductOwner.resources.replaceAll((key, value) -> 0);
        aqueductOwner.cityImprovements.put("SCIENCE", 3);

        rules.applyAction(state, 1, action("ROLL_DICE", null, null, null, null, null));

        assertThat(state.phase).isEqualTo("AQUEDUCT_CHOICE");
        assertThat(state.pendingAqueductChoices).extracting(choice -> choice.seatNo).containsExactly(2);
        assertThat(player(state, 1).resources.get("BRICK")).isEqualTo(1);

        rules.applyAction(state, 2, action("CHOOSE_AQUEDUCT_RESOURCE", null, null, null, "ORE", null));

        assertThat(state.phase).isEqualTo("ACTION");
        assertThat(state.pendingAqueductChoices).isEmpty();
        assertThat(aqueductOwner.resources.get("ORE")).isEqualTo(1);
    }

    @Test
    void aqueductChoiceRejectsWhenBankCannotSupplyRequestedResource() {
        CatanRules rules = fixedDiceRules(3, 5, 4);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_CITIES_KNIGHTS, 3);
        CatanRules.Hex hill = state.hexes.stream()
                .filter(hex -> "HILL".equals(hex.terrain))
                .findFirst()
                .orElseThrow();
        state.hexes.stream()
                .filter(hex -> hex.numberToken != null)
                .forEach(hex -> hex.numberToken = 11);
        hill.numberToken = 8;
        CatanRules.Vertex settlement = vertex(state, hill.vertexIds.get(0));
        settlement.ownerSeatNo = 1;
        settlement.buildingType = "SETTLEMENT";
        state.phase = "ROLL";
        state.activeSeatNo = 1;
        state.turnNo = 2;
        player(state, 1).resources.replaceAll((key, value) -> 0);
        CatanRules.PlayerState aqueductOwner = player(state, 2);
        aqueductOwner.resources.replaceAll((key, value) -> 0);
        aqueductOwner.cityImprovements.put("SCIENCE", 3);

        rules.applyAction(state, 1, action("ROLL_DICE", null, null, null, null, null));
        player(state, 3).resources.put("ORE", 19);

        assertThrows(BusinessLogicException.class,
                () -> rules.applyAction(state, 2, action("CHOOSE_AQUEDUCT_RESOURCE", null, null, null, "ORE", null)));

        assertThat(state.phase).isEqualTo("AQUEDUCT_CHOICE");
        assertThat(state.pendingAqueductChoices).extracting(choice -> choice.seatNo).containsExactly(2);
        assertThat(aqueductOwner.resources.get("ORE")).isZero();
        assertThat(player(state, 3).resources.get("ORE")).isEqualTo(19);
    }

    @Test
    void aqueductDoesNotTriggerOnSeven() {
        CatanRules rules = fixedDiceRules(3, 4, 4);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_CITIES_KNIGHTS, 3);
        state.phase = "ROLL";
        state.activeSeatNo = 1;
        state.turnNo = 2;
        player(state, 2).cityImprovements.put("SCIENCE", 3);

        rules.applyAction(state, 1, action("ROLL_DICE", null, null, null, null, null));

        assertThat(state.phase).isEqualTo("ACTION");
        assertThat(state.pendingAqueductChoices).isEmpty();
    }

    @Test
    void citiesKnightsSevenBeforeFirstBarbarianAttackDiscardsButSkipsRobber() {
        CatanRules rules = fixedDiceRules(3, 4, 4);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_CITIES_KNIGHTS, 3);
        state.phase = "ROLL";
        state.activeSeatNo = 1;
        state.turnNo = 2;
        player(state, 2).resources.put("BRICK", 8);
        int originalRobberHexId = state.robberHexId;

        rules.applyAction(state, 1, action("ROLL_DICE", null, null, null, null, null));

        assertThat(state.phase).isEqualTo("DISCARD");
        assertThat(state.pendingDiscardSeatNos).containsExactly(2);

        rules.applyAction(state, 2, discard(Map.of("BRICK", 4)));

        assertThat(state.phase).isEqualTo("ACTION");
        assertThat(state.robberHexId).isEqualTo(originalRobberHexId);
        state.phase = "ROBBER";
        assertThrows(BusinessLogicException.class, () -> rules.applyAction(state, 1, robber(landHexOtherThanRobber(state).id, null)));
    }

    @Test
    void citiesKnightsSevenAfterFirstBarbarianAttackMovesRobber() {
        CatanRules rules = fixedDiceRules(3, 4, 4);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_CITIES_KNIGHTS, 3);
        state.phase = "ROLL";
        state.activeSeatNo = 1;
        state.turnNo = 2;
        state.barbarianAttacks = 1;

        rules.applyAction(state, 1, action("ROLL_DICE", null, null, null, null, null));

        assertThat(state.phase).isEqualTo("ROBBER");
    }

    @Test
    void citiesKnightsCityWallIncreasesDiscardLimit() {
        CatanRules rules = fixedDiceRules(3, 4, 4);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_CITIES_KNIGHTS, 3);
        CatanRules.Vertex city = state.vertices.get(0);
        city.ownerSeatNo = 1;
        city.buildingType = "CITY";
        state.phase = "ACTION";
        state.activeSeatNo = 1;
        CatanRules.PlayerState player = player(state, 1);
        player.resources.put("BRICK", 2);

        rules.applyAction(state, 1, action("BUILD_CITY_WALL", city.id, null, null, null, null));

        assertThat(city.cityWall).isTrue();
        assertThat(player.cityWallCount).isEqualTo(1);

        player.resources.put("BRICK", 0);
        player.resources.put("ORE", 9);
        state.phase = "ROLL";
        state.barbarianAttacks = 1;
        rules.applyAction(state, 1, action("ROLL_DICE", null, null, null, null, null));

        assertThat(state.pendingDiscardSeatNos).doesNotContain(1);
        assertThat(state.phase).isEqualTo("ROBBER");
    }

    @Test
    void progressEngineerBuildsCityWallForFree() {
        CatanRules rules = fixedDiceRules(3, 4, 4);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_CITIES_KNIGHTS, 3);
        CatanRules.Vertex city = state.vertices.get(0);
        city.ownerSeatNo = 1;
        city.buildingType = "CITY";
        state.phase = "ACTION";
        state.activeSeatNo = 1;
        CatanRules.PlayerState player = player(state, 1);
        player.resources.put("BRICK", 0);
        player.progressCards.add(progress("P-ENGINEER", "SCIENCE", "ENGINEER"));

        rules.applyAction(state, 1, playProgress("P-ENGINEER", city.id, null, null, null));

        assertThat(city.cityWall).isTrue();
        assertThat(player.cityWallCount).isEqualTo(1);
        assertThat(player.progressCards).isEmpty();
    }

    @Test
    void progressInventorSwapsAllowedNumberTokens() {
        CatanRules rules = fixedDiceRules(3, 4, 4);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_CITIES_KNIGHTS, 3);
        state.phase = "ACTION";
        state.activeSeatNo = 1;
        CatanRules.Hex first = state.hexes.stream()
                .filter(hex -> hex.numberToken != null && hex.numberToken == 3)
                .findFirst()
                .orElseThrow();
        CatanRules.Hex second = state.hexes.stream()
                .filter(hex -> hex.numberToken != null && hex.numberToken == 11)
                .findFirst()
                .orElseThrow();
        player(state, 1).progressCards.add(progress("P-INVENTOR", "SCIENCE", "INVENTOR"));

        rules.applyAction(state, 1, playProgress("P-INVENTOR", null, List.of(first.id, second.id), null, null));

        assertThat(first.numberToken).isEqualTo(11);
        assertThat(second.numberToken).isEqualTo(3);
    }

    @Test
    void progressInventorCannotMoveProtectedNumbers() {
        CatanRules rules = fixedDiceRules(3, 4, 4);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_CITIES_KNIGHTS, 3);
        state.phase = "ACTION";
        state.activeSeatNo = 1;
        CatanRules.Hex protectedNumber = state.hexes.stream()
                .filter(hex -> hex.numberToken != null && hex.numberToken == 6)
                .findFirst()
                .orElseThrow();
        CatanRules.Hex allowedNumber = state.hexes.stream()
                .filter(hex -> hex.numberToken != null && hex.numberToken == 9)
                .findFirst()
                .orElseThrow();
        player(state, 1).progressCards.add(progress("P-INVENTOR", "SCIENCE", "INVENTOR"));

        assertThrows(BusinessLogicException.class,
                () -> rules.applyAction(state, 1, playProgress("P-INVENTOR", null, List.of(protectedNumber.id, allowedNumber.id), null, null)));

        assertThat(protectedNumber.numberToken).isEqualTo(6);
        assertThat(allowedNumber.numberToken).isEqualTo(9);
    }

    @Test
    void progressResourceAndTradeMonopolyCollectUpToTwoFromEachOpponent() {
        CatanRules rules = fixedDiceRules(3, 4, 4);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_CITIES_KNIGHTS, 3);
        state.phase = "ACTION";
        state.activeSeatNo = 1;
        CatanRules.PlayerState player = player(state, 1);
        player.progressCards.add(progress("P-RESOURCE", "TRADE", "RESOURCE_MONOPOLY"));
        player.progressCards.add(progress("P-TRADE", "TRADE", "TRADE_MONOPOLY"));
        player(state, 2).resources.put("ORE", 3);
        player(state, 3).resources.put("ORE", 1);
        player(state, 2).commodities.put("PAPER", 2);
        player(state, 3).commodities.put("PAPER", 1);

        rules.applyAction(state, 1, playProgress("P-RESOURCE", null, null, "ORE", null));
        rules.applyAction(state, 1, playProgress("P-TRADE", null, null, "PAPER", null));

        assertThat(player.resources.get("ORE")).isEqualTo(3);
        assertThat(player.commodities.get("PAPER")).isEqualTo(3);
        assertThat(player(state, 2).resources.get("ORE")).isEqualTo(1);
        assertThat(player(state, 2).commodities.get("PAPER")).isZero();
    }

    @Test
    void progressCommercialHarborLetsEachOpponentChooseCommodityForOfferedResource() {
        CatanRules rules = fixedDiceRules(3, 4, 4);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_CITIES_KNIGHTS, 3);
        state.phase = "ACTION";
        state.activeSeatNo = 1;
        CatanRules.PlayerState player = player(state, 1);
        player.progressCards.add(progress("P-HARBOR", "TRADE", "COMMERCIAL_HARBOR"));
        player.resources.put("BRICK", 2);
        player(state, 2).commodities.put("PAPER", 1);
        player(state, 3).commodities.put("CLOTH", 1);

        rules.applyAction(state, 1, playProgress("P-HARBOR", null, null, "BRICK", null));

        assertThat(state.phase).isEqualTo("COMMERCIAL_HARBOR");
        assertThat(state.pendingCommercialHarborSeatNos).containsExactly(2, 3);

        rules.applyAction(state, 2, action("RESPOND_COMMERCIAL_HARBOR", null, null, null, "PAPER", null));

        assertThat(state.phase).isEqualTo("COMMERCIAL_HARBOR");
        assertThat(player.resources.get("BRICK")).isEqualTo(1);
        assertThat(player.commodities.get("PAPER")).isEqualTo(1);
        assertThat(player(state, 2).resources.get("BRICK")).isEqualTo(1);
        assertThat(player(state, 2).commodities.get("PAPER")).isZero();

        rules.applyAction(state, 3, action("RESPOND_COMMERCIAL_HARBOR", null, null, null, "CLOTH", null));

        assertThat(state.phase).isEqualTo("ACTION");
        assertThat(player.resources.get("BRICK")).isZero();
        assertThat(player.commodities.get("CLOTH")).isEqualTo(1);
        assertThat(player(state, 3).resources.get("BRICK")).isEqualTo(1);
        assertThat(state.pendingCommercialHarborSeatNos).isEmpty();
    }

    @Test
    void progressCommercialHarborBotOpponentsRespondAutomatically() {
        CatanRules rules = fixedDiceRules(3, 4, 4);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_CITIES_KNIGHTS, 3);
        state.botSeatNos = new ArrayList<>(List.of(2, 3));
        state.phase = "ACTION";
        state.activeSeatNo = 1;
        CatanRules.PlayerState player = player(state, 1);
        player.progressCards.add(progress("P-HARBOR", "TRADE", "COMMERCIAL_HARBOR"));
        player.resources.put("BRICK", 2);
        player(state, 2).commodities.put("PAPER", 1);
        player(state, 3).commodities.put("CLOTH", 1);

        rules.applyAction(state, 1, playProgress("P-HARBOR", null, null, "BRICK", null));

        assertThat(state.phase).isEqualTo("ACTION");
        assertThat(state.pendingCommercialHarborSeatNos).isEmpty();
        assertThat(player.resources.get("BRICK")).isZero();
        assertThat(player.commodities.values().stream().mapToInt(Integer::intValue).sum()).isEqualTo(2);
        assertThat(player(state, 2).resources.get("BRICK")).isEqualTo(1);
        assertThat(player(state, 2).commodities.get("PAPER")).isZero();
        assertThat(player(state, 3).resources.get("BRICK")).isEqualTo(1);
        assertThat(player(state, 3).commodities.get("CLOTH")).isZero();
        assertThat(state.events).extracting(event -> event.eventType)
                .contains("PROGRESS_COMMERCIAL_HARBOR", "COMMERCIAL_HARBOR_EXCHANGE");
    }

    @Test
    void progressCommercialHarborIsSpentWhenNoOpponentHasCommodity() {
        CatanRules rules = fixedDiceRules(3, 4, 4);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_CITIES_KNIGHTS, 3);
        state.phase = "ACTION";
        state.activeSeatNo = 1;
        CatanRules.PlayerState player = player(state, 1);
        player.progressCards.add(progress("P-HARBOR", "TRADE", "COMMERCIAL_HARBOR"));
        player.resources.put("BRICK", 1);

        rules.applyAction(state, 1, playProgress("P-HARBOR", null, null, "BRICK", null));

        assertThat(state.phase).isEqualTo("ACTION");
        assertThat(player.progressCards).isEmpty();
        assertThat(player.resources.get("BRICK")).isEqualTo(1);
    }

    @Test
    void progressWarlordActivatesOwnedKnightsForFree() {
        CatanRules rules = fixedDiceRules(3, 4, 4);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_CITIES_KNIGHTS, 3);
        state.phase = "ACTION";
        state.activeSeatNo = 1;
        CatanRules.Vertex first = state.vertices.get(0);
        CatanRules.Vertex second = state.vertices.get(1);
        first.knightOwnerSeatNo = 1;
        first.knightLevel = 1;
        second.knightOwnerSeatNo = 1;
        second.knightLevel = 2;
        player(state, 1).progressCards.add(progress("P-WARLORD", "POLITICS", "WARLORD"));

        rules.applyAction(state, 1, playProgress("P-WARLORD", null, null, null, null));

        assertThat(first.knightActive).isTrue();
        assertThat(second.knightActive).isTrue();
    }

    @Test
    void progressSmithPromotesUpToTwoOwnedKnights() {
        CatanRules rules = fixedDiceRules(3, 4, 4);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_CITIES_KNIGHTS, 3);
        state.phase = "ACTION";
        state.activeSeatNo = 1;
        CatanRules.Vertex first = state.vertices.get(0);
        CatanRules.Vertex second = state.vertices.get(1);
        CatanRules.Vertex third = state.vertices.get(2);
        first.knightOwnerSeatNo = 1;
        first.knightLevel = 1;
        second.knightOwnerSeatNo = 1;
        second.knightLevel = 2;
        third.knightOwnerSeatNo = 1;
        third.knightLevel = 3;
        player(state, 1).cityImprovements.put("POLITICS", 3);
        player(state, 1).progressCards.add(progress("P-SMITH", "SCIENCE", "SMITH"));

        rules.applyAction(state, 1, playProgress("P-SMITH", null, null, null, null));

        assertThat(first.knightLevel).isEqualTo(2);
        assertThat(second.knightLevel).isEqualTo(3);
        assertThat(third.knightLevel).isEqualTo(3);
    }

    @Test
    void progressSmithRequiresFortressToPromoteStrongKnightToMightyKnight() {
        CatanRules rules = fixedDiceRules(3, 4, 4);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_CITIES_KNIGHTS, 3);
        state.phase = "ACTION";
        state.activeSeatNo = 1;
        CatanRules.Vertex basic = state.vertices.get(0);
        CatanRules.Vertex strong = state.vertices.get(1);
        basic.knightOwnerSeatNo = 1;
        basic.knightLevel = 1;
        strong.knightOwnerSeatNo = 1;
        strong.knightLevel = 2;
        player(state, 1).progressCards.add(progress("P-SMITH", "SCIENCE", "SMITH"));

        rules.applyAction(state, 1, playProgress("P-SMITH", null, null, null, null));

        assertThat(basic.knightLevel).isEqualTo(2);
        assertThat(strong.knightLevel).isEqualTo(2);
    }

    @Test
    void progressDiplomatRemovesAnOpenRoad() {
        CatanRules rules = fixedDiceRules(3, 4, 4);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_CITIES_KNIGHTS, 3);
        state.phase = "ACTION";
        state.activeSeatNo = 1;
        CatanRules.Edge road = state.edges.get(0);
        road.ownerSeatNo = 2;
        road.routeType = "ROAD";
        player(state, 2).remainingRoads = 14;
        player(state, 1).progressCards.add(progress("P-DIPLOMAT", "POLITICS", "DIPLOMAT"));

        rules.applyAction(state, 1, playProgress("P-DIPLOMAT", null, List.of(road.id), null, null));

        assertThat(road.ownerSeatNo).isNull();
        assertThat(road.routeType).isNull();
        assertThat(player(state, 2).remainingRoads).isEqualTo(15);
    }

    @Test
    void progressMedicineUpgradesSettlementWithDiscountedCost() {
        CatanRules rules = fixedDiceRules(3, 4, 4);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_CITIES_KNIGHTS, 3);
        CatanRules.Vertex settlement = state.vertices.get(0);
        settlement.ownerSeatNo = 1;
        settlement.buildingType = "SETTLEMENT";
        state.phase = "ACTION";
        state.activeSeatNo = 1;
        CatanRules.PlayerState player = player(state, 1);
        player.resources.put("GRAIN", 1);
        player.resources.put("ORE", 2);
        player.progressCards.add(progress("P-MEDICINE", "SCIENCE", "MEDICINE"));

        rules.applyAction(state, 1, playProgress("P-MEDICINE", settlement.id, null, null, null, null));

        assertThat(settlement.buildingType).isEqualTo("CITY");
        assertThat(player.resources.get("GRAIN")).isZero();
        assertThat(player.resources.get("ORE")).isZero();
    }

    @Test
    void progressBishopMovesRobberAndStealsFromEveryAdjacentOpponent() {
        CatanRules rules = fixedDiceRules(3, 4, 4);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_CITIES_KNIGHTS, 3);
        CatanRules.Hex target = state.hexes.stream()
                .filter(hex -> !"SEA".equals(hex.terrain) && hex.id != state.robberHexId)
                .findFirst()
                .orElseThrow();
        CatanRules.Vertex first = vertex(state, target.vertexIds.get(0));
        CatanRules.Vertex second = vertex(state, target.vertexIds.get(1));
        first.ownerSeatNo = 2;
        first.buildingType = "SETTLEMENT";
        second.ownerSeatNo = 3;
        second.buildingType = "SETTLEMENT";
        player(state, 2).resources.put("ORE", 1);
        player(state, 3).commodities.put("PAPER", 1);
        state.phase = "ACTION";
        state.activeSeatNo = 1;
        state.barbarianAttacks = 1;
        player(state, 1).progressCards.add(progress("P-BISHOP", "POLITICS", "BISHOP"));

        rules.applyAction(state, 1, playProgress("P-BISHOP", null, null, null, null, target.id));

        assertThat(state.robberHexId).isEqualTo(target.id);
        assertThat(player(state, 1).resources.get("ORE") + player(state, 1).commodities.get("PAPER")).isEqualTo(2);
    }

    @Test
    void progressBishopCannotMoveRobberBeforeFirstBarbarianAttack() {
        CatanRules rules = fixedDiceRules(3, 4, 4);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_CITIES_KNIGHTS, 3);
        CatanRules.Hex target = landHexOtherThanRobber(state);
        state.phase = "ACTION";
        state.activeSeatNo = 1;
        CatanRules.PlayerState player = player(state, 1);
        player.progressCards.add(progress("P-BISHOP", "POLITICS", "BISHOP"));

        assertThrows(BusinessLogicException.class,
                () -> rules.applyAction(state, 1, playProgress("P-BISHOP", null, null, null, null, target.id)));
        assertThat(player.progressCards).hasSize(1);
    }

    @Test
    void progressMasterMerchantStealsTwoCardsFromHigherScoreTarget() {
        CatanRules rules = fixedDiceRules(3, 4, 4);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_CITIES_KNIGHTS, 3);
        state.phase = "ACTION";
        state.activeSeatNo = 1;
        CatanRules.PlayerState player = player(state, 1);
        player.progressCards.add(progress("P-MASTER", "TRADE", "MASTER_MERCHANT"));
        player(state, 2).victoryPoints = 5;
        player(state, 2).publicVictoryPoints = 5;
        player(state, 2).resources.put("ORE", 2);
        player(state, 2).commodities.put("PAPER", 1);

        rules.applyAction(state, 1, playProgress("P-MASTER", null, null, null, 2, null));

        assertThat(state.phase).isEqualTo("MASTER_MERCHANT_CHOOSE");
        assertThat(state.pendingMasterMerchantAttackerSeatNo).isEqualTo(1);
        assertThat(state.pendingMasterMerchantTargetSeatNo).isEqualTo(2);
        assertThat(state.pendingMasterMerchantCount).isEqualTo(2);

        rules.applyAction(state, 1, chooseMasterMerchant(Map.of("ORE", 1), Map.of("PAPER", 1)));

        assertThat(state.phase).isEqualTo("ACTION");
        assertThat(player.resources.get("ORE")).isEqualTo(1);
        assertThat(player.commodities.get("PAPER")).isEqualTo(1);
        assertThat(player(state, 2).resources.get("ORE")).isEqualTo(1);
        assertThat(player(state, 2).commodities.get("PAPER")).isZero();
    }

    @Test
    void progressMasterMerchantBotAttackerChoosesCardsAutomatically() {
        CatanRules rules = fixedDiceRules(3, 4, 4);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_CITIES_KNIGHTS, 3);
        state.phase = "ACTION";
        state.activeSeatNo = 2;
        state.botSeatNos = new ArrayList<>(List.of(2));
        CatanRules.PlayerState bot = player(state, 2);
        bot.progressCards.add(progress("P-MASTER", "TRADE", "MASTER_MERCHANT"));
        CatanRules.PlayerState target = player(state, 1);
        target.victoryPoints = 5;
        target.publicVictoryPoints = 5;
        target.resources.put("ORE", 2);
        target.commodities.put("PAPER", 1);

        rules.applyAction(state, 2, playProgress("P-MASTER", null, null, null, 1, null));

        assertThat(state.pendingMasterMerchantAttackerSeatNo).isZero();
        assertThat(bot.resources.get("ORE") + bot.commodities.get("PAPER")).isEqualTo(2);
        assertThat(target.resources.get("ORE") + target.commodities.get("PAPER")).isEqualTo(1);
        assertThat(state.phase).isEqualTo("ROLL");
        assertThat(state.activeSeatNo).isEqualTo(3);
    }

    @Test
    void progressMerchantPlacesMerchantAndGrantsTwoToOneTrade() {
        CatanRules rules = fixedDiceRules(3, 4, 4);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_CITIES_KNIGHTS, 3);
        CatanRules.Hex hill = state.hexes.stream()
                .filter(hex -> "HILL".equals(hex.terrain))
                .findFirst()
                .orElseThrow();
        CatanRules.Vertex vertex = vertex(state, hill.vertexIds.get(0));
        vertex.ownerSeatNo = 1;
        vertex.buildingType = "CITY";
        state.phase = "ACTION";
        state.activeSeatNo = 1;
        CatanRules.PlayerState player = player(state, 1);
        player.progressCards.add(progress("P-MERCHANT", "TRADE", "MERCHANT"));
        player.resources.put("BRICK", 2);

        rules.applyAction(state, 1, playProgress("P-MERCHANT", null, null, null, null, hill.id));
        rules.applyAction(state, 1, action("MARITIME_TRADE", null, null, null, "BRICK", "ORE"));

        assertThat(state.merchantSeatNo).isEqualTo(1);
        assertThat(state.merchantHexId).isEqualTo(hill.id);
        assertThat(player.victoryPoints).isEqualTo(3);
        assertThat(player.resources.get("BRICK")).isZero();
        assertThat(player.resources.get("ORE")).isEqualTo(1);
    }

    @Test
    void progressMerchantFleetGrantsTemporaryTwoToOneTradeForSelectedCardType() {
        CatanRules rules = fixedDiceRules(3, 4, 4);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_CITIES_KNIGHTS, 3);
        state.phase = "ACTION";
        state.activeSeatNo = 1;
        CatanRules.PlayerState player = player(state, 1);
        player.progressCards.add(progress("P-FLEET", "TRADE", "MERCHANT_FLEET"));
        player.commodities.put("PAPER", 2);

        rules.applyAction(state, 1, playProgress("P-FLEET", null, null, "PAPER", null));
        rules.applyAction(state, 1, action("MARITIME_TRADE", null, null, null, "PAPER", "ORE"));

        assertThat(state.merchantFleetSeatNo).isEqualTo(1);
        assertThat(state.merchantFleetCardType).isEqualTo("PAPER");
        assertThat(player.commodities.get("PAPER")).isZero();
        assertThat(player.resources.get("ORE")).isEqualTo(1);

        rules.applyAction(state, 1, action("END_TURN", null, null, null, null, null));

        assertThat(state.merchantFleetSeatNo).isZero();
        assertThat(state.merchantFleetCardType).isNull();
    }

    @Test
    void progressSpyStealsProgressCardFromTarget() {
        CatanRules rules = fixedDiceRules(3, 4, 4);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_CITIES_KNIGHTS, 3);
        state.phase = "ACTION";
        state.activeSeatNo = 1;
        CatanRules.PlayerState player = player(state, 1);
        player.progressCards.add(progress("P-SPY", "POLITICS", "SPY"));
        player(state, 2).progressCards.add(progress("P-TARGET", "SCIENCE", "ENGINEER"));

        rules.applyAction(state, 1, playProgress("P-SPY", null, null, null, 2, null));

        assertThat(state.phase).isEqualTo("SPY_CHOOSE");
        assertThat(state.pendingSpyAttackerSeatNo).isEqualTo(1);
        assertThat(state.pendingSpyTargetSeatNo).isEqualTo(2);

        rules.applyAction(state, 1, chooseSpyProgress("P-TARGET"));

        assertThat(player.progressCards).extracting(card -> card.type).containsExactly("ENGINEER");
        assertThat(player(state, 2).progressCards).isEmpty();
        assertThat(state.phase).isEqualTo("ACTION");
    }

    @Test
    void progressSpyBotAttackerChoosesProgressCardAutomatically() {
        CatanRules rules = fixedDiceRules(3, 4, 4);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_CITIES_KNIGHTS, 3);
        state.phase = "ACTION";
        state.activeSeatNo = 2;
        state.botSeatNos = new ArrayList<>(List.of(2));
        CatanRules.PlayerState bot = player(state, 2);
        bot.progressCards.add(progress("P-SPY", "POLITICS", "SPY"));
        player(state, 1).progressCards.add(progress("P-TARGET", "SCIENCE", "ENGINEER"));

        rules.applyAction(state, 2, playProgress("P-SPY", null, null, null, 1, null));

        assertThat(state.pendingSpyAttackerSeatNo).isZero();
        assertThat(bot.progressCards).extracting(card -> card.type).contains("ENGINEER");
        assertThat(player(state, 1).progressCards).isEmpty();
        assertThat(state.phase).isEqualTo("ROLL");
        assertThat(state.activeSeatNo).isEqualTo(3);
    }

    @Test
    void progressSpyCannotStealProgressVictoryPointCards() {
        CatanRules rules = fixedDiceRules(3, 4, 4);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_CITIES_KNIGHTS, 3);
        state.phase = "ACTION";
        state.activeSeatNo = 1;
        CatanRules.PlayerState player = player(state, 1);
        player.progressCards.add(progress("P-SPY", "POLITICS", "SPY"));
        player(state, 2).progressCards.add(progress("P-PRINTER", "SCIENCE", "PRINTER"));

        assertThrows(BusinessLogicException.class,
                () -> rules.applyAction(state, 1, playProgress("P-SPY", null, null, null, 2, null)));

        assertThat(player.progressCards).extracting(card -> card.type).containsExactly("SPY");
        assertThat(player(state, 2).progressCards).extracting(card -> card.type).containsExactly("PRINTER");
    }

    @Test
    void progressWeddingLetsHigherScorePlayersChooseCardsToGive() {
        CatanRules rules = fixedDiceRules(3, 4, 4);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_CITIES_KNIGHTS, 3);
        state.phase = "ACTION";
        state.activeSeatNo = 1;
        CatanRules.PlayerState player = player(state, 1);
        player.victoryPoints = 3;
        player.publicVictoryPoints = 3;
        player.progressCards.add(progress("P-WEDDING", "POLITICS", "WEDDING"));
        CatanRules.PlayerState firstTarget = player(state, 2);
        firstTarget.victoryPoints = 5;
        firstTarget.publicVictoryPoints = 5;
        firstTarget.resources.put("ORE", 1);
        firstTarget.commodities.put("PAPER", 1);
        CatanRules.PlayerState secondTarget = player(state, 3);
        secondTarget.victoryPoints = 6;
        secondTarget.publicVictoryPoints = 6;
        secondTarget.resources.put("GRAIN", 1);

        rules.applyAction(state, 1, playProgress("P-WEDDING", null, null, null, null));

        assertThat(state.phase).isEqualTo("WEDDING_GIVE");
        assertThat(state.pendingWeddingSeatNos).containsExactly(2, 3);

        rules.applyAction(state, 2, respondWedding(Map.of("ORE", 1), Map.of("PAPER", 1)));

        assertThat(state.phase).isEqualTo("WEDDING_GIVE");
        assertThat(state.pendingWeddingSeatNos).containsExactly(3);

        rules.applyAction(state, 3, respondWedding(Map.of("GRAIN", 1), Map.of()));

        assertThat(state.phase).isEqualTo("ACTION");
        assertThat(player.resources.get("ORE")).isEqualTo(1);
        assertThat(player.resources.get("GRAIN")).isEqualTo(1);
        assertThat(player.commodities.get("PAPER")).isEqualTo(1);
        assertThat(firstTarget.resources.get("ORE")).isZero();
        assertThat(firstTarget.commodities.get("PAPER")).isZero();
        assertThat(secondTarget.resources.get("GRAIN")).isZero();
    }

    @Test
    void progressWeddingBotTargetsGiveCardsAutomatically() {
        CatanRules rules = fixedDiceRules(3, 4, 4);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_CITIES_KNIGHTS, 3);
        state.botSeatNos = new ArrayList<>(List.of(2, 3));
        state.phase = "ACTION";
        state.activeSeatNo = 1;
        CatanRules.PlayerState player = player(state, 1);
        player.victoryPoints = 3;
        player.publicVictoryPoints = 3;
        player.progressCards.add(progress("P-WEDDING", "POLITICS", "WEDDING"));
        CatanRules.PlayerState firstTarget = player(state, 2);
        firstTarget.victoryPoints = 5;
        firstTarget.publicVictoryPoints = 5;
        firstTarget.resources.put("ORE", 1);
        firstTarget.commodities.put("PAPER", 1);
        CatanRules.PlayerState secondTarget = player(state, 3);
        secondTarget.victoryPoints = 6;
        secondTarget.publicVictoryPoints = 6;
        secondTarget.resources.put("GRAIN", 1);

        rules.applyAction(state, 1, playProgress("P-WEDDING", null, null, null, null));

        assertThat(state.phase).isEqualTo("ACTION");
        assertThat(state.pendingWeddingSeatNos).isEmpty();
        assertThat(player.resources.get("ORE") + player.resources.get("GRAIN")
                + player.commodities.get("PAPER")).isEqualTo(3);
        assertThat(firstTarget.resources.get("ORE") + firstTarget.commodities.get("PAPER")).isZero();
        assertThat(secondTarget.resources.get("GRAIN")).isZero();
        assertThat(state.events).extracting(event -> event.eventType)
                .contains("PROGRESS_WEDDING", "WEDDING_GIVE_CARDS");
    }

    @Test
    void progressSaboteurQueuesEqualOrHigherScoreOpponentsForDiscardThenResumesAction() {
        CatanRules rules = fixedDiceRules(3, 4, 4);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_CITIES_KNIGHTS, 3);
        state.phase = "ACTION";
        state.activeSeatNo = 1;
        CatanRules.PlayerState player = player(state, 1);
        player.victoryPoints = 4;
        player.progressCards.add(progress("P-SABOTEUR", "POLITICS", "SABOTEUR"));
        player(state, 2).victoryPoints = 4;
        player(state, 2).resources.put("BRICK", 2);
        player(state, 3).victoryPoints = 3;
        player(state, 3).resources.put("BRICK", 2);

        rules.applyAction(state, 1, playProgress("P-SABOTEUR", null, null, null, null));

        assertThat(state.phase).isEqualTo("DISCARD");
        assertThat(state.pendingDiscardSeatNos).containsExactly(2);

        rules.applyAction(state, 2, discard(Map.of("BRICK", 1)));

        assertThat(state.phase).isEqualTo("ACTION");
        assertThat(state.postDiscardPhase).isNull();
        assertThat(player(state, 2).resources.get("BRICK")).isEqualTo(1);
        assertThat(player(state, 3).resources.get("BRICK")).isEqualTo(2);
    }

    @Test
    void progressDeserterLetsVictimChooseKnightThenAttackerPlacesMatchingKnight() {
        CatanRules rules = fixedDiceRules(3, 4, 4);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_CITIES_KNIGHTS, 3);
        state.phase = "ACTION";
        state.activeSeatNo = 1;
        CatanRules.Edge road = state.edges.get(0);
        road.ownerSeatNo = 1;
        road.routeType = "ROAD";
        CatanRules.Vertex target = vertex(state, road.vertexAId);
        target.knightOwnerSeatNo = 2;
        target.knightLevel = 2;
        target.knightActive = true;
        player(state, 1).progressCards.add(progress("P-DESERTER", "POLITICS", "DESERTER"));
        player(state, 2).remainingKnights = 5;

        rules.applyAction(state, 1, playProgress("P-DESERTER", null, null, null, 2, null));

        assertThat(state.phase).isEqualTo("DESERTER_REMOVE");
        assertThat(state.pendingDeserterTargetSeatNo).isEqualTo(2);

        rules.applyAction(state, 2, action("REMOVE_DESERTER_KNIGHT", target.id, null, null, null, null));

        assertThat(target.knightOwnerSeatNo).isNull();
        assertThat(player(state, 2).remainingKnights).isEqualTo(6);
        assertThat(state.phase).isEqualTo("DESERTER_PLACE");
        assertThat(state.pendingDeserterKnightLevel).isEqualTo(2);
        assertThat(state.pendingDeserterKnightActive).isTrue();

        rules.applyAction(state, 1, action("PLACE_DESERTER_KNIGHT", target.id, null, null, null, null));

        assertThat(state.phase).isEqualTo("ACTION");
        assertThat(target.knightOwnerSeatNo).isEqualTo(1);
        assertThat(target.knightLevel).isEqualTo(2);
        assertThat(target.knightActive).isTrue();
        assertThat(player(state, 1).remainingKnights).isEqualTo(5);
        assertThat(state.pendingDeserterTargetSeatNo).isZero();
    }

    @Test
    void progressDeserterBotVictimRemovesKnightAutomatically() {
        CatanRules rules = fixedDiceRules(3, 4, 4);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_CITIES_KNIGHTS, 3);
        state.phase = "ACTION";
        state.activeSeatNo = 1;
        state.botSeatNos = new ArrayList<>(List.of(2));
        CatanRules.Edge road = state.edges.get(0);
        road.ownerSeatNo = 1;
        road.routeType = "ROAD";
        CatanRules.Vertex target = vertex(state, road.vertexAId);
        target.knightOwnerSeatNo = 2;
        target.knightLevel = 2;
        target.knightActive = true;
        player(state, 1).progressCards.add(progress("P-DESERTER", "POLITICS", "DESERTER"));
        player(state, 2).remainingKnights = 5;

        rules.applyAction(state, 1, playProgress("P-DESERTER", null, null, null, 2, null));

        assertThat(target.knightOwnerSeatNo).isNull();
        assertThat(player(state, 2).remainingKnights).isEqualTo(6);
        assertThat(state.phase).isEqualTo("DESERTER_PLACE");
        assertThat(state.pendingDeserterKnightLevel).isEqualTo(2);

        rules.applyAction(state, 1, action("PLACE_DESERTER_KNIGHT", target.id, null, null, null, null));

        assertThat(state.phase).isEqualTo("ACTION");
        assertThat(target.knightOwnerSeatNo).isEqualTo(1);
        assertThat(state.pendingDeserterTargetSeatNo).isZero();
    }

    @Test
    void progressDeserterSkipsPlacementWhenAttackerHasNoLegalKnightSlot() {
        CatanRules rules = fixedDiceRules(3, 4, 4);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_CITIES_KNIGHTS, 3);
        state.phase = "ACTION";
        state.activeSeatNo = 1;
        CatanRules.Vertex target = state.vertices.get(0);
        target.knightOwnerSeatNo = 2;
        target.knightLevel = 1;
        player(state, 1).progressCards.add(progress("P-DESERTER", "POLITICS", "DESERTER"));
        player(state, 2).remainingKnights = 5;

        rules.applyAction(state, 1, playProgress("P-DESERTER", null, null, null, 2, null));
        rules.applyAction(state, 2, action("REMOVE_DESERTER_KNIGHT", target.id, null, null, null, null));

        assertThat(state.phase).isEqualTo("ACTION");
        assertThat(target.knightOwnerSeatNo).isNull();
        assertThat(player(state, 2).remainingKnights).isEqualTo(6);
        assertThat(state.pendingDeserterTargetSeatNo).isZero();
    }

    @Test
    void progressIntrigueLetsTargetOwnerMoveDisplacedKnightThroughOwnRoute() {
        CatanRules rules = fixedDiceRules(3, 4, 4);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_CITIES_KNIGHTS, 3);
        CatanRules.Vertex source = state.vertices.stream()
                .filter(vertex -> vertex.edgeIds.size() >= 2)
                .findFirst()
                .orElseThrow();
        CatanRules.Edge attackerRoad = edge(state, source.edgeIds.get(0));
        CatanRules.Edge targetRoute = edge(state, source.edgeIds.get(1));
        CatanRules.Vertex destination = vertex(state, targetRoute.vertexAId == source.id ? targetRoute.vertexBId : targetRoute.vertexAId);
        attackerRoad.ownerSeatNo = 1;
        attackerRoad.routeType = "ROAD";
        targetRoute.ownerSeatNo = 2;
        targetRoute.routeType = "ROAD";
        source.knightOwnerSeatNo = 2;
        source.knightLevel = 2;
        source.knightActive = true;
        state.phase = "ACTION";
        state.activeSeatNo = 1;
        player(state, 1).progressCards.add(progress("P-INTRIGUE", "POLITICS", "INTRIGUE"));

        rules.applyAction(state, 1, playProgress("P-INTRIGUE", source.id, null, null, null));

        assertThat(state.phase).isEqualTo("INTRIGUE_MOVE");
        assertThat(source.knightOwnerSeatNo).isNull();
        assertThat(state.pendingIntrigueTargetSeatNo).isEqualTo(2);

        rules.applyAction(state, 2, action("MOVE_INTRIGUE_KNIGHT", destination.id, null, null, null, null));

        assertThat(state.phase).isEqualTo("ACTION");
        assertThat(destination.knightOwnerSeatNo).isEqualTo(2);
        assertThat(destination.knightLevel).isEqualTo(2);
        assertThat(destination.knightActive).isTrue();
        assertThat(state.pendingIntrigueTargetSeatNo).isZero();
    }

    @Test
    void progressIntrigueBotTargetMovesDisplacedKnightAutomatically() {
        CatanRules rules = fixedDiceRules(3, 4, 4);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_CITIES_KNIGHTS, 3);
        CatanRules.Vertex source = state.vertices.stream()
                .filter(vertex -> vertex.edgeIds.size() >= 2)
                .findFirst()
                .orElseThrow();
        CatanRules.Edge attackerRoad = edge(state, source.edgeIds.get(0));
        CatanRules.Edge targetRoute = edge(state, source.edgeIds.get(1));
        CatanRules.Vertex destination = vertex(state, targetRoute.vertexAId == source.id ? targetRoute.vertexBId : targetRoute.vertexAId);
        attackerRoad.ownerSeatNo = 1;
        attackerRoad.routeType = "ROAD";
        targetRoute.ownerSeatNo = 2;
        targetRoute.routeType = "ROAD";
        source.knightOwnerSeatNo = 2;
        source.knightLevel = 2;
        source.knightActive = true;
        state.phase = "ACTION";
        state.activeSeatNo = 1;
        state.botSeatNos = new ArrayList<>(List.of(2));
        player(state, 1).progressCards.add(progress("P-INTRIGUE", "POLITICS", "INTRIGUE"));

        rules.applyAction(state, 1, playProgress("P-INTRIGUE", source.id, null, null, null));

        assertThat(state.phase).isEqualTo("ACTION");
        assertThat(source.knightOwnerSeatNo).isNull();
        assertThat(destination.knightOwnerSeatNo).isEqualTo(2);
        assertThat(state.pendingIntrigueTargetSeatNo).isZero();
    }

    @Test
    void progressIntrigueRemovesDisplacedKnightWhenNoLegalDestinationExists() {
        CatanRules rules = fixedDiceRules(3, 4, 4);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_CITIES_KNIGHTS, 3);
        CatanRules.Edge attackerRoad = state.edges.get(0);
        CatanRules.Vertex source = vertex(state, attackerRoad.vertexAId);
        attackerRoad.ownerSeatNo = 1;
        attackerRoad.routeType = "ROAD";
        source.knightOwnerSeatNo = 2;
        source.knightLevel = 1;
        state.phase = "ACTION";
        state.activeSeatNo = 1;
        player(state, 1).progressCards.add(progress("P-INTRIGUE", "POLITICS", "INTRIGUE"));
        player(state, 2).remainingKnights = 5;

        rules.applyAction(state, 1, playProgress("P-INTRIGUE", source.id, null, null, null));

        assertThat(state.phase).isEqualTo("ACTION");
        assertThat(source.knightOwnerSeatNo).isNull();
        assertThat(player(state, 2).remainingKnights).isEqualTo(6);
    }

    @Test
    void cityImprovementsCanAwardMetropolisPoints() {
        CatanRules rules = fixedDiceRules(3, 4);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_CITIES_KNIGHTS, 3);
        state.phase = "ACTION";
        state.activeSeatNo = 1;
        state.turnNo = 1;
        state.turnNo = 1;
        CatanRules.Vertex city = state.vertices.get(0);
        city.ownerSeatNo = 1;
        city.buildingType = "CITY";
        CatanRules.PlayerState player = player(state, 1);
        player.commodities.put("PAPER", 10);

        for (int i = 0; i < 4; i++) {
            rules.applyAction(state, 1, commoditiesAction("BUILD_CITY_IMPROVEMENT", null, "SCIENCE", null));
        }

        assertThat(player.cityImprovements.get("SCIENCE")).isEqualTo(4);
        assertThat(player.metropolisTypes).contains("SCIENCE");
        assertThat(player.victoryPoints).isEqualTo(4);
    }

    @Test
    void citiesKnightsCanBuildActivateAndPromoteKnight() {
        CatanRules rules = fixedDiceRules(3, 4);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_CITIES_KNIGHTS, 3);
        state.phase = "ACTION";
        state.activeSeatNo = 1;
        state.turnNo = 1;
        CatanRules.Vertex vertex = state.vertices.get(0);
        CatanRules.Edge edge = edge(state, vertex.edgeIds.get(0));
        edge.ownerSeatNo = 1;
        edge.routeType = "ROAD";
        CatanRules.PlayerState player = player(state, 1);
        player.resources.put("ORE", 2);
        player.resources.put("WOOL", 2);
        player.resources.put("GRAIN", 1);

        rules.applyAction(state, 1, action("BUILD_KNIGHT", vertex.id, null, null, null, null));
        rules.applyAction(state, 1, action("ACTIVATE_KNIGHT", vertex.id, null, null, null, null));
        rules.applyAction(state, 1, action("PROMOTE_KNIGHT", vertex.id, null, null, null, null));

        assertThat(vertex.knightOwnerSeatNo).isEqualTo(1);
        assertThat(vertex.knightActive).isTrue();
        assertThat(vertex.knightLevel).isEqualTo(2);
    }

    @Test
    void citiesKnightsRequiresFortressToPromoteStrongKnightToMightyKnight() {
        CatanRules rules = fixedDiceRules(3, 4);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_CITIES_KNIGHTS, 3);
        state.phase = "ACTION";
        state.activeSeatNo = 1;
        state.turnNo = 1;
        CatanRules.Vertex vertex = state.vertices.get(0);
        vertex.knightOwnerSeatNo = 1;
        vertex.knightLevel = 2;
        player(state, 1).resources.put("ORE", 2);
        player(state, 1).resources.put("WOOL", 2);

        assertThrows(BusinessLogicException.class,
                () -> rules.applyAction(state, 1, action("PROMOTE_KNIGHT", vertex.id, null, null, null, null)));

        assertThat(vertex.knightLevel).isEqualTo(2);

        player(state, 1).cityImprovements.put("POLITICS", 3);
        rules.applyAction(state, 1, action("PROMOTE_KNIGHT", vertex.id, null, null, null, null));

        assertThat(vertex.knightLevel).isEqualTo(3);
    }

    @Test
    void citiesKnightsActiveKnightCanMoveAlongRoadNetworkOnLaterTurn() {
        CatanRules rules = fixedDiceRules(3, 4);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_CITIES_KNIGHTS, 3);
        state.phase = "ACTION";
        state.activeSeatNo = 1;
        state.turnNo = 3;
        CatanRules.Vertex source = state.vertices.stream()
                .filter(vertex -> !vertex.edgeIds.isEmpty())
                .findFirst()
                .orElseThrow();
        CatanRules.Edge road = edge(state, source.edgeIds.get(0));
        CatanRules.Vertex destination = vertex(state, road.vertexAId == source.id ? road.vertexBId : road.vertexAId);
        road.ownerSeatNo = 1;
        road.routeType = "ROAD";
        source.knightOwnerSeatNo = 1;
        source.knightLevel = 1;
        source.knightActive = true;
        source.knightActivatedTurnNo = 2;

        rules.applyAction(state, 1, actionWithTargetVertex("MOVE_KNIGHT", source.id, destination.id));

        assertThat(source.knightOwnerSeatNo).isNull();
        assertThat(destination.knightOwnerSeatNo).isEqualTo(1);
        assertThat(destination.knightLevel).isEqualTo(1);
        assertThat(destination.knightActive).isFalse();
        assertThat(state.phase).isEqualTo("ACTION");
    }

    @Test
    void citiesKnightsStrongerKnightDisplacesWeakerKnight() {
        CatanRules rules = fixedDiceRules(3, 4);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_CITIES_KNIGHTS, 3);
        state.phase = "ACTION";
        state.activeSeatNo = 1;
        state.turnNo = 3;
        CatanRules.Vertex target = state.vertices.stream()
                .filter(vertex -> vertex.edgeIds.size() >= 2)
                .findFirst()
                .orElseThrow();
        CatanRules.Edge attackRoad = edge(state, target.edgeIds.get(0));
        CatanRules.Edge escapeRoad = edge(state, target.edgeIds.get(1));
        CatanRules.Vertex source = vertex(state, attackRoad.vertexAId == target.id ? attackRoad.vertexBId : attackRoad.vertexAId);
        CatanRules.Vertex escape = vertex(state, escapeRoad.vertexAId == target.id ? escapeRoad.vertexBId : escapeRoad.vertexAId);
        attackRoad.ownerSeatNo = 1;
        attackRoad.routeType = "ROAD";
        escapeRoad.ownerSeatNo = 2;
        escapeRoad.routeType = "ROAD";
        source.knightOwnerSeatNo = 1;
        source.knightLevel = 2;
        source.knightActive = true;
        source.knightActivatedTurnNo = 2;
        target.knightOwnerSeatNo = 2;
        target.knightLevel = 1;
        target.knightActive = true;
        target.knightActivatedTurnNo = 1;

        rules.applyAction(state, 1, actionWithTargetVertex("MOVE_KNIGHT", source.id, target.id));

        assertThat(target.knightOwnerSeatNo).isEqualTo(1);
        assertThat(target.knightLevel).isEqualTo(2);
        assertThat(target.knightActive).isFalse();
        assertThat(state.phase).isEqualTo("DISPLACED_KNIGHT_MOVE");
        assertThat(state.pendingDisplacedKnightTargetSeatNo).isEqualTo(2);

        rules.applyAction(state, 2, action("MOVE_DISPLACED_KNIGHT", escape.id, null, null, null, null));

        assertThat(escape.knightOwnerSeatNo).isEqualTo(2);
        assertThat(escape.knightLevel).isEqualTo(1);
        assertThat(escape.knightActive).isTrue();
        assertThat(escape.knightActivatedTurnNo).isEqualTo(state.turnNo);
        assertThat(state.phase).isEqualTo("ACTION");
    }

    @Test
    void citiesKnightsBotDisplacedKnightMovesAutomatically() {
        CatanRules rules = fixedDiceRules(3, 4);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_CITIES_KNIGHTS, 3);
        state.phase = "ACTION";
        state.activeSeatNo = 1;
        state.turnNo = 3;
        state.botSeatNos = new ArrayList<>(List.of(2));
        CatanRules.Vertex target = state.vertices.stream()
                .filter(vertex -> vertex.edgeIds.size() >= 2)
                .findFirst()
                .orElseThrow();
        CatanRules.Edge attackRoad = edge(state, target.edgeIds.get(0));
        CatanRules.Edge escapeRoad = edge(state, target.edgeIds.get(1));
        CatanRules.Vertex source = vertex(state, attackRoad.vertexAId == target.id ? attackRoad.vertexBId : attackRoad.vertexAId);
        CatanRules.Vertex escape = vertex(state, escapeRoad.vertexAId == target.id ? escapeRoad.vertexBId : escapeRoad.vertexAId);
        attackRoad.ownerSeatNo = 1;
        attackRoad.routeType = "ROAD";
        escapeRoad.ownerSeatNo = 2;
        escapeRoad.routeType = "ROAD";
        source.knightOwnerSeatNo = 1;
        source.knightLevel = 2;
        source.knightActive = true;
        source.knightActivatedTurnNo = 2;
        target.knightOwnerSeatNo = 2;
        target.knightLevel = 1;
        target.knightActive = true;
        target.knightActivatedTurnNo = 1;

        rules.applyAction(state, 1, actionWithTargetVertex("MOVE_KNIGHT", source.id, target.id));

        assertThat(state.phase).isEqualTo("ACTION");
        assertThat(target.knightOwnerSeatNo).isEqualTo(1);
        assertThat(escape.knightOwnerSeatNo).isEqualTo(2);
        assertThat(state.pendingDisplacedKnightTargetSeatNo).isZero();
    }

    @Test
    void citiesKnightsKnightCannotMoveOnActivationTurn() {
        CatanRules rules = fixedDiceRules(3, 4);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_CITIES_KNIGHTS, 3);
        state.phase = "ACTION";
        state.activeSeatNo = 1;
        state.turnNo = 3;
        CatanRules.Vertex source = state.vertices.stream()
                .filter(vertex -> !vertex.edgeIds.isEmpty())
                .findFirst()
                .orElseThrow();
        CatanRules.Edge road = edge(state, source.edgeIds.get(0));
        CatanRules.Vertex destination = vertex(state, road.vertexAId == source.id ? road.vertexBId : road.vertexAId);
        road.ownerSeatNo = 1;
        road.routeType = "ROAD";
        source.knightOwnerSeatNo = 1;
        source.knightLevel = 1;
        source.knightActive = true;
        source.knightActivatedTurnNo = state.turnNo;

        assertThrows(BusinessLogicException.class,
                () -> rules.applyAction(state, 1, actionWithTargetVertex("MOVE_KNIGHT", source.id, destination.id)));

        assertThat(source.knightOwnerSeatNo).isEqualTo(1);
        assertThat(destination.knightOwnerSeatNo).isNull();
    }

    @Test
    void citiesKnightsActiveKnightCanChaseAwayRobberOnLaterTurn() {
        CatanRules rules = fixedDiceRules(3, 4);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_CITIES_KNIGHTS, 3);
        state.phase = "ACTION";
        state.activeSeatNo = 1;
        state.turnNo = 3;
        state.barbarianAttacks = 1;
        CatanRules.Vertex knight = vertex(state, hex(state, state.robberHexId).vertexIds.get(0));
        knight.knightOwnerSeatNo = 1;
        knight.knightLevel = 1;
        knight.knightActive = true;
        knight.knightActivatedTurnNo = 2;
        CatanRules.Hex destination = landHexOtherThanRobber(state);
        CatanRules.Vertex victimVertex = destination.vertexIds.stream()
                .map(vertexId -> vertex(state, vertexId))
                .filter(vertex -> vertex.id != knight.id)
                .findFirst()
                .orElseThrow();
        victimVertex.ownerSeatNo = 2;
        victimVertex.buildingType = "SETTLEMENT";
        player(state, 2).resources.put("ORE", 1);

        rules.applyAction(state, 1, actionWithTargetSeat("CHASE_ROBBER_WITH_KNIGHT", knight.id, null, destination.id, 2, null, null));

        assertThat(state.robberHexId).isEqualTo(destination.id);
        assertThat(knight.knightActive).isFalse();
        assertThat(player(state, 1).resources.get("ORE")).isEqualTo(1);
        assertThat(player(state, 2).resources.get("ORE")).isZero();
        assertThat(state.events).extracting(event -> event.eventType).contains("CHASE_ROBBER_WITH_KNIGHT");
    }

    @Test
    void citiesKnightsKnightCannotChaseRobberOnActivationTurn() {
        CatanRules rules = fixedDiceRules(3, 4);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_CITIES_KNIGHTS, 3);
        state.phase = "ACTION";
        state.activeSeatNo = 1;
        state.turnNo = 3;
        state.barbarianAttacks = 1;
        CatanRules.Vertex knight = vertex(state, hex(state, state.robberHexId).vertexIds.get(0));
        knight.knightOwnerSeatNo = 1;
        knight.knightLevel = 1;
        knight.knightActive = true;
        knight.knightActivatedTurnNo = state.turnNo;
        CatanRules.Hex destination = landHexOtherThanRobber(state);

        assertThrows(BusinessLogicException.class,
                () -> rules.applyAction(state, 1, actionWithTargetSeat("CHASE_ROBBER_WITH_KNIGHT", knight.id, null, destination.id, null, null, null)));

        assertThat(state.robberHexId).isNotEqualTo(destination.id);
        assertThat(knight.knightActive).isTrue();
    }

    @Test
    void barbarianRaidDowngradesWeakestCityWhenKnightsAreInsufficient() {
        CatanRules rules = fixedDiceRules(2, 3, 1);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_CITIES_KNIGHTS, 3);
        state.phase = "ROLL";
        state.activeSeatNo = 1;
        state.barbarianPosition = state.barbarianTrackLength - 1;
        CatanRules.Vertex city = state.vertices.get(0);
        city.ownerSeatNo = 1;
        city.buildingType = "CITY";

        rules.applyAction(state, 1, action("ROLL_DICE", null, null, null, null, null));

        assertThat(city.buildingType).isEqualTo("SETTLEMENT");
        assertThat(state.barbarianPosition).isZero();
        assertThat(state.barbarianAttacks).isEqualTo(1);
    }

    @Test
    void barbarianDefenseTieLetsDefendersChooseProgressCards() {
        CatanRules rules = fixedDiceRules(2, 3, 1);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_CITIES_KNIGHTS, 3);
        state.phase = "ROLL";
        state.activeSeatNo = 1;
        state.barbarianPosition = state.barbarianTrackLength - 1;
        CatanRules.Vertex firstCity = state.vertices.get(0);
        CatanRules.Vertex secondCity = state.vertices.get(1);
        CatanRules.Vertex firstKnight = state.vertices.get(2);
        CatanRules.Vertex secondKnight = state.vertices.get(3);
        firstCity.ownerSeatNo = 1;
        firstCity.buildingType = "CITY";
        secondCity.ownerSeatNo = 2;
        secondCity.buildingType = "CITY";
        firstKnight.knightOwnerSeatNo = 1;
        firstKnight.knightLevel = 1;
        firstKnight.knightActive = true;
        secondKnight.knightOwnerSeatNo = 2;
        secondKnight.knightLevel = 1;
        secondKnight.knightActive = true;
        state.progressDecksByType.put("SCIENCE", new ArrayList<>(List.of(progress("P-SCIENCE", "SCIENCE", "ENGINEER"))));
        state.progressDecksByType.put("TRADE", new ArrayList<>(List.of(progress("P-TRADE", "TRADE", "MERCHANT"))));

        rules.applyAction(state, 1, action("ROLL_DICE", null, null, null, null, null));

        assertThat(state.phase).isEqualTo("DEFENDER_PROGRESS_CHOICE");
        assertThat(state.pendingDefenderProgressSeatNos).containsExactly(1, 2);
        assertThat(player(state, 1).defenderPoints).isZero();
        assertThat(player(state, 2).defenderPoints).isZero();

        rules.applyAction(state, 1, commoditiesAction("CHOOSE_DEFENDER_PROGRESS_CARD", null, "SCIENCE", null));

        assertThat(player(state, 1).progressCards).extracting(card -> card.type).containsExactly("ENGINEER");
        assertThat(state.phase).isEqualTo("DEFENDER_PROGRESS_CHOICE");
        assertThat(state.pendingDefenderProgressSeatNos).containsExactly(2);

        rules.applyAction(state, 2, commoditiesAction("CHOOSE_DEFENDER_PROGRESS_CARD", null, "TRADE", null));

        assertThat(player(state, 2).progressCards).extracting(card -> card.type).containsExactly("MERCHANT");
        assertThat(state.pendingDefenderProgressSeatNos).isEmpty();
        assertThat(state.phase).isEqualTo("ACTION");
        assertThat(state.events).extracting(event -> event.eventType).contains("DEFENDER_PROGRESS_AVAILABLE", "CHOOSE_DEFENDER_PROGRESS_CARD");
    }

    @Test
    void barbarianDefenseTieLetsBotDefenderChooseProgressCardAutomatically() {
        CatanRules rules = fixedDiceRules(2, 3, 1);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_CITIES_KNIGHTS, 3);
        state.botSeatNos = new ArrayList<>(List.of(2));
        state.phase = "ROLL";
        state.activeSeatNo = 1;
        state.barbarianPosition = state.barbarianTrackLength - 1;
        CatanRules.Vertex firstCity = state.vertices.get(0);
        CatanRules.Vertex secondCity = state.vertices.get(1);
        CatanRules.Vertex firstKnight = state.vertices.get(2);
        CatanRules.Vertex secondKnight = state.vertices.get(3);
        firstCity.ownerSeatNo = 1;
        firstCity.buildingType = "CITY";
        secondCity.ownerSeatNo = 2;
        secondCity.buildingType = "CITY";
        firstKnight.knightOwnerSeatNo = 1;
        firstKnight.knightLevel = 1;
        firstKnight.knightActive = true;
        secondKnight.knightOwnerSeatNo = 2;
        secondKnight.knightLevel = 1;
        secondKnight.knightActive = true;
        state.progressDecksByType.put("SCIENCE", new ArrayList<>(List.of(progress("P-SCIENCE", "SCIENCE", "ENGINEER"))));
        state.progressDecksByType.put("TRADE", new ArrayList<>(List.of(progress("P-TRADE", "TRADE", "MERCHANT"))));
        state.progressDecksByType.put("POLITICS", new ArrayList<>(List.of(progress("P-POLITICS", "POLITICS", "SPY"))));

        rules.applyAction(state, 1, action("ROLL_DICE", null, null, null, null, null));

        assertThat(state.phase).isEqualTo("DEFENDER_PROGRESS_CHOICE");
        assertThat(state.pendingDefenderProgressSeatNos).containsExactly(1);
        assertThat(player(state, 2).progressCards).hasSize(1);

        rules.applyAction(state, 1, commoditiesAction("CHOOSE_DEFENDER_PROGRESS_CARD", null, "SCIENCE", null));

        assertThat(state.pendingDefenderProgressSeatNos).isEmpty();
        assertThat(state.phase).isEqualTo("ACTION");
        assertThat(player(state, 1).progressCards).extracting(card -> card.type).containsExactly("ENGINEER");
        assertThat(state.events).extracting(event -> event.eventType)
                .contains("DEFENDER_PROGRESS_AVAILABLE", "CHOOSE_DEFENDER_PROGRESS_CARD");
    }

    @Test
    void barbarianRaidDowngradesAllTiedWeakestCityOwners() {
        CatanRules rules = fixedDiceRules(2, 3, 1);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_CITIES_KNIGHTS, 3);
        state.phase = "ROLL";
        state.activeSeatNo = 1;
        state.barbarianPosition = state.barbarianTrackLength - 1;
        CatanRules.Vertex firstCity = state.vertices.get(0);
        CatanRules.Vertex secondCity = state.vertices.get(1);
        CatanRules.Vertex defendedCity = state.vertices.get(2);
        CatanRules.Vertex knight = state.vertices.get(3);
        firstCity.ownerSeatNo = 1;
        firstCity.buildingType = "CITY";
        secondCity.ownerSeatNo = 2;
        secondCity.buildingType = "CITY";
        defendedCity.ownerSeatNo = 3;
        defendedCity.buildingType = "CITY";
        knight.knightOwnerSeatNo = 3;
        knight.knightLevel = 1;
        knight.knightActive = true;

        rules.applyAction(state, 1, action("ROLL_DICE", null, null, null, null, null));

        assertThat(firstCity.buildingType).isEqualTo("SETTLEMENT");
        assertThat(secondCity.buildingType).isEqualTo("SETTLEMENT");
        assertThat(defendedCity.buildingType).isEqualTo("CITY");
    }

    @Test
    void barbarianRaidSkipsMetropolisOnlyPlayerAndPillagesNextWeakest() {
        CatanRules rules = fixedDiceRules(2, 3, 1);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_CITIES_KNIGHTS, 3);
        state.phase = "ROLL";
        state.activeSeatNo = 1;
        state.barbarianPosition = state.barbarianTrackLength - 1;
        CatanRules.Vertex metropolis = state.vertices.get(0);
        CatanRules.Vertex secondCity = state.vertices.get(1);
        CatanRules.Vertex thirdCity = state.vertices.get(2);
        CatanRules.Vertex secondKnight = state.vertices.get(3);
        CatanRules.Vertex thirdKnight = state.vertices.get(4);
        metropolis.ownerSeatNo = 1;
        metropolis.buildingType = "CITY";
        secondCity.ownerSeatNo = 2;
        secondCity.buildingType = "CITY";
        thirdCity.ownerSeatNo = 3;
        thirdCity.buildingType = "CITY";
        player(state, 1).metropolisTypes.add("SCIENCE");
        state.metropolisSeatNosByType.put("SCIENCE", 1);
        secondKnight.knightOwnerSeatNo = 2;
        secondKnight.knightLevel = 1;
        secondKnight.knightActive = true;
        thirdKnight.knightOwnerSeatNo = 3;
        thirdKnight.knightLevel = 1;
        thirdKnight.knightActive = true;

        rules.applyAction(state, 1, action("ROLL_DICE", null, null, null, null, null));

        assertThat(metropolis.buildingType).isEqualTo("CITY");
        assertThat(secondCity.buildingType).isEqualTo("SETTLEMENT");
        assertThat(thirdCity.buildingType).isEqualTo("SETTLEMENT");
    }

    @Test
    void barbarianStrengthCountsMetropolisAsCityWithoutExtraStrength() {
        CatanRules rules = fixedDiceRules(2, 3, 1);
        CatanRules.State state = rules.newGame(TabletopGameVariant.CATAN_CITIES_KNIGHTS, 3);
        state.phase = "ROLL";
        state.activeSeatNo = 1;
        state.barbarianPosition = state.barbarianTrackLength - 1;
        CatanRules.Vertex metropolis = state.vertices.get(0);
        CatanRules.Vertex city = state.vertices.get(1);
        CatanRules.Vertex knight = state.vertices.get(2);
        metropolis.ownerSeatNo = 1;
        metropolis.buildingType = "CITY";
        city.ownerSeatNo = 2;
        city.buildingType = "CITY";
        player(state, 1).metropolisTypes.add("SCIENCE");
        state.metropolisSeatNosByType.put("SCIENCE", 1);
        knight.knightOwnerSeatNo = 1;
        knight.knightLevel = 2;
        knight.knightActive = true;

        rules.applyAction(state, 1, action("ROLL_DICE", null, null, null, null, null));

        assertThat(metropolis.buildingType).isEqualTo("CITY");
        assertThat(city.buildingType).isEqualTo("CITY");
        assertThat(state.events).extracting(event -> event.eventType).contains("BARBARIAN_DEFENDED");
    }

    private void setupAtFirstLegalSpot(CatanRules rules, CatanRules.State state, int seatNo) {
        if (state.setupStepIndex >= state.playerCount && setupAtFirstLegalSpot(rules, state, seatNo, true)) {
            return;
        }
        if (setupAtFirstLegalSpot(rules, state, seatNo, false)) {
            return;
        }
        throw new AssertionError("No legal setup spot");
    }

    private boolean setupAtFirstLegalSpot(CatanRules rules, CatanRules.State state, int seatNo, boolean requireStartingResource) {
        for (CatanRules.Vertex vertex : state.vertices) {
            if (vertex.ownerSeatNo != null) {
                continue;
            }
            if (requireStartingResource && !hasStartingResourceHex(state, vertex)) {
                continue;
            }
            for (Integer edgeId : vertex.edgeIds) {
                CatanRules.Edge edge = edge(state, edgeId);
                if (edge.ownerSeatNo != null) {
                    continue;
                }
                try {
                    rules.applyAction(state, seatNo, action("SETUP_BUILD", vertex.id, edge.id, null, null, null));
                    return true;
                } catch (BusinessLogicException ignored) {
                }
            }
        }
        return false;
    }

    private boolean hasStartingResourceHex(CatanRules.State state, CatanRules.Vertex vertex) {
        return vertex.hexIds.stream()
                .map(hexId -> hex(state, hexId))
                .anyMatch(hex -> List.of("FOREST", "PASTURE", "FIELD", "HILL", "MOUNTAIN").contains(hex.terrain));
    }

    private CatanRules fixedDiceRules(int... values) {
        AtomicInteger index = new AtomicInteger();
        return new CatanRules(() -> values[Math.min(index.getAndIncrement(), values.length - 1)]);
    }

    private CatanRules.State emptyCatanStateWithPlayers(int playerCount) {
        CatanRules.State state = new CatanRules.State();
        state.game = "CATAN";
        state.variantCode = "BASE";
        state.playerCount = playerCount;
        for (int seatNo = 1; seatNo <= playerCount; seatNo++) {
            CatanRules.PlayerState player = new CatanRules.PlayerState();
            player.seatNo = seatNo;
            state.players.add(player);
        }
        return state;
    }

    private CatanRules.State actionStateWithPlayers(int playerCount) {
        CatanRules.State state = emptyCatanStateWithPlayers(playerCount);
        state.phase = "ACTION";
        state.activeSeatNo = 1;
        state.turnNo = 1;
        state.winningPoints = 10;
        return state;
    }

    private CatanRules.State actionBaseGame(int playerCount) {
        CatanRules.State state = new CatanRules().newGame(TabletopGameVariant.CATAN_BASE, playerCount);
        state.phase = "ACTION";
        state.activeSeatNo = 1;
        state.turnNo = 1;
        return state;
    }

    private CatanRules.Vertex addOwnedProductionVertex(CatanRules.State state,
                                                       int seatNo,
                                                       List<String> terrains,
                                                       List<Integer> numbers) {
        CatanRules.Vertex vertex = addResourceVertex(state, terrains, numbers);
        vertex.ownerSeatNo = seatNo;
        vertex.buildingType = "SETTLEMENT";
        return vertex;
    }

    private CatanRules.Vertex addBotSettlementTarget(CatanRules.State state,
                                                    int seatNo,
                                                    List<String> terrains,
                                                    List<Integer> numbers) {
        CatanRules.Vertex target = addResourceVertex(state, terrains, numbers);
        CatanRules.Vertex anchor = new CatanRules.Vertex();
        anchor.id = nextVertexId(state);
        state.vertices.add(anchor);
        CatanRules.Edge road = new CatanRules.Edge();
        road.id = nextEdgeId(state);
        road.vertexAId = target.id;
        road.vertexBId = anchor.id;
        road.ownerSeatNo = seatNo;
        road.routeType = "ROAD";
        road.hexIds.addAll(target.hexIds);
        state.edges.add(road);
        target.edgeIds.add(road.id);
        anchor.edgeIds.add(road.id);
        target.adjacentVertexIds.add(anchor.id);
        anchor.adjacentVertexIds.add(target.id);
        for (Integer hexId : target.hexIds) {
            hex(state, hexId).edgeIds.add(road.id);
        }
        return target;
    }

    private CatanRules.Vertex addResourceVertex(CatanRules.State state,
                                                List<String> terrains,
                                                List<Integer> numbers) {
        CatanRules.Vertex vertex = new CatanRules.Vertex();
        vertex.id = nextVertexId(state);
        state.vertices.add(vertex);
        for (int index = 0; index < terrains.size(); index++) {
            CatanRules.Hex hex = new CatanRules.Hex();
            hex.id = nextHexId(state);
            hex.terrain = terrains.get(index);
            hex.numberToken = numbers.get(index);
            hex.islandId = 1;
            hex.vertexIds.add(vertex.id);
            state.hexes.add(hex);
            vertex.hexIds.add(hex.id);
        }
        return vertex;
    }

    private void addAqueductChoice(CatanRules.State state, int seatNo) {
        CatanRules.AqueductChoice choice = new CatanRules.AqueductChoice();
        choice.choiceNo = state.pendingAqueductChoices.size() + 1;
        choice.seatNo = seatNo;
        state.pendingAqueductChoices.add(choice);
    }

    private int nextHexId(CatanRules.State state) {
        return state.hexes.stream().mapToInt(hex -> hex.id).max().orElse(0) + 1;
    }

    private int nextVertexId(CatanRules.State state) {
        return state.vertices.stream().mapToInt(vertex -> vertex.id).max().orElse(0) + 1;
    }

    private int nextEdgeId(CatanRules.State state) {
        return state.edges.stream().mapToInt(edge -> edge.id).max().orElse(0) + 1;
    }

    private void addOwnedRoadPath(CatanRules.State state, int seatNo, int firstVertexId, int length) {
        for (int offset = 0; offset <= length; offset++) {
            CatanRules.Vertex vertex = new CatanRules.Vertex();
            vertex.id = firstVertexId + offset;
            state.vertices.add(vertex);
        }
        for (int offset = 0; offset < length; offset++) {
            CatanRules.Edge edge = new CatanRules.Edge();
            edge.id = state.edges.size() + 1;
            edge.vertexAId = firstVertexId + offset;
            edge.vertexBId = firstVertexId + offset + 1;
            edge.ownerSeatNo = seatNo;
            edge.routeType = "ROAD";
            state.edges.add(edge);
            CatanRules.Vertex a = vertex(state, edge.vertexAId);
            CatanRules.Vertex b = vertex(state, edge.vertexBId);
            a.edgeIds.add(edge.id);
            b.edgeIds.add(edge.id);
            a.adjacentVertexIds.add(b.id);
            b.adjacentVertexIds.add(a.id);
        }
    }

    private void addOpenEdge(CatanRules.State state, int vertexAId, int vertexBId) {
        if (state.vertices.stream().noneMatch(vertex -> vertex.id == vertexAId)) {
            CatanRules.Vertex vertex = new CatanRules.Vertex();
            vertex.id = vertexAId;
            state.vertices.add(vertex);
        }
        if (state.vertices.stream().noneMatch(vertex -> vertex.id == vertexBId)) {
            CatanRules.Vertex vertex = new CatanRules.Vertex();
            vertex.id = vertexBId;
            state.vertices.add(vertex);
        }
        CatanRules.Edge edge = new CatanRules.Edge();
        edge.id = state.edges.size() + 1;
        edge.vertexAId = vertexAId;
        edge.vertexBId = vertexBId;
        state.edges.add(edge);
        CatanRules.Vertex a = vertex(state, vertexAId);
        CatanRules.Vertex b = vertex(state, vertexBId);
        a.edgeIds.add(edge.id);
        b.edgeIds.add(edge.id);
        a.adjacentVertexIds.add(b.id);
        b.adjacentVertexIds.add(a.id);
    }

    private void invokeRefreshLongestRoad(CatanRules rules, CatanRules.State state) throws Exception {
        java.lang.reflect.Method method = CatanRules.class.getDeclaredMethod("refreshLongestRoad", CatanRules.State.class);
        method.setAccessible(true);
        method.invoke(rules, state);
    }

    private void invokeRefreshLargestArmy(CatanRules rules, CatanRules.State state) throws Exception {
        java.lang.reflect.Method method = CatanRules.class.getDeclaredMethod("refreshLargestArmy", CatanRules.State.class);
        method.setAccessible(true);
        method.invoke(rules, state);
    }

    private List<String> adjacentRedNumberPairs(CatanRules.State state) {
        List<String> pairs = new ArrayList<>();
        for (CatanRules.Hex hex : state.hexes) {
            if (!redNumber(hex.numberToken)) {
                continue;
            }
            for (Integer edgeId : hex.edgeIds) {
                CatanRules.Edge edge = edge(state, edgeId);
                for (Integer neighborHexId : edge.hexIds) {
                    if (neighborHexId <= hex.id) {
                        continue;
                    }
                    CatanRules.Hex neighbor = hex(state, neighborHexId);
                    if (redNumber(neighbor.numberToken)) {
                        pairs.add(hex.id + "-" + neighbor.id);
                    }
                }
            }
        }
        return pairs;
    }

    private boolean redNumber(Integer token) {
        return token != null && (token == 6 || token == 8);
    }

    private CatanRules.PlayerState player(CatanRules.State state, int seatNo) {
        return state.players.stream().filter(player -> player.seatNo == seatNo).findFirst().orElseThrow();
    }

    private CatanRules.Vertex vertex(CatanRules.State state, int vertexId) {
        return state.vertices.stream().filter(vertex -> vertex.id == vertexId).findFirst().orElseThrow();
    }

    private CatanRules.Edge edge(CatanRules.State state, int edgeId) {
        return state.edges.stream().filter(edge -> edge.id == edgeId).findFirst().orElseThrow();
    }

    private CatanRules.Hex hex(CatanRules.State state, int hexId) {
        return state.hexes.stream().filter(hex -> hex.id == hexId).findFirst().orElseThrow();
    }

    private CatanRules.Hex missionHex(CatanRules.State state, String missionType) {
        CatanRules.Hex mission = state.hexes.stream()
                .filter(candidate -> missionType.equals(candidate.missionType))
                .findFirst()
                .orElseThrow();
        mission.discovered = true;
        return mission;
    }

    private CatanRules.Hex spiceAdvantageHex(CatanRules.State state, String advantageType) {
        CatanRules.Hex mission = state.hexes.stream()
                .filter(candidate -> "SPICE".equals(candidate.missionType))
                .filter(candidate -> advantageType.equals(candidate.spiceAdvantageType))
                .findFirst()
                .orElseThrow();
        mission.discovered = true;
        return mission;
    }

    private CatanRules.Edge missionWaterEdge(CatanRules.State state, CatanRules.Hex missionHex) {
        return missionHex.edgeIds.stream()
                .map(edgeId -> edge(state, edgeId))
                .filter(edge -> edge.hexIds.stream().anyMatch(hexId -> "SEA".equals(hex(state, hexId).terrain)))
                .findFirst()
                .orElseThrow();
    }

    private CatanRules.Edge councilDockEdge(CatanRules.State state) {
        return edge(state, state.councilDockEdgeIds.get(0));
    }

    private CatanRules.Hex foreignSeaHex(CatanRules.State state) {
        return state.hexes.stream()
                .filter(hex -> "SEA".equals(hex.terrain))
                .filter(hex -> hex.id != state.pirateHexId)
                .filter(hex -> !seaTouchesMainIsland(state, hex))
                .findFirst()
                .orElseThrow();
    }

    private boolean seaTouchesMainIsland(CatanRules.State state, CatanRules.Hex source) {
        return source.edgeIds.stream()
                .map(edgeId -> edge(state, edgeId))
                .flatMap(edge -> edge.hexIds.stream())
                .map(hexId -> hex(state, hexId))
                .anyMatch(hex -> !"SEA".equals(hex.terrain) && hex.islandId == state.mainIslandId);
    }

    private CatanRules.Hex landHexOtherThanRobber(CatanRules.State state) {
        return state.hexes.stream()
                .filter(hex -> !"SEA".equals(hex.terrain))
                .filter(hex -> !"DESERT".equals(hex.terrain))
                .filter(hex -> hex.id != state.robberHexId)
                .findFirst()
                .orElseThrow();
    }

    private CatanRules.Hex landHexByTerrain(CatanRules.State state, String terrain) {
        return state.hexes.stream()
                .filter(hex -> terrain.equals(hex.terrain))
                .findFirst()
                .orElseThrow();
    }

    private CatanRules.Hex desertHex(CatanRules.State state) {
        return state.hexes.stream()
                .filter(hex -> "DESERT".equals(hex.terrain))
                .findFirst()
                .orElseThrow();
    }

    private CatanRules.Edge waterEdge(CatanRules.State state) {
        return state.edges.stream()
                .filter(edge -> edge.hexIds.stream().anyMatch(hexId -> "SEA".equals(hex(state, hexId).terrain)))
                .filter(edge -> edge.hexIds.stream().anyMatch(hexId -> !"SEA".equals(hex(state, hexId).terrain)))
                .filter(edge -> !edge.hexIds.contains(state.pirateHexId))
                .findFirst()
                .orElseThrow();
    }

    private CatanRules.Edge coastalWaterEdge(CatanRules.State state) {
        return state.edges.stream()
                .filter(edge -> edge.hexIds.stream().anyMatch(hexId -> "SEA".equals(hex(state, hexId).terrain)))
                .filter(edge -> edge.hexIds.stream().anyMatch(hexId -> !"SEA".equals(hex(state, hexId).terrain)))
                .findFirst()
                .orElseThrow();
    }

    private CatanRules.Vertex landVertexOnEdge(CatanRules.State state, CatanRules.Edge edge) {
        return List.of(vertex(state, edge.vertexAId), vertex(state, edge.vertexBId)).stream()
                .filter(vertex -> vertex.hexIds.stream().map(hexId -> hex(state, hexId)).anyMatch(hex -> !"SEA".equals(hex.terrain)))
                .findFirst()
                .orElseThrow();
    }

    private CatanRules.Vertex foreignIslandVertex(CatanRules.State state) {
        return state.vertices.stream()
                .filter(vertex -> vertex.hexIds.stream().map(hexId -> hex(state, hexId)).anyMatch(hex -> hex.foreignIsland))
                .findFirst()
                .orElseThrow();
    }

    private CatanRules.Vertex forgottenTribeVertex(CatanRules.State state) {
        return state.vertices.stream()
                .filter(vertex -> vertex.hexIds.stream().map(hexId -> hex(state, hexId)).anyMatch(hex -> hex.forgottenTribeIsland))
                .filter(vertex -> vertex.hexIds.stream()
                        .map(hexId -> hex(state, hexId))
                        .noneMatch(hex -> !"SEA".equals(hex.terrain) && !hex.forgottenTribeIsland))
                .findFirst()
                .orElseThrow();
    }

    private CatanRules.Edge forgottenTribeGiftEdge(CatanRules.State state, String giftType) {
        return state.edges.stream()
                .filter(edge -> giftType.equals(edge.forgottenTribeGiftType))
                .filter(edge -> edge.ownerSeatNo == null)
                .filter(edge -> edge.forgottenTribeGiftClaimedSeatNo == null)
                .filter(edge -> !edge.hexIds.contains(state.pirateHexId))
                .filter(edge -> edge.hexIds.stream().anyMatch(hexId -> "SEA".equals(hex(state, hexId).terrain)))
                .findFirst()
                .orElseThrow();
    }

    private CatanRules.Vertex mainCoastalVertexWithoutPort(CatanRules.State state) {
        return state.vertices.stream()
                .filter(vertex -> vertex.portType == null)
                .filter(vertex -> vertex.hexIds.stream()
                        .map(hexId -> hex(state, hexId))
                        .anyMatch(hex -> hex.islandId == state.mainIslandId && !"SEA".equals(hex.terrain)))
                .filter(vertex -> vertex.edgeIds.stream()
                        .map(edgeId -> edge(state, edgeId))
                        .anyMatch(edge -> edge.hexIds.stream().anyMatch(hexId -> "SEA".equals(hex(state, hexId).terrain))))
                .findFirst()
                .orElseThrow();
    }

    private CatanRules.Vertex portVertex(CatanRules.State state, String portType) {
        return state.vertices.stream()
                .filter(vertex -> portType.equals(vertex.portType))
                .findFirst()
                .orElseThrow();
    }

    private int foreignIslandId(CatanRules.State state, CatanRules.Vertex vertex) {
        return vertex.hexIds.stream()
                .map(hexId -> hex(state, hexId))
                .filter(hex -> hex.foreignIsland || !"SEA".equals(hex.terrain))
                .map(hex -> hex.islandId)
                .findFirst()
                .orElseThrow();
    }

    private CatanRules.Vertex islandVertex(CatanRules.State state, int islandId) {
        return state.vertices.stream()
                .filter(vertex -> vertex.hexIds.stream()
                        .map(hexId -> hex(state, hexId))
                        .anyMatch(hex -> hex.islandId == islandId))
                .findFirst()
                .orElseThrow();
    }

    private CatanRules.Edge adjacentWaterEdge(CatanRules.State state, CatanRules.Edge source) {
        return state.edges.stream()
                .filter(edge -> edge.id != source.id)
                .filter(edge -> sharesVertex(source, edge))
                .filter(edge -> edge.hexIds.stream().anyMatch(hexId -> "SEA".equals(hex(state, hexId).terrain)))
                .findFirst()
                .orElseThrow();
    }

    private boolean isWaterEdge(CatanRules.State state, CatanRules.Edge edge) {
        return edge.hexIds.stream().anyMatch(hexId -> "SEA".equals(hex(state, hexId).terrain));
    }

    private CatanRules.Edge pureSeaEdgeWithAdjacentOwnedRoad(CatanRules.State state, int seatNo) {
        for (CatanRules.Edge seaEdge : state.edges) {
            if (seaEdge.hexIds.isEmpty()
                    || seaEdge.hexIds.stream().anyMatch(hexId -> !"SEA".equals(hex(state, hexId).terrain))) {
                continue;
            }
            for (Integer vertexId : List.of(seaEdge.vertexAId, seaEdge.vertexBId)) {
                for (Integer adjacentEdgeId : vertex(state, vertexId).edgeIds) {
                    CatanRules.Edge adjacent = edge(state, adjacentEdgeId);
                    if (adjacent.id == seaEdge.id
                            || adjacent.hexIds.stream().noneMatch(hexId -> !"SEA".equals(hex(state, hexId).terrain))) {
                        continue;
                    }
                    adjacent.ownerSeatNo = seatNo;
                    adjacent.routeType = "ROAD";
                    return seaEdge;
                }
            }
        }
        throw new AssertionError("No pure sea edge adjacent to a land route found");
    }

    private boolean edgeFacesHex(CatanRules.State state, CatanRules.Edge edge, int hexId) {
        return edge.hexIds.contains(hexId)
                || vertex(state, edge.vertexAId).hexIds.contains(hexId)
                || vertex(state, edge.vertexBId).hexIds.contains(hexId);
    }

    private List<CatanRules.Edge> waterPath(CatanRules.State state, CatanRules.Edge source, int edgeCount) {
        List<CatanRules.Edge> path = new ArrayList<>();
        path.add(source);
        if (!extendWaterPath(state, source, edgeCount, path, new HashSet<>(Set.of(source.id)))) {
            throw new AssertionError("No water path found");
        }
        return path;
    }

    private boolean extendWaterPath(CatanRules.State state,
                                    CatanRules.Edge current,
                                    int edgeCount,
                                    List<CatanRules.Edge> path,
                                    Set<Integer> visitedEdgeIds) {
        if (path.size() == edgeCount) {
            return true;
        }
        for (CatanRules.Edge next : state.edges) {
            if (visitedEdgeIds.contains(next.id)
                    || next.ownerSeatNo != null
                    || !sharesVertex(current, next)
                    || next.hexIds.stream().noneMatch(hexId -> "SEA".equals(hex(state, hexId).terrain))) {
                continue;
            }
            visitedEdgeIds.add(next.id);
            path.add(next);
            if (extendWaterPath(state, next, edgeCount, path, visitedEdgeIds)) {
                return true;
            }
            path.remove(path.size() - 1);
            visitedEdgeIds.remove(next.id);
        }
        return false;
    }

    private boolean sharesVertex(CatanRules.Edge first, CatanRules.Edge second) {
        return first.vertexAId == second.vertexAId
                || first.vertexAId == second.vertexBId
                || first.vertexBId == second.vertexAId
                || first.vertexBId == second.vertexBId;
    }

    private TabletopGameRoomDto.ActionRequest action(String actionType,
                                                     Integer vertexId,
                                                     Integer edgeId,
                                                     Integer hexId,
                                                     String resource,
                                                     String targetResource) {
        return new TabletopGameRoomDto.ActionRequest(
                actionType,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                vertexId,
                edgeId,
                null,
                hexId,
                null,
                resource,
                targetResource,
                null,
                null,
                null
        );
    }

    private TabletopGameRoomDto.ActionRequest actionWithTargetSeat(String actionType,
                                                                   Integer vertexId,
                                                                   Integer edgeId,
                                                                   Integer hexId,
                                                                   Integer targetSeatNo,
                                                                   String resource,
                                                                   String targetResource) {
        return new TabletopGameRoomDto.ActionRequest(
                actionType,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                vertexId,
                edgeId,
                null,
                hexId,
                targetSeatNo,
                resource,
                targetResource,
                null,
                null,
                null
        );
    }

    private TabletopGameRoomDto.ActionRequest domesticTrade(Integer targetSeatNo,
                                                            Map<String, Integer> offerResources,
                                                            Map<String, Integer> requestResources) {
        return new TabletopGameRoomDto.ActionRequest(
                "PROPOSE_TRADE",
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                targetSeatNo,
                null,
                null,
                null,
                offerResources,
                null,
                requestResources,
                null
        );
    }

    private TabletopGameRoomDto.ActionRequest actionWithTargetVertex(String actionType,
                                                                     Integer vertexId,
                                                                     Integer targetVertexId) {
        return new TabletopGameRoomDto.ActionRequest(
                actionType,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                vertexId,
                targetVertexId,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null
        );
    }

    private TabletopGameRoomDto.ActionRequest discard(Map<String, Integer> resources) {
        return new TabletopGameRoomDto.ActionRequest(
                "DISCARD_RESOURCES",
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                resources,
                null
        );
    }

    private TabletopGameRoomDto.ActionRequest camelBid(Map<String, Integer> resources) {
        return new TabletopGameRoomDto.ActionRequest(
                "BID_CAMEL",
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                resources,
                null
        );
    }

    private TabletopGameRoomDto.ActionRequest actionWithCardAndEdge(String actionType, String cardId, Integer edgeId) {
        return new TabletopGameRoomDto.ActionRequest(
                actionType,
                null,
                null,
                null,
                null,
                null,
                null,
                List.of(cardId),
                null,
                edgeId,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null
        );
    }

    private TabletopGameRoomDto.ActionRequest discardProgress(String cardId) {
        return new TabletopGameRoomDto.ActionRequest(
                "DISCARD_PROGRESS_CARD",
                null,
                null,
                null,
                null,
                null,
                null,
                List.of(cardId),
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null
        );
    }

    private TabletopGameRoomDto.ActionRequest chooseSpyProgress(String cardId) {
        return new TabletopGameRoomDto.ActionRequest(
                "CHOOSE_SPY_PROGRESS_CARD",
                null,
                null,
                null,
                null,
                null,
                null,
                List.of(cardId),
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null
        );
    }

    private TabletopGameRoomDto.ActionRequest chooseMasterMerchant(Map<String, Integer> resources,
                                                                   Map<String, Integer> commodities) {
        return new TabletopGameRoomDto.ActionRequest(
                "CHOOSE_MASTER_MERCHANT_CARDS",
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                resources,
                commodities
        );
    }

    private TabletopGameRoomDto.ActionRequest respondWedding(Map<String, Integer> resources,
                                                             Map<String, Integer> commodities) {
        return new TabletopGameRoomDto.ActionRequest(
                "RESPOND_WEDDING_CARDS",
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                resources,
                commodities
        );
    }

    private TabletopGameRoomDto.ActionRequest goldChoice(Map<String, Integer> resources) {
        return new TabletopGameRoomDto.ActionRequest(
                "CHOOSE_GOLD_RESOURCE",
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                resources,
                null
        );
    }

    private TabletopGameRoomDto.ActionRequest commoditiesAction(String actionType,
                                                                Integer vertexId,
                                                                String improvementType,
                                                                Map<String, Integer> commodities) {
        return new TabletopGameRoomDto.ActionRequest(
                actionType,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                vertexId,
                null,
                null,
                null,
                null,
                null,
                null,
                improvementType,
                null,
                commodities
        );
    }

    private TabletopGameRoomDto.ActionRequest robber(Integer hexId, Integer targetSeatNo) {
        return new TabletopGameRoomDto.ActionRequest(
                "MOVE_ROBBER",
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                hexId,
                targetSeatNo,
                null,
                null,
                null,
                null,
                null
        );
    }

    private TabletopGameRoomDto.ActionRequest playDev(String cardId,
                                                      Integer hexId,
                                                      Integer targetSeatNo,
                                                      List<Integer> edgeIds,
                                                      String resource,
                                                      String targetResource) {
        return new TabletopGameRoomDto.ActionRequest(
                "PLAY_DEVELOPMENT_CARD",
                null,
                null,
                null,
                null,
                null,
                null,
                List.of(cardId),
                null,
                null,
                edgeIds,
                hexId,
                targetSeatNo,
                resource,
                targetResource,
                null,
                null,
                null
        );
    }

    private TabletopGameRoomDto.ActionRequest playProgress(String cardId,
                                                           Integer vertexId,
                                                           List<Integer> edgeIds,
                                                           String resource,
                                                           String improvementType) {
        return playProgress(cardId, vertexId, edgeIds, resource, null, null, improvementType);
    }

    private TabletopGameRoomDto.ActionRequest playProgress(String cardId,
                                                           Integer vertexId,
                                                           List<Integer> edgeIds,
                                                           String resource,
                                                           Integer targetSeatNo,
                                                           Integer hexId) {
        return playProgress(cardId, vertexId, edgeIds, resource, targetSeatNo, hexId, null);
    }

    private TabletopGameRoomDto.ActionRequest playProgress(String cardId,
                                                           Integer vertexId,
                                                           List<Integer> edgeIds,
                                                           String resource,
                                                           Integer targetSeatNo,
                                                           Integer hexId,
                                                           String improvementType) {
        return new TabletopGameRoomDto.ActionRequest(
                "PLAY_PROGRESS_CARD",
                null,
                null,
                null,
                null,
                null,
                null,
                List.of(cardId),
                vertexId,
                null,
                edgeIds,
                hexId,
                targetSeatNo,
                resource,
                null,
                improvementType,
                null,
                null
        );
    }

    private TabletopGameRoomDto.ActionRequest playProgressDice(String cardId, Integer redDie, Integer whiteDie) {
        return new TabletopGameRoomDto.ActionRequest(
                "PLAY_PROGRESS_CARD",
                null,
                redDie,
                whiteDie,
                null,
                null,
                null,
                List.of(cardId),
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null
        );
    }

    private TabletopGameRoomDto.ActionRequest shipMove(Integer fromEdgeId, Integer toEdgeId) {
        return shipMovePath(List.of(fromEdgeId, toEdgeId));
    }

    private TabletopGameRoomDto.ActionRequest shipMovePath(List<Integer> edgeIds) {
        return new TabletopGameRoomDto.ActionRequest(
                "MOVE_SHIP",
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                edgeIds,
                null,
                null,
                null,
                null,
                null,
                null,
                null
        );
    }

    private CatanRules.DevelopmentCard dev(String id, String type, int purchasedTurnNo) {
        CatanRules.DevelopmentCard card = new CatanRules.DevelopmentCard();
        card.id = id;
        card.type = type;
        card.purchasedTurnNo = purchasedTurnNo;
        return card;
    }

    private CatanRules.ProgressCard progress(String id, String deckType, String type) {
        CatanRules.ProgressCard card = new CatanRules.ProgressCard();
        card.id = id;
        card.deckType = deckType;
        card.type = type;
        card.title = type;
        return card;
    }
}

package community.game.tabletop.service;

import community.exception.BusinessLogicException;
import community.game.tabletop.dto.TabletopGameRoomDto;
import community.game.tabletop.entity.TabletopGameVariant;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SplendorRulesTest {

    private final SplendorRules rules = new SplendorRules();

    @Test
    void authenticDeckAndInitialSetupMatchOfficialCounts() {
        assertThat(SplendorRules.buildTier1Deck()).hasSize(40);
        assertThat(SplendorRules.buildTier2Deck()).hasSize(30);
        assertThat(SplendorRules.buildTier3Deck()).hasSize(20);
        assertThat(SplendorRules.buildNobles()).hasSize(10);

        SplendorRules.State s2 = rules.newGame(TabletopGameVariant.SPLENDOR_BASE, 2, List.of(), new Random(42));
        assertThat(s2.targetPoints).isEqualTo(15);
        assertThat(s2.bank.get("DIAMOND")).isEqualTo(4);
        assertThat(s2.bank.get("GOLD")).isEqualTo(5);
        assertThat(s2.nobles).hasSize(3);
        assertThat(s2.market.get("1")).hasSize(4);
        assertThat(s2.deckCounts.get("1")).isEqualTo(36);
        assertThat(s2.deckCounts.get("2")).isEqualTo(26);
        assertThat(s2.deckCounts.get("3")).isEqualTo(16);

        SplendorRules.State s3 = rules.newGame(TabletopGameVariant.SPLENDOR_QUICK, 3, List.of(), new Random(42));
        assertThat(s3.targetPoints).isEqualTo(12);
        assertThat(s3.bank.get("RUBY")).isEqualTo(5);
        assertThat(s3.nobles).hasSize(4);

        SplendorRules.State s4 = rules.newGame(TabletopGameVariant.SPLENDOR_ROYAL, 4, List.of(), new Random(42));
        assertThat(s4.targetPoints).isEqualTo(18);
        assertThat(s4.bank.get("ONYX")).isEqualTo(7);
        assertThat(s4.nobles).hasSize(5);
    }

    @Test
    void takeThreeDifferentAndTwoIdenticalEnforcesFourSupplyRule() {
        SplendorRules.State state = rules.newGame(TabletopGameVariant.SPLENDOR_BASE, 2, List.of(), new Random(7));

        rules.applyAction(state, 1, TabletopGameRoomDto.ActionRequest.builder()
                .actionType("TAKE_GEMS")
                .resources(Map.of("DIAMOND", 1, "SAPPHIRE", 1, "EMERALD", 1))
                .build());

        assertThat(state.activeSeatNo).isEqualTo(2);
        assertThat(state.bank.get("DIAMOND")).isEqualTo(3);
        assertThat(state.players.get(0).tokens.get("DIAMOND")).isEqualTo(1);

        // DIAMOND는 은행에 3개뿐이므로 같은 색 2개 가져오기 불가
        TabletopGameRoomDto.ActionRequest invalidDouble = TabletopGameRoomDto.ActionRequest.builder()
                .actionType("TAKE_GEMS")
                .resources(Map.of("DIAMOND", 2))
                .build();
        assertThatThrownBy(() -> rules.applyAction(state, 2, invalidDouble))
                .isInstanceOf(BusinessLogicException.class);

        // RUBY는 4개 있으므로 같은 색 2개 가져오기 성공
        rules.applyAction(state, 2, TabletopGameRoomDto.ActionRequest.builder()
                .actionType("TAKE_GEMS")
                .resources(Map.of("RUBY", 2))
                .build());

        assertThat(state.bank.get("RUBY")).isEqualTo(2);
        assertThat(state.players.get(1).tokens.get("RUBY")).isEqualTo(2);
    }

    @Test
    void bonusDiscountAndGoldWildcardPurchaseWorksAndRefillsMarket() {
        SplendorRules.State state = rules.newGame(TabletopGameVariant.SPLENDOR_BASE, 2, List.of(), new Random(11));
        SplendorRules.PlayerState p1 = state.players.get(0);
        SplendorRules.Card target = state.market.get("1").get(0);

        int idx = 0;
        for (Map.Entry<String, Integer> entry : target.cost.entrySet()) {
            if (idx == 0) {
                p1.bonuses.put(entry.getKey(), 1);
                int rem = Math.max(0, entry.getValue() - 1);
                if (rem > 0) {
                    p1.tokens.put("GOLD", p1.tokens.get("GOLD") + 1);
                    p1.tokens.put(entry.getKey(), rem - 1);
                }
            } else {
                p1.tokens.put(entry.getKey(), entry.getValue());
            }
            idx++;
        }

        int deckBefore = state.deckCounts.get("1");
        rules.applyAction(state, 1, TabletopGameRoomDto.ActionRequest.builder()
                .actionType("BUY_CARD")
                .pieceCode(target.id)
                .build());

        assertThat(p1.purchasedCards).hasSize(1);
        assertThat(p1.bonuses.get(target.bonus)).isGreaterThanOrEqualTo(1);
        assertThat(state.market.get("1")).hasSize(4);
        assertThat(state.deckCounts.get("1")).isEqualTo(deckBefore - 1);
        assertThat(state.activeSeatNo).isEqualTo(2);
    }

    @Test
    void reserveBlindCardMasksFromOtherSeatsAndEnforcesThreeReserveLimit() {
        SplendorRules.State state = rules.newGame(TabletopGameVariant.SPLENDOR_BASE, 2, List.of(), new Random(19));

        rules.applyAction(state, 1, TabletopGameRoomDto.ActionRequest.builder()
                .actionType("RESERVE_CARD")
                .diceCount(2)
                .build());

        assertThat(state.players.get(0).reservedCards).hasSize(1);
        assertThat(state.players.get(0).tokens.get("GOLD")).isEqualTo(1);
        assertThat(state.bank.get("GOLD")).isEqualTo(4);

        SplendorRules.State selfView = rules.sanitize(state, 1);
        SplendorRules.State otherView = rules.sanitize(state, 2);
        SplendorRules.State publicView = rules.sanitize(state, null);

        assertThat(selfView.decks).isEmpty();
        assertThat(selfView.players.get(0).reservedCards.get(0).hidden).isFalse();
        assertThat(selfView.players.get(0).reservedCards.get(0).card).isNotNull();

        assertThat(otherView.players.get(0).reservedCards.get(0).hidden).isTrue();
        assertThat(otherView.players.get(0).reservedCards.get(0).card).isNull();
        assertThat(otherView.players.get(0).reservedCards.get(0).tier).isEqualTo(2);
        assertThat(publicView.players.get(0).reservedCards.get(0).hidden).isTrue();
    }

    @Test
    void tokenOverTenTriggersReturnPhaseAndMultiNobleTriggersChoicePhase() {
        SplendorRules.State state = rules.newGame(TabletopGameVariant.SPLENDOR_BASE, 2, List.of(), new Random(23));
        SplendorRules.PlayerState p1 = state.players.get(0);

        p1.tokens.put("DIAMOND", 3);
        p1.tokens.put("SAPPHIRE", 3);
        p1.tokens.put("EMERALD", 3);

        for (int i = 0; i < 2; i++) {
            for (Map.Entry<String, Integer> req : state.nobles.get(i).requirement.entrySet()) {
                p1.bonuses.put(req.getKey(), Math.max(p1.bonuses.get(req.getKey()), req.getValue()));
            }
        }

        rules.applyAction(state, 1, TabletopGameRoomDto.ActionRequest.builder()
                .actionType("TAKE_GEMS")
                .resources(Map.of("RUBY", 1, "ONYX", 1, "DIAMOND", 1))
                .build());

        assertThat(state.phase).isEqualTo("RETURN_TOKENS");
        assertThat(state.pendingReturnCount).isEqualTo(2);
        assertThat(state.activeSeatNo).isEqualTo(1);

        rules.applyAction(state, 1, TabletopGameRoomDto.ActionRequest.builder()
                .actionType("RETURN_TOKENS")
                .resources(Map.of("DIAMOND", 1, "SAPPHIRE", 1))
                .build());

        assertThat(state.phase).isEqualTo("CHOOSE_NOBLE");
        assertThat(state.pendingNobleIds).hasSizeGreaterThanOrEqualTo(2);
        assertThat(state.activeSeatNo).isEqualTo(1);

        String chosenNobleId = state.pendingNobleIds.get(0);
        rules.applyAction(state, 1, TabletopGameRoomDto.ActionRequest.builder()
                .actionType("CHOOSE_NOBLE")
                .pieceCode(chosenNobleId)
                .build());

        assertThat(p1.nobles).hasSize(1);
        assertThat(p1.prestige).isEqualTo(3);
        assertThat(state.phase).isEqualTo("ACTION");
        assertThat(state.activeSeatNo).isEqualTo(2);
    }

    @Test
    void finalRoundCompletesEqualTurnsAndAppliesFewestCardsTieBreaker() {
        SplendorRules.State state = rules.newGame(TabletopGameVariant.SPLENDOR_QUICK, 2, List.of(), new Random(31));
        SplendorRules.PlayerState p1 = state.players.get(0);
        SplendorRules.PlayerState p2 = state.players.get(1);

        p1.prestige = 12;
        p1.purchasedCards.addAll(List.of(new SplendorRules.Card(), new SplendorRules.Card(), new SplendorRules.Card()));

        p2.prestige = 12;
        p2.purchasedCards.addAll(List.of(new SplendorRules.Card(), new SplendorRules.Card()));

        rules.applyAction(state, 1, TabletopGameRoomDto.ActionRequest.builder()
                .actionType("TAKE_GEMS")
                .resources(Map.of("DIAMOND", 1, "SAPPHIRE", 1, "EMERALD", 1))
                .build());

        assertThat(state.finalRoundTriggered).isTrue();
        assertThat(state.phase).isEqualTo("ACTION");
        assertThat(state.activeSeatNo).isEqualTo(2);

        rules.applyAction(state, 2, TabletopGameRoomDto.ActionRequest.builder()
                .actionType("TAKE_GEMS")
                .resources(Map.of("RUBY", 1, "ONYX", 1, "DIAMOND", 1))
                .build());

        assertThat(state.phase).isEqualTo("FINISHED");
        assertThat(state.winnerSeatNo).isEqualTo(2);
        assertThat(state.winnerSeatNos).containsExactly(2);
        assertThat(p2.winner).isTrue();
        assertThat(p1.winner).isFalse();
    }

    @Test
    void fullAiSimulationFinishesCleanlyWithinBoundedTurns() {
        SplendorRules.State state = rules.newGame(TabletopGameVariant.SPLENDOR_QUICK, 3, List.of(2, 3), new Random(99));
        int safety = 0;
        while (!"FINISHED".equals(state.phase) && safety < 120) {
            safety++;
            if (state.activeSeatNo == 1) {
                SplendorRules.PlayerState p1 = state.players.get(0);
                TabletopGameRoomDto.ActionRequest req;
                if ("RETURN_TOKENS".equals(state.phase)) {
                    Map<String, Integer> ret = new LinkedHashMap<>();
                    int left = state.pendingReturnCount;
                    for (String g : SplendorRules.ALL_GEMS) {
                        int have = p1.tokens.getOrDefault(g, 0);
                        int take = Math.min(have, left);
                        if (take > 0) {
                            ret.put(g, take);
                            left -= take;
                        }
                        if (left == 0) break;
                    }
                    req = TabletopGameRoomDto.ActionRequest.builder()
                            .actionType("RETURN_TOKENS")
                            .resources(ret)
                            .build();
                } else if ("CHOOSE_NOBLE".equals(state.phase)) {
                    req = TabletopGameRoomDto.ActionRequest.builder()
                            .actionType("CHOOSE_NOBLE")
                            .pieceCode(state.pendingNobleIds.get(0))
                            .build();
                } else {
                    SplendorRules.Card buyable = null;
                    for (int t = 3; t >= 1 && buyable == null; t--) {
                        for (SplendorRules.Card c : state.market.get(String.valueOf(t))) {
                            if (rules.computePayment(p1, c) != null) {
                                buyable = c;
                                break;
                            }
                        }
                    }
                    if (buyable != null) {
                        req = TabletopGameRoomDto.ActionRequest.builder()
                                .actionType("BUY_CARD")
                                .pieceCode(buyable.id)
                                .build();
                    } else {
                        Map<String, Integer> take = new LinkedHashMap<>();
                        for (String g : SplendorRules.STANDARD_GEMS) {
                            if (state.bank.getOrDefault(g, 0) > 0 && take.size() < 3) {
                                take.put(g, 1);
                            }
                        }
                        if (!take.isEmpty()) {
                            req = TabletopGameRoomDto.ActionRequest.builder()
                                    .actionType("TAKE_GEMS")
                                    .resources(take)
                                    .build();
                        } else {
                            req = TabletopGameRoomDto.ActionRequest.builder()
                                    .actionType("PASS")
                                    .build();
                        }
                    }
                }
                rules.applyAction(state, 1, req);
            }
        }
        assertThat(state.phase).isEqualTo("FINISHED");
        assertThat(state.winnerSeatNos).isNotEmpty();
    }
}

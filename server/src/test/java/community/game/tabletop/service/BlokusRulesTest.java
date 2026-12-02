package community.game.tabletop.service;

import community.exception.BusinessLogicException;
import community.game.tabletop.dto.TabletopGameRoomDto;
import community.game.tabletop.entity.TabletopGameVariant;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

class BlokusRulesTest {

    private final BlokusRules rules = new BlokusRules();

    @Test
    void variantPlayerCountsAreValidatedByTheRuleEngine() {
        assertThrows(BusinessLogicException.class, () -> rules.newGame(TabletopGameVariant.BLOKUS_DUO, 3));
        assertThrows(BusinessLogicException.class, () -> rules.newGame(TabletopGameVariant.BLOKUS_TEAM, 3));
        assertThrows(BusinessLogicException.class, () -> rules.newGame(TabletopGameVariant.CATAN_BASE, 3));
    }

    @Test
    void firstPieceMustCoverTheColorCorner() {
        BlokusRules.State state = rules.newGame(TabletopGameVariant.BLOKUS_BASE, 4);

        assertThrows(BusinessLogicException.class, () -> rules.applyAction(state, 1, place("I1", 1, 1)));

        rules.applyAction(state, 1, place("I1", 0, 0));

        assertThat(state.board).hasSize(1);
        assertThat(state.currentColor).isEqualTo("YELLOW");
        assertThat(state.currentSeatNo).isEqualTo(2);
    }

    @Test
    void rejectedFirstPlacementDoesNotChangeBoardTurnOrPieces() {
        BlokusRules.State state = rules.newGame(TabletopGameVariant.BLOKUS_BASE, 4);
        BlokusRules.ColorState blue = color(state, "BLUE");
        int remainingPieceCount = blue.remainingPieceCodes.size();

        assertThrows(BusinessLogicException.class, () -> rules.applyAction(state, 1, place("I1", 1, 1)));

        assertThat(state.board).isEmpty();
        assertThat(state.currentColor).isEqualTo("BLUE");
        assertThat(state.currentSeatNo).isEqualTo(1);
        assertThat(blue.remainingPieceCodes).hasSize(remainingPieceCount).contains("I1");
        assertThat(state.moveHistory).isEmpty();
    }

    @Test
    void sameColorMustTouchByCornerAndCannotTouchByEdge() {
        BlokusRules.State state = startedFourPlayerGame();

        assertThrows(BusinessLogicException.class, () -> rules.applyAction(state, 1, place("I2", 0, 1)));

        rules.applyAction(state, 1, place("I2", 1, 1));

        assertThat(state.board).hasSize(6);
        assertThat(state.colors.stream()
                .filter(color -> "BLUE".equals(color.color))
                .findFirst()
                .orElseThrow()
                .remainingPieceCodes).doesNotContain("I1", "I2");
    }

    @Test
    void rejectedSecondPlacementKeepsTurnAndPieceAvailable() {
        BlokusRules.State state = startedFourPlayerGame();
        BlokusRules.ColorState blue = color(state, "BLUE");
        int boardCellCount = state.board.size();
        int remainingPieceCount = blue.remainingPieceCodes.size();

        assertThrows(BusinessLogicException.class, () -> rules.applyAction(state, 1, place("I2", 0, 1)));

        assertThat(state.board).hasSize(boardCellCount);
        assertThat(state.currentColor).isEqualTo("BLUE");
        assertThat(state.currentSeatNo).isEqualTo(1);
        assertThat(blue.remainingPieceCodes).hasSize(remainingPieceCount).contains("I2");
        assertThat(state.moveHistory).hasSize(4);
    }

    @Test
    void passIsRejectedWhenCurrentColorStillHasLegalMove() {
        BlokusRules.State state = startedFourPlayerGame();
        BlokusRules.ColorState blue = color(state, "BLUE");
        int boardCellCount = state.board.size();
        int remainingPieceCount = blue.remainingPieceCodes.size();
        int moveCount = state.moveHistory.size();

        assertThrows(BusinessLogicException.class, () -> rules.applyAction(state, 1, pass()));

        assertThat(state.board).hasSize(boardCellCount);
        assertThat(state.currentColor).isEqualTo("BLUE");
        assertThat(state.currentSeatNo).isEqualTo(1);
        assertThat(blue.passed).isFalse();
        assertThat(blue.remainingPieceCodes).hasSize(remainingPieceCount);
        assertThat(state.moveHistory).hasSize(moveCount);
    }

    @Test
    void twoPlayerVariantKeepsOfficialColorOrderButAlternatesControllers() {
        BlokusRules.State state = rules.newGame(TabletopGameVariant.BLOKUS_TWO_PLAYER, 2);

        rules.applyAction(state, 1, place("I1", 0, 0));
        rules.applyAction(state, 2, place("I1", 19, 0));

        assertThat(state.currentColor).isEqualTo("RED");
        assertThat(state.currentSeatNo).isEqualTo(1);
    }

    @Test
    void threePlayerVariantSharesGreenControllerInSeatOrder() {
        BlokusRules.State state = rules.newGame(TabletopGameVariant.BLOKUS_THREE_PLAYER, 3);

        rules.applyAction(state, 1, place("I1", 0, 0));
        rules.applyAction(state, 2, place("I1", 19, 0));
        rules.applyAction(state, 3, place("I1", 19, 19));

        assertThat(state.currentColor).isEqualTo("GREEN");
        assertThat(state.currentSeatNo).isEqualTo(1);

        rules.applyAction(state, 1, place("I1", 0, 19));
        rules.applyAction(state, 1, place("I2", 1, 1));
        rules.applyAction(state, 2, place("I2", 17, 1));
        rules.applyAction(state, 3, place("I2", 17, 18));

        assertThat(state.currentColor).isEqualTo("GREEN");
        assertThat(state.currentSeatNo).isEqualTo(2);
        assertThat(color(state, "GREEN").shared).isTrue();
        assertThat(color(state, "GREEN").controllerSeatNos).containsExactly(1, 2, 3);
        assertThat(state.scores).extracting(score -> score.scoreKey).containsExactly("SEAT_1", "SEAT_2", "SEAT_3");
    }

    @Test
    void teamVariantScoresOppositeColorsTogether() {
        BlokusRules.State state = rules.newGame(TabletopGameVariant.BLOKUS_TEAM, 4);
        BlokusRules.ColorState blue = color(state, "BLUE");
        BlokusRules.ColorState red = color(state, "RED");
        BlokusRules.ColorState yellow = color(state, "YELLOW");
        BlokusRules.ColorState green = color(state, "GREEN");
        blue.remainingPieceCodes.clear();
        blue.lastPieceCode = "I1";
        red.remainingPieceCodes.clear();
        red.lastPieceCode = "I2";
        yellow.remainingPieceCodes = new java.util.ArrayList<>(java.util.List.of("I1"));
        green.remainingPieceCodes.clear();
        blue.passed = true;
        red.passed = true;
        yellow.passed = true;
        green.passed = true;
        state.currentColor = "GREEN";
        state.currentSeatNo = 4;

        rules.applyAction(state, 4, pass());

        assertThat(state.phase).isEqualTo("FINISHED");
        assertThat(state.scores)
                .anySatisfy(score -> {
                    assertThat(score.scoreKey).isEqualTo("TEAM_1");
                    assertThat(score.score).isEqualTo(35);
                    assertThat(score.winner).isTrue();
                })
                .anySatisfy(score -> {
                    assertThat(score.scoreKey).isEqualTo("TEAM_2");
                    assertThat(score.score).isEqualTo(14);
                    assertThat(score.winner).isFalse();
                });
    }

    @Test
    void baseGameStartCornersFollowClockwiseColorOrder() {
        BlokusRules.State state = rules.newGame(TabletopGameVariant.BLOKUS_BASE, 4);

        assertThat(state.startPoints)
                .extracting(point -> point.color + ":" + point.x + ":" + point.y)
                .containsExactly("BLUE:0:0", "YELLOW:19:0", "RED:19:19", "GREEN:0:19");
    }

    @Test
    void duoUsesFourteenByFourteenBoardAndCentralStartPoints() {
        BlokusRules.State state = rules.newGame(TabletopGameVariant.BLOKUS_DUO, 2);

        assertThat(state.duoRule).isTrue();
        assertThat(state.boardSize).isEqualTo(14);
        assertThat(state.colors).extracting(color -> color.color).containsExactly("BLUE", "YELLOW");
        assertThat(state.startPoints).extracting(point -> point.x + ":" + point.y).containsExactly("4:4", "9:9");

        assertThrows(BusinessLogicException.class, () -> rules.applyAction(state, 1, place("I1", 0, 0)));

        rules.applyAction(state, 1, place("I1", 4, 4));
        rules.applyAction(state, 2, place("I1", 9, 9));

        assertThat(state.currentColor).isEqualTo("BLUE");
        assertThat(state.currentSeatNo).isEqualTo(1);
    }

    @Test
    void duoStillRequiresCornerContactAfterTheStartPoint() {
        BlokusRules.State state = rules.newGame(TabletopGameVariant.BLOKUS_DUO, 2);
        rules.applyAction(state, 1, place("I1", 4, 4));
        rules.applyAction(state, 2, place("I1", 9, 9));

        assertThrows(BusinessLogicException.class, () -> rules.applyAction(state, 1, place("I2", 4, 5)));

        rules.applyAction(state, 1, place("I2", 5, 5));

        assertThat(state.board).hasSize(4);
        assertThat(state.currentColor).isEqualTo("YELLOW");
    }

    @Test
    void finishingMoveRefreshesWinnerFlags() {
        BlokusRules.State state = rules.newGame(TabletopGameVariant.BLOKUS_DUO, 2);
        BlokusRules.ColorState blue = state.colors.stream()
                .filter(color -> "BLUE".equals(color.color))
                .findFirst()
                .orElseThrow();
        BlokusRules.ColorState yellow = state.colors.stream()
                .filter(color -> "YELLOW".equals(color.color))
                .findFirst()
                .orElseThrow();

        blue.remainingPieceCodes.clear();
        blue.lastPieceCode = "I1";
        yellow.remainingPieceCodes.clear();
        yellow.passed = true;
        state.currentColor = "BLUE";
        state.currentSeatNo = 1;

        rules.applyAction(state, 1, pass());

        assertThat(state.phase).isEqualTo("FINISHED");
        assertThat(state.scores)
                .anySatisfy(score -> {
                    assertThat(score.scoreKey).isEqualTo("SEAT_1");
                    assertThat(score.score).isEqualTo(20);
                    assertThat(score.winner).isTrue();
                })
                .anySatisfy(score -> {
                    assertThat(score.scoreKey).isEqualTo("SEAT_2");
                    assertThat(score.winner).isFalse();
                });
    }

    @Test
    void finishedTiedTopScoresMarkAllWinners() {
        BlokusRules.State state = rules.newGame(TabletopGameVariant.BLOKUS_DUO, 2);
        BlokusRules.ColorState blue = color(state, "BLUE");
        BlokusRules.ColorState yellow = color(state, "YELLOW");
        blue.remainingPieceCodes.clear();
        blue.lastPieceCode = "I1";
        yellow.remainingPieceCodes.clear();
        yellow.lastPieceCode = "I1";
        yellow.passed = true;
        state.currentColor = "BLUE";
        state.currentSeatNo = 1;

        rules.applyAction(state, 1, pass());

        assertThat(state.phase).isEqualTo("FINISHED");
        assertThat(state.scores)
                .filteredOn(score -> score.winner)
                .extracting(score -> score.scoreKey)
                .containsExactlyInAnyOrder("SEAT_1", "SEAT_2");
        assertThat(state.scores).extracting(score -> score.score).containsExactly(20, 20);
    }

    @Test
    void botSeatPlacesALegalMoveAndReturnsTheTurnToTheHuman() {
        BlokusRules.State state = rules.newGame(TabletopGameVariant.BLOKUS_DUO, 2, List.of(2));

        rules.applyAction(state, 1, place("I1", 4, 4));

        assertThat(state.botSeatNos).containsExactly(2);
        assertThat(state.phase).isEqualTo("PLAYING");
        assertThat(state.currentSeatNo).isEqualTo(1);
        assertThat(state.currentColor).isEqualTo("BLUE");
        assertThat(state.moveHistory).extracting(move -> move.seatNo).contains(2);
        assertThat(state.board).anySatisfy(cell -> {
            assertThat(cell.seatNo).isEqualTo(2);
            assertThat(cell.color).isEqualTo("YELLOW");
        });
        assertThat(color(state, "YELLOW").remainingPieceCodes).hasSizeLessThan(21);
    }

    @Test
    void botOpeningReplyUsesLargePieceInsteadOfSmallFallback() {
        BlokusRules.State state = rules.newGame(TabletopGameVariant.BLOKUS_DUO, 2, List.of(2));

        rules.applyAction(state, 1, place("I1", 4, 4));

        BlokusRules.MoveRecord botMove = state.moveHistory.stream()
                .filter(move -> move.seatNo == 2)
                .findFirst()
                .orElseThrow();
        assertThat(botMove.pass).isFalse();
        assertThat(botMove.cellCount).isEqualTo(5);
        assertThat(botMove.pieceCode).isNotEqualTo("I1");
        assertThat(color(state, "YELLOW").lastPieceCode).isEqualTo(botMove.pieceCode);
    }

    @Test
    void botOpeningReplyKeepsFutureDiagonalExpansionCorners() {
        BlokusRules.State state = rules.newGame(TabletopGameVariant.BLOKUS_DUO, 2, List.of(2));

        rules.applyAction(state, 1, place("I1", 4, 4));

        List<BlokusRules.Cell> botCells = state.board.stream()
                .filter(cell -> "YELLOW".equals(cell.color))
                .map(cell -> new BlokusRules.Cell(cell.x, cell.y))
                .toList();

        assertThat(futureCornerCount(state, "YELLOW", botCells)).isGreaterThanOrEqualTo(4);
    }

    @Test
    void moveHistoryRecordsPlacedCellsForReplayChoreography() {
        BlokusRules.State state = rules.newGame(TabletopGameVariant.BLOKUS_DUO, 2);
        rules.applyAction(state, 1, place("I2", 4, 4));

        assertThat(state.moveHistory).hasSize(1);
        BlokusRules.MoveRecord rec = state.moveHistory.get(0);
        assertThat(rec.pieceCode).isEqualTo("I2");
        assertThat(rec.anchorX).isEqualTo(4);
        assertThat(rec.anchorY).isEqualTo(4);
        assertThat(rec.placedCells).extracting(c -> c.x + ":" + c.y).containsExactlyInAnyOrder("4:4", "5:4");
    }

    @Test
    void botPreservesMonominoI1WhenLargerLegalMovesExist() {
        BlokusRules.State state = rules.newGame(TabletopGameVariant.BLOKUS_DUO, 2, List.of(2));
        BlokusRules.ColorState yellow = color(state, "YELLOW");
        yellow.remainingPieceCodes = new java.util.ArrayList<>(List.of("I1", "I2", "V3"));

        rules.applyAction(state, 1, place("I1", 4, 4));

        BlokusRules.MoveRecord botMove = state.moveHistory.stream()
                .filter(move -> move.seatNo == 2)
                .findFirst()
                .orElseThrow();
        assertThat(botMove.pieceCode).isNotEqualTo("I1");
        assertThat(yellow.remainingPieceCodes).contains("I1");
    }

    @Test
    void botPrioritizesSealingOpponentOpenCorner() {
        BlokusRules.State state = rules.newGame(TabletopGameVariant.BLOKUS_DUO, 2, List.of(2));
        // BLUE placed at (4,4) -> BLUE open corners include (5,5)
        // Place YELLOW at (6,6) -> YELLOW open corners include (5,5) (sealing BLUE!) and (7,7), (5,7), (7,5)
        BlokusRules.BoardCell blueCell = new BlokusRules.BoardCell();
        blueCell.x = 4; blueCell.y = 4; blueCell.color = "BLUE"; blueCell.pieceCode = "I1"; blueCell.seatNo = 1;
        BlokusRules.BoardCell yellowCell = new BlokusRules.BoardCell();
        yellowCell.x = 6; yellowCell.y = 6; yellowCell.color = "YELLOW"; yellowCell.pieceCode = "I1"; yellowCell.seatNo = 2;
        state.board.add(blueCell);
        state.board.add(yellowCell);
        color(state, "BLUE").remainingPieceCodes.remove("I1");
        color(state, "YELLOW").remainingPieceCodes = new java.util.ArrayList<>(List.of("I1"));
        state.currentColor = "YELLOW";
        state.currentSeatNo = 2;

        rules.playBots(state);

        BlokusRules.MoveRecord botMove = state.moveHistory.get(state.moveHistory.size() - 1);
        assertThat(botMove.placedCells).extracting(c -> c.x + ":" + c.y).contains("5:5");
    }

    private BlokusRules.State startedFourPlayerGame() {
        BlokusRules.State state = rules.newGame(TabletopGameVariant.BLOKUS_BASE, 4);
        rules.applyAction(state, 1, place("I1", 0, 0));
        rules.applyAction(state, 2, place("I1", 19, 0));
        rules.applyAction(state, 3, place("I1", 19, 19));
        rules.applyAction(state, 4, place("I1", 0, 19));
        return state;
    }

    private BlokusRules.ColorState color(BlokusRules.State state, String color) {
        return state.colors.stream()
                .filter(item -> color.equals(item.color))
                .findFirst()
                .orElseThrow();
    }

    private int futureCornerCount(BlokusRules.State state, String color, List<BlokusRules.Cell> cells) {
        java.util.Set<String> projectedOwn = state.board.stream()
                .filter(cell -> color.equals(cell.color))
                .map(cell -> cell.x + ":" + cell.y)
                .collect(java.util.stream.Collectors.toSet());
        java.util.Set<String> projectedOccupied = state.board.stream()
                .map(cell -> cell.x + ":" + cell.y)
                .collect(java.util.stream.Collectors.toSet());
        for (BlokusRules.Cell cell : cells) {
            projectedOwn.add(cell.x + ":" + cell.y);
            projectedOccupied.add(cell.x + ":" + cell.y);
        }
        java.util.Set<String> corners = new java.util.HashSet<>();
        int[][] diagonal = {{1, 1}, {1, -1}, {-1, 1}, {-1, -1}};
        int[][] orthogonal = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        for (BlokusRules.Cell cell : cells) {
            for (int[] delta : diagonal) {
                int x = cell.x + delta[0];
                int y = cell.y + delta[1];
                String key = x + ":" + y;
                if (x < 0 || y < 0 || x >= state.boardSize || y >= state.boardSize || projectedOccupied.contains(key)) {
                    continue;
                }
                boolean blocked = false;
                for (int[] side : orthogonal) {
                    if (projectedOwn.contains((x + side[0]) + ":" + (y + side[1]))) {
                        blocked = true;
                        break;
                    }
                }
                if (!blocked) {
                    corners.add(key);
                }
            }
        }
        return corners.size();
    }

    private TabletopGameRoomDto.ActionRequest place(String pieceCode, int x, int y) {
        return new TabletopGameRoomDto.ActionRequest("PLACE", pieceCode, x, y, 0, false, null, null, null, null, null, null, null, null, null, null, null, null);
    }

    private TabletopGameRoomDto.ActionRequest pass() {
        return new TabletopGameRoomDto.ActionRequest("PASS", null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null);
    }
}

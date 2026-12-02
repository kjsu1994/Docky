package community.game.tabletop.service;

import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;
import community.game.tabletop.dto.TabletopGameRoomDto;
import community.game.tabletop.entity.TabletopGameCode;
import community.game.tabletop.entity.TabletopGameVariant;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Component
public class BlokusRules {
    private static final int BOARD_SIZE = 20;
    private static final int DUO_BOARD_SIZE = 14;
    private static final List<String> COLOR_ORDER = List.of("BLUE", "YELLOW", "RED", "GREEN");
    private static final List<String> DUO_COLOR_ORDER = List.of("BLUE", "YELLOW");
    private static final Map<String, String> COLOR_LABELS = Map.of(
            "BLUE", "파랑",
            "YELLOW", "노랑",
            "RED", "빨강",
            "GREEN", "초록"
    );
    private static final Map<String, Cell> START_CORNERS = Map.of(
            "BLUE", new Cell(0, 0),
            "YELLOW", new Cell(19, 0),
            "RED", new Cell(19, 19),
            "GREEN", new Cell(0, 19)
    );
    private static final List<PieceDef> PIECES = List.of(
            piece("I1", "한 칸", c(0, 0)),
            piece("I2", "두 칸", c(0, 0), c(1, 0)),
            piece("I3", "세 칸 직선", c(0, 0), c(1, 0), c(2, 0)),
            piece("V3", "세 칸 꺾임", c(0, 0), c(0, 1), c(1, 0)),
            piece("I4", "네 칸 직선", c(0, 0), c(1, 0), c(2, 0), c(3, 0)),
            piece("O4", "네 칸 사각", c(0, 0), c(1, 0), c(0, 1), c(1, 1)),
            piece("T4", "네 칸 T", c(0, 0), c(1, 0), c(2, 0), c(1, 1)),
            piece("L4", "네 칸 L", c(0, 0), c(0, 1), c(0, 2), c(1, 2)),
            piece("Z4", "네 칸 Z", c(0, 0), c(1, 0), c(1, 1), c(2, 1)),
            piece("F5", "다섯 칸 F", c(1, 0), c(2, 0), c(0, 1), c(1, 1), c(1, 2)),
            piece("I5", "다섯 칸 직선", c(0, 0), c(1, 0), c(2, 0), c(3, 0), c(4, 0)),
            piece("L5", "다섯 칸 L", c(0, 0), c(0, 1), c(0, 2), c(0, 3), c(1, 3)),
            piece("P5", "다섯 칸 P", c(0, 0), c(1, 0), c(0, 1), c(1, 1), c(0, 2)),
            piece("N5", "다섯 칸 N", c(1, 0), c(2, 0), c(0, 1), c(1, 1), c(0, 2)),
            piece("T5", "다섯 칸 T", c(0, 0), c(1, 0), c(2, 0), c(1, 1), c(1, 2)),
            piece("U5", "다섯 칸 U", c(0, 0), c(2, 0), c(0, 1), c(1, 1), c(2, 1)),
            piece("V5", "다섯 칸 V", c(0, 0), c(0, 1), c(0, 2), c(1, 2), c(2, 2)),
            piece("W5", "다섯 칸 W", c(0, 0), c(0, 1), c(1, 1), c(1, 2), c(2, 2)),
            piece("X5", "다섯 칸 X", c(1, 0), c(0, 1), c(1, 1), c(2, 1), c(1, 2)),
            piece("Y5", "다섯 칸 Y", c(0, 0), c(0, 1), c(0, 2), c(0, 3), c(1, 1)),
            piece("Z5", "다섯 칸 Z", c(0, 0), c(1, 0), c(1, 1), c(1, 2), c(2, 2))
    );
    private static final Map<String, PieceDef> PIECE_MAP = PIECES.stream()
            .collect(Collectors.toMap(piece -> piece.code, piece -> piece, (a, b) -> a, LinkedHashMap::new));

    public State newGame(TabletopGameVariant variant, int playerCount) {
        TabletopGameVariant effectiveVariant = variant == null ? TabletopGameVariant.BLOKUS_BASE : variant;
        if (effectiveVariant.getGameCode() != TabletopGameCode.BLOKUS
                || playerCount < effectiveVariant.getMinPlayers()
                || playerCount > effectiveVariant.getMaxPlayers()) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        State state = new State();
        state.game = "BLOKUS";
        state.duoRule = "DUO".equals(effectiveVariant.getCode());
        state.boardSize = state.duoRule ? DUO_BOARD_SIZE : BOARD_SIZE;
        state.variantCode = effectiveVariant.getCode();
        state.playerCount = playerCount;
        state.phase = "PLAYING";
        state.turnNumber = 1;
        state.sharedGreenTurnIndex = 0;
        state.pieces = copyPieces();
        state.colorOrder = state.duoRule ? DUO_COLOR_ORDER : COLOR_ORDER;
        state.startPoints = startPoints(state);
        for (String color : state.colorOrder) {
            ColorState colorState = new ColorState();
            colorState.color = color;
            colorState.label = COLOR_LABELS.get(color);
            colorState.ownerSeatNo = ownerSeatNo(playerCount, color);
            colorState.controllerSeatNos = controllerSeatNos(playerCount, color);
            colorState.shared = playerCount == 3 && "GREEN".equals(color);
            colorState.scoring = !(playerCount == 3 && "GREEN".equals(color));
            colorState.passed = false;
            colorState.remainingPieceCodes = PIECES.stream().map(piece -> piece.code).collect(Collectors.toList());
            state.colors.add(colorState);
        }
        state.currentColor = "BLUE";
        state.currentSeatNo = 1;
        refreshScores(state);
        return state;
    }

    public State newGame(TabletopGameVariant variant, int playerCount, List<Integer> botSeatNos) {
        State state = newGame(variant, playerCount);
        state.botSeatNos = sanitizedBotSeatNos(playerCount, botSeatNos);
        state.botProfiles = TabletopBotProfile.snapshotsFor("BLOKUS", state.botSeatNos);
        playBots(state);
        return state;
    }

    public State applyAction(State state, int seatNo, TabletopGameRoomDto.ActionRequest request) {
        if (state == null || !"PLAYING".equals(state.phase)) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        refreshTurnController(state);
        if (seatNo != state.currentSeatNo) {
            throw new BusinessLogicException(ExceptionCode.ACCESS_DENIED);
        }
        String actionType = request == null || request.getActionType() == null
                ? "PLACE"
                : request.getActionType().trim().toUpperCase();
        if ("PASS".equals(actionType)) {
            pass(state, seatNo);
            playBots(state);
            return state;
        }
        place(state, seatNo, request);
        playBots(state);
        return state;
    }

    public void playBots(State state) {
        if (state == null || state.botSeatNos == null || state.botSeatNos.isEmpty()) {
            return;
        }
        int guard = 0;
        while ("PLAYING".equals(state.phase) && guard++ < 300) {
            refreshTurnController(state);
            if (!isBot(state, state.currentSeatNo)) {
                return;
            }
            ColorState colorState = colorState(state, state.currentColor);
            BotMove move = chooseBotMove(state, colorState);
            if (move == null) {
                pass(state, state.currentSeatNo);
                continue;
            }
            place(state, state.currentSeatNo, new TabletopGameRoomDto.ActionRequest(
                    "PLACE",
                    move.pieceCode,
                    move.anchorX,
                    move.anchorY,
                    move.rotation,
                    move.flipped,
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
                    null
            ));
        }
    }

    private void place(State state, int seatNo, TabletopGameRoomDto.ActionRequest request) {
        if (request == null || request.getPieceCode() == null
                || request.getAnchorX() == null || request.getAnchorY() == null) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        ColorState colorState = colorState(state, state.currentColor);
        String pieceCode = request.getPieceCode().trim().toUpperCase();
        PieceDef piece = piece(pieceCode);
        if (!colorState.remainingPieceCodes.contains(pieceCode)) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        int anchorX = request.getAnchorX();
        int anchorY = request.getAnchorY();
        int rotation = request.getRotation() == null ? 0 : ((request.getRotation() % 360) + 360) % 360;
        boolean flipped = Boolean.TRUE.equals(request.getFlipped());
        List<Cell> cells = transformedCells(
                piece,
                anchorX,
                anchorY,
                rotation,
                flipped
        );
        if (!isLegalPlacement(state, colorState, cells)) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        for (Cell cell : cells) {
            BoardCell boardCell = new BoardCell();
            boardCell.x = cell.x;
            boardCell.y = cell.y;
            boardCell.color = colorState.color;
            boardCell.pieceCode = pieceCode;
            boardCell.seatNo = seatNo;
            state.board.add(boardCell);
        }
        colorState.remainingPieceCodes.remove(pieceCode);
        colorState.lastPieceCode = pieceCode;
        colorState.passed = colorState.remainingPieceCodes.isEmpty();
        addHistory(state, seatNo, colorState.color, pieceCode, cells.size(), false, anchorX, anchorY, rotation, flipped, cells);
        afterColorAction(state, colorState);
        advanceTurn(state);
    }

    private void pass(State state, int seatNo) {
        ColorState colorState = colorState(state, state.currentColor);
        if (hasAnyLegalMove(state, colorState)) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        colorState.passed = true;
        addHistory(state, seatNo, colorState.color, null, 0, true, 0, 0, 0, false, List.of());
        afterColorAction(state, colorState);
        advanceTurn(state);
    }

    private void afterColorAction(State state, ColorState colorState) {
        if (colorState.shared) {
            state.sharedGreenTurnIndex++;
        }
        autoMarkBlockedColors(state);
    }

    private void autoMarkBlockedColors(State state) {
        for (ColorState colorState : state.colors) {
            if (!colorState.passed && !hasAnyLegalMove(state, colorState)) {
                colorState.passed = true;
            }
        }
    }

    private void advanceTurn(State state) {
        refreshScores(state);
        if (state.colors.stream().allMatch(color -> color.passed)) {
            state.phase = "FINISHED";
            state.currentColor = null;
            state.currentSeatNo = 0;
            state.turnNumber = state.moveHistory.size();
            refreshScores(state);
            return;
        }
        int currentIndex = state.currentColor == null ? -1 : state.colorOrder.indexOf(state.currentColor);
        for (int i = 1; i <= state.colorOrder.size(); i++) {
            String nextColor = state.colorOrder.get((currentIndex + i + state.colorOrder.size()) % state.colorOrder.size());
            ColorState next = colorState(state, nextColor);
            if (!next.passed) {
                state.currentColor = nextColor;
                state.currentSeatNo = currentControllerSeatNo(state, next);
                state.turnNumber = state.moveHistory.size() + 1;
                return;
            }
        }
    }

    private boolean hasAnyLegalMove(State state, ColorState colorState) {
        if (colorState.remainingPieceCodes == null || colorState.remainingPieceCodes.isEmpty()) {
            return false;
        }
        BoardContext boardContext = boardContext(state);
        Set<Cell> anchors = openCornerAnchors(boardContext, colorState);
        if (anchors.isEmpty()) {
            return false;
        }
        for (String pieceCode : colorState.remainingPieceCodes) {
            PieceDef piece = piece(pieceCode);
            for (Orientation orientation : orientations(piece)) {
                Set<String> triedAnchors = new HashSet<>();
                for (Cell target : anchors) {
                    for (Cell rel : orientation.cells) {
                        int ax = target.x - rel.x;
                        int ay = target.y - rel.y;
                        if (!triedAnchors.add(key(ax, ay))) {
                            continue;
                        }
                        List<Cell> cells = placeOrientation(orientation.cells, ax, ay);
                        if (isLegalPlacement(boardContext, colorState, cells)) {
                            return true;
                        }
                    }
                }
            }
        }
        return false;
    }

    private BotMove chooseBotMove(State state, ColorState colorState) {
        if (colorState == null || colorState.remainingPieceCodes == null || colorState.remainingPieceCodes.isEmpty()) {
            return null;
        }
        BoardContext boardContext = boardContext(state);
        Set<Cell> ownAnchors = openCornerAnchors(boardContext, colorState);
        if (ownAnchors.isEmpty()) {
            return null;
        }
        Set<String> ownAnchorKeys = ownAnchors.stream()
                .map(c -> key(c.x, c.y))
                .collect(Collectors.toSet());
        Set<String> opponentOpenCornerKeys = new HashSet<>();
        for (ColorState other : state.colors) {
            if (Objects.equals(other.color, colorState.color) || other.passed) {
                continue;
            }
            for (Cell oppAnchor : openCornerAnchors(boardContext, other)) {
                opponentOpenCornerKeys.add(key(oppAnchor.x, oppAnchor.y));
            }
        }

        TabletopBotProfile profile = TabletopBotProfile.forSeat("BLOKUS", state.currentSeatNo);
        BotMove best = null;
        double bestScore = Double.NEGATIVE_INFINITY;
        List<String> pieceCodes = colorState.remainingPieceCodes.stream()
                .sorted(Comparator.comparingInt((String code) -> piece(code).cells.size()).reversed())
                .collect(Collectors.toList());
        for (String pieceCode : pieceCodes) {
            PieceDef piece = piece(pieceCode);
            for (Orientation orientation : orientations(piece)) {
                Set<String> triedAnchors = new HashSet<>();
                for (Cell target : ownAnchors) {
                    for (Cell rel : orientation.cells) {
                        int ax = target.x - rel.x;
                        int ay = target.y - rel.y;
                        if (!triedAnchors.add(key(ax, ay))) {
                            continue;
                        }
                        List<Cell> cells = placeOrientation(orientation.cells, ax, ay);
                        if (!isLegalPlacement(boardContext, colorState, cells)) {
                            continue;
                        }
                        double score = botPlacementScore(
                                state,
                                boardContext,
                                colorState,
                                piece,
                                cells,
                                profile,
                                ownAnchorKeys,
                                opponentOpenCornerKeys
                        );
                        score += profile.noise("blokus", state.turnNumber, pieceCode.hashCode() + ax * 31 + ay) * 2.2;
                        if (score > bestScore) {
                            BotMove move = new BotMove();
                            move.pieceCode = pieceCode;
                            move.anchorX = ax;
                            move.anchorY = ay;
                            move.rotation = orientation.rotation;
                            move.flipped = orientation.flipped;
                            best = move;
                            bestScore = score;
                        }
                    }
                }
            }
        }
        return best;
    }

    private Set<Cell> openCornerAnchors(BoardContext boardContext, ColorState colorState) {
        Set<Cell> anchors = new LinkedHashSet<>();
        boolean firstPiece = !boardContext.colorsOnBoard.contains(colorState.color);
        if (firstPiece) {
            if (boardContext.duoRule) {
                for (String startKey : boardContext.startPointKeys) {
                    if (!boardContext.occupied.contains(startKey)) {
                        String[] parts = startKey.split(":");
                        if (parts.length == 2) {
                            anchors.add(new Cell(Integer.parseInt(parts[0]), Integer.parseInt(parts[1])));
                        }
                    }
                }
                return anchors;
            }
            Cell corner = START_CORNERS.get(colorState.color);
            if (corner != null && !boardContext.occupied.contains(key(corner.x, corner.y))) {
                anchors.add(corner);
            }
            return anchors;
        }
        int[][] diagonal = {{1, 1}, {1, -1}, {-1, 1}, {-1, -1}};
        int[][] orthogonal = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        for (Map.Entry<String, String> entry : boardContext.colorByCell.entrySet()) {
            if (!Objects.equals(colorState.color, entry.getValue())) {
                continue;
            }
            String[] parts = entry.getKey().split(":");
            if (parts.length != 2) {
                continue;
            }
            int ox = Integer.parseInt(parts[0]);
            int oy = Integer.parseInt(parts[1]);
            for (int[] delta : diagonal) {
                int cx = ox + delta[0];
                int cy = oy + delta[1];
                String cKey = key(cx, cy);
                if (cx < 0 || cy < 0 || cx >= boardContext.boardSize || cy >= boardContext.boardSize
                        || boardContext.occupied.contains(cKey)) {
                    continue;
                }
                boolean orthoBlocked = false;
                for (int[] side : orthogonal) {
                    if (colorState.color.equals(boardContext.colorByCell.get(key(cx + side[0], cy + side[1])))) {
                        orthoBlocked = true;
                        break;
                    }
                }
                if (!orthoBlocked) {
                    anchors.add(new Cell(cx, cy));
                }
            }
        }
        return anchors;
    }

    private double botPlacementScore(State state,
                                     BoardContext boardContext,
                                     ColorState colorState,
                                     PieceDef piece,
                                     List<Cell> cells,
                                     TabletopBotProfile profile,
                                     Set<String> ownAnchorKeys,
                                     Set<String> opponentOpenCornerKeys) {
        double center = (state.boardSize - 1) / 2.0;
        double averageDistance = cells.stream()
                .mapToDouble(cell -> Math.abs(cell.x - center) + Math.abs(cell.y - center))
                .average()
                .orElse(0.0);
        boolean firstPiece = !boardContext.colorsOnBoard.contains(colorState.color);
        int diagonalContacts = diagonalContactCount(state, colorState.color, cells);
        int edgePressure = cells.stream()
                .mapToInt(cell -> cell.x == 0 || cell.y == 0 || cell.x == state.boardSize - 1 || cell.y == state.boardSize - 1 ? 1 : 0)
                .sum();
        int futureCorners = futureCornerCount(boardContext, colorState.color, cells);
        int sealedOpponentCorners = sealedOpponentCornerCount(cells, opponentOpenCornerKeys);
        int destroyedOwnCorners = destroyedOwnCornerCount(cells, ownAnchorKeys);
        int opponentPressure = opponentCornerPressure(boardContext, colorState.color, cells);
        // 마지막 1칸(I1) 보너스(+20점)를 위해 남은 조각이 3개 이상일 때는 I1 조기 소비를 강력히 억제한다.
        double monominoPenalty = ("I1".equals(piece.code) && colorState.remainingPieceCodes.size() >= 3) ? -16.0 : 0.0;
        // 초반 5칸 펜토미노 중앙 진출 가산
        double earlyCenterPush = (state.turnNumber <= 16 && piece.cells.size() == 5)
                ? (4.5 - averageDistance * 0.25)
                : 0.0;
        return piece.cells.size() * (13.5 + profile.opportunism * 4.0)
                - averageDistance * (0.55 + profile.patience * 0.2)
                + diagonalContacts * (3.5 + profile.disruption * 1.5)
                + futureCorners * (3.8 + profile.patience)
                - destroyedOwnCorners * 1.4
                + sealedOpponentCorners * (7.5 + profile.disruption * 3.0)
                + opponentPressure * (0.8 + profile.disruption * 0.8)
                + edgePressure * (profile.riskTolerance - 0.4)
                + earlyCenterPush
                + monominoPenalty
                + (firstPiece ? piece.cells.size() * 3.0 : 0.0);
    }

    private int sealedOpponentCornerCount(List<Cell> cells, Set<String> opponentOpenCornerKeys) {
        if (opponentOpenCornerKeys == null || opponentOpenCornerKeys.isEmpty()) {
            return 0;
        }
        int sealed = 0;
        for (Cell cell : cells) {
            if (opponentOpenCornerKeys.contains(key(cell.x, cell.y))) {
                sealed++;
            }
        }
        return sealed;
    }

    private int destroyedOwnCornerCount(List<Cell> cells, Set<String> ownAnchorKeys) {
        if (ownAnchorKeys == null || ownAnchorKeys.isEmpty()) {
            return 0;
        }
        Set<String> blocked = new HashSet<>();
        int[][] orthogonal = {{0, 0}, {1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        for (Cell cell : cells) {
            for (int[] d : orthogonal) {
                String k = key(cell.x + d[0], cell.y + d[1]);
                if (ownAnchorKeys.contains(k)) {
                    blocked.add(k);
                }
            }
        }
        return blocked.size();
    }

    private int futureCornerCount(BoardContext boardContext, String color, List<Cell> cells) {
        Set<String> projectedOwn = new HashSet<>();
        for (Map.Entry<String, String> entry : boardContext.colorByCell.entrySet()) {
            if (Objects.equals(color, entry.getValue())) {
                projectedOwn.add(entry.getKey());
            }
        }
        Set<String> projectedOccupied = new HashSet<>(boardContext.occupied);
        for (Cell cell : cells) {
            projectedOwn.add(key(cell.x, cell.y));
            projectedOccupied.add(key(cell.x, cell.y));
        }

        Set<String> corners = new HashSet<>();
        int[][] diagonal = {{1, 1}, {1, -1}, {-1, 1}, {-1, -1}};
        int[][] orthogonal = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        for (Cell cell : cells) {
            for (int[] delta : diagonal) {
                int x = cell.x + delta[0];
                int y = cell.y + delta[1];
                String candidate = key(x, y);
                if (x < 0 || y < 0 || x >= boardContext.boardSize || y >= boardContext.boardSize || projectedOccupied.contains(candidate)) {
                    continue;
                }
                boolean orthogonallyBlocked = false;
                for (int[] side : orthogonal) {
                    if (projectedOwn.contains(key(x + side[0], y + side[1]))) {
                        orthogonallyBlocked = true;
                        break;
                    }
                }
                if (!orthogonallyBlocked) {
                    corners.add(candidate);
                }
            }
        }
        return corners.size();
    }

    private int opponentCornerPressure(BoardContext boardContext, String color, List<Cell> cells) {
        Set<String> placed = cells.stream()
                .map(cell -> key(cell.x, cell.y))
                .collect(Collectors.toSet());
        int pressure = 0;
        int[][] diagonal = {{1, 1}, {1, -1}, {-1, 1}, {-1, -1}};
        for (Cell opponent : opponentCells(boardContext, color)) {
            for (int[] delta : diagonal) {
                if (placed.contains(key(opponent.x + delta[0], opponent.y + delta[1]))) {
                    pressure++;
                }
            }
        }
        return pressure;
    }

    private List<Cell> opponentCells(BoardContext boardContext, String color) {
        List<Cell> cells = new ArrayList<>();
        for (Map.Entry<String, String> entry : boardContext.colorByCell.entrySet()) {
            if (Objects.equals(color, entry.getValue())) {
                continue;
            }
            String[] parts = entry.getKey().split(":");
            if (parts.length != 2) {
                continue;
            }
            cells.add(new Cell(Integer.parseInt(parts[0]), Integer.parseInt(parts[1])));
        }
        return cells;
    }

    private int diagonalContactCount(State state, String color, List<Cell> cells) {
        Set<String> colorCells = state.board.stream()
                .filter(cell -> Objects.equals(color, cell.color))
                .map(cell -> key(cell.x, cell.y))
                .collect(Collectors.toSet());
        int count = 0;
        for (Cell cell : cells) {
            int[][] diagonal = {{1, 1}, {1, -1}, {-1, 1}, {-1, -1}};
            for (int[] delta : diagonal) {
                if (colorCells.contains(key(cell.x + delta[0], cell.y + delta[1]))) {
                    count++;
                }
            }
        }
        return count;
    }

    private boolean isBot(State state, int seatNo) {
        return state.botSeatNos != null && state.botSeatNos.contains(seatNo);
    }

    private boolean isLegalPlacement(State state, ColorState colorState, List<Cell> cells) {
        return isLegalPlacement(boardContext(state), colorState, cells);
    }

    private boolean isLegalPlacement(BoardContext boardContext, ColorState colorState, List<Cell> cells) {
        if (cells == null || cells.isEmpty()) {
            return false;
        }
        for (Cell cell : cells) {
            if (cell.x < 0 || cell.y < 0 || cell.x >= boardContext.boardSize || cell.y >= boardContext.boardSize) {
                return false;
            }
            if (boardContext.occupied.contains(key(cell.x, cell.y))) {
                return false;
            }
        }

        boolean firstPieceForColor = !boardContext.colorsOnBoard.contains(colorState.color);
        if (firstPieceForColor) {
            if (boardContext.duoRule) {
                return cells.stream()
                        .anyMatch(cell -> boardContext.startPointKeys.contains(key(cell.x, cell.y)));
            }
            Cell corner = START_CORNERS.get(colorState.color);
            return corner != null && cells.stream().anyMatch(cell -> cell.x == corner.x && cell.y == corner.y);
        }

        boolean hasDiagonalContact = false;
        for (Cell cell : cells) {
            int[][] orthogonal = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
            for (int[] delta : orthogonal) {
                if (colorState.color.equals(boardContext.colorByCell.get(key(cell.x + delta[0], cell.y + delta[1])))) {
                    return false;
                }
            }
            int[][] diagonal = {{1, 1}, {1, -1}, {-1, 1}, {-1, -1}};
            for (int[] delta : diagonal) {
                if (colorState.color.equals(boardContext.colorByCell.get(key(cell.x + delta[0], cell.y + delta[1])))) {
                    hasDiagonalContact = true;
                }
            }
        }
        return hasDiagonalContact;
    }

    private BoardContext boardContext(State state) {
        BoardContext boardContext = new BoardContext();
        boardContext.boardSize = state.boardSize;
        boardContext.duoRule = state.duoRule;
        boardContext.startPointKeys = state.startPoints.stream()
                .map(point -> key(point.x, point.y))
                .collect(Collectors.toSet());
        for (BoardCell cell : state.board) {
            boardContext.occupied.add(key(cell.x, cell.y));
            boardContext.colorByCell.put(key(cell.x, cell.y), cell.color);
            boardContext.colorsOnBoard.add(cell.color);
        }
        return boardContext;
    }

    private void refreshScores(State state) {
        Map<String, Integer> colorScores = new LinkedHashMap<>();
        for (ColorState colorState : state.colors) {
            int remainingSquares = colorState.remainingPieceCodes.stream()
                    .map(this::piece)
                    .mapToInt(piece -> piece.cells.size())
                    .sum();
            int score = -remainingSquares;
            if (colorState.remainingPieceCodes.isEmpty()) {
                score = 15;
                if ("I1".equals(colorState.lastPieceCode)) {
                    score += 5;
                }
            }
            colorState.score = score;
            colorScores.put(colorState.color, score);
        }

        List<ScoreSummary> scores = new ArrayList<>();
        if (state.duoRule) {
            scores.add(score("SEAT_1", "플레이어 1 (파랑)", List.of("BLUE"), colorScores));
            scores.add(score("SEAT_2", "플레이어 2 (노랑)", List.of("YELLOW"), colorScores));
        } else if ("TEAM".equals(state.variantCode) && state.playerCount == 4) {
            scores.add(score("TEAM_1", "1팀 (파랑+빨강)", List.of("BLUE", "RED"), colorScores));
            scores.add(score("TEAM_2", "2팀 (노랑+초록)", List.of("YELLOW", "GREEN"), colorScores));
        } else if (state.playerCount == 2) {
            scores.add(score("SEAT_1", "플레이어 1 (파랑+빨강)", List.of("BLUE", "RED"), colorScores));
            scores.add(score("SEAT_2", "플레이어 2 (노랑+초록)", List.of("YELLOW", "GREEN"), colorScores));
        } else if (state.playerCount == 3) {
            scores.add(score("SEAT_1", "플레이어 1 (파랑)", List.of("BLUE"), colorScores));
            scores.add(score("SEAT_2", "플레이어 2 (노랑)", List.of("YELLOW"), colorScores));
            scores.add(score("SEAT_3", "플레이어 3 (빨강)", List.of("RED"), colorScores));
        } else {
            scores.add(score("SEAT_1", "플레이어 1 (파랑)", List.of("BLUE"), colorScores));
            scores.add(score("SEAT_2", "플레이어 2 (노랑)", List.of("YELLOW"), colorScores));
            scores.add(score("SEAT_3", "플레이어 3 (빨강)", List.of("RED"), colorScores));
            scores.add(score("SEAT_4", "플레이어 4 (초록)", List.of("GREEN"), colorScores));
        }
        int best = scores.stream().mapToInt(score -> score.score).max().orElse(0);
        scores.forEach(score -> score.winner = "FINISHED".equals(state.phase) && score.score == best);
        state.scores = scores;
    }

    private ScoreSummary score(String key, String label, List<String> colors, Map<String, Integer> colorScores) {
        ScoreSummary score = new ScoreSummary();
        score.scoreKey = key;
        score.label = label;
        score.colors = colors;
        score.score = colors.stream().mapToInt(color -> colorScores.getOrDefault(color, 0)).sum();
        return score;
    }

    private void refreshTurnController(State state) {
        if (state.currentColor == null) {
            return;
        }
        ColorState colorState = colorState(state, state.currentColor);
        state.currentSeatNo = currentControllerSeatNo(state, colorState);
    }

    private int currentControllerSeatNo(State state, ColorState colorState) {
        if (colorState.shared && !colorState.controllerSeatNos.isEmpty()) {
            return colorState.controllerSeatNos.get(state.sharedGreenTurnIndex % colorState.controllerSeatNos.size());
        }
        return colorState.ownerSeatNo;
    }

    private int ownerSeatNo(int playerCount, String color) {
        if (playerCount == 2 && DUO_COLOR_ORDER.contains(color)) {
            return "BLUE".equals(color) ? 1 : 2;
        }
        if (playerCount == 2) {
            return "BLUE".equals(color) || "RED".equals(color) ? 1 : 2;
        }
        if (playerCount == 3 && "GREEN".equals(color)) {
            return 0;
        }
        return COLOR_ORDER.indexOf(color) + 1;
    }

    private List<Integer> controllerSeatNos(int playerCount, String color) {
        if (playerCount == 3 && "GREEN".equals(color)) {
            return List.of(1, 2, 3);
        }
        return List.of(ownerSeatNo(playerCount, color));
    }

    private List<StartPoint> startPoints(State state) {
        if (state.duoRule) {
            return List.of(
                    startPoint(null, 4, 4),
                    startPoint(null, 9, 9)
            );
        }
        return List.of(
                startPoint("BLUE", 0, 0),
                startPoint("YELLOW", state.boardSize - 1, 0),
                startPoint("RED", state.boardSize - 1, state.boardSize - 1),
                startPoint("GREEN", 0, state.boardSize - 1)
        );
    }

    private StartPoint startPoint(String color, int x, int y) {
        StartPoint point = new StartPoint();
        point.color = color;
        point.x = x;
        point.y = y;
        return point;
    }

    private ColorState colorState(State state, String color) {
        return state.colors.stream()
                .filter(item -> item.color.equals(color))
                .findFirst()
                .orElseThrow(() -> new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE));
    }

    private PieceDef piece(String pieceCode) {
        PieceDef piece = PIECE_MAP.get(pieceCode);
        if (piece == null) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        return piece;
    }

    private List<PieceDef> copyPieces() {
        return PIECES.stream()
                .map(piece -> piece(piece.code, piece.name, piece.cells.toArray(new Cell[0])))
                .collect(Collectors.toList());
    }

    private List<Cell> transformedCells(PieceDef piece, int anchorX, int anchorY, int rotation, boolean flipped) {
        int normalizedRotation = ((rotation % 360) + 360) % 360;
        if (normalizedRotation % 90 != 0) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        List<Cell> rotated = new ArrayList<>();
        for (Cell cell : piece.cells) {
            int x = flipped ? -cell.x : cell.x;
            int y = cell.y;
            int nextX;
            int nextY;
            switch (normalizedRotation) {
                case 90:
                    nextX = y;
                    nextY = -x;
                    break;
                case 180:
                    nextX = -x;
                    nextY = -y;
                    break;
                case 270:
                    nextX = -y;
                    nextY = x;
                    break;
                default:
                    nextX = x;
                    nextY = y;
            }
            rotated.add(new Cell(nextX, nextY));
        }
        return placeOrientation(normalize(rotated), anchorX, anchorY);
    }

    private List<Orientation> orientations(PieceDef piece) {
        Set<String> seen = new LinkedHashSet<>();
        List<Orientation> result = new ArrayList<>();
        for (boolean flipped : List.of(false, true)) {
            for (int rotation : List.of(0, 90, 180, 270)) {
                List<Cell> cells = normalize(transformedCells(piece, 0, 0, rotation, flipped));
                String signature = signature(cells);
                if (seen.add(signature)) {
                    Orientation orientation = new Orientation();
                    orientation.rotation = rotation;
                    orientation.flipped = flipped;
                    orientation.cells = cells;
                    result.add(orientation);
                }
            }
        }
        return result;
    }

    private List<Cell> normalize(List<Cell> cells) {
        int minX = cells.stream().mapToInt(cell -> cell.x).min().orElse(0);
        int minY = cells.stream().mapToInt(cell -> cell.y).min().orElse(0);
        return cells.stream()
                .map(cell -> new Cell(cell.x - minX, cell.y - minY))
                .sorted(Comparator.comparingInt((Cell cell) -> cell.y).thenComparingInt(cell -> cell.x))
                .collect(Collectors.toList());
    }

    private List<Cell> placeOrientation(List<Cell> cells, int anchorX, int anchorY) {
        return cells.stream()
                .map(cell -> new Cell(cell.x + anchorX, cell.y + anchorY))
                .collect(Collectors.toList());
    }

    private void addHistory(State state,
                            int seatNo,
                            String color,
                            String pieceCode,
                            int cellCount,
                            boolean pass,
                            int anchorX,
                            int anchorY,
                            int rotation,
                            boolean flipped,
                            List<Cell> placedCells) {
        MoveRecord record = new MoveRecord();
        record.turnNumber = state.moveHistory.size() + 1;
        record.seatNo = seatNo;
        record.color = color;
        record.pieceCode = pieceCode;
        record.cellCount = cellCount;
        record.pass = pass;
        record.anchorX = anchorX;
        record.anchorY = anchorY;
        record.rotation = rotation;
        record.flipped = flipped;
        record.placedCells = placedCells == null
                ? new ArrayList<>()
                : placedCells.stream().map(cell -> new Cell(cell.x, cell.y)).collect(Collectors.toList());
        state.moveHistory.add(record);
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

    private static PieceDef piece(String code, String name, Cell... cells) {
        PieceDef piece = new PieceDef();
        piece.code = code;
        piece.name = name;
        piece.size = cells.length;
        piece.cells = List.of(cells);
        return piece;
    }

    private static Cell c(int x, int y) {
        return new Cell(x, y);
    }

    private String signature(List<Cell> cells) {
        return cells.stream()
                .map(cell -> key(cell.x, cell.y))
                .collect(Collectors.joining("|"));
    }

    private String key(int x, int y) {
        return x + ":" + y;
    }

    public static class State {
        public String game;
        public int boardSize;
        public String variantCode;
        public int playerCount;
        public boolean duoRule;
        public String phase;
        public String currentColor;
        public int currentSeatNo;
        public int turnNumber;
        public int sharedGreenTurnIndex;
        public List<Integer> botSeatNos = new ArrayList<>();
        public List<TabletopBotProfile.Snapshot> botProfiles = new ArrayList<>();
        public List<String> colorOrder = new ArrayList<>();
        public List<StartPoint> startPoints = new ArrayList<>();
        public List<ColorState> colors = new ArrayList<>();
        public List<BoardCell> board = new ArrayList<>();
        public List<MoveRecord> moveHistory = new ArrayList<>();
        public List<PieceDef> pieces = new ArrayList<>();
        public List<ScoreSummary> scores = new ArrayList<>();
    }

    public static class ColorState {
        public String color;
        public String label;
        public int ownerSeatNo;
        public List<Integer> controllerSeatNos = new ArrayList<>();
        public boolean shared;
        public boolean scoring;
        public boolean passed;
        public String lastPieceCode;
        public int score;
        public List<String> remainingPieceCodes = new ArrayList<>();
    }

    public static class BoardCell {
        public int x;
        public int y;
        public String color;
        public String pieceCode;
        public int seatNo;
    }

    public static class StartPoint {
        public String color;
        public int x;
        public int y;
    }

    public static class MoveRecord {
        public int turnNumber;
        public int seatNo;
        public String color;
        public String pieceCode;
        public int cellCount;
        public boolean pass;
        public int anchorX;
        public int anchorY;
        public int rotation;
        public boolean flipped;
        public List<Cell> placedCells = new ArrayList<>();
    }

    public static class ScoreSummary {
        public String scoreKey;
        public String label;
        public List<String> colors = new ArrayList<>();
        public int score;
        public boolean winner;
    }

    public static class PieceDef {
        public String code;
        public String name;
        public int size;
        public List<Cell> cells = new ArrayList<>();
    }

    public static class Cell {
        public int x;
        public int y;

        public Cell() {
        }

        public Cell(int x, int y) {
            this.x = x;
            this.y = y;
        }

        @Override
        public boolean equals(Object other) {
            if (this == other) {
                return true;
            }
            if (!(other instanceof Cell)) {
                return false;
            }
            Cell cell = (Cell) other;
            return x == cell.x && y == cell.y;
        }

        @Override
        public int hashCode() {
            return Objects.hash(x, y);
        }
    }

    private static class Orientation {
        private int rotation;
        private boolean flipped;
        private List<Cell> cells = new ArrayList<>();
    }

    private static class BotMove {
        private String pieceCode;
        private int anchorX;
        private int anchorY;
        private int rotation;
        private boolean flipped;
    }

    private static class BoardContext {
        private int boardSize;
        private boolean duoRule;
        private final Set<String> occupied = new HashSet<>();
        private final Map<String, String> colorByCell = new HashMap<>();
        private final Set<String> colorsOnBoard = new HashSet<>();
        private Set<String> startPointKeys = new HashSet<>();
    }
}

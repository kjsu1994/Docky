import { useCallback, useEffect, useRef, useState } from "react";
import { getCrystalTheme } from "./blokusCrystalPalette.js";

const SPEED_KEY = "docky.blokus.speed";

const readSavedSpeed = () => {
  try {
    return typeof window !== "undefined" && window.localStorage.getItem(SPEED_KEY) === "2" ? 2 : 1;
  } catch {
    return 1;
  }
};

export const useBlokusChoreography = ({
  phase = "PLAYING",
  moveHistory = [],
  canvasRef = null,
  playFoley = () => {},
  haptic = () => {},
  confetti = () => {},
}) => {
  const [speedMultiplier, setSpeedMultiplier] = useState(readSavedSpeed);
  const [slamCellKeys, setSlamCellKeys] = useState(() => new Set());
  const [cutInEvent, setCutInEvent] = useState(null);

  const prevMoveCountRef = useRef(moveHistory.length);
  const prevPhaseRef = useRef(phase);
  const timersRef = useRef([]);

  const clearAllTimers = useCallback(() => {
    timersRef.current.forEach((id) => window.clearTimeout(id));
    timersRef.current = [];
  }, []);

  const toggleSpeed = useCallback(() => {
    setSpeedMultiplier((prev) => {
      const next = prev === 2 ? 1 : 2;
      try {
        window.localStorage.setItem(SPEED_KEY, String(next));
      } catch {
        // ignore
      }
      return next;
    });
  }, []);

  const skipChoreography = useCallback(() => {
    clearAllTimers();
    setCutInEvent(null);
    setSlamCellKeys(new Set());
  }, [clearAllTimers]);

  useEffect(() => () => clearAllTimers(), [clearAllTimers]);

  // AI 연속 수 포함 새로 추가된 moveHistory 항목을 순차 크리스탈 착지 연출!
  useEffect(() => {
    const prevCount = prevMoveCountRef.current;
    if (moveHistory.length > prevCount) {
      const addedMoves = moveHistory.slice(prevCount).slice(-4);
      const stepDelay = Math.round(280 / speedMultiplier);
      clearAllTimers();

      addedMoves.forEach((move, idx) => {
        const timerId = window.setTimeout(() => {
          const isPass = Boolean(move?.pass);
          const color = String(move?.color || "BLUE");
          const theme = getCrystalTheme(color);
          const pieceCode = String(move?.pieceCode ?? move?.piece_code ?? "");
          const cellCount = Number(move?.cellCount ?? move?.cell_count ?? 0);
          const placedCells = Array.isArray(move?.placedCells ?? move?.placed_cells)
            ? move.placedCells ?? move.placed_cells
            : [];

          if (isPass) {
            playFoley("blockPass");
            setCutInEvent({
              id: `pass-${move?.turnNumber ?? idx}`,
              badge: `${theme.name} PASS`,
              title: `${theme.name} 패스`,
              subtitle: "둘 수 있는 위치가 없어 다음 색으로 넘어갑니다.",
              color,
            });
          } else {
            playFoley("crystalPlace", { pieceSize: cellCount || 3 });
            haptic("place");
            if (placedCells.length) {
              setSlamCellKeys(new Set(placedCells.map((c) => `${c.x}:${c.y}`)));
              canvasRef?.current?.emitCrystalSlam?.(placedCells, color);
            }
            if (cellCount >= 5) {
              setCutInEvent({
                id: `pento-${move?.turnNumber ?? idx}`,
                badge: `${theme.jewelName} PENTOMINO`,
                title: `${theme.name} 5칸 돌파! (${pieceCode})`,
                subtitle: "대형 펜토미노로 영토를 넓혔습니다.",
                color,
              });
            }
          }
        }, idx * stepDelay);
        timersRef.current.push(timerId);
      });

      const clearId = window.setTimeout(() => {
        setSlamCellKeys(new Set());
        setCutInEvent(null);
      }, addedMoves.length * stepDelay + Math.round(1500 / speedMultiplier));
      timersRef.current.push(clearId);
    }
    prevMoveCountRef.current = moveHistory.length;
  }, [canvasRef, clearAllTimers, haptic, moveHistory, playFoley, speedMultiplier]);

  // 게임 종료 시 4색 프리즘 빅토리 버스트
  useEffect(() => {
    if (phase !== prevPhaseRef.current) {
      if (phase === "FINISHED") {
        playFoley("win");
        haptic("win");
        canvasRef?.current?.emitVictoryPrism?.();
        confetti({ count: 64 });
      }
      prevPhaseRef.current = phase;
    }
  }, [canvasRef, confetti, haptic, phase, playFoley]);

  return {
    speedMultiplier,
    toggleSpeed,
    slamCellKeys,
    cutInEvent,
    skipChoreography,
  };
};

export default useBlokusChoreography;

import { useEffect, useRef, useState } from "react";
import { useReactiveTheme } from "../shared/useReactiveTheme.js";
import { Game3DStageFrame } from "../shared/three3d/index.js";
import { DalmutiSceneEngine } from "./dalmuti3d/DalmutiSceneEngine.js";

/**
 * 달무티(Dalmuti) Pure Three.js 3D 왕실 연회 테이블 스테이지.
 */
export const Dalmuti3DStage = ({
  currentTrickRank = 0,
  currentTrickCount = 0,
  currentTrickName = "",
  turnOrderSeatNos = [],
  activeSeatNo = 0,
  mySeatNo = 0,
  handCountBySeat = {},
  playerName = (s) => `${s}번`,
  onSwitchTo2D = null,
  onWebGLFallback = null,
}) => {
  const isDark = useReactiveTheme();
  const canvasRef = useRef(null);
  const engineRef = useRef(null);
  const [topView, setTopView] = useState(false);
  const [projectedSeats, setProjectedSeats] = useState([]);

  const fallbackRef = useRef(onWebGLFallback);
  fallbackRef.current = onWebGLFallback;

  useEffect(() => {
    const canvas = canvasRef.current;
    if (!canvas) return undefined;
    try {
      const engine = new DalmutiSceneEngine(canvas, {
        onProjectLabels: ({ seats }) => setProjectedSeats(seats || []),
        onContextLost: () => fallbackRef.current?.(),
      });
      engineRef.current = engine;
      return () => {
        engine.dispose();
        engineRef.current = null;
      };
    } catch {
      fallbackRef.current?.();
      return undefined;
    }
  }, []);

  useEffect(() => {
    engineRef.current?.syncState({
      currentTrickRank,
      currentTrickCount,
      currentTrickName,
      turnOrderSeatNos,
      activeSeatNo,
      mySeatNo,
      handCountBySeat,
      darkMode: isDark,
    });
  }, [currentTrickRank, currentTrickCount, currentTrickName, turnOrderSeatNos, activeSeatNo, mySeatNo, handCountBySeat, isDark]);

  return (
    <Game3DStageFrame
      gameCode="dalmuti"
      title="달무티 3D 왕실 테이블"
      subtitle={currentTrickRank ? `현재 기준: No.${currentTrickRank} ${currentTrickName} × ${currentTrickCount}장` : "새 기준을 여는 차례입니다"}
      canvasRef={canvasRef}
      engineRef={engineRef}
      heightClass="h-[clamp(320px,46dvh,500px)] sm:h-[clamp(410px,54dvh,580px)]"
      topView={topView}
      onToggleTopView={() => {
        const next = engineRef.current?.toggleTopView?.();
        if (typeof next === "boolean") setTopView(next);
      }}
      onResetCamera={() => {
        engineRef.current?.resetCamera?.();
        setTopView(false);
      }}
      onSwitchTo2D={onSwitchTo2D}
      ariaLabel="달무티 3D 왕실 테이블"
      projectedSlot={
        <>
          {projectedSeats
            .filter((s) => s.visible && s.xPct > 4 && s.xPct < 96 && s.yPct > 8 && s.yPct < 94)
            .map((seat) => (
              <div
                key={`dl-seat-${seat.seatNo}`}
                style={{ left: `${seat.xPct}%`, top: `${seat.yPct}%` }}
                className={`absolute -translate-x-1/2 -translate-y-1/2 rounded-full border px-2 py-0.5 text-[10px] font-black whitespace-nowrap shadow-md backdrop-blur-xs ${
                  seat.isActive
                    ? "border-amber-300 bg-amber-400/95 text-slate-950"
                    : seat.isOut
                      ? "border-emerald-300/60 bg-emerald-950/85 text-emerald-200"
                      : "border-white/20 bg-slate-950/80 text-white"
                }`}
              >
                {seat.rankOrder === 1 ? "👑 " : `${seat.rankOrder}. `}
                {playerName(seat.seatNo)} · {seat.cardsLeft}장
              </div>
            ))}
        </>
      }
    />
  );
};

export default Dalmuti3DStage;

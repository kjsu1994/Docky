import { useEffect, useRef, useState } from "react";
import { useReactiveTheme } from "../shared/useReactiveTheme.js";
import { Game3DStageFrame } from "../shared/three3d/index.js";
import { PokerSceneEngine } from "./poker3d/PokerSceneEngine.js";

/**
 * 포커(Poker) Pure Three.js 3D 카지노 테이블 아레나.
 */
export const Poker3DStage = ({
  phase = "",
  phaseLabel = "",
  pot = 0,
  activeSeatNo = 0,
  dealerSeatNo = 0,
  mySeatNo = 0,
  communityCards = [],
  pokerPlayers = [],
  winningCardIdSet = new Set(),
  isFiveCardDraw = false,
  pokerPlayerName = (p) => `${p?.seatNo || ""}번`,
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
      const engine = new PokerSceneEngine(canvas, {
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
      phase,
      pot,
      activeSeatNo,
      dealerSeatNo,
      mySeatNo,
      communityCards,
      pokerPlayers,
      winningCardIdSet,
      isFiveCardDraw,
      darkMode: isDark,
    });
  }, [phase, pot, activeSeatNo, dealerSeatNo, mySeatNo, communityCards, pokerPlayers, winningCardIdSet, isFiveCardDraw, isDark]);

  const playerBySeat = new Map(
    pokerPlayers.map((p) => [Number(p?.seatNo ?? p?.seat_no ?? 0), p]),
  );

  return (
    <Game3DStageFrame
      gameCode="poker"
      title="포커 3D VIP 테이블"
      subtitle={`${phaseLabel || "진행 중"} · 중앙 팟 ${Number(pot || 0).toLocaleString("ko-KR")}칩`}
      canvasRef={canvasRef}
      engineRef={engineRef}
      heightClass="h-[clamp(330px,48dvh,540px)] sm:h-[clamp(430px,56dvh,620px)]"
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
      ariaLabel="포커 3D 카지노 테이블"
      projectedSlot={
        <>
          {projectedSeats
            .filter((s) => s.visible && s.xPct > 4 && s.xPct < 96 && s.yPct > 8 && s.yPct < 94)
            .map((seat) => {
              const pObj = playerBySeat.get(seat.seatNo);
              const name = pObj ? pokerPlayerName(pObj) : `${seat.seatNo}번`;
              return (
                <div
                  key={`pk-seat-${seat.seatNo}`}
                  style={{ left: `${seat.xPct}%`, top: `${seat.yPct}%` }}
                  className={`absolute -translate-x-1/2 -translate-y-1/2 rounded-xl border px-2 py-0.5 text-[10px] font-black shadow-md backdrop-blur-xs ${
                    seat.winner
                      ? "border-amber-300 bg-amber-400/90 text-slate-950"
                      : seat.isActive
                        ? "border-emerald-300 bg-emerald-500/90 text-slate-950"
                        : seat.folded
                          ? "border-white/10 bg-slate-950/60 text-slate-400"
                          : "border-white/20 bg-slate-950/80 text-white"
                  }`}
                >
                  <div className="flex items-center gap-1 whitespace-nowrap">
                    {seat.isDealer && <span className="rounded bg-amber-300 px-1 text-[8px] text-slate-950">D</span>}
                    <span className="max-w-[68px] truncate">{name}</span>
                    <span className="tabular-nums text-amber-200">{seat.chips}</span>
                  </div>
                </div>
              );
            })}
        </>
      }
    />
  );
};

export default Poker3DStage;

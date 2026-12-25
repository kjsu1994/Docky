import { useEffect, useRef, useState } from "react";
import { Game3DStageFrame } from "../shared/three3d/index.js";
import { MafiaSceneEngine } from "./mafia3d/MafiaSceneEngine.js";

/**
 * 마피아(Mafia) Pure Three.js 3D 느와르 마을 광장 스테이지.
 */
export const Mafia3DStage = ({
  mafiaPlayers = [],
  phase = "DISCUSSION",
  phaseLabel = "",
  mySeatNo = 0,
  selectableSeatNos = [],
  selectedTargetSeatNo = 0,
  voteCounts = {},
  playerNameBySeat = (s) => `${s}번`,
  onSelectTarget = () => {},
  onSwitchTo2D = null,
  onWebGLFallback = null,
}) => {
  const canvasRef = useRef(null);
  const engineRef = useRef(null);
  const [topView, setTopView] = useState(false);
  const [projectedSeats, setProjectedSeats] = useState([]);

  const callbacksRef = useRef({ onSelectTarget, onWebGLFallback });
  callbacksRef.current = { onSelectTarget, onWebGLFallback };

  useEffect(() => {
    const canvas = canvasRef.current;
    if (!canvas) return undefined;
    try {
      const engine = new MafiaSceneEngine(canvas, {
        onSelectSeat: (seatNo) => callbacksRef.current.onSelectTarget?.(seatNo),
        onProjectLabels: ({ seats }) => setProjectedSeats(seats || []),
        onContextLost: () => callbacksRef.current.onWebGLFallback?.(),
      });
      engineRef.current = engine;
      return () => {
        engine.dispose();
        engineRef.current = null;
      };
    } catch {
      callbacksRef.current.onWebGLFallback?.();
      return undefined;
    }
  }, []);

  const selectableList = Array.from(selectableSeatNos || []);

  useEffect(() => {
    engineRef.current?.syncState({
      mafiaPlayers,
      phase,
      mySeatNo,
      selectableSeatNos: selectableList,
      selectedTargetSeatNo,
      voteCounts,
    });
  }, [mafiaPlayers, phase, mySeatNo, selectableSeatNos, selectedTargetSeatNo, voteCounts]);

  return (
    <Game3DStageFrame
      gameCode="mafia"
      title="마피아 3D 마을 광장"
      subtitle={selectableList.length > 0 ? `${phaseLabel} · 대상을 3D 피규어에서 직접 탭하세요` : `${phaseLabel} · 모닥불 광장 감시`}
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
      ariaLabel="마피아 3D 마을 광장"
      projectedSlot={
        <>
          {projectedSeats
            .filter((s) => s.visible && s.xPct > 4 && s.xPct < 96 && s.yPct > 8 && s.yPct < 94)
            .map((seat) => (
              <div
                key={`mf-3d-${seat.seatNo}`}
                style={{ left: `${seat.xPct}%`, top: `${seat.yPct}%` }}
                className={`absolute -translate-x-1/2 -translate-y-1/2 rounded-full border px-2 py-0.5 text-[10px] font-black whitespace-nowrap shadow-md ${
                  seat.isSelected
                    ? "border-rose-300 bg-rose-600/95 text-white"
                    : !seat.alive
                      ? "border-white/10 bg-slate-950/75 text-slate-400 line-through"
                      : seat.isMe
                        ? "border-sky-300 bg-sky-500/90 text-slate-950"
                        : "border-white/20 bg-slate-950/80 text-white"
                }`}
              >
                {playerNameBySeat(seat.seatNo)}
                {seat.votes > 0 ? ` · ${seat.votes}표` : ""}
              </div>
            ))}
        </>
      }
    />
  );
};

export default Mafia3DStage;

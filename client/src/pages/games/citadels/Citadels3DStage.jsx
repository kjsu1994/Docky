import { useEffect, useRef, useState } from "react";
import { useReactiveTheme } from "../shared/useReactiveTheme.js";
import { Game3DStageFrame } from "../shared/three3d/index.js";
import { CitadelsSceneEngine } from "./citadels3d/CitadelsSceneEngine.js";

/**
 * 시티델(Citadels) Pure Three.js 3D 중세 미니어처 도시 스카이라인 스테이지.
 */
export const Citadels3DStage = ({
  citadelsPlayers = [],
  activeSeatNo = 0,
  crownSeatNo = 0,
  mySeatNo = 0,
  playerName = (s) => `${s}번`,
  onSwitchTo2D = null,
  onWebGLFallback = null,
}) => {
  const isDark = useReactiveTheme();
  const canvasRef = useRef(null);
  const engineRef = useRef(null);
  const [topView, setTopView] = useState(false);
  const [projectedCities, setProjectedCities] = useState([]);

  const fallbackRef = useRef(onWebGLFallback);
  fallbackRef.current = onWebGLFallback;

  useEffect(() => {
    const canvas = canvasRef.current;
    if (!canvas) return undefined;
    try {
      const engine = new CitadelsSceneEngine(canvas, {
        onProjectLabels: ({ cities }) => setProjectedCities(cities || []),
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
      citadelsPlayers,
      activeSeatNo,
      crownSeatNo,
      mySeatNo,
      darkMode: isDark,
    });
  }, [citadelsPlayers, activeSeatNo, crownSeatNo, mySeatNo, isDark]);

  return (
    <Game3DStageFrame
      gameCode="citadels"
      title="시티델 3D 왕국 스카이라인"
      subtitle="구역을 건설할수록 3D 미니어처 성채와 궁전이 솟아오릅니다"
      canvasRef={canvasRef}
      engineRef={engineRef}
      heightClass="h-[clamp(330px,48dvh,520px)] sm:h-[clamp(430px,56dvh,600px)]"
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
      ariaLabel="시티델 3D 미니어처 도시 보드"
      projectedSlot={
        <>
          {projectedCities
            .filter((c) => c.visible && c.xPct > 4 && c.xPct < 96 && c.yPct > 8 && c.yPct < 94)
            .map((city) => (
              <div
                key={`cit-3d-${city.seatNo}`}
                style={{ left: `${city.xPct}%`, top: `${city.yPct}%` }}
                className={`absolute -translate-x-1/2 -translate-y-1/2 rounded-full border px-2 py-0.5 text-[10px] font-black whitespace-nowrap shadow-md ${
                  city.isActive
                    ? "border-amber-300 bg-amber-400/95 text-slate-950"
                    : "border-white/20 bg-slate-950/80 text-white"
                }`}
              >
                {city.isCrown ? "👑 " : ""}
                {playerName(city.seatNo)} · {city.districtCount}/8 · 💰{city.gold}
              </div>
            ))}
        </>
      }
    />
  );
};

export default Citadels3DStage;

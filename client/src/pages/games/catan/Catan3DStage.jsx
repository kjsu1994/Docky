import { useEffect, useRef, useState } from "react";
import { useReactiveTheme } from "../shared/useReactiveTheme.js";
import { Game3DStageFrame } from "../shared/three3d/index.js";
import { CatanSceneEngine } from "./catan3d/CatanSceneEngine.js";

const PORT_SHORT = {
  ANY: "3:1",
  BRICK: "벽돌",
  LUMBER: "목재",
  WOOL: "양털",
  GRAIN: "곡물",
  ORE: "광석",
};

/**
 * 카탄(Catan) Pure Three.js 3D 육각 군도 인터랙티브 스테이지.
 */
export const Catan3DStage = ({
  hexes = [],
  edges = [],
  vertices = [],
  ports = [],
  catanPlayers = [],
  radius = 8.4,
  selectedHexId = null,
  selectedEdgeId = null,
  selectedVertexId = null,
  robberHexId = null,
  pirateHexId = null,
  lastRoll = 0,
  die1 = 0,
  die2 = 0,
  zoom = 1,
  onSelectHex = () => {},
  onSelectEdge = () => {},
  onSelectVertex = () => {},
  onSwitchTo2D = null,
  onWebGLFallback = null,
}) => {
  const isDark = useReactiveTheme();
  const canvasRef = useRef(null);
  const engineRef = useRef(null);
  const [topView, setTopView] = useState(false);
  const [projectedPorts, setProjectedPorts] = useState([]);

  const callbacksRef = useRef({ onSelectHex, onSelectEdge, onSelectVertex, onWebGLFallback });
  callbacksRef.current = { onSelectHex, onSelectEdge, onSelectVertex, onWebGLFallback };

  useEffect(() => {
    const canvas = canvasRef.current;
    if (!canvas) return undefined;
    try {
      const engine = new CatanSceneEngine(canvas, {
        onSelectHex: (id) => callbacksRef.current.onSelectHex?.(id),
        onSelectEdge: (id) => callbacksRef.current.onSelectEdge?.(id),
        onSelectVertex: (id) => callbacksRef.current.onSelectVertex?.(id),
        onProjectLabels: ({ ports: nextPorts }) => setProjectedPorts(nextPorts || []),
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

  useEffect(() => {
    engineRef.current?.syncState({
      hexes,
      edges,
      vertices,
      ports,
      catanPlayers,
      radius,
      selectedHexId,
      selectedEdgeId,
      selectedVertexId,
      robberHexId,
      pirateHexId,
      lastRoll,
      die1,
      die2,
      zoom,
      darkMode: isDark,
    });
  }, [
    hexes,
    edges,
    vertices,
    ports,
    catanPlayers,
    radius,
    selectedHexId,
    selectedEdgeId,
    selectedVertexId,
    robberHexId,
    pirateHexId,
    lastRoll,
    die1,
    die2,
    zoom,
    isDark,
  ]);

  return (
    <Game3DStageFrame
      gameCode="catan"
      title="카탄 3D 군도"
      subtitle={lastRoll ? `최근 주사위 합 ${lastRoll}` : "정점·변·타일을 직접 탭해 건설하세요"}
      canvasRef={canvasRef}
      engineRef={engineRef}
      heightClass="h-[clamp(360px,56dvh,600px)] sm:h-[clamp(480px,64dvh,700px)]"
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
      ariaLabel="카탄 3D 인터랙티브 보드"
      projectedSlot={
        <>
          {projectedPorts
            .filter((p) => p.visible && p.xPct > 4 && p.xPct < 96 && p.yPct > 8 && p.yPct < 92)
            .map((port) => (
              <div
                key={`catan-port-${port.id}`}
                style={{ left: `${port.xPct}%`, top: `${port.yPct}%` }}
                className="absolute -translate-x-1/2 -translate-y-1/2 rounded-full border border-sky-300/45 bg-slate-950/80 px-1.5 py-0.5 text-[9px] font-black text-sky-100 shadow-sm backdrop-blur-xs"
              >
                ⚓ {port.resource === "ANY" ? `${port.ratio}:1` : `${PORT_SHORT[port.resource] || port.resource} ${port.ratio}:1`}
              </div>
            ))}
        </>
      }
    />
  );
};

export default Catan3DStage;

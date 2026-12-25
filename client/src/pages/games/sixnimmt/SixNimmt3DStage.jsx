import { useEffect, useRef, useState } from "react";
import { useReactiveTheme } from "../shared/useReactiveTheme.js";
import { Game3DStageFrame } from "../shared/three3d/index.js";
import { SixNimmtSceneEngine } from "./sixnimmt3d/SixNimmtSceneEngine.js";

/**
 * 6 nimmt!(젝스님트) Pure Three.js 3D 알파인 카드 레일 스테이지.
 */
export const SixNimmt3DStage = ({
  boardRows = [],
  needsRowChoice = false,
  recommendedRowIndex = -1,
  selectedRowIndex = -1,
  bustRowIndex = -1,
  onChooseRow = () => {},
  onSwitchTo2D = null,
  onWebGLFallback = null,
}) => {
  const isDark = useReactiveTheme();
  const canvasRef = useRef(null);
  const engineRef = useRef(null);
  const [topView, setTopView] = useState(false);
  const [projectedRows, setProjectedRows] = useState([]);

  const callbacksRef = useRef({ onChooseRow, onWebGLFallback });
  callbacksRef.current = { onChooseRow, onWebGLFallback };

  useEffect(() => {
    const canvas = canvasRef.current;
    if (!canvas) return undefined;
    try {
      const engine = new SixNimmtSceneEngine(canvas, {
        onChooseRow: (idx) => callbacksRef.current.onChooseRow?.(idx),
        onProjectLabels: ({ rows }) => setProjectedRows(rows || []),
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
      boardRows,
      needsRowChoice,
      recommendedRowIndex,
      selectedRowIndex,
      bustRowIndex,
      darkMode: isDark,
    });
  }, [boardRows, needsRowChoice, recommendedRowIndex, selectedRowIndex, bustRowIndex, isDark]);

  return (
    <Game3DStageFrame
      gameCode="six-nimmt"
      title="6 nimmt! 3D 알파인 보드"
      subtitle={needsRowChoice ? "회수할 3D 행을 직접 탭하세요!" : "4개 카드 레일 · 6번째 칸 회수 주의"}
      canvasRef={canvasRef}
      engineRef={engineRef}
      heightClass="h-[clamp(340px,50dvh,540px)] sm:h-[clamp(440px,58dvh,620px)]"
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
      ariaLabel="6 nimmt! 3D 알파인 보드"
      projectedSlot={
        <>
          {projectedRows
            .filter((r) => r.visible)
            .map((row) => (
              <div
                key={`sn-row-${row.rowIndex}`}
                style={{ left: `${Math.max(8, row.xPct)}%`, top: `${row.yPct}%` }}
                className={`absolute -translate-x-1/2 -translate-y-1/2 rounded-full border px-2 py-0.5 text-[10px] font-black whitespace-nowrap shadow-md ${
                  row.isRec
                    ? "border-emerald-300 bg-emerald-500/95 text-slate-950"
                    : row.isFull
                      ? "border-rose-300 bg-rose-600/95 text-white"
                      : "border-amber-300/40 bg-slate-950/80 text-amber-200"
                }`}
              >
                {row.rowIndex + 1}행 · {row.penalty}벌점
              </div>
            ))}
        </>
      }
    />
  );
};

export default SixNimmt3DStage;

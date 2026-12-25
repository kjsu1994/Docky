import { useEffect, useRef, useState } from "react";
import { useReactiveTheme } from "../shared/useReactiveTheme.js";
import { Game3DStageFrame } from "../shared/three3d/index.js";
import { NoThanksSceneEngine } from "./nothanks3d/NoThanksSceneEngine.js";

/**
 * 노 땡스(No Thanks) Pure Three.js 3D 황금 금고 테이블 스테이지.
 */
export const NoThanks3DStage = ({
  currentCard = null,
  potChips = 0,
  deckRemaining = 0,
  connected = false,
  isBridge = false,
  onSwitchTo2D = null,
  onWebGLFallback = null,
}) => {
  const isDark = useReactiveTheme();
  const canvasRef = useRef(null);
  const engineRef = useRef(null);
  const [topView, setTopView] = useState(false);

  const fallbackRef = useRef(onWebGLFallback);
  fallbackRef.current = onWebGLFallback;

  useEffect(() => {
    const canvas = canvasRef.current;
    if (!canvas) return undefined;
    try {
      const engine = new NoThanksSceneEngine(canvas, {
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
      currentCard,
      potChips,
      deckRemaining,
      connected,
      isBridge,
      darkMode: isDark,
    });
  }, [currentCard, potChips, deckRemaining, connected, isBridge, isDark]);

  return (
    <Game3DStageFrame
      gameCode="no-thanks"
      title="노 땡스 3D 황금 금고"
      subtitle={`현재 카드 #${currentCard ?? "-"} · 쌓인 칩 ${potChips}개 · 남은 덱 ${deckRemaining}장`}
      canvasRef={canvasRef}
      engineRef={engineRef}
      heightClass="h-[clamp(310px,44dvh,480px)] sm:h-[clamp(390px,52dvh,540px)]"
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
      ariaLabel="노 땡스 3D 금고 테이블"
    />
  );
};

export default NoThanks3DStage;

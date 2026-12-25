import { useEffect, useRef, useState } from "react";
import { useReactiveTheme } from "../shared/useReactiveTheme.js";
import { Game3DStageFrame } from "../shared/three3d/index.js";
import { TelestrationsSceneEngine } from "./telestrations3d/TelestrationsSceneEngine.js";

/**
 * 텔레스트레이션(Telestrations) Pure Three.js 3D 아티스트 데스크 & 스프링 스케치북 스테이지.
 */
export const Telestrations3DStage = ({
  phaseLabel = "",
  stepNo = 1,
  totalSteps = 4,
  leftText = "",
  rightText = "",
  imageData = "",
  completedCount = 0,
  totalPlayers = 4,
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
      const engine = new TelestrationsSceneEngine(canvas, {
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
      phaseLabel,
      stepNo,
      totalSteps,
      leftText,
      rightText,
      imageData,
      completedCount,
      totalPlayers,
      darkMode: isDark,
    });
  }, [phaseLabel, stepNo, totalSteps, leftText, rightText, imageData, completedCount, totalPlayers, isDark]);

  return (
    <Game3DStageFrame
      gameCode="telestrations"
      title="텔레스트레이션 3D 스케치북 데스크"
      subtitle={`${phaseLabel} · ${stepNo}/${totalSteps}단계 · 완료 ${completedCount}/${totalPlayers}명`}
      canvasRef={canvasRef}
      engineRef={engineRef}
      heightClass="h-[clamp(290px,42dvh,440px)] sm:h-[clamp(360px,48dvh,480px)]"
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
      ariaLabel="텔레스트레이션 3D 스케치북 데스크"
    />
  );
};

export default Telestrations3DStage;

import { useCallback, useEffect, useState } from "react";
import { Box, Compass, Layers, Maximize2, Minimize2, RotateCcw, ZoomIn, ZoomOut } from "lucide-react";
import { supportsWebGL } from "./createThreeStageRuntime.js";

/**
 * 게임별 3D / 2D 뷰 모드 상태를 localStorage에 기억하는 공용 훅.
 * - 기본값은 3D이며, reducedMotion 또는 WebGL 미지원 환경에서는 자동으로 2D로 안전 폴백한다.
 */
export const useGame3DMode = (gameKey, { reducedMotion = false, default3D = true } = {}) => {
  const storageKey = `docky_3d_mode_${gameKey}`;
  const [prefer3D, setPrefer3D] = useState(() => {
    if (typeof window === "undefined") return default3D;
    try {
      const saved = window.localStorage.getItem(storageKey);
      if (saved === "2d") return false;
      if (saved === "3d") return true;
    } catch {
      // storage access optional
    }
    return default3D;
  });
  const [webglFailed, setWebglFailed] = useState(false);

  const webglOk = supportsWebGL() && !webglFailed;
  const is3D = Boolean(prefer3D && !reducedMotion && webglOk);

  const setMode = useCallback(
    (next3D) => {
      const value = Boolean(next3D);
      setPrefer3D(value);
      if (value) setWebglFailed(false);
      try {
        window.localStorage.setItem(storageKey, value ? "3d" : "2d");
      } catch {
        // ignore
      }
    },
    [storageKey],
  );

  const handleWebGLFallback = useCallback(() => {
    setWebglFailed(true);
  }, []);

  return {
    is3D,
    webglOk,
    prefer3D,
    setMode,
    switchTo2D: () => setMode(false),
    switchTo3D: () => setMode(true),
    handleWebGLFallback,
  };
};

/**
 * 2D 뷰에서 3D 뷰로 복귀할 수 있는 컴팩트 배지 토글 버튼.
 */
export const Game3DModeTogglePill = ({ is3D, onToggle, disabled = false, className = "" }) => (
  <button
    type="button"
    disabled={disabled}
    onClick={() => onToggle(!is3D)}
    data-smoke="game-3d-mode-toggle"
    className={`inline-flex items-center gap-1.5 rounded-full border px-2.5 py-1 text-[11px] font-black transition active:scale-95 disabled:opacity-45 ${
      is3D
        ? "border-amber-300/60 bg-slate-900/80 text-amber-200 hover:bg-slate-900"
        : "border-sky-300/60 bg-sky-500/15 text-sky-700 hover:bg-sky-500/25 dark:text-sky-200"
    } ${className}`}
  >
    {is3D ? <Layers className="h-3.5 w-3.5" /> : <Box className="h-3.5 w-3.5" />}
    <span>{is3D ? "2D 보기" : "3D 보기"}</span>
  </button>
);

/**
 * 모든 3D 보드게임 스테이지가 공유하는 반응형 풀블리드 캔버스 컨테이너.
 * - 확대/축소(+/-), 전체화면 크게 보기(Maximize), 탑뷰/시점 초기화, 2D 전환을 기본 제공한다.
 */
export const Game3DStageFrame = ({
  gameCode,
  title,
  subtitle = "",
  canvasRef,
  engineRef = null,
  heightClass = "h-[clamp(350px,54dvh,580px)] sm:h-[clamp(460px,62dvh,680px)]",
  topView = false,
  onToggleTopView = null,
  onResetCamera = null,
  onZoomIn = null,
  onZoomOut = null,
  onSwitchTo2D = null,
  extraControls = null,
  topLeftSlot = null,
  projectedSlot = null,
  bottomSlot = null,
  ariaLabel = "3D 게임 보드",
  className = "",
}) => {
  const [hintVisible, setHintVisible] = useState(true);
  const [expanded, setExpanded] = useState(false);

  useEffect(() => {
    const timer = window.setTimeout(() => setHintVisible(false), 4500);
    return () => window.clearTimeout(timer);
  }, []);

  useEffect(() => {
    const eng = engineRef?.current;
    eng?.runtime?.setWheelZoomEnabled?.(expanded);
    const raf = requestAnimationFrame(() => {
      eng?.runtime?.resize?.();
    });
    if (!expanded) return () => cancelAnimationFrame(raf);

    const onKeyDown = (e) => {
      if (e.key === "Escape") setExpanded(false);
    };
    window.addEventListener("keydown", onKeyDown);
    return () => {
      cancelAnimationFrame(raf);
      window.removeEventListener("keydown", onKeyDown);
    };
  }, [expanded, engineRef]);

  const handleZoomIn = () => {
    if (onZoomIn) onZoomIn();
    else engineRef?.current?.runtime?.zoomIn?.();
  };

  const handleZoomOut = () => {
    if (onZoomOut) onZoomOut();
    else engineRef?.current?.runtime?.zoomOut?.();
  };

  const handleReset = () => {
    if (onResetCamera) onResetCamera();
    else engineRef?.current?.resetCamera?.();
  };

  const canZoom = Boolean(onZoomIn || engineRef);

  return (
    <div
      data-smoke={`${gameCode}-3d-stage`}
      data-expanded={expanded ? "true" : "false"}
      className={
        expanded
          ? "fixed inset-0 z-[70] h-[100dvh] w-[100vw] overflow-hidden bg-slate-950"
          : `relative w-full overflow-hidden rounded-3xl border border-slate-700/40 bg-slate-950 shadow-2xl ${heightClass} ${className}`
      }
    >
      <canvas
        ref={canvasRef}
        aria-label={ariaLabel}
        className="block h-full w-full touch-none select-none cursor-grab active:cursor-grabbing"
      />

      {/* 3D->2D 투영 라벨 레이어 */}
      {projectedSlot && (
        <div className="pointer-events-none absolute inset-0 overflow-hidden">{projectedSlot}</div>
      )}

      {/* 좌상단 상태 배지 */}
      <div className="pointer-events-none absolute left-3 top-3 z-10 flex max-w-[44%] flex-col gap-1 sm:max-w-[55%]">
        <div className="pointer-events-auto inline-flex max-w-full items-center gap-1.5 rounded-full border border-white/15 bg-slate-950/75 px-2.5 py-1 text-[11px] font-black text-white backdrop-blur-md sm:px-3">
          <Box className="h-3.5 w-3.5 shrink-0 text-amber-300" />
          <span className="truncate">{title}</span>
          <span className="shrink-0 rounded bg-amber-400/20 px-1.5 py-0.5 text-[9px] font-black text-amber-200">3D</span>
        </div>
        {subtitle && (
          <div className="hidden w-fit rounded-full border border-white/10 bg-slate-950/65 px-2.5 py-0.5 text-[10px] font-bold text-slate-200 backdrop-blur-sm sm:block">
            {subtitle}
          </div>
        )}
        {topLeftSlot}
      </div>

      {/* 우상단 줌(+/-) · 크게보기 · 카메라 · 2D 전환 컨트롤 */}
      <div className="absolute right-3 top-3 z-10 flex flex-wrap items-center justify-end gap-1">
        {extraControls}
        {canZoom && (
          <div className="inline-flex items-center overflow-hidden rounded-full border border-white/15 bg-slate-950/75 backdrop-blur-md">
            <button
              type="button"
              onClick={handleZoomOut}
              title="축소"
              aria-label="3D 보드 축소"
              className="p-1.5 text-slate-200 transition hover:bg-white/15 active:scale-95"
            >
              <ZoomOut className="h-3.5 w-3.5" />
            </button>
            <button
              type="button"
              onClick={handleZoomIn}
              title="확대"
              aria-label="3D 보드 확대"
              data-smoke={`${gameCode}-3d-zoom-in`}
              className="border-l border-white/15 p-1.5 text-amber-200 transition hover:bg-white/15 active:scale-95"
            >
              <ZoomIn className="h-3.5 w-3.5" />
            </button>
          </div>
        )}
        <button
          type="button"
          onClick={() => setExpanded((v) => !v)}
          title={expanded ? "원래 크기로" : "크게 보기 (전체화면)"}
          aria-label={expanded ? "3D 보드 축소" : "3D 보드 크게 보기"}
          data-smoke={`${gameCode}-3d-expand`}
          className={`inline-flex items-center gap-1 rounded-full border px-2 py-1 text-[11px] font-black backdrop-blur-md transition active:scale-95 ${
            expanded
              ? "border-amber-300 bg-amber-400 text-slate-950"
              : "border-white/15 bg-slate-950/75 text-slate-100 hover:bg-slate-900"
          }`}
        >
          {expanded ? <Minimize2 className="h-3.5 w-3.5" /> : <Maximize2 className="h-3.5 w-3.5" />}
          <span className="hidden sm:inline">{expanded ? "닫기" : "크게"}</span>
        </button>
        {onToggleTopView && (
          <button
            type="button"
            onClick={onToggleTopView}
            title="탑뷰 / 입체뷰 전환"
            className={`inline-flex items-center gap-1 rounded-full border px-2 py-1 text-[11px] font-black backdrop-blur-md transition active:scale-95 ${
              topView
                ? "border-sky-300/70 bg-sky-500/30 text-sky-100"
                : "border-white/15 bg-slate-950/75 text-slate-200 hover:bg-slate-900"
            }`}
          >
            <Compass className="h-3.5 w-3.5" />
            <span className="hidden md:inline">{topView ? "입체뷰" : "탑뷰"}</span>
          </button>
        )}
        {onResetCamera && (
          <button
            type="button"
            onClick={handleReset}
            title="시점 초기화"
            className="inline-flex items-center justify-center rounded-full border border-white/15 bg-slate-950/75 p-1.5 text-slate-200 backdrop-blur-md transition hover:bg-slate-900 active:scale-95"
          >
            <RotateCcw className="h-3.5 w-3.5" />
          </button>
        )}
        {onSwitchTo2D && !expanded && (
          <button
            type="button"
            onClick={onSwitchTo2D}
            data-smoke={`${gameCode}-switch-2d`}
            className="inline-flex items-center gap-1 rounded-full border border-white/15 bg-slate-950/75 px-2 py-1 text-[11px] font-black text-slate-100 backdrop-blur-md transition hover:bg-slate-900 active:scale-95"
          >
            <Layers className="h-3.5 w-3.5 text-sky-300" />
            <span>2D</span>
          </button>
        )}
      </div>

      {/* 드래그/핀치 안내 힌트 */}
      {hintVisible && (
        <div className="pointer-events-none absolute bottom-3 left-3 z-10 rounded-full border border-white/10 bg-slate-950/65 px-2.5 py-1 text-[10px] font-bold text-slate-300 backdrop-blur-sm">
          드래그 회전 · +/- 또는 핀치 확대 · 크게 보기 지원
        </div>
      )}

      {/* 하단 커스텀 오버레이 */}
      {bottomSlot && (
        <div className="pointer-events-none absolute inset-x-3 bottom-3 z-10 flex items-end justify-between gap-2">
          {bottomSlot}
        </div>
      )}
    </div>
  );
};

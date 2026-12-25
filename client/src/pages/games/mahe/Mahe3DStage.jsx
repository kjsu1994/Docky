import { useCallback, useEffect, useMemo, useRef, useState } from "react";
import { AnimatePresence, m } from "motion/react";
import { Box, Compass, Layers, RotateCcw, Sparkles, Waves, X } from "lucide-react";
import { useReactiveTheme } from "../shared/useReactiveTheme.js";
import { getMaheTurtlePalette, MaheTurtleArt } from "./MaheAnimatedTurtle.jsx";
import { MaheSceneEngine } from "./mahe3d/MaheSceneEngine.js";

const shortenMaheName = (name, maxLen = 4) => {
  const clean = String(name || "").trim();
  if (clean.length <= maxLen) return clean;
  return `${clean.slice(0, maxLen)}…`;
};

const supportsWebGL = () => {
  if (typeof document === "undefined") return false;
  try {
    const testCanvas = document.createElement("canvas");
    return Boolean(testCanvas.getContext("webgl2") || testCanvas.getContext("webgl"));
  } catch {
    return false;
  }
};

/**
 * 마헤(Mahe) Pure Three.js 3D 인터랙티브 열대 섬 디오라마 스테이지.
 * - MaheIslandStage(2D)와 동일한 Props 계약으로 동작하며, WebGL 미지원/컨텍스트 손실 시 2D로 자동 폴백한다.
 */
export const Mahe3DStage = ({
  trackSize = 21,
  activePosition = 0,
  activeSeatNo = 0,
  mySeatNo = 0,
  highlightedSeatNo = null,
  onHighlightSeat = () => {},
  projectedSteps = 0,
  projectedDestination = 0,
  projectedScores = false,
  currentEgg = null,
  eggDeckLength = 0,
  finalEggRound = false,
  dice = [],
  diceSum = 0,
  isBust = false,
  phase = "ROLLING",
  winnerSeats = [],
  startSeatNos = [],
  visualStacks = new Map(),
  playerName = (s) => `${s}번`,
  reducedMotion = false,
  isPlayingChoreography = false,
  hoppingSeats = [],
  hopTick = 0,
  stackPopup = null,
  bustEffect = null,
  eggFlight = null,
  finishArchGlow = false,
  cutInEvent = null,
  dizzySeats = [],
  celebratingSeats = [],
  tensionLevel = 0,
  onSkipChoreography = () => {},
  onSwitchTo2D = null,
  onWebGLFallback = null,
}) => {
  const isDark = useReactiveTheme();
  const canvasRef = useRef(null);
  const engineRef = useRef(null);
  const [topView, setTopView] = useState(false);
  const [inspectedPos, setInspectedPos] = useState(null);
  const [projected, setProjected] = useState({
    stacks: [],
    shrine: { xPct: 50, yPct: 38, visible: true },
    beach: { xPct: 50, yPct: 72, visible: true },
    beachCount: 0,
  });

  const latestPropsRef = useRef(null);
  latestPropsRef.current = {
    trackSize,
    activePosition,
    activeSeatNo,
    mySeatNo,
    highlightedSeatNo,
    projectedSteps,
    projectedDestination,
    projectedScores,
    currentEgg,
    finalEggRound,
    dice,
    isBust,
    phase,
    winnerSeats,
    startSeatNos,
    visualStacks,
    isPlayingChoreography,
    hoppingSeats,
    hopTick,
    stackPopup,
    bustEffect,
    eggFlight,
    finishArchGlow,
    dizzySeats,
    celebratingSeats,
    darkMode: isDark,
  };

  const handleSelectTile = useCallback(
    (pos) => {
      if (latestPropsRef.current?.isPlayingChoreography) {
        onSkipChoreography?.();
        return;
      }
      if (pos === null || pos === undefined) {
        setInspectedPos(null);
        onHighlightSeat?.(null);
        return;
      }
      const seats = pos === 0
        ? (latestPropsRef.current?.startSeatNos || [])
        : (latestPropsRef.current?.visualStacks?.get(pos) || []);
      if (!seats.length) {
        setInspectedPos(null);
        onHighlightSeat?.(null);
        return;
      }
      setInspectedPos((prev) => {
        if (prev === pos) {
          onHighlightSeat?.(null);
          return null;
        }
        onHighlightSeat?.(Number(seats[seats.length - 1]));
        return pos;
      });
    },
    [onHighlightSeat, onSkipChoreography],
  );

  // Three.js 엔진 초기화 및 ResizeObserver 연결
  useEffect(() => {
    const canvas = canvasRef.current;
    if (!canvas) return undefined;
    if (!supportsWebGL()) {
      onWebGLFallback?.();
      return undefined;
    }

    let engine = null;
    try {
      const initialMood = finalEggRound ? "sunset" : isDark ? "night" : "day";
      engine = new MaheSceneEngine(canvas, {
        trackSize,
        mood: initialMood,
        onSelectTile: handleSelectTile,
        onProjectLabels: (next) => setProjected(next),
        onContextLost: () => onWebGLFallback?.(),
      });
      engineRef.current = engine;
      if (latestPropsRef.current) {
        engine.syncState(latestPropsRef.current);
      }
    } catch {
      onWebGLFallback?.();
      return undefined;
    }

    const parent = canvas.parentElement;
    const ro = typeof ResizeObserver !== "undefined" && parent
      ? new ResizeObserver(() => engineRef.current?.resize())
      : null;
    if (ro && parent) ro.observe(parent);

    return () => {
      ro?.disconnect();
      engine?.dispose();
      engineRef.current = null;
    };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [trackSize]);

  // 상태 변경 시 3D 씬 동기화
  useEffect(() => {
    engineRef.current?.syncState(latestPropsRef.current);
  }, [
    activePosition,
    activeSeatNo,
    bustEffect,
    celebratingSeats,
    currentEgg,
    dice,
    dizzySeats,
    eggFlight,
    finalEggRound,
    finishArchGlow,
    highlightedSeatNo,
    hopTick,
    hoppingSeats,
    isBust,
    isDark,
    isPlayingChoreography,
    mySeatNo,
    phase,
    projectedDestination,
    projectedScores,
    projectedSteps,
    stackPopup,
    startSeatNos,
    trackSize,
    visualStacks,
    winnerSeats,
  ]);

  const inspectedSeats = useMemo(() => {
    if (inspectedPos === null) return [];
    if (inspectedPos === 0) return startSeatNos;
    return visualStacks.get(inspectedPos) || [];
  }, [inspectedPos, startSeatNos, visualStacks]);

  const isDanger = tensionLevel >= 2;

  return (
    <div
      className={`relative my-1.5 h-[min(76vw,340px)] min-h-[285px] w-full select-none overflow-hidden rounded-[1.5rem] shadow-[0_24px_60px_-18px_rgba(8,145,178,0.5)] ring-2 transition-all duration-500 sm:my-2 sm:h-[440px] sm:rounded-[1.75rem] lg:h-[clamp(480px,62vh,680px)] ${
        bustEffect
          ? "mahe-board-shake ring-rose-400/85"
          : finalEggRound
            ? "ring-amber-300/90 shadow-[0_24px_70px_-14px_rgba(245,158,11,0.55)]"
            : isDanger
              ? "ring-rose-400/75"
              : "ring-cyan-300/75 dark:ring-cyan-500/40"
      }`}
      data-smoke="mahe-3d-stage"
      data-mahe-view-mode="3d"
    >
      {/* 3D WebGL 캔버스 */}
      <canvas
        ref={canvasRef}
        className="block h-full w-full cursor-grab touch-pan-y active:cursor-grabbing"
        aria-label="마헤 3D 열대 섬 디오라마 보드"
      />

      {/* 상단 좌측: 3D 배지 & 주사위 요약 */}
      <div className="pointer-events-none absolute left-3 top-3 z-20 flex flex-wrap items-center gap-1.5">
        <span className="inline-flex items-center gap-1 rounded-full border border-white/25 bg-slate-950/60 px-2.5 py-1 text-[10px] font-black text-cyan-200 backdrop-blur-md">
          <Box className="h-3 w-3 text-cyan-300" />
          3D 디오라마
        </span>
        {dice.length > 0 && (
          <span
            className={`hidden items-center gap-1 rounded-full border px-2.5 py-1 text-[10px] font-black backdrop-blur-md sm:inline-flex ${
              isBust
                ? "border-rose-400/60 bg-rose-600/85 text-white"
                : "border-amber-300/45 bg-slate-950/65 text-amber-200"
            }`}
          >
            주사위 합 {diceSum} {isBust ? "· 버스트!" : `(${dice.join("+")})`}
          </span>
        )}
      </div>

      {/* 상단 우측: 카메라 시점 전환 / 리셋 / 2D 전환 */}
      <div className="absolute right-3 top-3 z-20 flex items-center gap-1.5">
        <button
          type="button"
          onClick={() => {
            const next = engineRef.current?.toggleTopView();
            setTopView(Boolean(next));
          }}
          title={topView ? "45° 디오라마 시점" : "위에서 내려다보기"}
          aria-label="카메라 시점 전환"
          className="inline-flex h-8 items-center gap-1 rounded-full border border-white/25 bg-slate-950/60 px-2.5 text-[10px] font-black text-white backdrop-blur-md transition hover:bg-slate-900/85"
        >
          <Compass className="h-3.5 w-3.5 text-amber-300" />
          <span className="hidden sm:inline">{topView ? "디오라마" : "탑뷰"}</span>
        </button>
        <button
          type="button"
          onClick={() => {
            engineRef.current?.resetCamera();
            setTopView(false);
          }}
          title="카메라 시점 초기화"
          aria-label="카메라 초기화"
          className="inline-flex h-8 w-8 items-center justify-center rounded-full border border-white/25 bg-slate-950/60 text-white backdrop-blur-md transition hover:bg-slate-900/85"
        >
          <RotateCcw className="h-3.5 w-3.5" />
        </button>
        {onSwitchTo2D && (
          <button
            type="button"
            onClick={onSwitchTo2D}
            data-smoke="mahe-view-toggle"
            className="inline-flex h-8 items-center gap-1 rounded-full border border-white/25 bg-slate-950/60 px-2.5 text-[10px] font-black text-white backdrop-blur-md transition hover:bg-slate-900/85"
          >
            <Layers className="h-3.5 w-3.5 text-emerald-300" />
            <span>2D</span>
          </button>
        )}
      </div>

      {/* 3D -> 2D 투영 HTML 오버레이: 중앙 황금 알 점수 & 트랙 위 거북이 이름표 */}
      <div className="pointer-events-none absolute inset-0 z-10 overflow-hidden">
        {/* 중앙 황금 알 신전 라벨 */}
        {projected.shrine?.visible && (
          <div
            className="absolute -translate-x-1/2 -translate-y-1/2"
            style={{
              left: `${Math.max(18, Math.min(82, projected.shrine.xPct))}%`,
              top: `${Math.max(18, Math.min(72, projected.shrine.yPct))}%`,
            }}
          >
            <div className="flex flex-col items-center">
              <span className="whitespace-nowrap rounded-full border border-amber-300/75 bg-slate-950/75 px-2.5 py-0.5 text-[11px] font-black text-amber-300 shadow-lg backdrop-blur-sm">
                {currentEgg !== null ? `황금 알 ${currentEgg}점` : "알 정산 완료"}
              </span>
              {eggDeckLength > 0 && (
                <span className="mt-0.5 whitespace-nowrap rounded-full bg-slate-950/55 px-1.5 py-0.5 text-[9px] font-bold text-amber-100/90">
                  남은 알 {eggDeckLength}개
                </span>
              )}
            </div>
          </div>
        )}

        {/* 출발 해변 대기 카운트 */}
        {projected.beach?.visible && projected.beachCount > 0 && (
          <div
            className="absolute -translate-x-1/2 -translate-y-1/2"
            style={{
              left: `${Math.max(15, Math.min(85, projected.beach.xPct))}%`,
              top: `${Math.max(60, Math.min(90, projected.beach.yPct))}%`,
            }}
          >
            <span className="whitespace-nowrap rounded-full border border-sky-300/40 bg-slate-950/65 px-2 py-0.5 text-[10px] font-black text-sky-100 backdrop-blur-sm">
              출발 해변 · {projected.beachCount}마리
            </span>
          </div>
        )}

        {/* 각 점유 칸의 최상단 거북이 미니 이름표 & 스택 수 */}
        {projected.stacks.map((item) => {
          const palette = getMaheTurtlePalette(item.topSeat);
          const isMeTop = item.topSeat === Number(mySeatNo);
          const hasMeInStack = item.seats.includes(Number(mySeatNo));
          const isTopActive = item.topSeat === Number(activeSeatNo);
          return (
            <div
              key={`label-pos-${item.pos}`}
              className="absolute -translate-x-1/2 -translate-y-full transition-[left,top] duration-100"
              style={{
                left: `${Math.max(8, Math.min(92, item.xPct))}%`,
                top: `${Math.max(10, Math.min(90, item.yPct))}%`,
              }}
            >
              <div
                className={`inline-flex items-center gap-1 whitespace-nowrap rounded-full border px-2 py-0.5 text-[10px] font-black shadow-md backdrop-blur-sm ${
                  isTopActive
                    ? "border-emerald-300 bg-emerald-950/85 text-emerald-100"
                    : hasMeInStack
                      ? "border-sky-300 bg-sky-950/85 text-sky-100"
                      : "border-white/30 bg-slate-950/75 text-white"
                }`}
              >
                <span
                  className="inline-block h-2.5 w-2.5 shrink-0 rounded-full border border-white/70"
                  style={{ backgroundColor: palette.shell }}
                />
                <span>{isMeTop ? "나" : shortenMaheName(playerName(item.topSeat), 4)}</span>
                {item.seats.length > 1 && (
                  <span className="rounded-full bg-amber-400 px-1 text-[9px] font-black text-slate-950">
                    ×{item.seats.length}
                  </span>
                )}
              </div>
            </div>
          );
        })}
      </div>

      {/* 하단 안내(드래그 회전 / 칸 클릭) */}
      <div className="pointer-events-none absolute bottom-2.5 left-1/2 z-10 -translate-x-1/2">
        <span className="whitespace-nowrap rounded-full bg-slate-950/50 px-2.5 py-0.5 text-[10px] font-bold text-white/80 backdrop-blur-sm">
          드래그로 섬 회전 · 거북이 터치로 업기 확인
        </span>
      </div>

      {/* 시네마틱 컷인 배너 (버스트 / 업기 / 결승 돌파 — pointer-events-none) */}
      <AnimatePresence>
        {cutInEvent && (
          <m.div
            key={cutInEvent.key}
            initial={reducedMotion ? { opacity: 1 } : { opacity: 0, y: -14, scale: 0.9 }}
            animate={{ opacity: 1, y: 0, scale: 1 }}
            exit={{ opacity: 0, y: -10, scale: 0.95 }}
            className="pointer-events-none absolute left-1/2 top-14 z-30 w-[86%] max-w-xs -translate-x-1/2"
          >
            <div
              className={`rounded-2xl border px-3.5 py-2 text-center shadow-2xl backdrop-blur-md ${
                cutInEvent.tone === "bust"
                  ? "border-rose-300/70 bg-rose-600/90 text-white"
                  : cutInEvent.tone === "egg" || cutInEvent.tone === "win"
                    ? "border-amber-200/80 bg-amber-500/92 text-slate-950"
                    : "border-emerald-200/80 bg-emerald-600/90 text-white"
              }`}
            >
              <div className="flex items-center justify-center gap-1.5 text-sm font-black">
                {cutInEvent.tone === "bust" ? <Waves className="h-4 w-4" /> : <Sparkles className="h-4 w-4" />}
                <span>{cutInEvent.title}</span>
              </div>
              {cutInEvent.subtitle && (
                <div className="mt-0.5 text-[11px] font-bold opacity-95">{cutInEvent.subtitle}</div>
              )}
            </div>
          </m.div>
        )}
      </AnimatePresence>

      {/* 칸/거북이 스택 인스펙터 팝오버 */}
      <AnimatePresence>
        {inspectedPos !== null && inspectedSeats.length > 0 && (
          <m.div
            initial={{ opacity: 0, y: 12 }}
            animate={{ opacity: 1, y: 0 }}
            exit={{ opacity: 0, y: 10 }}
            className="absolute bottom-9 left-1/2 z-30 w-[88%] max-w-xs -translate-x-1/2 rounded-2xl border border-line bg-surface/95 p-3 shadow-2xl backdrop-blur-md"
          >
            <div className="flex items-center justify-between gap-2">
              <div className="text-xs font-black text-ink">
                {inspectedPos === 0 ? "출발 해변" : `${inspectedPos}번 디딤돌`} · {inspectedSeats.length}마리
              </div>
              <button
                type="button"
                onClick={() => {
                  setInspectedPos(null);
                  onHighlightSeat?.(null);
                }}
                aria-label="닫기"
                className="inline-flex h-6 w-6 items-center justify-center rounded-full bg-control text-ink-muted hover:text-ink"
              >
                <X className="h-3.5 w-3.5" />
              </button>
            </div>
            <div className="mt-2 space-y-1.5">
              {[...inspectedSeats].reverse().map((seatNo, idx) => {
                const isTop = idx === 0 && inspectedPos > 0;
                const isMe = Number(seatNo) === Number(mySeatNo);
                return (
                  <div
                    key={`inspect-seat-${seatNo}`}
                    className="flex items-center justify-between gap-2 rounded-xl border border-line/70 bg-control/60 px-2.5 py-1.5"
                  >
                    <div className="flex min-w-0 items-center gap-2">
                      <MaheTurtleArt seatNo={seatNo} size="compact" isMe={isMe} />
                      <span className="truncate text-xs font-black text-ink">
                        {playerName(seatNo)}
                      </span>
                    </div>
                    <div className="flex shrink-0 items-center gap-1">
                      {isTop && (
                        <span className="rounded-full bg-amber-500/20 px-2 py-0.5 text-[10px] font-black text-amber-700 dark:text-amber-300">
                          맨 위 지휘
                        </span>
                      )}
                      {isMe && (
                        <span className="rounded-full bg-sky-500/20 px-2 py-0.5 text-[10px] font-black text-sky-700 dark:text-sky-300">
                          나
                        </span>
                      )}
                    </div>
                  </div>
                );
              })}
            </div>
          </m.div>
        )}
      </AnimatePresence>
    </div>
  );
};

export default Mahe3DStage;

import { useEffect, useState } from "react";
import { AnimatePresence, m } from "motion/react";
import { Crown, Flame, Moon, Sparkles, Sun, Zap } from "lucide-react";
import { SPRING_BANNER } from "../motionTokens.js";

const TONE_MAP = {
  turn: {
    shell: "border-emerald-400/50 bg-emerald-950/90 text-emerald-50 dark:bg-emerald-950/95 shadow-[0_14px_36px_rgba(16,185,129,0.28)]",
    badge: "bg-emerald-400/20 text-emerald-200",
    Icon: Zap,
  },
  gold: {
    shell: "border-amber-400/55 bg-slate-950/90 text-amber-50 dark:bg-slate-900/95 shadow-[0_14px_36px_rgba(245,158,11,0.28)]",
    badge: "bg-amber-400/20 text-amber-200",
    Icon: Crown,
  },
  phase: {
    shell: "border-sky-400/50 bg-slate-950/90 text-sky-50 dark:bg-slate-900/95 shadow-[0_14px_36px_rgba(56,189,248,0.24)]",
    badge: "bg-sky-400/20 text-sky-200",
    Icon: Sparkles,
  },
  danger: {
    shell: "border-rose-400/55 bg-rose-950/90 text-rose-50 dark:bg-rose-950/95 shadow-[0_14px_36px_rgba(244,63,94,0.28)]",
    badge: "bg-rose-400/20 text-rose-200",
    Icon: Flame,
  },
  night: {
    shell: "border-indigo-400/55 bg-indigo-950/95 text-indigo-50 shadow-[0_14px_36px_rgba(99,102,241,0.3)]",
    badge: "bg-indigo-400/20 text-indigo-200",
    Icon: Moon,
  },
  day: {
    shell: "border-amber-300/70 bg-amber-50/95 text-amber-950 dark:border-amber-400/45 dark:bg-amber-950/95 dark:text-amber-50 shadow-[0_14px_36px_rgba(245,158,11,0.22)]",
    badge: "bg-amber-500/20 text-amber-800 dark:text-amber-200",
    Icon: Sun,
  },
};

/**
 * 비차단(pointer-events-none) 시네마틱 턴/페이즈 배너.
 * 360px 모바일에서는 상단 슬림 필 형태로 자동 축소해 보드와 액션 버튼을 가리지 않는다.
 */
export const GamePhaseBanner = ({
  signal = "",
  title = "",
  subtitle = "",
  tone = "phase",
  durationMs = 1750,
}) => {
  const [visible, setVisible] = useState(false);

  useEffect(() => {
    if (!signal || !title) {
      setVisible(false);
      return undefined;
    }
    setVisible(true);
    const timer = window.setTimeout(() => setVisible(false), durationMs);
    return () => window.clearTimeout(timer);
  }, [durationMs, signal, title]);

  const style = TONE_MAP[tone] || TONE_MAP.phase;
  const Icon = style.Icon;

  return (
    <div
      className="pointer-events-none sticky top-[70px] z-40 flex h-0 w-full justify-center overflow-visible px-2 sm:top-[76px]"
      aria-live="polite"
      data-smoke="game-phase-banner"
    >
      <AnimatePresence mode="wait">
        {visible && title && (
          <m.div
            key={signal}
            initial={{ opacity: 0, y: -18, scale: 0.9 }}
            animate={{ opacity: 1, y: 0, scale: 1 }}
            exit={{ opacity: 0, y: -12, scale: 0.94 }}
            transition={SPRING_BANNER}
            className={`game-banner-sweep inline-flex h-fit max-w-[92vw] items-center gap-2 rounded-full border px-3.5 py-2 backdrop-blur-xl sm:gap-3 sm:px-5 sm:py-2.5 ${style.shell}`}
          >
            <span className={`flex h-7 w-7 shrink-0 items-center justify-center rounded-full ring-1 ring-white/25 sm:h-8 sm:w-8 ${style.badge}`}>
              <Icon className="h-3.5 w-3.5 sm:h-4 sm:w-4" />
            </span>
            <div className="min-w-0 leading-tight">
              <div className="truncate text-xs font-black tracking-tight sm:text-[15px]">{title}</div>
              {subtitle && (
                <div className="hidden truncate text-[11px] font-semibold opacity-85 sm:block">{subtitle}</div>
              )}
            </div>
          </m.div>
        )}
      </AnimatePresence>
    </div>
  );
};

export default GamePhaseBanner;

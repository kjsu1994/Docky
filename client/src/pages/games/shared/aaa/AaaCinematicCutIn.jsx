import { useEffect, useState } from "react";
import { AnimatePresence, m } from "motion/react";
import { Crown, Flame, Shield, Skull, Sparkles, Swords } from "lucide-react";

const TONE_MAP = {
  gold: {
    bg: "from-amber-500/95 via-yellow-400/95 to-amber-600/95 text-slate-950 border-amber-200",
    glow: "shadow-[0_0_45px_rgba(251,191,36,0.55)]",
    Icon: Crown,
  },
  crimson: {
    bg: "from-rose-700/95 via-red-600/95 to-rose-900/95 text-white border-rose-300/70",
    glow: "shadow-[0_0_45px_rgba(244,63,94,0.55)]",
    Icon: Swords,
  },
  arcane: {
    bg: "from-violet-700/95 via-purple-600/95 to-indigo-900/95 text-white border-violet-300/70",
    glow: "shadow-[0_0_45px_rgba(168,85,247,0.55)]",
    Icon: Sparkles,
  },
  emerald: {
    bg: "from-emerald-600/95 via-teal-500/95 to-emerald-800/95 text-white border-emerald-300/70",
    glow: "shadow-[0_0_45px_rgba(16,185,129,0.55)]",
    Icon: Shield,
  },
  noir: {
    bg: "from-slate-900/95 via-zinc-900/95 to-rose-950/95 text-rose-100 border-rose-400/60",
    glow: "shadow-[0_0_45px_rgba(225,29,72,0.5)]",
    Icon: Skull,
  },
  fire: {
    bg: "from-orange-600/95 via-amber-500/95 to-red-700/95 text-white border-amber-200/80",
    glow: "shadow-[0_0_45px_rgba(249,115,22,0.55)]",
    Icon: Flame,
  },
};

/**
 * 하스스톤 · 발라트로 스타일 0.95초 시네마틱 이벤트 컷인.
 * - pointer-events-none으로 모바일·PC 조작을 0% 방해하면서 강렬한 타격감과 몰입감을 제공한다.
 */
export const AaaCinematicCutIn = ({
  signal = "",
  badge = "",
  title = "",
  subtitle = "",
  tone = "gold",
  durationMs = 1150,
  reducedMotion = false,
}) => {
  const [visibleKey, setVisibleKey] = useState("");

  useEffect(() => {
    if (!signal || !title || reducedMotion) return undefined;
    setVisibleKey(signal);
    const timer = window.setTimeout(() => setVisibleKey(""), durationMs);
    return () => window.clearTimeout(timer);
  }, [signal, title, durationMs, reducedMotion]);

  const preset = TONE_MAP[tone] || TONE_MAP.gold;
  const IconComp = preset.Icon;

  return (
    <AnimatePresence>
      {visibleKey && (
        <m.div
          key={visibleKey}
          initial={{ opacity: 0, scale: 0.86, y: -14 }}
          animate={{ opacity: 1, scale: 1, y: 0 }}
          exit={{ opacity: 0, scale: 1.06, y: -8 }}
          transition={{ type: "spring", stiffness: 420, damping: 26 }}
          className="pointer-events-none fixed inset-x-4 top-20 z-[65] mx-auto flex max-w-md justify-center sm:top-24"
          aria-hidden="true"
        >
          <div
            className={`relative flex items-center gap-3 overflow-hidden rounded-2xl border-2 bg-gradient-to-r px-4 py-3 backdrop-blur-md ${preset.bg} ${preset.glow}`}
          >
            <div className="flex h-10 w-10 shrink-0 items-center justify-center rounded-xl bg-black/20">
              <IconComp className="h-5 w-5" />
            </div>
            <div className="min-w-0">
              {badge && (
                <div className="text-[10px] font-black uppercase tracking-[0.2em] opacity-85">
                  {badge}
                </div>
              )}
              <div className="truncate text-base font-black tracking-tight sm:text-lg">{title}</div>
              {subtitle && <div className="truncate text-xs font-bold opacity-90">{subtitle}</div>}
            </div>
          </div>
        </m.div>
      )}
    </AnimatePresence>
  );
};

export default AaaCinematicCutIn;

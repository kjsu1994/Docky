import { createContext, useCallback, useContext, useMemo, useRef, useState } from "react";
import { LazyMotion, MotionConfig } from "motion/react";
import { Volume2, VolumeX, Sparkles } from "lucide-react";
import { prefersReducedMotion } from "../utils/motion.js";
import { playFoleySound, triggerGameHaptic } from "../hooks/useGameSound.js";
import BoardGameFxCanvas from "./BoardGameFxCanvas.jsx";

const SOUND_KEY = "docky.game.sound";
const MOTION_KEY = "docky.game.reducedMotion";

const readStoredBool = (key, fallback) => {
  try {
    if (typeof window === "undefined") return fallback;
    const raw = window.localStorage.getItem(key);
    if (raw === "true") return true;
    if (raw === "false") return false;
    return fallback;
  } catch {
    return fallback;
  }
};

const writeStoredBool = (key, value) => {
  try {
    if (typeof window !== "undefined") {
      window.localStorage.setItem(key, value ? "true" : "false");
    }
  } catch {
    // 스토리지 제한 환경에서는 무시
  }
};

const loadMotionFeatures = () => import("motion/react").then((mod) => mod.domMax);

const noopFx = {
  soundEnabled: true,
  reducedMotion: false,
  toggleSound: () => {},
  toggleReducedMotion: () => {},
  playFoley: () => {},
  haptic: () => {},
  burstAtElement: () => {},
  chipArcBetween: () => {},
  confetti: () => {},
  impactAtElement: () => {},
  setAmbientMood: () => {},
};

const GameMotionContext = createContext(noopFx);

export const useGameFx = () => useContext(GameMotionContext);

export const GameMotionControls = ({ className = "" }) => {
  const { soundEnabled, reducedMotion, toggleSound, toggleReducedMotion } = useGameFx();

  return (
    <div
      className={`inline-flex items-center gap-1 rounded-full border border-line/80 bg-surface/85 px-1.5 py-1 text-[11px] font-bold shadow-sm backdrop-blur-md ${className}`}
      data-smoke="game-motion-controls"
    >
      <button
        type="button"
        onClick={toggleSound}
        className={`inline-flex min-h-[30px] items-center gap-1 rounded-full px-2.5 py-1 transition ${
          soundEnabled
            ? "bg-amber-500/15 text-amber-700 dark:text-amber-300"
            : "text-ink-muted hover:bg-control"
        }`}
        aria-pressed={soundEnabled}
        title={soundEnabled ? "효과음·진동 끄기" : "효과음·진동 켜기"}
      >
        {soundEnabled ? <Volume2 className="h-3.5 w-3.5" /> : <VolumeX className="h-3.5 w-3.5" />}
        <span className="hidden sm:inline">{soundEnabled ? "효과음" : "음소거"}</span>
      </button>
      <button
        type="button"
        onClick={toggleReducedMotion}
        className={`inline-flex min-h-[30px] items-center gap-1 rounded-full px-2.5 py-1 transition ${
          !reducedMotion
            ? "bg-sky-500/15 text-sky-700 dark:text-sky-300"
            : "text-ink-muted hover:bg-control"
        }`}
        aria-pressed={!reducedMotion}
        title={reducedMotion ? "연출 애니메이션 켜기" : "모션 최소화"}
      >
        <Sparkles className="h-3.5 w-3.5" />
        <span className="hidden sm:inline">{reducedMotion ? "저모션" : "연출"}</span>
      </button>
    </div>
  );
};

export const GameMotionProvider = ({ children, className = "" }) => {
  const fxRef = useRef(null);
  const [soundEnabled, setSoundEnabled] = useState(() => readStoredBool(SOUND_KEY, true));
  const [userReducedMotion, setUserReducedMotion] = useState(() => readStoredBool(MOTION_KEY, false));

  const reducedMotion = userReducedMotion || prefersReducedMotion();

  const toggleSound = useCallback(() => {
    setSoundEnabled((prev) => {
      const next = !prev;
      writeStoredBool(SOUND_KEY, next);
      if (next) {
        playFoleySound("chip");
      }
      return next;
    });
  }, []);

  const toggleReducedMotion = useCallback(() => {
    setUserReducedMotion((prev) => {
      const next = !prev;
      writeStoredBool(MOTION_KEY, next);
      return next;
    });
  }, []);

  const playFoley = useCallback((kind, options) => {
    if (!soundEnabled) return;
    playFoleySound(kind, options);
  }, [soundEnabled]);

  const haptic = useCallback((pattern = "tap") => {
    if (!soundEnabled || reducedMotion) return;
    triggerGameHaptic(pattern);
  }, [reducedMotion, soundEnabled]);

  const relativeCenter = (el) => {
    const canvasRect = fxRef.current?.getCanvasRect?.();
    if (!canvasRect || !el?.getBoundingClientRect) return null;
    const rect = el.getBoundingClientRect();
    return {
      x: rect.left - canvasRect.left + rect.width / 2,
      y: rect.top - canvasRect.top + rect.height / 2,
    };
  };

  const burstAtElement = useCallback((el, { tone = "gold", count = 14 } = {}) => {
    if (reducedMotion) return;
    const pos = relativeCenter(el);
    fxRef.current?.emitSparkBurst?.({
      x: pos?.x,
      y: pos?.y,
      tone,
      count,
    });
  }, [reducedMotion]);

  const impactAtElement = useCallback((el, { tone = "gold", radius } = {}) => {
    if (reducedMotion) return;
    const pos = relativeCenter(el);
    fxRef.current?.emitImpactRing?.({
      x: pos?.x,
      y: pos?.y,
      tone,
      radius,
    });
  }, [reducedMotion]);

  const chipArcBetween = useCallback((fromEl, toEl, { tone = "gold", count = 3 } = {}) => {
    if (reducedMotion) return;
    const from = relativeCenter(fromEl);
    const to = relativeCenter(toEl);
    fxRef.current?.emitChipArc?.({
      x0: from?.x,
      y0: from?.y,
      x1: to?.x,
      y1: to?.y,
      tone,
      count,
    });
  }, [reducedMotion]);

  const confetti = useCallback((opts = {}) => {
    if (reducedMotion) return;
    fxRef.current?.emitConfetti?.(opts);
  }, [reducedMotion]);

  const setAmbientMood = useCallback((mood = "none") => {
    if (reducedMotion) {
      fxRef.current?.setAmbientMood?.("none");
      return;
    }
    fxRef.current?.setAmbientMood?.(mood);
  }, [reducedMotion]);

  const value = useMemo(() => ({
    soundEnabled,
    reducedMotion,
    toggleSound,
    toggleReducedMotion,
    playFoley,
    haptic,
    burstAtElement,
    impactAtElement,
    chipArcBetween,
    confetti,
    setAmbientMood,
  }), [
    burstAtElement,
    chipArcBetween,
    confetti,
    haptic,
    impactAtElement,
    playFoley,
    reducedMotion,
    setAmbientMood,
    soundEnabled,
    toggleReducedMotion,
    toggleSound,
  ]);

  return (
    <GameMotionContext.Provider value={value}>
      <MotionConfig reducedMotion={reducedMotion ? "always" : "user"}>
        <LazyMotion features={loadMotionFeatures}>
          <div className={`game-motion-stage relative ${className}`} data-motion-reduced={reducedMotion ? "true" : "false"}>
            {children}
            <BoardGameFxCanvas ref={fxRef} disabled={reducedMotion} />
          </div>
        </LazyMotion>
      </MotionConfig>
    </GameMotionContext.Provider>
  );
};

export default GameMotionProvider;

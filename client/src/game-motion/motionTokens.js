/**
 * Tactile Luxury 보드게임 모션 디자인 토큰.
 * 다크/라이트 모드, 모바일/웹 비율, 터치 포인터 환경을 모두 반영한다.
 */

export const SPRING_TACTILE = {
  type: "spring",
  stiffness: 520,
  damping: 32,
  mass: 0.78,
};

export const SPRING_CARD_DEAL = {
  type: "spring",
  stiffness: 340,
  damping: 27,
  mass: 0.9,
};

export const SPRING_DICE_SETTLE = {
  type: "spring",
  stiffness: 410,
  damping: 21,
  mass: 1.05,
};

export const SPRING_PIECE_SNAP = {
  type: "spring",
  stiffness: 480,
  damping: 26,
  mass: 0.85,
};

export const SPRING_BANNER = {
  type: "spring",
  stiffness: 390,
  damping: 30,
  mass: 0.85,
};

export const EASE_LUXURY = [0.22, 1, 0.36, 1];

export const FX_PALETTES = {
  dark: {
    gold: ["#fde68a", "#fbbf24", "#f59e0b", "#fffbeb"],
    emerald: ["#6ee7b7", "#34d399", "#10b981", "#ecfdf5"],
    sky: ["#7dd3fc", "#38bdf8", "#0ea5e9", "#f0f9ff"],
    rose: ["#fda4af", "#fb7185", "#f43f5e", "#fff1f2"],
    violet: ["#c4b5fd", "#a78bfa", "#8b5cf6", "#f5f3ff"],
    diamond: ["#ffffff", "#e2e8f0", "#cbd5e1", "#f8fafc"],
    sapphire: ["#93c5fd", "#3b82f6", "#1d4ed8", "#dbeafe"],
    ruby: ["#fda4af", "#f43f5e", "#be123c", "#ffe4e6"],
    onyx: ["#94a3b8", "#475569", "#1e293b", "#cbd5e1"],
    celebration: ["#fde047", "#38bdf8", "#34d399", "#fb7185", "#c084fc", "#f59e0b"],
    blendMode: "lighter",
    ringAlpha: 0.72,
    ambientNight: "rgba(129, 140, 248, 0.32)",
    ambientDay: "rgba(251, 191, 36, 0.24)",
  },
  light: {
    gold: ["#d97706", "#f59e0b", "#b45309", "#fbbf24"],
    emerald: ["#059669", "#10b981", "#047857", "#34d399"],
    sky: ["#0284c7", "#0ea5e9", "#0369a1", "#38bdf8"],
    rose: ["#e11d48", "#f43f5e", "#be123c", "#fb7185"],
    violet: ["#7c3aed", "#8b5cf6", "#6d28d9", "#a78bfa"],
    diamond: ["#64748b", "#94a3b8", "#475569", "#cbd5e1"],
    sapphire: ["#1d4ed8", "#2563eb", "#1e40af", "#60a5fa"],
    ruby: ["#be123c", "#e11d48", "#9f1239", "#fb7185"],
    onyx: ["#1e293b", "#334155", "#0f172a", "#64748b"],
    celebration: ["#d97706", "#0284c7", "#059669", "#e11d48", "#7c3aed", "#ea580c"],
    blendMode: "source-over",
    ringAlpha: 0.56,
    ambientNight: "rgba(79, 70, 229, 0.22)",
    ambientDay: "rgba(217, 119, 6, 0.18)",
  },
};

export const detectDarkTheme = () => {
  if (typeof document === "undefined") return false;
  const explicit = document.documentElement?.dataset?.theme;
  if (explicit === "dark") return true;
  if (explicit === "light") return false;
  return typeof window !== "undefined"
    && typeof window.matchMedia === "function"
    && window.matchMedia("(prefers-color-scheme: dark)").matches;
};

export const getThemeFxPalette = (isDark = detectDarkTheme()) => (
  isDark ? FX_PALETTES.dark : FX_PALETTES.light
);

export const isCompactViewport = () => (
  typeof window !== "undefined" && (window.innerWidth < 640 || window.innerHeight < 760)
);

export const isTouchPointer = () => (
  typeof window !== "undefined"
  && typeof window.matchMedia === "function"
  && window.matchMedia("(hover: none), (pointer: coarse)").matches
);

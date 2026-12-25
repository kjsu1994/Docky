/**
 * 스플렌더 6종 보석 메타데이터·색약 친화 컷팅 실루엣·르네상스 카드 팔레트.
 * 다크/라이트 듀얼 테마에서 높은 명암비와 보석 광택을 동시에 보장한다.
 */

export const STANDARD_GEMS = ["DIAMOND", "SAPPHIRE", "EMERALD", "RUBY", "ONYX"];
export const ALL_GEMS = ["DIAMOND", "SAPPHIRE", "EMERALD", "RUBY", "ONYX", "GOLD"];

export const GEM_META = {
  DIAMOND: {
    key: "DIAMOND",
    label: "다이아몬드",
    short: "다이아",
    fxKey: "diamond",
    face: "from-slate-50 via-slate-100 to-slate-300",
    rim: "#94a3b8",
    rimDark: "#475569",
    chipBg: "#f8fafc",
    chipText: "#0f172a",
    badgeDark: "bg-slate-100 text-slate-900 border-slate-300",
    badgeLight: "bg-slate-100 text-slate-900 border-slate-300",
    cardDark: "from-slate-800/95 via-slate-900/95 to-slate-950",
    cardLight: "from-slate-50 via-white to-slate-100",
    glow: "rgba(226, 232, 240, 0.45)",
    accent: "#cbd5e1",
  },
  SAPPHIRE: {
    key: "SAPPHIRE",
    label: "사파이어",
    short: "사파이어",
    fxKey: "sapphire",
    face: "from-sky-400 via-blue-600 to-blue-900",
    rim: "#2563eb",
    rimDark: "#1e3a8a",
    chipBg: "#2563eb",
    chipText: "#ffffff",
    badgeDark: "bg-blue-600 text-white border-blue-300/70",
    badgeLight: "bg-blue-600 text-white border-blue-700",
    cardDark: "from-blue-950/95 via-slate-900/95 to-indigo-950",
    cardLight: "from-sky-50 via-blue-50/90 to-indigo-50",
    glow: "rgba(59, 130, 246, 0.48)",
    accent: "#3b82f6",
  },
  EMERALD: {
    key: "EMERALD",
    label: "에메랄드",
    short: "에메랄드",
    fxKey: "emerald",
    face: "from-emerald-300 via-emerald-600 to-emerald-950",
    rim: "#059669",
    rimDark: "#064e3b",
    chipBg: "#059669",
    chipText: "#ffffff",
    badgeDark: "bg-emerald-600 text-white border-emerald-300/70",
    badgeLight: "bg-emerald-600 text-white border-emerald-700",
    cardDark: "from-emerald-950/95 via-slate-900/95 to-teal-950",
    cardLight: "from-emerald-50 via-teal-50/80 to-emerald-100/70",
    glow: "rgba(16, 185, 129, 0.48)",
    accent: "#10b981",
  },
  RUBY: {
    key: "RUBY",
    label: "루비",
    short: "루비",
    fxKey: "ruby",
    face: "from-rose-400 via-rose-600 to-red-950",
    rim: "#e11d48",
    rimDark: "#881337",
    chipBg: "#e11d48",
    chipText: "#ffffff",
    badgeDark: "bg-rose-600 text-white border-rose-300/70",
    badgeLight: "bg-rose-600 text-white border-rose-700",
    cardDark: "from-rose-950/95 via-slate-900/95 to-red-950",
    cardLight: "from-rose-50 via-pink-50/80 to-rose-100/70",
    glow: "rgba(244, 63, 94, 0.48)",
    accent: "#f43f5e",
  },
  ONYX: {
    key: "ONYX",
    label: "오닉스",
    short: "오닉스",
    fxKey: "onyx",
    face: "from-zinc-500 via-zinc-800 to-zinc-950",
    rim: "#52525b",
    rimDark: "#18181b",
    chipBg: "#27272a",
    chipText: "#ffffff",
    badgeDark: "bg-zinc-800 text-zinc-100 border-zinc-400/70",
    badgeLight: "bg-zinc-800 text-white border-zinc-900",
    cardDark: "from-zinc-900/95 via-neutral-950 to-stone-950",
    cardLight: "from-stone-100 via-zinc-100/90 to-stone-200/80",
    glow: "rgba(148, 163, 184, 0.36)",
    accent: "#71717a",
  },
  GOLD: {
    key: "GOLD",
    label: "황금(조커)",
    short: "황금",
    fxKey: "gold",
    face: "from-amber-200 via-amber-500 to-amber-800",
    rim: "#d97706",
    rimDark: "#78350f",
    chipBg: "#d97706",
    chipText: "#ffffff",
    badgeDark: "bg-amber-500 text-slate-950 border-amber-200",
    badgeLight: "bg-amber-500 text-slate-950 border-amber-600",
    cardDark: "from-amber-950/95 via-slate-900 to-yellow-950",
    cardLight: "from-amber-50 via-yellow-50 to-amber-100",
    glow: "rgba(245, 158, 11, 0.55)",
    accent: "#f59e0b",
  },
};

export const TIER_META = {
  1: {
    tier: 1,
    roman: "I",
    label: "1단계 광산",
    dots: 1,
    deckGrad: "from-emerald-800 via-emerald-900 to-slate-950",
    deckBorder: "border-emerald-400/50",
    pillDark: "bg-emerald-500/20 text-emerald-200 border-emerald-400/40",
    pillLight: "bg-emerald-100 text-emerald-800 border-emerald-300",
  },
  2: {
    tier: 2,
    roman: "II",
    label: "2단계 길드",
    dots: 2,
    deckGrad: "from-amber-700 via-amber-900 to-slate-950",
    deckBorder: "border-amber-400/55",
    pillDark: "bg-amber-500/20 text-amber-200 border-amber-400/40",
    pillLight: "bg-amber-100 text-amber-800 border-amber-300",
  },
  3: {
    tier: 3,
    roman: "III",
    label: "3단계 왕실",
    dots: 3,
    deckGrad: "from-indigo-800 via-blue-950 to-slate-950",
    deckBorder: "border-sky-300/55",
    pillDark: "bg-indigo-500/20 text-indigo-200 border-indigo-400/40",
    pillLight: "bg-indigo-100 text-indigo-800 border-indigo-300",
  },
};

/**
 * 색약 사용자도 즉시 구별할 수 있는 6종 보석 고유 컷팅 아이콘 SVG.
 */
export function GemCutIcon({ gem, size = 18, className = "" }) {
  const key = String(gem || "DIAMOND").toUpperCase();
  if (key === "DIAMOND") {
    return (
      <svg width={size} height={size} viewBox="0 0 24 24" className={className} aria-hidden="true">
        <polygon points="12,2 21,9 12,22 3,9" fill="url(#spl-g-d)" stroke="#94a3b8" strokeWidth="1.4" />
        <polygon points="12,2 16.5,9 12,22 7.5,9" fill="rgba(255,255,255,0.55)" />
        <line x1="3" y1="9" x2="21" y2="9" stroke="rgba(148,163,184,0.8)" strokeWidth="1.2" />
        <defs>
          <linearGradient id="spl-g-d" x1="0" y1="0" x2="1" y2="1">
            <stop offset="0%" stopColor="#ffffff" />
            <stop offset="55%" stopColor="#e2e8f0" />
            <stop offset="100%" stopColor="#94a3b8" />
          </linearGradient>
        </defs>
      </svg>
    );
  }
  if (key === "SAPPHIRE") {
    return (
      <svg width={size} height={size} viewBox="0 0 24 24" className={className} aria-hidden="true">
        <polygon points="12,2 20,7 20,17 12,22 4,17 4,7" fill="#2563eb" stroke="#bfdbfe" strokeWidth="1.4" />
        <polygon points="12,6 16.5,9 16.5,15 12,18 7.5,15 7.5,9" fill="#60a5fa" opacity="0.82" />
        <circle cx="9.5" cy="8.5" r="1.4" fill="#ffffff" opacity="0.9" />
      </svg>
    );
  }
  if (key === "EMERALD") {
    return (
      <svg width={size} height={size} viewBox="0 0 24 24" className={className} aria-hidden="true">
        <polygon points="7,3 17,3 21,7 21,17 17,21 7,21 3,17 3,7" fill="#059669" stroke="#a7f3d0" strokeWidth="1.4" />
        <rect x="7.5" y="7.5" width="9" height="9" rx="1.5" fill="#34d399" opacity="0.78" />
        <circle cx="9.2" cy="9.2" r="1.3" fill="#ffffff" opacity="0.9" />
      </svg>
    );
  }
  if (key === "RUBY") {
    return (
      <svg width={size} height={size} viewBox="0 0 24 24" className={className} aria-hidden="true">
        <polygon points="12,2 22,12 12,22 2,12" fill="#e11d48" stroke="#fecdd3" strokeWidth="1.4" />
        <polygon points="12,6.2 17.8,12 12,17.8 6.2,12" fill="#fb7185" opacity="0.8" />
        <circle cx="9.5" cy="9.5" r="1.3" fill="#ffffff" opacity="0.9" />
      </svg>
    );
  }
  if (key === "ONYX") {
    return (
      <svg width={size} height={size} viewBox="0 0 24 24" className={className} aria-hidden="true">
        <circle cx="12" cy="12" r="9.5" fill="#27272a" stroke="#d4d4d8" strokeWidth="1.5" />
        <polygon points="12,5 17,12 12,19 7,12" fill="#52525b" stroke="#a1a1aa" strokeWidth="1" />
        <circle cx="9.2" cy="8.8" r="1.3" fill="#f4f4f5" opacity="0.85" />
      </svg>
    );
  }
  // GOLD
  return (
    <svg width={size} height={size} viewBox="0 0 24 24" className={className} aria-hidden="true">
      <polygon
        points="12,2 14.9,8.3 21.8,9.1 16.6,13.8 18,20.6 12,17.1 6,20.6 7.4,13.8 2.2,9.1 9.1,8.3"
        fill="#f59e0b"
        stroke="#fef3c7"
        strokeWidth="1.3"
      />
      <circle cx="12" cy="11.5" r="2.6" fill="#fef08a" opacity="0.9" />
    </svg>
  );
}

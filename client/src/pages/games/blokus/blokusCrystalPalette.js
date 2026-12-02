export const BLOKUS_CRYSTAL_PALETTE = {
  BLUE: {
    name: "파랑",
    jewelName: "사파이어",
    rgb: [59, 130, 246],
    hex: "#3b82f6",
    lightHex: "#93c5fd",
    deepHex: "#1d4ed8",
    tileStyle: {
      background: "linear-gradient(145deg, #60a5fa 0%, #2563eb 52%, #1d4ed8 100%)",
      boxShadow:
        "inset 0 2px 2px rgba(255,255,255,0.65), inset 0 -2px 3px rgba(15,23,42,0.45), 0 2px 5px rgba(29,78,216,0.45)",
      borderColor: "rgba(191,219,254,0.85)",
    },
    ghostStyle: {
      background: "linear-gradient(145deg, rgba(96,165,250,0.88), rgba(37,99,235,0.84))",
      boxShadow: "inset 0 2px 3px rgba(255,255,255,0.85), 0 0 12px rgba(59,130,246,0.75)",
    },
    beaconBg: "bg-blue-400",
    beaconRing: "ring-blue-300/80",
    badgeCls: "border-blue-300/70 bg-blue-500/15 text-blue-700 dark:border-blue-400/40 dark:bg-blue-500/20 dark:text-blue-200",
    barCls: "from-blue-400 to-indigo-600",
    dotCls: "bg-blue-500",
    svgStops: ["#93c5fd", "#3b82f6", "#1d4ed8"],
  },
  YELLOW: {
    name: "노랑",
    jewelName: "시트린",
    rgb: [245, 158, 11],
    hex: "#f59e0b",
    lightHex: "#fef08a",
    deepHex: "#b45309",
    tileStyle: {
      background: "linear-gradient(145deg, #fef08a 0%, #facc15 48%, #d97706 100%)",
      boxShadow:
        "inset 0 2px 2px rgba(255,255,255,0.82), inset 0 -2px 3px rgba(120,53,15,0.42), 0 2px 5px rgba(217,119,6,0.45)",
      borderColor: "rgba(254,249,195,0.92)",
    },
    ghostStyle: {
      background: "linear-gradient(145deg, rgba(254,240,138,0.92), rgba(245,158,11,0.88))",
      boxShadow: "inset 0 2px 3px rgba(255,255,255,0.9), 0 0 12px rgba(250,204,21,0.8)",
    },
    beaconBg: "bg-amber-300",
    beaconRing: "ring-amber-200/85",
    badgeCls: "border-amber-300/70 bg-amber-500/15 text-amber-800 dark:border-amber-400/40 dark:bg-amber-500/20 dark:text-amber-200",
    barCls: "from-yellow-300 to-amber-500",
    dotCls: "bg-amber-400",
    svgStops: ["#fef9c3", "#facc15", "#ca8a04"],
  },
  RED: {
    name: "빨강",
    jewelName: "루비",
    rgb: [244, 63, 94],
    hex: "#f43f5e",
    lightHex: "#fda4af",
    deepHex: "#be123c",
    tileStyle: {
      background: "linear-gradient(145deg, #fb7185 0%, #e11d48 52%, #9f1239 100%)",
      boxShadow:
        "inset 0 2px 2px rgba(255,255,255,0.65), inset 0 -2px 3px rgba(76,5,25,0.48), 0 2px 5px rgba(190,18,60,0.45)",
      borderColor: "rgba(254,205,211,0.85)",
    },
    ghostStyle: {
      background: "linear-gradient(145deg, rgba(251,113,133,0.9), rgba(225,29,72,0.85))",
      boxShadow: "inset 0 2px 3px rgba(255,255,255,0.85), 0 0 12px rgba(244,63,94,0.8)",
    },
    beaconBg: "bg-rose-400",
    beaconRing: "ring-rose-300/80",
    badgeCls: "border-rose-300/70 bg-rose-500/15 text-rose-700 dark:border-rose-400/40 dark:bg-rose-500/20 dark:text-rose-200",
    barCls: "from-rose-400 to-red-600",
    dotCls: "bg-rose-500",
    svgStops: ["#fecdd3", "#f43f5e", "#be123c"],
  },
  GREEN: {
    name: "초록",
    jewelName: "에메랄드",
    rgb: [16, 185, 129],
    hex: "#10b981",
    lightHex: "#6ee7b7",
    deepHex: "#047857",
    tileStyle: {
      background: "linear-gradient(145deg, #34d399 0%, #059669 52%, #065f46 100%)",
      boxShadow:
        "inset 0 2px 2px rgba(255,255,255,0.65), inset 0 -2px 3px rgba(2,44,34,0.48), 0 2px 5px rgba(4,120,87,0.45)",
      borderColor: "rgba(167,243,208,0.85)",
    },
    ghostStyle: {
      background: "linear-gradient(145deg, rgba(52,211,153,0.9), rgba(5,150,105,0.85))",
      boxShadow: "inset 0 2px 3px rgba(255,255,255,0.85), 0 0 12px rgba(16,185,129,0.78)",
    },
    beaconBg: "bg-emerald-400",
    beaconRing: "ring-emerald-300/80",
    badgeCls: "border-emerald-300/70 bg-emerald-500/15 text-emerald-700 dark:border-emerald-400/40 dark:bg-emerald-500/20 dark:text-emerald-200",
    barCls: "from-emerald-400 to-teal-600",
    dotCls: "bg-emerald-500",
    svgStops: ["#a7f3d0", "#10b981", "#047857"],
  },
};

export const getCrystalTheme = (color) =>
  BLOKUS_CRYSTAL_PALETTE[String(color || "").toUpperCase()] || BLOKUS_CRYSTAL_PALETTE.BLUE;

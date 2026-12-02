import { useId } from "react";

const getCardPalette = (value) => {
  if (!Number.isFinite(value)) {
    return {
      top: "#f8fafc",
      bottom: "#cbd5e1",
      rim: "#94a3b8",
      accent: "#64748b",
      badge: "대기",
      numColor: "#334155",
      ribbonBg: "#e2e8f0",
    };
  }
  if (value <= 12) {
    return {
      top: "#ecfdf5",
      bottom: "#a7f3d0",
      rim: "#10b981",
      accent: "#047857",
      badge: "저점",
      numColor: "#064e3b",
      ribbonBg: "#d1fae5",
    };
  }
  if (value <= 23) {
    return {
      top: "#fffbeb",
      bottom: "#fde68a",
      rim: "#f59e0b",
      accent: "#b45309",
      badge: "중점",
      numColor: "#78350f",
      ribbonBg: "#fef3c7",
    };
  }
  return {
    top: "#fff1f2",
    bottom: "#fecdd3",
    rim: "#e11d48",
    accent: "#9f1239",
    badge: "고위험",
    numColor: "#881337",
    ribbonBg: "#ffe4e6",
  };
};

export const NoThanksCardFace = ({ value = null, compact = false, highlightRun = false, className = "" }) => {
  const uid = useId().replace(/[^a-zA-Z0-9_-]/g, "");
  const numeric = Number(value);
  const hasValue = Number.isFinite(numeric) && numeric > 0;
  const safeValue = hasValue ? Math.max(3, Math.min(35, numeric)) : null;
  const palette = getCardPalette(safeValue);
  const cardLabel = hasValue ? `${safeValue}번 노땡스 카드` : "대기 중인 노땡스 카드";
  const bodyGradId = `nt-card-body-${uid}`;
  const sheenGradId = `nt-card-sheen-${uid}`;
  const activeRim = highlightRun ? "#10b981" : palette.rim;

  return (
    <svg
      viewBox="0 0 180 240"
      className={className}
      data-smoke="no-thanks-current-card-art"
      role="img"
      aria-label={cardLabel}
    >
      <defs>
        <linearGradient id={bodyGradId} x1="0%" y1="0%" x2="100%" y2="100%">
          <stop offset="0%" stopColor={palette.top} />
          <stop offset="100%" stopColor={palette.bottom} />
        </linearGradient>
        <linearGradient id={sheenGradId} x1="0%" y1="0%" x2="0%" y2="100%">
          <stop offset="0%" stopColor="#ffffff" stopOpacity="0.86" />
          <stop offset="48%" stopColor="#ffffff" stopOpacity="0.22" />
          <stop offset="100%" stopColor="#ffffff" stopOpacity="0" />
        </linearGradient>
      </defs>

      {/* 3D Layered Deck Elevation */}
      <rect x="24" y="25" width="136" height="202" rx="22" fill="#0f172a" opacity="0.22" />
      <rect x="20" y="17" width="142" height="210" rx="22" fill="#1e293b" opacity="0.12" />

      {/* Main Linen Brass Card Body */}
      <rect x="14" y="8" width="152" height="222" rx="22" fill={`url(#${bodyGradId})`} stroke={activeRim} strokeWidth="3.5" />
      <rect x="24" y="18" width="132" height="202" rx="16" fill="rgba(255,255,255,0.72)" stroke={activeRim} strokeWidth="2" strokeOpacity="0.72" />
      <rect x="26" y="20" width="128" height="74" rx="14" fill={`url(#${sheenGradId})`} />

      {/* Top & Bottom Corner Indices */}
      {hasValue ? (
        <>
          <text x="36" y="45" fontSize="18" fontWeight="900" fill={palette.accent}>{safeValue}</text>
          <text x="145" y="212" textAnchor="end" fontSize="16" fontWeight="900" fill={palette.accent}>{safeValue}</text>
          <rect x="104" y="29" width="42" height="19" rx="9.5" fill={palette.ribbonBg} stroke={palette.rim} strokeWidth="1.2" />
          <text x="125" y="42" textAnchor="middle" fontSize="9.5" fontWeight="900" fill={palette.accent}>{palette.badge}</text>
        </>
      ) : null}

      {/* Art-Deco Medallion Frame around Hero Number */}
      <circle cx="90" cy="112" r="45" fill="rgba(255,255,255,0.68)" stroke={activeRim} strokeWidth="2.2" strokeDasharray={highlightRun ? "6 4" : undefined} />
      <text
        x="90"
        y={compact ? 128 : 132}
        textAnchor="middle"
        fontSize={hasValue ? "62" : "52"}
        fontWeight="900"
        letterSpacing="-2"
        fill={palette.numColor}
      >
        {hasValue ? safeValue : "?"}
      </text>

      {!compact && (
        <>
          <text x="90" y="176" textAnchor="middle" fontSize="13" fontWeight="900" fill={palette.accent}>노땡스</text>
          <text x="90" y="192" textAnchor="middle" fontSize="9.5" fontWeight="800" fill="#475569">
            {hasValue ? (highlightRun ? "연속 연결 가능!" : "가져가거나 칩 내고 패스") : "공개 카드 대기"}
          </text>
        </>
      )}
    </svg>
  );
};

export const NoThanksChipToken = ({ className = "", style, label = "노땡스 칩" }) => {
  const uid = useId().replace(/[^a-zA-Z0-9_-]/g, "");
  const goldId = `nt-chip-gold-${uid}`;
  const innerId = `nt-chip-inner-${uid}`;

  return (
    <svg
      viewBox="0 0 64 64"
      className={className}
      style={style}
      data-smoke="no-thanks-chip-token"
      role="img"
      aria-label={label}
    >
      <defs>
        <radialGradient id={goldId} cx="34%" cy="26%" r="74%">
          <stop offset="0%" stopColor="#fef9c3" />
          <stop offset="45%" stopColor="#f59e0b" />
          <stop offset="88%" stopColor="#b45309" />
          <stop offset="100%" stopColor="#78350f" />
        </radialGradient>
        <linearGradient id={innerId} x1="0%" y1="0%" x2="100%" y2="100%">
          <stop offset="0%" stopColor="#fffbeb" stopOpacity="0.92" />
          <stop offset="100%" stopColor="#fcd34d" stopOpacity="0.65" />
        </linearGradient>
      </defs>
      <circle cx="32" cy="34" r="27" fill="#451a03" opacity="0.28" />
      <circle cx="32" cy="31" r="27" fill={`url(#${goldId})`} stroke="#fde68a" strokeWidth="3" />
      {[0, 45, 90, 135, 180, 225, 270, 315].map((angle) => (
        <rect
          key={angle}
          x="30"
          y="5"
          width="4"
          height="8"
          rx="2"
          fill="#fef3c7"
          transform={`rotate(${angle} 32 31)`}
          opacity="0.9"
        />
      ))}
      <circle cx="32" cy="31" r="18" fill={`url(#${innerId})`} stroke="#b45309" strokeWidth="2" />
      <circle cx="32" cy="31" r="14.5" fill="none" stroke="#fffbeb" strokeWidth="1.2" strokeDasharray="3 2.5" />
      <text x="32" y="36" textAnchor="middle" fontSize="13" fontWeight="900" fill="#78350f">칩</text>
    </svg>
  );
};

export default NoThanksCardFace;

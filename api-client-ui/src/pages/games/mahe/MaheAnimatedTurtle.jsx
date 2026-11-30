import { m } from "motion/react";

export const MAHE_TURTLE_PALETTES = [
  { shell: "#10b981", shellHi: "#6ee7b7", shellStroke: "#065f46", body: "#bef264", bodyStroke: "#4d7c0f", text: "#022c22" },
  { shell: "#0ea5e9", shellHi: "#7dd3fc", shellStroke: "#075985", body: "#a5f3fc", bodyStroke: "#0e7490", text: "#082f49" },
  { shell: "#f59e0b", shellHi: "#fde68a", shellStroke: "#92400e", body: "#fef08a", bodyStroke: "#b45309", text: "#451a03" },
  { shell: "#f43f5e", shellHi: "#fda4af", shellStroke: "#9f1239", body: "#fecdd3", bodyStroke: "#be123c", text: "#4c0519" },
  { shell: "#8b5cf6", shellHi: "#ddd6fe", shellStroke: "#5b21b6", body: "#f0abfc", bodyStroke: "#a21caf", text: "#2e1065" },
  { shell: "#14b8a6", shellHi: "#99f6e4", shellStroke: "#115e59", body: "#a7f3d0", bodyStroke: "#047857", text: "#042f2e" },
  { shell: "#f97316", shellHi: "#fed7aa", shellStroke: "#9a3412", body: "#fde68a", bodyStroke: "#c2410c", text: "#431407" },
  { shell: "#64748b", shellHi: "#cbd5e1", shellStroke: "#334155", body: "#e2e8f0", bodyStroke: "#475569", text: "#0f172a" },
];

/**
 * 픽사/닌텐도 감성의 입체 거북이 캐릭터 SVG.
 * - 기존 스모크 계약(`data-smoke="mahe-turtle-token"`, `data-smoke="mahe-turtle-art"`)을 100% 유지한다.
 * - mood("idle" | "hop" | "sweat" | "dizzy" | "happy")에 따라 표정과 지느러미 움직임이 변한다.
 */
export const MaheTurtleArt = ({
  seatNo,
  compact = false,
  mood = "idle",
  isActive = false,
  isTopRider = false,
  className = "",
}) => {
  const palette = MAHE_TURTLE_PALETTES[(Math.max(1, Number(seatNo)) - 1) % MAHE_TURTLE_PALETTES.length] || MAHE_TURTLE_PALETTES[0];
  const label = `${seatNo}번 거북이`;
  const paddling = mood === "hop";

  return (
    <svg
      viewBox="0 0 104 76"
      className={`${compact ? "h-8 w-11 sm:h-10 sm:w-14" : "h-10 w-14"} shrink-0 overflow-visible drop-shadow-[0_4px_6px_rgba(15,23,42,0.34)] ${className}`}
      title={label}
      aria-label={label}
      role="img"
      data-smoke="mahe-turtle-token"
    >
      <g data-smoke="mahe-turtle-art">
        {/* 바닥 그림자 */}
        <ellipse cx="48" cy="64" rx="28" ry="6" fill="rgba(15,23,42,0.22)" />

        {/* 앞/뒤 지느러미 (점프 시 교차 패들링) */}
        <g style={paddling ? { transformOrigin: "34px 20px", animation: "mahe-flipper-a 0.18s ease-in-out infinite alternate" } : undefined}>
          <ellipse cx="32" cy="18" rx="11" ry="6.8" fill={palette.body} stroke={palette.bodyStroke} strokeWidth="3.5" transform="rotate(-22 32 18)" />
        </g>
        <g style={paddling ? { transformOrigin: "34px 56px", animation: "mahe-flipper-b 0.18s ease-in-out infinite alternate" } : undefined}>
          <ellipse cx="32" cy="56" rx="11" ry="6.8" fill={palette.body} stroke={palette.bodyStroke} strokeWidth="3.5" transform="rotate(22 32 56)" />
        </g>
        <ellipse cx="62" cy="20" rx="8.5" ry="5.5" fill={palette.body} stroke={palette.bodyStroke} strokeWidth="3" transform="rotate(18 62 20)" />
        <ellipse cx="62" cy="54" rx="8.5" ry="5.5" fill={palette.body} stroke={palette.bodyStroke} strokeWidth="3" transform="rotate(-18 62 54)" />

        {/* 꼬리 */}
        <path d="M21 34l-12 5 12 6z" fill={palette.body} stroke={palette.bodyStroke} strokeWidth="3.5" strokeLinejoin="round" />

        {/* 머리 */}
        <ellipse cx="78" cy="37" rx="14.5" ry="12" fill={palette.body} stroke={palette.bodyStroke} strokeWidth="3.8" />
        {/* 귀여운 볼터치 */}
        <ellipse cx="81" cy="43" rx="3.2" ry="1.8" fill="#fb7185" opacity="0.45" />

        {/* 입체 등껍질 */}
        <ellipse cx="47" cy="37" rx="28.5" ry="22.5" fill={palette.shell} stroke={palette.shellStroke} strokeWidth="4.6" />
        {/* 등껍질 육각 모자이크 라인 */}
        <polygon
          points="47,20 60,28 60,46 47,54 34,46 34,28"
          fill={palette.shellHi}
          fillOpacity="0.28"
          stroke={palette.shellStroke}
          strokeWidth="2"
          opacity="0.7"
        />
        <path d="M47 15v5M47 54v5M22 37h12M60 37h15" stroke={palette.shellStroke} strokeWidth="2.2" strokeLinecap="round" opacity="0.45" />
        {/* 유리 광택 하이라이트 */}
        <path d="M29 29c9-10 27-12 39-2" fill="none" stroke="rgba(255,255,255,0.62)" strokeWidth="4" strokeLinecap="round" />

        {/* 현재 차례 외곽 황금 링 */}
        {isActive && (
          <ellipse cx="47" cy="37" rx="31.5" ry="25.5" fill="none" stroke="#fde047" strokeWidth="2.5" strokeDasharray="5 4" opacity="0.95" />
        )}

        {/* 표정 시스템 */}
        {mood === "dizzy" ? (
          <g stroke="#0f172a" strokeWidth="2.4" strokeLinecap="round">
            <path d="M80 31l5 5M85 31l-5 5" />
            <circle cx="84" cy="43" r="2.2" fill="none" />
          </g>
        ) : mood === "happy" ? (
          <g>
            <path d="M79 34c2-3 5-3 7 0" fill="none" stroke="#0f172a" strokeWidth="2.6" strokeLinecap="round" />
            <path d="M79 42c2.5 2.4 5.5 2.4 8 0" fill="none" stroke="#0f172a" strokeWidth="2.2" strokeLinecap="round" />
          </g>
        ) : (
          <g>
            <circle cx="83" cy="33.5" r="3.4" fill="#0f172a" />
            <circle cx="84.2" cy="32.2" r="1.2" fill="#ffffff" />
            {mood === "hop" && <path d="M79 42c2.5 2 5 2 7.5 0" fill="none" stroke="#0f172a" strokeWidth="2" strokeLinecap="round" />}
          </g>
        )}

        {/* 위험 구간 긴장 땀방울 💧 */}
        {mood === "sweat" && (
          <path
            d="M73 19c0 3.5-2.6 5.4-2.6 7.4a2.6 2.6 0 0 0 5.2 0c0-2-2.6-3.9-2.6-7.4Z"
            fill="#38bdf8"
            stroke="#0284c7"
            strokeWidth="1.2"
          />
        )}

        {/* 업고 가기 최상단 지배자 미니 왕관 */}
        {isTopRider && (
          <g transform="translate(36, 1)">
            <path d="M2 13L5 4l6 5 6-5 3 9Z" fill="#facc15" stroke="#a16207" strokeWidth="1.8" strokeLinejoin="round" />
          </g>
        )}

        {/* 등껍질 좌석 번호 */}
        <text x="47" y="44" textAnchor="middle" fontSize="21" fontWeight="900" fill={palette.text}>
          {seatNo}
        </text>
      </g>
    </svg>
  );
};

/**
 * 수직 3D 업고 가기 타워 컴포넌트.
 * - 같은 칸의 거북이들을 아래→위(translateY)로 입체 적층하고, 점프/착지 시 스쿼시·스트레치·관성 출렁임을 연출한다.
 */
export const MaheTurtleTower = ({
  seatNos = [],
  compact = false,
  activeSeatNo = 0,
  hoppingSeats = [],
  hopTick = 0,
  dizzySeats = [],
  celebratingSeats = [],
  isDanger = false,
  isLandingSquash = false,
  verticalStack = true,
}) => {
  if (!seatNos.length) return null;
  const hoppingSet = new Set(hoppingSeats.map(Number));
  const dizzySet = new Set(dizzySeats.map(Number));
  const celebSet = new Set(celebratingSeats.map(Number));
  const stackStepY = compact ? 13 : 16;

  if (!verticalStack) {
    // 출발 해변이나 점수판 등 가로 나열 영역
    return (
      <div className="flex items-center -space-x-2">
        {seatNos.map((seatNo) => {
          const num = Number(seatNo);
          const isDizzy = dizzySet.has(num);
          const isHappy = celebSet.has(num);
          const isTurn = num === Number(activeSeatNo);
          const mood = isDizzy ? "dizzy" : isHappy ? "happy" : isTurn && isDanger ? "sweat" : "idle";
          return (
            <m.div
              key={`mahe-beach-turtle-${num}`}
              animate={
                isDizzy
                  ? { rotate: [0, -18, 18, -10, 0], scale: [1, 0.92, 1.04, 1] }
                  : isHappy
                    ? { y: [0, -6, 0], scale: [1, 1.12, 1] }
                    : { y: 0, rotate: 0, scale: 1 }
              }
              transition={{ duration: 0.45, ease: "easeOut" }}
            >
              <MaheTurtleArt seatNo={num} compact={compact} mood={mood} isActive={isTurn} />
            </m.div>
          );
        })}
      </div>
    );
  }

  return (
    <div className="relative flex flex-col items-center justify-end" style={{ height: compact ? 30 : 38, width: compact ? 38 : 48 }}>
      {seatNos.map((seatNo, idx) => {
        const num = Number(seatNo);
        const isHopping = hoppingSet.has(num);
        const isDizzy = dizzySet.has(num);
        const isHappy = celebSet.has(num);
        const isTurn = num === Number(activeSeatNo);
        const isTopRider = seatNos.length > 1 && idx === seatNos.length - 1;
        const mood = isDizzy
          ? "dizzy"
          : isHappy
            ? "happy"
            : isHopping
              ? "hop"
              : isTurn && isDanger
                ? "sweat"
                : "idle";

        const baseY = -(idx * stackStepY);
        const wobbleDeg = idx * 4.5;

        return (
          <m.div
            key={`mahe-tower-${num}-${isHopping ? hopTick : "rest"}`}
            className="absolute bottom-0 left-1/2 -translate-x-1/2"
            style={{ zIndex: 10 + idx }}
            initial={
              isHopping
                ? { y: baseY - 15, scaleX: 0.9, scaleY: 1.14, rotate: -wobbleDeg }
                : isLandingSquash
                  ? { y: baseY - 8, scaleX: 1.16, scaleY: 0.8 }
                  : false
            }
            animate={
              isDizzy
                ? { y: baseY, rotate: [0, -22, 22, -12, 0], scale: [1, 0.94, 1.04, 1] }
                : isLandingSquash
                  ? { y: baseY, scaleX: [1.18, 0.94, 1], scaleY: [0.78, 1.1, 1], rotate: [0, wobbleDeg * 0.6, 0] }
                  : isHopping
                    ? { y: [baseY, baseY - 14, baseY], scaleX: [1, 0.92, 1.08, 1], scaleY: [1, 1.14, 0.9, 1], rotate: [0, -wobbleDeg, wobbleDeg * 0.6, 0] }
                    : isHappy
                      ? { y: [baseY, baseY - 8, baseY], scale: [1, 1.12, 1] }
                      : { y: baseY, scaleX: 1, scaleY: 1, rotate: 0 }
            }
            transition={{ duration: isHopping ? 0.16 : 0.36, ease: "easeOut" }}
          >
            <MaheTurtleArt
              seatNo={num}
              compact={compact}
              mood={mood}
              isActive={isTurn}
              isTopRider={isTopRider}
            />
          </m.div>
        );
      })}
    </div>
  );
};

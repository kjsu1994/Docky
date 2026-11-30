import { m } from "motion/react";

export const MAHE_TURTLE_PALETTES = [
  { shell: "#10b981", shellHi: "#6ee7b7", shellStroke: "#065f46", body: "#bef264", bodyStroke: "#3f6212", text: "#ffffff" },
  { shell: "#0284c7", shellHi: "#7dd3fc", shellStroke: "#0c4a6e", body: "#bae6fd", bodyStroke: "#0369a1", text: "#ffffff" },
  { shell: "#f59e0b", shellHi: "#fde68a", shellStroke: "#92400e", body: "#fef08a", bodyStroke: "#a16207", text: "#ffffff" },
  { shell: "#e11d48", shellHi: "#fda4af", shellStroke: "#881337", body: "#fecdd3", bodyStroke: "#9f1239", text: "#ffffff" },
  { shell: "#7c3aed", shellHi: "#ddd6fe", shellStroke: "#4c1d95", body: "#e9d5ff", bodyStroke: "#6b21a8", text: "#ffffff" },
  { shell: "#0d9488", shellHi: "#99f6e4", shellStroke: "#115e59", body: "#a7f3d0", bodyStroke: "#047857", text: "#ffffff" },
  { shell: "#ea580c", shellHi: "#fed7aa", shellStroke: "#9a3412", body: "#fde68a", bodyStroke: "#c2410c", text: "#ffffff" },
  { shell: "#475569", shellHi: "#cbd5e1", shellStroke: "#1e293b", body: "#e2e8f0", bodyStroke: "#334155", text: "#ffffff" },
];

export const getMaheTurtlePalette = (seatNo) => (
  MAHE_TURTLE_PALETTES[(Math.max(1, Number(seatNo)) - 1) % MAHE_TURTLE_PALETTES.length] || MAHE_TURTLE_PALETTES[0]
);

const TURTLE_SIZE_CLASSES = {
  board: "h-11 w-[56px] sm:h-14 sm:w-[70px] lg:h-[60px] lg:w-[76px]",
  beach: "h-10 w-[50px] sm:h-12 sm:w-[60px]",
  beachCompact: "h-8 w-[40px] sm:h-10 sm:w-[50px]",
  compact: "h-8 w-[42px] sm:h-9 sm:w-[48px]",
};

/**
 * 고시인성 픽사/닌텐도 감성 입체 거북이 캐릭터 SVG.
 * - 기존 스모크 계약(`data-smoke="mahe-turtle-token"`, `data-smoke="mahe-turtle-art"`)을 100% 유지한다.
 * - 타이트한 viewBox("8 5 88 64") + 흰색 외곽 윤곽선 + 굵은 백색/암색 아웃라인 숫자로
 *   모바일/데스크톱 및 라이트/다크 모든 배경에서 단번에 식별된다.
 * - isMe(내 거북이 "나" 배지), isHighlighted(점수판/칸 연동 황금 스포트라이트) 지원.
 */
export const MaheTurtleArt = ({
  seatNo,
  compact = false,
  size = "",
  mood = "idle",
  isActive = false,
  isTopRider = false,
  isMe = false,
  isHighlighted = false,
  className = "",
}) => {
  const palette = getMaheTurtlePalette(seatNo);
  const label = `${seatNo}번 거북이${isMe ? " (나)" : ""}`;
  const paddling = mood === "hop";
  const resolvedSize = size || (compact ? "compact" : "board");
  const sizeClass = TURTLE_SIZE_CLASSES[resolvedSize] || TURTLE_SIZE_CLASSES.board;

  return (
    <svg
      viewBox="8 4 88 66"
      className={`${sizeClass} !max-w-none shrink-0 overflow-visible transition-transform duration-200 ${
        isHighlighted
          ? "scale-115 drop-shadow-[0_0_12px_rgba(250,204,21,0.95)]"
          : isMe
            ? "drop-shadow-[0_5px_10px_rgba(2,132,199,0.55)]"
            : "drop-shadow-[0_4px_7px_rgba(15,23,42,0.45)]"
      } ${className}`}
      title={label}
      aria-label={label}
      role="img"
      data-smoke="mahe-turtle-token"
    >
      <g data-smoke="mahe-turtle-art">
        {/* 바닥 그림자 */}
        <ellipse cx="48" cy="64" rx="28" ry="5.5" fill="rgba(15,23,42,0.28)" />

        {/* 앞/뒤 지느러미 (점프 시 교차 패들링) */}
        <g style={paddling ? { transformOrigin: "34px 20px", animation: "mahe-flipper-a 0.18s ease-in-out infinite alternate" } : undefined}>
          <ellipse cx="32" cy="18" rx="11" ry="6.8" fill={palette.body} stroke="#ffffff" strokeWidth="5.4" transform="rotate(-22 32 18)" />
          <ellipse cx="32" cy="18" rx="11" ry="6.8" fill={palette.body} stroke={palette.bodyStroke} strokeWidth="2.8" transform="rotate(-22 32 18)" />
        </g>
        <g style={paddling ? { transformOrigin: "34px 56px", animation: "mahe-flipper-b 0.18s ease-in-out infinite alternate" } : undefined}>
          <ellipse cx="32" cy="56" rx="11" ry="6.8" fill={palette.body} stroke="#ffffff" strokeWidth="5.4" transform="rotate(22 32 56)" />
          <ellipse cx="32" cy="56" rx="11" ry="6.8" fill={palette.body} stroke={palette.bodyStroke} strokeWidth="2.8" transform="rotate(22 32 56)" />
        </g>
        <ellipse cx="62" cy="20" rx="8.5" ry="5.5" fill={palette.body} stroke={palette.bodyStroke} strokeWidth="2.8" transform="rotate(18 62 20)" />
        <ellipse cx="62" cy="54" rx="8.5" ry="5.5" fill={palette.body} stroke={palette.bodyStroke} strokeWidth="2.8" transform="rotate(-18 62 54)" />

        {/* 꼬리 */}
        <path d="M21 34l-11 5 11 6z" fill={palette.body} stroke={palette.bodyStroke} strokeWidth="3.2" strokeLinejoin="round" />

        {/* 머리 (흰색 대비 외곽 + 본체) */}
        <ellipse cx="79" cy="37" rx="14.5" ry="12.2" fill={palette.body} stroke="#ffffff" strokeWidth="5.6" />
        <ellipse cx="79" cy="37" rx="14.5" ry="12.2" fill={palette.body} stroke={palette.bodyStroke} strokeWidth="3.2" />
        {/* 귀여운 볼터치 */}
        <ellipse cx="82" cy="43.5" rx="3.4" ry="1.9" fill="#fb7185" opacity="0.52" />

        {/* 입체 등껍질 — 흰색 고대비 윤곽선으로 물·스택과 확실히 분리 */}
        <ellipse cx="47" cy="37" rx="29.5" ry="23.5" fill={palette.shell} stroke="#ffffff" strokeWidth="7.4" />
        <ellipse cx="47" cy="37" rx="29" ry="23" fill={palette.shell} stroke={palette.shellStroke} strokeWidth="4.2" />

        {/* 등껍질 육각 모자이크 라인 */}
        <polygon
          points="47,19 61,27.5 61,46.5 47,55 33,46.5 33,27.5"
          fill={palette.shellHi}
          fillOpacity="0.28"
          stroke={palette.shellStroke}
          strokeWidth="2"
          opacity="0.72"
        />
        <path d="M47 14v5M47 55v5M21 37h12M61 37h15" stroke={palette.shellStroke} strokeWidth="2.2" strokeLinecap="round" opacity="0.45" />
        {/* 유리 광택 하이라이트 */}
        <path d="M28 28c10-10 28-12 40-2" fill="none" stroke="rgba(255,255,255,0.68)" strokeWidth="3.8" strokeLinecap="round" />

        {/* 하이라이트 / 현재 차례 외곽 발광 링 */}
        {isHighlighted && (
          <ellipse cx="47" cy="37" rx="33.5" ry="27.5" fill="none" stroke="#facc15" strokeWidth="4" opacity="0.98" />
        )}
        {isActive && !isHighlighted && (
          <ellipse cx="47" cy="37" rx="33" ry="27" fill="none" stroke="#fde047" strokeWidth="3" strokeDasharray="6 4" opacity="0.96" />
        )}

        {/* 표정 시스템 */}
        {mood === "dizzy" ? (
          <g stroke="#0f172a" strokeWidth="2.5" strokeLinecap="round">
            <path d="M81 31l5 5M86 31l-5 5" />
            <circle cx="85" cy="43" r="2.2" fill="none" />
          </g>
        ) : mood === "happy" ? (
          <g>
            <path d="M80 34c2-3 5-3 7 0" fill="none" stroke="#0f172a" strokeWidth="2.6" strokeLinecap="round" />
            <path d="M80 42c2.5 2.4 5.5 2.4 8 0" fill="none" stroke="#0f172a" strokeWidth="2.2" strokeLinecap="round" />
          </g>
        ) : (
          <g>
            <circle cx="84" cy="33.5" r="3.6" fill="#0f172a" />
            <circle cx="85.2" cy="32.1" r="1.3" fill="#ffffff" />
            {mood === "hop" && <path d="M80 42c2.5 2 5 2 7.5 0" fill="none" stroke="#0f172a" strokeWidth="2.1" strokeLinecap="round" />}
          </g>
        )}

        {/* 위험 구간 긴장 땀방울 */}
        {mood === "sweat" && (
          <path
            d="M73 17c0 3.6-2.7 5.5-2.7 7.6a2.7 2.7 0 0 0 5.4 0c0-2.1-2.7-4-2.7-7.6Z"
            fill="#38bdf8"
            stroke="#0284c7"
            strokeWidth="1.4"
          />
        )}

        {/* 업고 가기 최상단 지배자 황금 왕관 */}
        {isTopRider && (
          <g transform="translate(35, -1)">
            <path d="M2 14L5 4l7 5.5 7-5.5 3 10Z" fill="#facc15" stroke="#713f12" strokeWidth="2" strokeLinejoin="round" />
          </g>
        )}

        {/* 내 거북이("나") 식별 배지 — 보드 위에서 본인 말을 0.1초 만에 찾도록 */}
        {isMe && resolvedSize !== "compact" && (
          <g transform="translate(76, 8)">
            <rect x="-12" y="-8" width="24" height="16" rx="8" fill="#0284c7" stroke="#ffffff" strokeWidth="2.4" />
            <text x="0" y="3.5" textAnchor="middle" fontSize="10.5" fontWeight="900" fill="#ffffff">
              나
            </text>
          </g>
        )}

        {/* 등껍질 초대형 고대비 좌석 번호 (흰 글자 + 짙은 외곽선) */}
        <text
          x="47"
          y="46.5"
          textAnchor="middle"
          fontSize="27"
          fontWeight="900"
          fill="#ffffff"
          stroke="rgba(15,23,42,0.92)"
          strokeWidth="5.4"
          paintOrder="stroke"
          strokeLinejoin="round"
        >
          {seatNo}
        </text>
      </g>
    </svg>
  );
};

/**
 * 수직 3D 업고 가기 타워 컴포넌트.
 * - 같은 칸의 거북이들을 아래→위(translateY)로 입체 적층하고,
 *   점프/착지 시 스쿼시·스트레치·관성 출렁임 및 점수판 연동 스포트라이트를 연출한다.
 */
export const MaheTurtleTower = ({
  seatNos = [],
  compact = false,
  size = "board",
  activeSeatNo = 0,
  mySeatNo = 0,
  highlightedSeatNo = null,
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
  const stackStepY = compact ? 15 : 22;

  if (!verticalStack) {
    const beachSize = compact ? "beachCompact" : "beach";
    return (
      <div className="flex items-center -space-x-1.5 sm:-space-x-1">
        {seatNos.map((seatNo) => {
          const num = Number(seatNo);
          const isDizzy = dizzySet.has(num);
          const isHappy = celebSet.has(num);
          const isTurn = num === Number(activeSeatNo);
          const isMe = num === Number(mySeatNo);
          const isHighlighted = highlightedSeatNo !== null && Number(highlightedSeatNo) === num;
          const isDimmed = highlightedSeatNo !== null && !isHighlighted;
          const mood = isDizzy ? "dizzy" : isHappy ? "happy" : isTurn && isDanger ? "sweat" : "idle";
          return (
            <m.div
              key={`mahe-beach-turtle-${num}`}
              className={isDimmed ? "opacity-45 transition-opacity" : "transition-opacity"}
              animate={
                isDizzy
                  ? { rotate: [0, -18, 18, -10, 0], scale: [1, 0.92, 1.04, 1] }
                  : isHappy
                    ? { y: [0, -6, 0], scale: [1, 1.12, 1] }
                    : { y: 0, rotate: 0, scale: 1 }
              }
              transition={{ duration: 0.45, ease: "easeOut" }}
            >
              <MaheTurtleArt
                seatNo={num}
                size={beachSize}
                mood={mood}
                isActive={isTurn}
                isMe={isMe}
                isHighlighted={isHighlighted}
              />
            </m.div>
          );
        })}
      </div>
    );
  }

  return (
    <div
      className={`relative flex flex-col items-center justify-end overflow-visible ${
        compact ? "h-9 w-12" : "h-11 w-[56px] sm:h-14 sm:w-[70px] lg:h-[60px] lg:w-[76px]"
      }`}
    >
      {seatNos.map((seatNo, idx) => {
        const num = Number(seatNo);
        const isHopping = hoppingSet.has(num);
        const isDizzy = dizzySet.has(num);
        const isHappy = celebSet.has(num);
        const isTurn = num === Number(activeSeatNo);
        const isMe = num === Number(mySeatNo);
        const isTopRider = seatNos.length > 1 && idx === seatNos.length - 1;
        const isHighlighted = highlightedSeatNo !== null && Number(highlightedSeatNo) === num;
        const isDimmed = highlightedSeatNo !== null && !isHighlighted;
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
        const wobbleDeg = idx * 4;

        return (
          <m.div
            key={`mahe-tower-${num}-${isHopping ? hopTick : "rest"}`}
            className={`absolute inset-x-0 bottom-0 flex justify-center ${isDimmed ? "opacity-45" : "opacity-100"} transition-opacity`}
            style={{ zIndex: isHighlighted ? 30 + idx : 10 + idx }}
            initial={
              isHopping
                ? { y: baseY - 16, scaleX: 0.9, scaleY: 1.14, rotate: -wobbleDeg }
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
                    ? { y: [baseY, baseY - 15, baseY], scaleX: [1, 0.92, 1.08, 1], scaleY: [1, 1.14, 0.9, 1], rotate: [0, -wobbleDeg, wobbleDeg * 0.6, 0] }
                    : isHappy
                      ? { y: [baseY, baseY - 8, baseY], scale: [1, 1.12, 1] }
                      : { y: baseY, scaleX: 1, scaleY: 1, rotate: 0 }
            }
            transition={{ duration: isHopping ? 0.16 : 0.36, ease: "easeOut" }}
          >
            <MaheTurtleArt
              seatNo={num}
              size={compact ? "compact" : size}
              mood={mood}
              isActive={isTurn}
              isTopRider={isTopRider}
              isMe={isMe}
              isHighlighted={isHighlighted}
            />
          </m.div>
        );
      })}
    </div>
  );
};

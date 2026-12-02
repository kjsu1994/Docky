import { useMemo, useState } from "react";
import { AnimatePresence, m } from "motion/react";
import { Crown, Sparkles, Waves, X } from "lucide-react";
import { MaheOceanFxCanvas } from "./MaheOceanFxCanvas.jsx";
import { getMaheTurtlePalette, MaheTurtleArt, MaheTurtleTower } from "./MaheAnimatedTurtle.jsx";
import { buildMaheProjectedArcPath, getMaheTrackPoint, MAHE_BEACH_POS, MAHE_SHRINE_POS } from "./maheTrackGeometry.js";

const shortenMaheName = (name, maxLen = 4) => {
  const clean = String(name || "").trim();
  if (clean.length <= maxLen) return clean;
  return `${clean.slice(0, maxLen)}…`;
};

/**
 * 마헤(Mahe) 인터랙티브 열대 섬 디오라마 스테이지.
 * - 라이트: 햇살 찬란한 에메랄드 석호 & 백사장 섬
 * - 다크: 깊은 별빛 야간 석호 & 발광 산호 트랙
 * - finalEggRound: 황금빛 노을 피날레 모드
 * - 고시인성 대형 거북이 + 내 거북이("나") 배지 + 점유 칸 이름/업기 순서 필 + 탭 상세 인스펙터
 * - 모든 연출 컷인/이펙트는 pointer-events-none으로 모바일 터치 조작을 절대 가리지 않는다.
 */
export const MaheIslandStage = ({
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
  startSpaceLabel = "",
  startActive = false,
  startProjected = false,
  visualStacks = new Map(),
  playerName = (s) => `${s}번`,
  oceanFxRef = null,
  reducedMotion = false,
  // Choreography states
  isPlayingChoreography = false,
  hoppingSeats = [],
  hopTick = 0,
  landingSquashPos = null,
  stackPopup = null,
  bustEffect = null,
  eggFlight = null,
  finishArchGlow = false,
  cutInEvent = null,
  dizzySeats = [],
  celebratingSeats = [],
  tensionLevel = 0,
  onSkipChoreography = () => {},
}) => {
  const [inspectedPos, setInspectedPos] = useState(null);

  const projectedArcPath = useMemo(() => {
    if (!projectedSteps || isBust || phase === "FINISHED" || isPlayingChoreography) return "";
    return buildMaheProjectedArcPath(activePosition, projectedSteps, trackSize);
  }, [activePosition, isBust, isPlayingChoreography, phase, projectedSteps, trackSize]);

  const trackTiles = useMemo(
    () => Array.from({ length: Math.max(1, trackSize - 1) }, (_, idx) => {
      const pos = idx + 1;
      return getMaheTrackPoint(pos, trackSize);
    }),
    [trackSize],
  );

  const isDanger = tensionLevel >= 2;
  const archHot = projectedScores || finishArchGlow || finalEggRound;
  const winnerList = winnerSeats.length ? winnerSeats : celebratingSeats;

  const inspectedSeats = useMemo(() => {
    if (inspectedPos === null) return [];
    if (inspectedPos === 0) return startSeatNos;
    return visualStacks.get(inspectedPos) || [];
  }, [inspectedPos, startSeatNos, visualStacks]);

  const handleToggleInspect = (pos, seats) => {
    if (isPlayingChoreography) {
      onSkipChoreography();
      return;
    }
    if (!seats.length) {
      setInspectedPos(null);
      onHighlightSeat(null);
      return;
    }
    if (inspectedPos === pos) {
      setInspectedPos(null);
      onHighlightSeat(null);
    } else {
      setInspectedPos(pos);
      onHighlightSeat(Number(seats[seats.length - 1]));
    }
  };

  return (
    <div
      className={`relative mx-auto my-2 aspect-square w-full max-w-[620px] select-none rounded-full shadow-[0_24px_60px_-20px_rgba(8,145,178,0.45)] ring-4 transition-all duration-500 ${
        bustEffect
          ? "mahe-board-shake ring-rose-400/80"
          : finalEggRound
            ? "ring-amber-300/85 shadow-[0_24px_70px_-16px_rgba(245,158,11,0.5)]"
            : isDanger
              ? "ring-rose-400/70"
              : "ring-cyan-200/80 dark:ring-cyan-500/35"
      }`}
      onClick={() => {
        if (isPlayingChoreography) {
          onSkipChoreography();
        } else if (inspectedPos !== null) {
          setInspectedPos(null);
          onHighlightSeat(null);
        }
      }}
      data-mahe-stage="tropical-diorama"
    >
      {/* 원형 클리핑 전용 내부 레이어 — 바다·파도·비네트는 깔끔한 원으로 자르되, 거북이 타워는 잘리지 않게 분리 */}
      <div className="pointer-events-none absolute inset-0 overflow-hidden rounded-full">
        {/* 1. 열대 섬 디오라마 SVG 레이어 */}
        <svg
          viewBox="0 0 600 600"
          className="absolute inset-0 h-full w-full"
          aria-hidden="true"
        >
          <defs>
            {/* 라이트 모드 에메랄드 석호 */}
            <radialGradient id="maheOceanDay" cx="46%" cy="38%" r="62%">
              <stop offset="0%" stopColor="#67e8f9" />
              <stop offset="48%" stopColor="#22d3ee" />
              <stop offset="82%" stopColor="#0891b2" />
              <stop offset="100%" stopColor="#0e7490" />
            </radialGradient>
            {/* 다크 모드 야간 발광 석호 */}
            <radialGradient id="maheOceanNight" cx="50%" cy="42%" r="60%">
              <stop offset="0%" stopColor="#134e4a" />
              <stop offset="50%" stopColor="#0f2942" />
              <stop offset="86%" stopColor="#09182c" />
              <stop offset="100%" stopColor="#050d1a" />
            </radialGradient>
            {/* 파이널 7점 알 황금 노을 석호 */}
            <radialGradient id="maheOceanGolden" cx="50%" cy="40%" r="60%">
              <stop offset="0%" stopColor="#fde68a" />
              <stop offset="45%" stopColor="#f59e0b" />
              <stop offset="80%" stopColor="#0e7490" />
              <stop offset="100%" stopColor="#164e63" />
            </radialGradient>
            {/* 백사장 섬 표면 */}
            <radialGradient id="maheSandGrad" cx="45%" cy="36%" r="58%">
              <stop offset="0%" stopColor="#fef9c3" />
              <stop offset="58%" stopColor="#fde68a" />
              <stop offset="88%" stopColor="#f5c97a" />
              <stop offset="100%" stopColor="#e2a856" />
            </radialGradient>
            {/* 중앙 숲 정글 링 */}
            <radialGradient id="maheJungleGrad" cx="42%" cy="36%" r="60%">
              <stop offset="0%" stopColor="#4ade80" />
              <stop offset="65%" stopColor="#16a34a" />
              <stop offset="100%" stopColor="#15803d" />
            </radialGradient>
            {/* 황금 결승선 그라데이션 */}
            <linearGradient id="maheGoldArch" x1="0%" y1="0%" x2="0%" y2="100%">
              <stop offset="0%" stopColor="#fef08a" />
              <stop offset="50%" stopColor="#f59e0b" />
              <stop offset="100%" stopColor="#b45309" />
            </linearGradient>
          </defs>

          {/* 바다 배경 (라이트/다크/골든) */}
          <circle cx="300" cy="300" r="300" fill={finalEggRound ? "url(#maheOceanGolden)" : "url(#maheOceanDay)"} className="dark:hidden" />
          <circle cx="300" cy="300" r="300" fill={finalEggRound ? "url(#maheOceanGolden)" : "url(#maheOceanNight)"} className="hidden dark:block" />

          {/* 외곽 심해 물결 궤도 & 산호 링 */}
          <circle cx="300" cy="300" r="286" fill="none" stroke="rgba(255,255,255,0.16)" strokeWidth="2" strokeDasharray="10 14" />
          <circle cx="300" cy="300" r="254" fill="none" stroke="rgba(255,255,255,0.22)" strokeWidth="30" />
          <circle cx="300" cy="300" r="254" fill="none" stroke="rgba(254,243,199,0.52)" strokeWidth="4" strokeDasharray="6 8" />

          {/* 산호초 & 바다 별 장식 */}
          <g opacity="0.6">
            <circle cx="96" cy="148" r="10" fill="#fb7185" />
            <circle cx="107" cy="140" r="7" fill="#fda4af" />
            <circle cx="508" cy="158" r="9" fill="#f97316" />
            <circle cx="497" cy="148" r="6" fill="#fdba74" />
            <circle cx="102" cy="456" r="11" fill="#34d399" />
            <circle cx="496" cy="458" r="10" fill="#c084fc" />
          </g>

          {/* 해안선 하얀 파도 거품 */}
          <circle cx="300" cy="300" r="194" fill="rgba(255,255,255,0.38)" />
          {/* 열대 모래섬 본체 */}
          <circle cx="300" cy="300" r="184" fill="url(#maheSandGrad)" stroke="rgba(255,255,255,0.65)" strokeWidth="3" />
          {/* 내륙 정글/야자 숲 영역 */}
          <ellipse cx="300" cy="264" rx="126" ry="102" fill="url(#maheJungleGrad)" opacity="0.22" />

          {/* 흔들리는 열대 야자수 2그루 */}
          <g transform="translate(182, 224)">
            <g className={reducedMotion ? "" : "mahe-palm-sway"} style={{ transformOrigin: "0px 26px" }}>
              <path d="M0 28 C-3 14 -6 4 -2 -8" stroke="#92400e" strokeWidth="7" strokeLinecap="round" fill="none" />
              <path d="M-2 -8 C-24 -14 -34 -2 -38 8 C-24 2 -14 2 -2 -6Z" fill="#16a34a" />
              <path d="M-2 -8 C16 -18 30 -8 34 4 C20 -1 10 0 -2 -6Z" fill="#22c55e" />
              <path d="M-2 -8 C-14 -26 6 -32 16 -24 C8 -16 4 -12 -2 -8Z" fill="#15803d" />
              <circle cx="-4" cy="-2" r="4" fill="#78350f" />
              <circle cx="3" cy="-1" r="3.6" fill="#78350f" />
            </g>
          </g>
          <g transform="translate(418, 226)">
            <g className={reducedMotion ? "" : "mahe-palm-sway"} style={{ transformOrigin: "0px 26px", animationDelay: "1.4s" }}>
              <path d="M0 28 C4 14 6 4 2 -8" stroke="#92400e" strokeWidth="7" strokeLinecap="round" fill="none" />
              <path d="M2 -8 C24 -14 34 -2 38 8 C24 2 14 2 2 -6Z" fill="#16a34a" />
              <path d="M2 -8 C-16 -18 -30 -8 -34 4 C-20 -1 -10 0 2 -6Z" fill="#22c55e" />
              <path d="M2 -8 C14 -26 -6 -32 -16 -24 C-8 -16 -4 -12 2 -8Z" fill="#15803d" />
              <circle cx="4" cy="-2" r="4" fill="#78350f" />
            </g>
          </g>

          {/* 출발 해변 만(Cove) 장식 곡선 */}
          <path d="M206 436 Q300 470 394 436" fill="none" stroke="rgba(14,116,144,0.22)" strokeWidth="6" strokeLinecap="round" />

          {/* 결승선 황금 게이트 (12시 정중앙 — 20번·1번 칸과 360px에서도 절대 겹치지 않는 슬림 리본 + 내측 배지) */}
          <g transform="translate(300, 0)">
            {archHot && (
              <ellipse cx="0" cy="56" rx="18" ry="34" fill="#fde047" opacity="0.45" />
            )}
            {/* 20번과 1번 사이 좁은 틈을 가르는 황금 결승선 리본 */}
            <line
              x1="0"
              y1="24"
              x2="0"
              y2="78"
              stroke="url(#maheGoldArch)"
              strokeWidth={archHot ? "7" : "5.5"}
              strokeLinecap="round"
            />
            <line
              x1="0"
              y1="28"
              x2="0"
              y2="74"
              stroke="#fef9c3"
              strokeWidth="2"
              strokeDasharray="4 4"
              strokeLinecap="round"
            />
            {/* 상단 미니 황금 다이아 핀 */}
            <polygon points="0,12 7,21 0,28 -7,21" fill="#facc15" stroke="#92400e" strokeWidth="1.8" />
            {/* 내측(y=90)에 배치해 20번·1번 칸 원과 완벽히 분리된 결승선 배지 */}
            <polygon points="0,76 -6,84 6,84" fill={archHot ? "#f59e0b" : "#0f172a"} />
            <rect
              x="-28"
              y="83"
              width="56"
              height="18"
              rx="9"
              fill={archHot ? "#f59e0b" : "#0f172a"}
              stroke="#fef08a"
              strokeWidth="2"
            />
            <text x="0" y="95.5" textAnchor="middle" fontSize="9.5" fontWeight="900" fill="#ffffff">
              {archHot ? "알 획득!" : "결승선"}
            </text>
          </g>

          {/* 예상 이동 해안선 발광 트레일 */}
          {projectedArcPath && (
            <g>
              <path
                d={projectedArcPath}
                fill="none"
                stroke={projectedScores ? "rgba(250,204,21,0.38)" : "rgba(52,211,153,0.34)"}
                strokeWidth="12"
                strokeLinecap="round"
              />
              <path
                d={projectedArcPath}
                fill="none"
                stroke={projectedScores ? "#fde047" : "#34d399"}
                strokeWidth="4.5"
                strokeDasharray="10 6"
                strokeLinecap="round"
                className={reducedMotion ? "" : "mahe-trail-flow"}
              />
            </g>
          )}
        </svg>

        {/* 2. 전용 60fps 2D Canvas 파도/물보라/황금 광선 FX 레이어 */}
        <MaheOceanFxCanvas
          ref={oceanFxRef}
          disabled={reducedMotion}
          finalEggRound={finalEggRound}
          tensionLevel={tensionLevel}
        />

        {/* 3. 위험 구간(합계 6~7) 심장박동 비네트 오버레이 */}
        {isDanger && !isBust && !reducedMotion && (
          <div
            className="mahe-tension-pulse absolute inset-0 z-20 rounded-full"
            style={{
              boxShadow: "inset 0 0 56px 14px rgba(244, 63, 94, 0.55)",
            }}
            aria-hidden="true"
          />
        )}
      </div>

      {/* 4. 중앙 황금 알 신전 + 실시간 주사위 아레나 */}
      <div
        className="pointer-events-none absolute z-30 flex -translate-x-1/2 -translate-y-1/2 flex-col items-center"
        style={{ left: `${MAHE_SHRINE_POS.xPct}%`, top: `${MAHE_SHRINE_POS.yPct}%` }}
      >
        <m.div
          animate={
            finalEggRound
              ? { y: [0, -5, 0], scale: [1, 1.04, 1] }
              : isDanger
                ? { scale: [1, 1.03, 1] }
                : { y: [0, -3, 0] }
          }
          transition={{ duration: finalEggRound ? 2.2 : 3.2, repeat: Infinity, ease: "easeInOut" }}
          className={`relative flex h-20 w-20 flex-col items-center justify-center rounded-full border-2 text-center shadow-xl backdrop-blur-md sm:h-28 sm:w-28 lg:h-32 lg:w-32 ${
            finalEggRound
              ? "border-amber-300 bg-gradient-to-b from-amber-100/95 via-amber-50/95 to-yellow-200/95 text-amber-950 shadow-amber-500/40"
              : "border-white/85 bg-white/95 text-slate-900 dark:border-amber-400/40 dark:bg-slate-900/90 dark:text-white"
          }`}
        >
          {finalEggRound && (
            <Crown className="absolute -top-3.5 h-5 w-5 text-amber-500 drop-shadow sm:h-6 sm:w-6" />
          )}
          <div
            className={`text-[9px] font-black tracking-tight sm:text-[11px] ${
              finalEggRound ? "text-amber-900" : "text-amber-700 dark:text-amber-300"
            }`}
          >
            {finalEggRound ? "마지막 7점 알" : "황금 알 보상"}
          </div>
          <div className="mt-0.5 flex items-center gap-1">
            <span className="inline-block h-4 w-3.5 rounded-[50%_50%_46%_46%/60%_60%_40%_40%] bg-gradient-to-br from-yellow-200 via-amber-400 to-amber-600 shadow-inner ring-1 ring-amber-700/30 sm:h-6 sm:w-5" />
            <span
              className={`text-xl font-black tabular-nums sm:text-3xl ${
                finalEggRound ? "text-amber-800" : "text-amber-600 dark:text-amber-300"
              }`}
            >
              {currentEgg ?? "-"}
            </span>
          </div>
          <div
            className={`mt-0.5 rounded-full px-1.5 py-0.5 text-[8px] font-extrabold sm:px-2 sm:text-[10px] ${
              finalEggRound
                ? "bg-amber-900/15 text-amber-950"
                : "bg-amber-500/15 text-amber-800 dark:text-amber-200"
            }`}
          >
            남은 알 {eggDeckLength}장
          </div>
        </m.div>

        {/* 주사위 굴림 중 중앙 아레나 실시간 합계 필 */}
        <AnimatePresence>
          {dice.length > 0 && phase !== "FINISHED" && (
            <m.div
              key={`arena-dice-${dice.join("-")}`}
              initial={{ opacity: 0, y: -6, scale: 0.85 }}
              animate={{ opacity: 1, y: 0, scale: 1 }}
              exit={{ opacity: 0, y: -4, scale: 0.9 }}
              className={`mt-1.5 inline-flex items-center gap-1.5 rounded-full border px-2.5 py-0.5 text-[10px] font-black shadow-md backdrop-blur-md sm:text-xs ${
                isBust
                  ? "border-rose-300 bg-rose-600 text-white"
                  : isDanger
                    ? "border-amber-300 bg-rose-500/95 text-white"
                    : "border-emerald-300 bg-slate-950/85 text-emerald-200"
              }`}
            >
              <span>🎲 {dice.join(" + ")}</span>
              <span className="opacity-70">=</span>
              <span className="tabular-nums">{diceSum}</span>
            </m.div>
          )}
        </AnimatePresence>
      </div>

      {/* 5. 출발 해변 (position = 0) — 클릭/탭 시 대기 거북이 상세 표시 */}
      <button
        type="button"
        onClick={(e) => {
          e.stopPropagation();
          handleToggleInspect(0, startSeatNos);
        }}
        className={`absolute z-30 max-w-[78%] -translate-x-1/2 -translate-y-1/2 rounded-full border px-3 py-1.5 shadow-lg backdrop-blur-md transition-all duration-300 sm:px-4 sm:py-2 ${
          inspectedPos === 0
            ? "border-amber-400 bg-amber-50/95 ring-4 ring-amber-300/75 dark:bg-amber-950/95"
            : startProjected
              ? "tabletop-projected-space border-amber-400 bg-amber-50/95 ring-4 ring-amber-300/60 dark:bg-amber-950/90"
              : startActive
                ? "tabletop-active-space border-emerald-400 bg-emerald-50/95 ring-4 ring-emerald-300/50 dark:bg-emerald-950/90"
                : "border-white/75 bg-white/90 hover:border-cyan-300 dark:border-white/20 dark:bg-slate-900/90"
        }`}
        style={{ left: `${MAHE_BEACH_POS.xPct}%`, top: `${MAHE_BEACH_POS.yPct}%` }}
        aria-label={startSpaceLabel}
        title={startSpaceLabel}
      >
        {startSeatNos.length > 0 ? (
          <div className="flex flex-col items-center">
            <MaheTurtleTower
              seatNos={startSeatNos}
              compact={startSeatNos.length > 3}
              activeSeatNo={activeSeatNo}
              mySeatNo={mySeatNo}
              highlightedSeatNo={highlightedSeatNo}
              dizzySeats={dizzySeats}
              celebratingSeats={winnerList}
              isDanger={isDanger}
              verticalStack={false}
            />
            <span className="mt-0.5 text-[9px] font-black text-slate-600 dark:text-slate-300 sm:text-[10px]">
              출발 해변 · {startSeatNos.map((s) => `${s}${Number(s) === Number(mySeatNo) ? "(나)" : ""}`).join(", ")}
            </span>
          </div>
        ) : (
          <span className="block px-2 text-[10px] font-extrabold text-slate-500 dark:text-slate-300">출발 해변</span>
        )}
      </button>

      {/* 6. 20개 해안 디딤돌 트랙 칸 + 대형 고대비 거북이 타워 + 이름/업기 순서 필 */}
      {trackTiles.map((pt) => {
        const position = pt.position;
        const seatNos = visualStacks.get(position) || [];
        const hasTurtles = seatNos.length > 0;
        const topSeatNo = hasTurtles ? Number(seatNos[seatNos.length - 1]) : 0;
        const topPalette = topSeatNo ? getMaheTurtlePalette(topSeatNo) : null;
        const containsMe = seatNos.some((s) => Number(s) === Number(mySeatNo));
        const containsHighlighted = highlightedSeatNo !== null && seatNos.some((s) => Number(s) === Number(highlightedSeatNo));
        const isActiveCell = position === activePosition;
        const isProjectedCell = position === projectedDestination && projectedSteps > 0 && !isBust && !isPlayingChoreography;
        const isSquashing = landingSquashPos === position;
        const isInspected = inspectedPos === position;
        const hasStackPopup = stackPopup?.pos === position;

        const spaceLabel = [
          `${position}번 칸`,
          hasTurtles ? `아래에서 위 순서 ${seatNos.map((s) => playerName(s)).join(" → ")}` : "비어 있음",
          isActiveCell ? "현재 차례 거북이 위치" : "",
          isProjectedCell ? `${projectedSteps}칸 이동 시 도착 예정` : "",
          isProjectedCell && projectedScores ? "알 획득 가능" : "",
        ].filter(Boolean).join(" · ");

        // 원형 보드 외곽에서 잘리지 않도록 내측 방향 정렬 계산
        const pillAlignClass = pt.xPct < 22
          ? "left-0 translate-x-0"
          : pt.xPct > 78
            ? "right-0 translate-x-0"
            : "left-1/2 -translate-x-1/2";
        const pillVerticalClass = pt.yPct > 84
          ? "-top-5 sm:-top-6"
          : "top-[calc(100%+2px)]";

        const tileZIndex = isInspected || containsHighlighted
          ? 45
          : isActiveCell
            ? 40
            : hasTurtles
              ? 34
              : 24;

        return (
          <div
            key={position}
            className="absolute -translate-x-1/2 -translate-y-1/2"
            style={{ left: `${pt.xPct}%`, top: `${pt.yPct}%`, zIndex: tileZIndex }}
          >
            {/* 디딤돌 타일 본체 (거북이가 있으면 탭/클릭 가능) */}
            <button
              type="button"
              onClick={(e) => {
                e.stopPropagation();
                handleToggleInspect(position, seatNos);
              }}
              aria-label={spaceLabel}
              title={spaceLabel}
              className={`relative flex h-8 w-8 items-center justify-center rounded-full border-2 text-[10px] font-black shadow-md transition-all duration-200 sm:h-10 sm:w-10 sm:text-xs lg:h-11 lg:w-11 ${
                hasTurtles ? "cursor-pointer hover:scale-110" : "cursor-default"
              } ${
                isInspected || containsHighlighted
                  ? "scale-110 border-amber-400 bg-amber-100 text-amber-950 ring-4 ring-amber-300/80 dark:bg-amber-900 dark:text-amber-100"
                  : isProjectedCell
                    ? "tabletop-projected-space scale-110 border-amber-400 bg-amber-100 text-amber-900 ring-4 ring-amber-300/70 dark:bg-amber-900/90 dark:text-amber-100"
                    : isActiveCell
                      ? "tabletop-active-space scale-105 border-emerald-400 bg-emerald-50 text-emerald-800 ring-4 ring-emerald-300/60 dark:bg-emerald-950/90 dark:text-emerald-200"
                      : "border-white/90 bg-white/95 text-slate-700 dark:border-cyan-400/40 dark:bg-slate-900/90 dark:text-cyan-100"
              }`}
            >
              <span className={hasTurtles ? "opacity-35" : ""}>{position}</span>
            </button>

            {/* 수직 3D 업고 가기 대형 거북이 타워 */}
            {hasTurtles && (
              <div className="pointer-events-none absolute -top-3 left-1/2 -translate-x-1/2 sm:-top-4 lg:-top-5">
                <MaheTurtleTower
                  seatNos={seatNos}
                  size="board"
                  activeSeatNo={activeSeatNo}
                  mySeatNo={mySeatNo}
                  highlightedSeatNo={highlightedSeatNo}
                  hoppingSeats={hoppingSeats}
                  hopTick={hopTick}
                  dizzySeats={dizzySeats}
                  celebratingSeats={winnerList}
                  isDanger={isDanger}
                  isLandingSquash={isSquashing}
                  verticalStack
                />
              </div>
            )}

            {/* 점유 칸 고대비 이름 / 업기 순서 식별 필 */}
            {hasTurtles && topPalette && (
              <div
                className={`pointer-events-none absolute z-40 flex items-center gap-1 whitespace-nowrap rounded-full border px-1.5 py-0.5 text-[9px] font-black leading-none text-white shadow-[0_3px_10px_rgba(0,0,0,0.55)] backdrop-blur-sm sm:px-2 sm:py-0.5 sm:text-[10px] ${pillAlignClass} ${pillVerticalClass} ${
                  seatNos.length > 1
                    ? "border-amber-300/90 bg-slate-950/95"
                    : containsMe
                      ? "border-sky-300/95 bg-sky-950/95"
                      : isActiveCell
                        ? "border-emerald-300/90 bg-slate-950/95"
                        : "border-white/50 bg-slate-950/90"
                }`}
              >
                <span
                  className="inline-block h-2 w-2 shrink-0 rounded-full ring-1 ring-white/80"
                  style={{ backgroundColor: topPalette.shell }}
                />
                {seatNos.length > 1 ? (
                  <>
                    <span className="text-amber-300">{seatNos.join("→")}</span>
                    <span className="hidden opacity-95 sm:inline">· {shortenMaheName(playerName(topSeatNo), 3)}</span>
                  </>
                ) : (
                  <span>
                    {shortenMaheName(playerName(topSeatNo), 4)}
                    {containsMe ? "(나)" : ""}
                  </span>
                )}
              </div>
            )}

            {/* 업고 가기 착지 팝업 배지 */}
            <AnimatePresence>
              {hasStackPopup && (
                <m.div
                  key={stackPopup.key}
                  initial={{ opacity: 0, y: 8, scale: 0.7 }}
                  animate={{ opacity: 1, y: -34, scale: 1 }}
                  exit={{ opacity: 0, y: -48, scale: 0.85 }}
                  transition={{ duration: 0.55 }}
                  className="pointer-events-none absolute left-1/2 top-0 z-50 -translate-x-1/2 whitespace-nowrap rounded-full bg-teal-600 px-2.5 py-0.5 text-[10px] font-black text-white shadow-lg ring-2 ring-white/80"
                >
                  {stackPopup.text}
                </m.div>
              )}
            </AnimatePresence>
          </div>
        );
      })}

      {/* 7. 탭/클릭 칸 상세 인스펙터 팝오버 (누가 어느 순서로 업혀있는지 한눈에 확인) */}
      <AnimatePresence>
        {inspectedPos !== null && inspectedSeats.length > 0 && (
          <m.div
            key={`tile-inspector-${inspectedPos}`}
            initial={{ opacity: 0, y: 10, scale: 0.94 }}
            animate={{ opacity: 1, y: 0, scale: 1 }}
            exit={{ opacity: 0, y: 8, scale: 0.94 }}
            transition={{ duration: 0.18 }}
            onClick={(e) => e.stopPropagation()}
            className="absolute inset-x-4 bottom-[22%] z-50 mx-auto max-w-[290px] rounded-2xl border border-amber-300/75 bg-slate-950/95 p-3 text-white shadow-2xl backdrop-blur-xl sm:max-w-[330px]"
            data-smoke="mahe-tile-inspector"
          >
            <div className="flex items-center justify-between gap-2">
              <div className="flex items-center gap-1.5 text-xs font-black text-amber-300">
                <span>{inspectedPos === 0 ? "출발 해변" : `${inspectedPos}번 칸`}</span>
                <span className="text-white/50">·</span>
                <span className="text-white">
                  {inspectedPos === 0 ? `대기 ${inspectedSeats.length}마리` : `결승선까지 ${Math.max(1, trackSize - inspectedPos)}칸`}
                </span>
              </div>
              <button
                type="button"
                onClick={() => {
                  setInspectedPos(null);
                  onHighlightSeat(null);
                }}
                aria-label="칸 상세 닫기"
                className="flex h-6 w-6 items-center justify-center rounded-full bg-white/10 text-white/80 hover:bg-white/20"
              >
                <X className="h-3.5 w-3.5" />
              </button>
            </div>
            <div className="mt-2 space-y-1">
              {inspectedSeats.map((s, idx) => {
                const num = Number(s);
                const pal = getMaheTurtlePalette(num);
                const isTop = inspectedSeats.length > 1 && idx === inspectedSeats.length - 1;
                const isMe = num === Number(mySeatNo);
                return (
                  <div
                    key={`inspect-seat-${num}`}
                    className="flex items-center justify-between gap-2 rounded-xl bg-white/10 px-2.5 py-1.5 text-[11px] font-bold"
                  >
                    <div className="flex min-w-0 items-center gap-2">
                      <span
                        className="flex h-5 w-5 shrink-0 items-center justify-center rounded-full text-[11px] font-black text-white ring-2 ring-white/80"
                        style={{ backgroundColor: pal.shell }}
                      >
                        {num}
                      </span>
                      <span className="truncate font-black text-white">
                        {playerName(num)}
                        {isMe ? " (나)" : ""}
                      </span>
                    </div>
                    <div className="flex shrink-0 items-center gap-1 text-[10px]">
                      {inspectedSeats.length > 1 && (
                        <span className="rounded-full bg-white/15 px-1.5 py-0.5 font-bold text-slate-200">
                          {idx + 1}단
                        </span>
                      )}
                      {isTop && (
                        <span className="inline-flex items-center gap-0.5 rounded-full bg-amber-400 px-1.5 py-0.5 font-black text-slate-950">
                          <Crown className="h-2.5 w-2.5" />
                          맨 위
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

      {/* 8. 시네마틱 컷인 오버레이 (모두 pointer-events-none, 자동 퇴장) */}
      <AnimatePresence>
        {/* A. 업고 가기 지배권 발동 사선 컷인 */}
        {cutInEvent && (
          <m.div
            key={cutInEvent.key}
            initial={{ opacity: 0, x: -40, scale: 0.92 }}
            animate={{ opacity: 1, x: 0, scale: 1 }}
            exit={{ opacity: 0, x: 40, scale: 0.94 }}
            transition={{ type: "spring", stiffness: 360, damping: 24 }}
            className="pointer-events-none absolute inset-x-4 top-[22%] z-50 flex justify-center"
          >
            <div className="game-banner-sweep relative flex items-center gap-2.5 overflow-hidden rounded-2xl border border-amber-300/80 bg-slate-950/90 px-4 py-2.5 text-white shadow-2xl backdrop-blur-xl">
              <MaheTurtleArt seatNo={cutInEvent.seatNo} compact mood="happy" isTopRider />
              <div className="min-w-0 text-left">
                <div className="flex items-center gap-1 text-[10px] font-extrabold text-amber-300">
                  <Sparkles className="h-3 w-3" />
                  업고 가기 지배권
                </div>
                <div className="truncate text-sm font-black sm:text-base">{cutInEvent.title}</div>
                <div className="truncate text-[11px] font-semibold text-slate-300">{cutInEvent.subtitle}</div>
              </div>
            </div>
          </m.div>
        )}

        {/* B. 버스트 파도 휩쓸림 컷인 */}
        {bustEffect && (
          <m.div
            key={bustEffect.key}
            initial={{ opacity: 0, scale: 0.72, y: 12 }}
            animate={{ opacity: 1, scale: 1, y: 0 }}
            exit={{ opacity: 0, scale: 1.08, y: -12 }}
            transition={{ type: "spring", stiffness: 420, damping: 22 }}
            className="pointer-events-none absolute inset-x-4 top-[48%] z-50 flex justify-center"
          >
            <div className="flex items-center gap-2.5 rounded-2xl border-2 border-rose-300 bg-gradient-to-r from-rose-600 via-red-600 to-rose-700 px-4 py-2.5 text-white shadow-2xl">
              <Waves className="h-5 w-5 shrink-0 animate-bounce text-cyan-200" />
              <div className="text-left">
                <div className="text-sm font-black sm:text-base">합계 {bustEffect.diceSum} 버스트!</div>
                <div className="text-[11px] font-bold text-rose-100">출발 해변으로 풍덩 돌아갑니다</div>
              </div>
            </div>
          </m.div>
        )}

        {/* C. 황금 알 부화 & 트로피 비행 연출 */}
        {eggFlight && (
          <m.div
            key={eggFlight.key}
            initial={{ opacity: 0, y: 24, scale: 0.6 }}
            animate={{ opacity: [0, 1, 1, 0], y: [24, -18, -34, -56], scale: [0.6, 1.15, 1.08, 0.9] }}
            transition={{ duration: 1.15, times: [0, 0.22, 0.72, 1], ease: "easeOut" }}
            className="pointer-events-none absolute left-1/2 top-[38%] z-50 -translate-x-1/2"
          >
            <div className="flex items-center gap-2 rounded-full border-2 border-yellow-200 bg-gradient-to-r from-amber-500 via-yellow-400 to-amber-500 px-4 py-2 text-slate-950 shadow-[0_12px_36px_rgba(245,158,11,0.6)]">
              <Crown className="h-4 w-4 text-amber-950" />
              <span className="whitespace-nowrap text-sm font-black sm:text-base">
                +{eggFlight.eggValue}점 황금 알! ({eggFlight.scorerName})
              </span>
            </div>
          </m.div>
        )}
      </AnimatePresence>
    </div>
  );
};
export default MaheIslandStage;

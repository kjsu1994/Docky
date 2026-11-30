import { useMemo } from "react";
import { AnimatePresence, m } from "motion/react";
import { Crown, Sparkles, Waves } from "lucide-react";
import { MaheOceanFxCanvas } from "./MaheOceanFxCanvas.jsx";
import { MaheTurtleArt, MaheTurtleTower } from "./MaheAnimatedTurtle.jsx";
import { buildMaheProjectedArcPath, getMaheTrackPoint, MAHE_BEACH_POS, MAHE_SHRINE_POS } from "./maheTrackGeometry.js";

/**
 * 마헤(Mahe) 인터랙티브 열대 섬 디오라마 스테이지.
 * - 라이트: 햇살 찬란한 에메랄드 석호 & 백사장 섬
 * - 다크: 깊은 별빛 야간 석호 & 발광 산호 트랙
 * - finalEggRound: 황금빛 노을 피날레 모드
 * - 모든 컷인/이펙트는 pointer-events-none으로 모바일 터치 조작을 절대 가리지 않는다.
 */
export const MaheIslandStage = ({
  trackSize = 21,
  activePosition = 0,
  activeSeatNo = 0,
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
  speedMultiplier = 1,
  onToggleSpeed = () => {},
  onSkipChoreography = () => {},
}) => {
  const projectedArcPath = useMemo(() => {
    if (!projectedSteps || isBust || phase === "FINISHED") return "";
    return buildMaheProjectedArcPath(activePosition, projectedSteps, trackSize);
  }, [activePosition, isBust, phase, projectedSteps, trackSize]);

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

  return (
    <div
      className={`relative mx-auto aspect-square w-full max-w-[620px] select-none overflow-hidden rounded-full shadow-[0_24px_60px_-20px_rgba(8,145,178,0.45)] ring-4 transition-all duration-500 ${
        bustEffect
          ? "mahe-board-shake ring-rose-400/80"
          : finalEggRound
            ? "ring-amber-300/85 shadow-[0_24px_70px_-16px_rgba(245,158,11,0.5)]"
            : isDanger
              ? "ring-rose-400/65"
              : "ring-cyan-200/80 dark:ring-cyan-500/35"
      }`}
      onClick={isPlayingChoreography ? onSkipChoreography : undefined}
      data-mahe-stage="tropical-diorama"
    >
      {/* 1. 열대 섬 디오라마 SVG 레이어 */}
      <svg
        viewBox="0 0 600 600"
        className="pointer-events-none absolute inset-0 h-full w-full"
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
          {/* 황금 알 광택 */}
          <linearGradient id="maheGoldArch" x1="0%" y1="0%" x2="100%" y2="100%">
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
        <g opacity="0.62">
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
        {/* 내륙 정글/야자 숲 영역 (상단 중앙 신전 감싸기) */}
        <ellipse cx="300" cy="264" rx="126" ry="102" fill="url(#maheJungleGrad)" opacity="0.22" />

        {/* 흔들리는 열대 야자수 2그루 (좌·우 상단 — 외부 translate와 내부 sway 애니메이션 분리) */}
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

        {/* 결승선 황금 아치 (12시 정중앙 독립 배치 — 20번과 1번 사이 관문) */}
        <g transform="translate(300, 48)">
          {archHot && (
            <ellipse cx="0" cy="4" rx="44" ry="22" fill="#fde047" opacity="0.45" />
          )}
          <path
            d="M-28 24 C-28 -12 28 -12 28 24"
            fill="none"
            stroke="url(#maheGoldArch)"
            strokeWidth={archHot ? "7.5" : "6"}
            strokeLinecap="round"
          />
          <rect x="-25" y="-12" width="50" height="17" rx="8.5" fill={archHot ? "#f59e0b" : "#0f172a"} stroke="#fef08a" strokeWidth="2" />
          <text x="0" y="0" textAnchor="middle" fontSize="9.5" fontWeight="900" fill="#ffffff">
            {archHot ? "알 획득!" : "결승선"}
          </text>
        </g>

        {/* 예상 이동 해안선 발광 트레일 (주사위 굴렸을 때 도착 경로 실시간 표시) */}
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

      {/* 3. 위험 구간(합계 6~7) 심장박동 비네트 오버레이 (pointer-events-none) */}
      {isDanger && !isBust && !reducedMotion && (
        <div
          className="mahe-tension-pulse pointer-events-none absolute inset-0 z-20 rounded-full"
          style={{
            boxShadow: "inset 0 0 56px 14px rgba(244, 63, 94, 0.55)",
          }}
          aria-hidden="true"
        />
      )}

      {/* 4. 중앙 황금 알 신전 + 실시간 주사위 아레나 */}
      <div
        className="absolute z-30 flex -translate-x-1/2 -translate-y-1/2 flex-col items-center"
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
          <div className="text-[9px] font-black tracking-tight text-amber-700 dark:text-amber-300 sm:text-[11px]">
            {finalEggRound ? "마지막 7점 알" : "황금 알 보상"}
          </div>
          <div className="mt-0.5 flex items-center gap-1">
            <span className="inline-block h-4 w-3.5 rounded-[50%_50%_46%_46%/60%_60%_40%_40%] bg-gradient-to-br from-yellow-200 via-amber-400 to-amber-600 shadow-inner ring-1 ring-amber-700/30 sm:h-6 sm:w-5" />
            <span className="text-xl font-black tabular-nums text-amber-600 dark:text-amber-300 sm:text-3xl">
              {currentEgg ?? "-"}
            </span>
          </div>
          <div className="mt-0.5 rounded-full bg-amber-500/15 px-1.5 py-0.5 text-[8px] font-extrabold text-amber-800 dark:text-amber-200 sm:px-2 sm:text-[10px]">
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

      {/* 6. 출발 해변 (position = 0) */}
      <div
        className={`absolute z-30 max-w-[74%] -translate-x-1/2 -translate-y-1/2 rounded-full border px-2.5 py-1.5 shadow-lg backdrop-blur-md transition-all duration-300 sm:px-3.5 sm:py-2 ${
          startProjected
            ? "tabletop-projected-space border-amber-400 bg-amber-50/95 ring-4 ring-amber-300/60 dark:bg-amber-950/90"
            : startActive
              ? "tabletop-active-space border-emerald-400 bg-emerald-50/95 ring-4 ring-emerald-300/50 dark:bg-emerald-950/90"
              : "border-white/75 bg-white/88 dark:border-white/15 dark:bg-slate-900/85"
        }`}
        style={{ left: `${MAHE_BEACH_POS.xPct}%`, top: `${MAHE_BEACH_POS.yPct}%` }}
        role="img"
        aria-label={startSpaceLabel}
        title={startSpaceLabel}
      >
        {startSeatNos.length > 0 ? (
          <MaheTurtleTower
            seatNos={startSeatNos}
            compact={startSeatNos.length > 3}
            activeSeatNo={activeSeatNo}
            dizzySeats={dizzySeats}
            celebratingSeats={winnerList}
            isDanger={isDanger}
            verticalStack={false}
          />
        ) : (
          <span className="block px-2 text-[10px] font-extrabold text-slate-500 dark:text-slate-300">출발 해변</span>
        )}
      </div>

      {/* 7. 20개 해안 디딤돌 트랙 칸 + 수직 3D 업고 가기 거북이 타워 */}
      {trackTiles.map((pt) => {
        const position = pt.position;
        const seatNos = visualStacks.get(position) || [];
        const isActiveCell = position === activePosition;
        const isProjectedCell = position === projectedDestination && projectedSteps > 0 && !isBust;
        const isSquashing = landingSquashPos === position;
        const hasStackPopup = stackPopup?.pos === position;

        const spaceLabel = [
          `${position}번 칸`,
          seatNos.length ? `아래에서 위 순서 ${seatNos.map((s) => playerName(s)).join(" → ")}` : "비어 있음",
          isActiveCell ? "현재 차례 거북이 위치" : "",
          isProjectedCell ? `${projectedSteps}칸 이동 시 도착 예정` : "",
          isProjectedCell && projectedScores ? "알 획득 가능" : "",
        ].filter(Boolean).join(" · ");

        return (
          <div
            key={position}
            className="absolute -translate-x-1/2 -translate-y-1/2"
            style={{ left: `${pt.xPct}%`, top: `${pt.yPct}%`, zIndex: seatNos.length ? 32 : 24 }}
            role="img"
            aria-label={spaceLabel}
            title={spaceLabel}
          >
            {/* 디딤돌 타일 본체 */}
            <div
              className={`relative flex h-8 w-8 items-center justify-center rounded-full border-2 text-[10px] font-black shadow-md transition-all duration-200 sm:h-10 sm:w-10 sm:text-[11px] lg:h-11 lg:w-11 ${
                isProjectedCell
                  ? "tabletop-projected-space scale-110 border-amber-400 bg-amber-100 text-amber-900 ring-4 ring-amber-300/65 dark:bg-amber-900/90 dark:text-amber-100"
                  : isActiveCell
                    ? "tabletop-active-space scale-105 border-emerald-400 bg-emerald-50 text-emerald-800 ring-4 ring-emerald-300/55 dark:bg-emerald-950/90 dark:text-emerald-200"
                    : "border-white/90 bg-white/92 text-slate-600 dark:border-cyan-400/35 dark:bg-slate-900/88 dark:text-cyan-100"
              }`}
            >
              <span className={seatNos.length ? "opacity-45" : ""}>{position}</span>
            </div>

            {/* 수직 3D 업고 가기 거북이 타워 */}
            {seatNos.length > 0 && (
              <div className="pointer-events-none absolute -top-2.5 left-1/2 -translate-x-1/2 sm:-top-3">
                <MaheTurtleTower
                  seatNos={seatNos}
                  compact
                  activeSeatNo={activeSeatNo}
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

            {/* 업고 가기 착지 팝업 배지 */}
            <AnimatePresence>
              {hasStackPopup && (
                <m.div
                  key={stackPopup.key}
                  initial={{ opacity: 0, y: 8, scale: 0.7 }}
                  animate={{ opacity: 1, y: -28, scale: 1 }}
                  exit={{ opacity: 0, y: -42, scale: 0.85 }}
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

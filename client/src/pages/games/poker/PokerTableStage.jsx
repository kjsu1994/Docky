import { lazy, Suspense } from "react";
import { BookOpen, Bot, Crown, FastForward, Flame, Sparkles } from "lucide-react";
import UserAvatar from "../../../common/UserAvatar.jsx";
import { AnimatedNumber, useGameFx } from "../../../game-motion/index.js";
import { useReactiveTheme } from "../shared/useReactiveTheme.js";
import { Game3DModeTogglePill, useGame3DMode } from "../shared/three3d/Game3DStageFrame.jsx";
import PokerFxCanvas from "./PokerFxCanvas.jsx";

const Poker3DStage = lazy(() => import("./Poker3DStage.jsx"));

const get = (obj, snake, camel, fallback = undefined) => obj?.[camel] ?? obj?.[snake] ?? fallback;
const listOf = (value) => (Array.isArray(value) ? value : []);

const SEAT_RING_COLORS = [
  "ring-amber-400/80",
  "ring-sky-400/80",
  "ring-rose-400/80",
  "ring-emerald-400/80",
  "ring-violet-400/80",
  "ring-teal-400/80",
  "ring-pink-400/80",
  "ring-indigo-400/80",
];

const ACTION_BADGE_META = {
  RAISE: { label: "레이즈", cls: "bg-amber-400/25 text-amber-100 ring-1 ring-amber-300/50" },
  ALL_IN: { label: "올인!", cls: "bg-rose-500/35 text-rose-100 ring-1 ring-rose-400/70" },
  CALL: { label: "콜", cls: "bg-emerald-400/25 text-emerald-100 ring-1 ring-emerald-300/50" },
  CHECK: { label: "체크", cls: "bg-sky-400/20 text-sky-100 ring-1 ring-sky-300/40" },
  FOLD: { label: "폴드", cls: "bg-zinc-600/40 text-zinc-200 ring-1 ring-zinc-400/40" },
  DRAW: { label: "교체", cls: "bg-indigo-400/25 text-indigo-100 ring-1 ring-indigo-300/40" },
  STAND_PAT: { label: "유지", cls: "bg-teal-400/25 text-teal-100 ring-1 ring-teal-300/50" },
  SB: { label: "SB", cls: "bg-white/15 text-white/80" },
  BB: { label: "BB", cls: "bg-white/15 text-white/80" },
  ANTE: { label: "앤티", cls: "bg-white/15 text-white/80" },
};

const SLOT_LABELS = ["FLOP 1", "FLOP 2", "FLOP 3", "TURN", "RIVER"];

const PotChipStackIcon = ({ pot = 0 }) => {
  const stackCount = pot >= 120 ? 5 : pot >= 60 ? 4 : pot >= 25 ? 3 : pot > 0 ? 2 : 1;
  const colors = ["#fbbf24", "#f43f5e", "#10b981", "#38bdf8", "#f59e0b"];
  return (
    <svg
      viewBox="0 0 36 32"
      className="h-7 w-8 shrink-0 !max-w-none"
      aria-hidden="true"
      focusable="false"
    >
      {Array.from({ length: stackCount }, (_, idx) => {
        const y = 25 - idx * 4.2;
        const fill = colors[idx % colors.length];
        return (
          <g key={idx}>
            <ellipse cx="18" cy={y + 2} rx="13" ry="4.6" fill="#09090b" opacity="0.45" />
            <ellipse cx="18" cy={y} rx="13" ry="4.5" fill={fill} stroke="#fef3c7" strokeWidth="1.2" />
            <ellipse cx="18" cy={y} rx="7.5" ry="2.3" fill="none" stroke="#ffffff" strokeWidth="1" strokeDasharray="3 2.5" opacity="0.8" />
          </g>
        );
      })}
    </svg>
  );
};

const formatLastAction = (action, amount) => {
  const code = String(action || "").toUpperCase();
  const meta = ACTION_BADGE_META[code];
  if (!meta) return null;
  if (code === "DRAW" && amount > 0) return { text: `${amount}장 교체`, cls: meta.cls };
  if ((code === "CALL" || code === "RAISE" || code === "ALL_IN") && amount > 0) {
    return { text: `${meta.label} ${amount}`, cls: meta.cls };
  }
  return { text: meta.label, cls: meta.cls };
};

const PokerTableStage = ({
  phase = "",
  phaseLabel = "",
  isFiveCardDraw = false,
  ante = 0,
  smallBlind = 0,
  bigBlind = 0,
  handNo = 0,
  maxHands = 0,
  pot = 0,
  lastPot = 0,
  streetRaiseCount = 0,
  activeSeatNo = 0,
  dealerSeatNo = 0,
  mySeatNo = 0,
  myTurn = false,
  communityCards = [],
  pokerPlayers = [],
  roomPlayers = [],
  winningCardIdSet = new Set(),
  holeCardSlots = 2,
  speedMultiplier = 1,
  toggleSpeed = () => {},
  showRankGuide = false,
  toggleRankGuide = () => {},
  cutInEvent = null,
  skipChoreography = () => {},
  allInShake = false,
  potPulse = false,
  canvasRef = null,
  pokerPlayerName = () => "",
  pokerPlayerProfileUrl = () => "",
  pokerPlayerLevelMeta = () => ({}),
  pokerCardId = () => "",
  renderCommunityStandby = () => null,
  renderPokerCard = () => null,
  heroHandDock = null,
}) => {
  const dark = useReactiveTheme();
  const { reducedMotion } = useGameFx();
  const poker3D = useGame3DMode("poker", { reducedMotion });
  const isShowdown = phase === "HAND_FINISHED" || phase === "FINISHED";
  const displayPot = pot || lastPot || 0;
  const feltMatUrl = dark ? "/images/poker/felt-dark.jpg" : "/images/poker/felt-light.jpg";

  return (
    <div
      data-smoke="poker-table-stage"
      className={`relative overflow-hidden rounded-[1.5rem] border p-3 shadow-2xl transition-colors duration-300 sm:p-5 ${
        dark
          ? "border-emerald-700/70 bg-zinc-950 text-white"
          : "border-emerald-700/35 bg-stone-100 text-slate-900"
      } ${myTurn ? "game-turn-spotlight" : ""} ${allInShake ? "poker-allin-shake" : ""}`}
    >
      {/* 상단 카지노 테이블 헤더 (모바일 360px 100% 폭 안전) */}
      <div className="relative z-10 flex flex-col gap-3 sm:flex-row sm:items-start sm:justify-between">
        <div className="min-w-0 flex-1">
          <div className="flex flex-wrap items-center gap-1.5">
            <span className={`text-[11px] font-black uppercase tracking-[0.18em] ${dark ? "text-emerald-300" : "text-emerald-700"}`}>
              {isFiveCardDraw ? "Five-card Draw" : "Texas Hold'em"}
            </span>
            <span className={`rounded-full px-2 py-0.5 text-[10px] font-black ${dark ? "bg-white/10 text-amber-200" : "bg-amber-100 text-amber-900"}`}>
              H{handNo || 1}/{maxHands || "-"}
            </span>
            {streetRaiseCount >= 3 && (
              <span className="inline-flex items-center gap-0.5 rounded-full bg-rose-500/30 px-2 py-0.5 text-[10px] font-black text-rose-100 ring-1 ring-rose-400/50">
                <Flame className="h-2.5 w-2.5" />
                CAP
              </span>
            )}
          </div>
          <h2 className="mt-1 text-xl font-black tracking-tight sm:text-2xl">포커 테이블</h2>
          <div className={`mt-1 text-xs font-bold ${dark ? "text-emerald-100/80" : "text-slate-600"}`}>
            {phaseLabel} · {isFiveCardDraw ? `앤티 ${ante} · 베팅 단위 ${bigBlind}` : `블라인드 ${smallBlind}/${bigBlind}`}
          </div>
        </div>

        <div className="grid grid-cols-3 gap-2 text-center sm:flex sm:shrink-0 sm:items-stretch sm:text-right">
          <div className={`rounded-2xl px-3 py-2 backdrop-blur-sm ${dark ? "bg-white/10" : "border border-amber-300/70 bg-amber-50/90"}`}>
            <div className={`text-[10px] font-black ${dark ? "text-emerald-100/70" : "text-amber-800"}`}>POT</div>
            <div className={`text-lg font-black ${dark ? "text-amber-300" : "text-amber-700"}`}>
              <AnimatedNumber value={displayPot} />
            </div>
          </div>
          <button
            type="button"
            onClick={toggleSpeed}
            title="연출 속도 전환 (1x / 2x)"
            className={`flex flex-col items-center justify-center rounded-2xl px-3 py-2 text-xs font-black transition ${
              dark ? "bg-white/10 text-white hover:bg-white/20" : "border border-stone-300 bg-white text-slate-800 hover:bg-stone-50"
            }`}
          >
            <FastForward className="mb-0.5 h-3.5 w-3.5 text-amber-500" />
            {speedMultiplier}x
          </button>
          <button
            type="button"
            onClick={toggleRankGuide}
            aria-pressed={showRankGuide}
            className={`flex flex-col items-center justify-center rounded-2xl px-3 py-2 text-xs font-black transition ${
              showRankGuide
                ? "bg-amber-400 text-zinc-950"
                : dark
                  ? "bg-white/10 text-white hover:bg-white/20"
                  : "border border-stone-300 bg-white text-slate-800 hover:bg-stone-50"
            }`}
          >
            <BookOpen className="mb-0.5 h-3.5 w-3.5" />
            족보표
          </button>
        </div>
      </div>

      {/* 몬테카를로 에메랄드 오벌 펠트 스테이지 */}
      <div
        className={`relative mt-4 overflow-hidden rounded-[2rem] border-2 p-3.5 text-white shadow-[inset_0_0_60px_rgba(0,0,0,0.55)] sm:p-5 ${
          dark ? "border-amber-300/35" : "border-amber-600/45"
        }`}
        style={{
          backgroundImage: `url(${feltMatUrl})`,
          backgroundSize: "cover",
          backgroundPosition: "center",
        }}
      >
        <div
          aria-hidden="true"
          className="pointer-events-none absolute inset-0"
          style={{
            background: dark
              ? "radial-gradient(ellipse at 50% 30%, rgba(16,185,129,0.16), rgba(4,20,14,0.58))"
              : "radial-gradient(ellipse at 50% 30%, rgba(6,78,59,0.52), rgba(4,47,46,0.72))",
          }}
        />
        {/* 브라스 이너 레일 장식선 */}
        <div
          aria-hidden="true"
          className="pointer-events-none absolute inset-2.5 rounded-[1.6rem] border border-amber-200/20"
        />

        <PokerFxCanvas ref={canvasRef} phase={phase} isShowdown={isShowdown} />

        {/* 시네마틱 컷인 배너 (ALL-IN / SHOWDOWN) */}
        {cutInEvent && (
          <div
            onClick={skipChoreography}
            role="status"
            className="relative z-20 mb-3 flex cursor-pointer flex-wrap items-center justify-between gap-2 rounded-2xl border border-white/25 bg-black/70 px-4 py-2.5 backdrop-blur-md"
          >
            <div className="min-w-0">
              <div className={`text-[10px] font-black uppercase tracking-[0.2em] ${
                cutInEvent.tone === "rose" ? "text-rose-300" : "text-amber-300"
              }`}>
                {cutInEvent.badge}
              </div>
              <div className="text-base font-black text-white sm:text-lg">{cutInEvent.title}</div>
              <div className="line-clamp-1 text-xs font-bold text-white/80">{cutInEvent.subtitle}</div>
            </div>
            <span className="rounded-full bg-white/15 px-2.5 py-1 text-[10px] font-black text-white/80">
              탭하여 닫기
            </span>
          </div>
        )}

        {/* 중앙 팟 칩 타워 & 순번 인디케이터 */}
        <div className="relative z-10 mb-3 flex flex-wrap items-center justify-between gap-2">
          <div className={`inline-flex items-center gap-2 rounded-full border border-amber-300/35 bg-black/45 px-3.5 py-1.5 backdrop-blur-sm ${potPulse ? "poker-pot-pulse" : ""}`}>
            <PotChipStackIcon pot={displayPot} />
            <div className="leading-tight">
              <div className="text-[9px] font-black uppercase tracking-[0.16em] text-amber-200/80">CENTER POT</div>
              <div className="text-sm font-black text-amber-300">
                <AnimatedNumber value={displayPot} />칩
              </div>
            </div>
          </div>

          <div className="inline-flex items-center gap-1.5 rounded-full border border-white/15 bg-black/40 px-3 py-1.5 text-[11px] font-black text-emerald-100 backdrop-blur-sm">
            <Sparkles className="h-3.5 w-3.5 text-amber-300" />
            {activeSeatNo ? `현재 순번: ${activeSeatNo}번` : isShowdown ? "쇼다운 정산 완료" : phaseLabel}
            <Game3DModeTogglePill is3D={poker3D.is3D} onToggle={poker3D.setMode} disabled={!poker3D.webglOk} className="ml-1" />
          </div>
        </div>

        {poker3D.is3D ? (
          <div className="relative z-10">
            <Suspense fallback={<div className="h-[300px] w-full animate-pulse rounded-3xl bg-slate-900/80" />}>
              <Poker3DStage
                phase={phase}
                phaseLabel={phaseLabel}
                pot={displayPot}
                activeSeatNo={activeSeatNo}
                dealerSeatNo={dealerSeatNo}
                mySeatNo={mySeatNo}
                communityCards={communityCards}
                pokerPlayers={pokerPlayers}
                winningCardIdSet={winningCardIdSet}
                isFiveCardDraw={isFiveCardDraw}
                pokerPlayerName={(p) => pokerPlayerName(roomPlayers, p)}
                onSwitchTo2D={poker3D.switchTo2D}
                onWebGLFallback={poker3D.handleWebGLFallback}
              />
            </Suspense>
          </div>
        ) : (
        <>
        {/* 커뮤니티 카드 보드 (텍사스 홀덤) 또는 5장 드로우 스탠바이 브리핑 */}
        <div className="relative z-10 flex min-h-28 flex-wrap items-center justify-center gap-2 rounded-2xl border border-white/10 bg-black/25 px-2 py-3 backdrop-blur-sm">
          {isFiveCardDraw ? (
            renderCommunityStandby()
          ) : (
            Array.from({ length: 5 }, (_, index) => {
              const card = communityCards[index];
              const cardId = card ? pokerCardId(card) : "";
              const isWinningCard = Boolean(cardId && winningCardIdSet.has(cardId));
              return (
                <div key={`${handNo}-${index}-${cardId || "back"}`} className="flex flex-col items-center gap-1">
                  <div className={`rounded-xl p-0.5 transition ${card ? "poker-card-flip-in" : ""} ${isWinningCard ? "poker-winner-glow rounded-xl bg-amber-400/20" : ""}`}>
                    {renderPokerCard({
                      card,
                      hidden: !card,
                      delay: index * 0.055,
                      selected: isWinningCard,
                    })}
                  </div>
                  <span className={`text-[9px] font-black tracking-[0.12em] ${
                    isWinningCard ? "text-amber-300" : card ? "text-emerald-200/80" : "text-white/35"
                  }`}>
                    {isWinningCard ? "베스트" : SLOT_LABELS[index]}
                  </span>
                </div>
              );
            })
          )}
        </div>

        {/* 플레이어 좌석 그리드 (AI 성향·실시간 액션·딜러/블라인드 버튼) */}
        <div className="relative z-10 mt-4 grid grid-cols-1 gap-2 sm:grid-cols-2 lg:grid-cols-4">
          {pokerPlayers.map((player) => {
            const seatNo = Number(get(player, "seat_no", "seatNo", 0));
            const isMe = seatNo === Number(mySeatNo);
            const isActive = activeSeatNo === seatNo;
            const folded = Boolean(get(player, "folded", "folded", false));
            const allIn = Boolean(get(player, "all_in", "allIn", false));
            const winner = Boolean(get(player, "winner", "winner", false));
            const smallBlindSeat = Boolean(get(player, "small_blind", "smallBlind", false));
            const bigBlindSeat = Boolean(get(player, "big_blind", "bigBlind", false));
            const bot = Boolean(get(player, "bot", "bot", false));
            const botStyle = String(get(player, "bot_style", "botStyle", "") || "");
            const lastAction = String(get(player, "last_action", "lastAction", "") || "");
            const lastActionAmount = Number(get(player, "last_action_amount", "lastActionAmount", 0));
            const actionChip = formatLastAction(lastAction, lastActionAmount);
            const holeCards = listOf(get(player, "hole_cards", "holeCards", []));
            const levelMeta = bot ? {} : pokerPlayerLevelMeta(roomPlayers, player);
            const ringCls = SEAT_RING_COLORS[(Math.max(1, seatNo) - 1) % SEAT_RING_COLORS.length];

            return (
              <div
                key={seatNo}
                className={`rounded-2xl border px-3 py-2.5 transition ${
                  winner
                    ? "poker-winner-glow border-amber-300 bg-amber-950/70 text-white"
                    : isActive
                      ? "border-amber-300 bg-white text-slate-900 shadow-lg"
                      : isMe
                        ? "border-emerald-300/45 bg-emerald-950/65 text-white"
                        : "border-white/15 bg-zinc-950/55 text-white"
                } ${folded ? "opacity-55" : ""}`}
              >
                <div className="flex items-start justify-between gap-2">
                  <div className="flex min-w-0 items-center gap-2">
                    <div className={`shrink-0 rounded-full ring-2 ${folded ? "ring-zinc-600/60 grayscale" : ringCls}`}>
                      <UserAvatar
                        name={pokerPlayerName(roomPlayers, player)}
                        profileUrl={bot ? "" : pokerPlayerProfileUrl(roomPlayers, player)}
                        level={levelMeta.level}
                        rewardTier={levelMeta.rewardTier}
                        frameCode={levelMeta.frameCode}
                        size="xs"
                      />
                    </div>
                    <div className="min-w-0">
                      <div className="flex items-center gap-1">
                        <span className="truncate text-sm font-black">{pokerPlayerName(roomPlayers, player)}</span>
                        {isMe && (
                          <span className="shrink-0 rounded-full bg-amber-300 px-1.5 py-0.5 text-[9px] font-black text-zinc-950">
                            나
                          </span>
                        )}
                      </div>
                      <div className="flex flex-wrap items-center gap-1 text-[10px] font-bold opacity-75">
                        <span>좌석 {seatNo}</span>
                        {seatNo === dealerSeatNo && (
                          <span className="rounded-full bg-amber-400 px-1.5 py-0 text-[9px] font-black text-zinc-950">D</span>
                        )}
                        {smallBlindSeat && (
                          <span className="rounded-full bg-sky-400/25 px-1.5 py-0 text-[9px] font-black">SB</span>
                        )}
                        {bigBlindSeat && (
                          <span className="rounded-full bg-rose-400/25 px-1.5 py-0 text-[9px] font-black">BB</span>
                        )}
                      </div>
                    </div>
                  </div>
                  <div className="flex shrink-0 items-center gap-1">
                    {winner ? (
                      <Crown className="h-4 w-4 text-amber-300" />
                    ) : bot ? (
                      <Bot className="h-4 w-4 opacity-75" />
                    ) : (
                      <Crown className="h-4 w-4 text-amber-400" />
                    )}
                  </div>
                </div>

                {/* AI 성향 및 직전 행동 뱃지 */}
                {(botStyle || actionChip) && (
                  <div className="mt-1.5 flex flex-wrap items-center gap-1">
                    {bot && botStyle && (
                      <span className={`rounded-full px-1.5 py-0.5 text-[9px] font-black ${
                        isActive ? "bg-slate-900/10 text-slate-700" : "bg-white/10 text-emerald-100/85"
                      }`}>
                        {botStyle}
                      </span>
                    )}
                    {actionChip && (
                      <span className={`rounded-full px-2 py-0.5 text-[9px] font-black ${
                        isActive ? "bg-slate-900 text-amber-300" : actionChip.cls
                      }`}>
                        {actionChip.text}
                      </span>
                    )}
                  </div>
                )}

                <div className="mt-2 flex items-center justify-between gap-2">
                  <div className={`flex flex-wrap gap-1 ${isFiveCardDraw ? "max-w-[14.5rem]" : ""}`}>
                    {Array.from({ length: holeCardSlots }, (_, index) => {
                      const card = holeCards[index];
                      const cId = card ? pokerCardId(card) : "";
                      const isWinningHole = Boolean(cId && winningCardIdSet.has(cId));
                      return (
                        <div key={cId || index} className={isWinningHole ? "rounded-lg ring-2 ring-amber-300" : ""}>
                          {renderPokerCard({
                            card,
                            hidden: !card,
                            compact: true,
                            selected: isWinningHole,
                          })}
                        </div>
                      );
                    })}
                  </div>
                  <div className="shrink-0 text-right text-xs font-black">
                    <div>{Number(get(player, "chips", "chips", 0))}칩</div>
                    {!!Number(get(player, "current_bet", "currentBet", 0)) && (
                      <div className={isActive ? "text-amber-700" : "text-amber-300"}>
                        베팅 {get(player, "current_bet", "currentBet", 0)}
                      </div>
                    )}
                    {folded && <div className={isActive ? "text-rose-600" : "text-rose-300"}>폴드</div>}
                    {allIn && <div className={isActive ? "text-sky-700" : "text-sky-300"}>올인</div>}
                  </div>
                </div>

                {get(player, "hand_rank_label", "handRankLabel", "") && (
                  <div className={`mt-2 rounded-full px-2 py-1 text-center text-[11px] font-black ${
                    winner
                      ? "bg-amber-400 text-zinc-950"
                      : isActive
                        ? "bg-slate-900/10 text-slate-900"
                        : "bg-white/10 text-white"
                  }`}>
                    {get(player, "hand_rank_label", "handRankLabel", "")}
                  </div>
                )}
              </div>
            );
          })}
        </div>
        </>
        )}

        {/* 플레이어 전용 히어로 핸드 독 */}
        {heroHandDock && <div className="relative z-10 mt-4">{heroHandDock}</div>}
      </div>
    </div>
  );
};

export default PokerTableStage;

import { Eye, EyeOff, Sparkles } from "lucide-react";
import { GameActionSheet } from "../shared/GameActionSheet.jsx";

const HAND_RANK_LADDER = [
  { rank: 8, name: "스트레이트 플러시", sample: "A♠ K♠ Q♠ J♠ 10♠" },
  { rank: 7, name: "포카드", sample: "K♠ K♥ K♦ K♣ 9♠" },
  { rank: 6, name: "풀하우스", sample: "Q♠ Q♥ Q♦ 8♣ 8♠" },
  { rank: 5, name: "플러시", sample: "A♥ J♥ 8♥ 5♥ 2♥" },
  { rank: 4, name: "스트레이트", sample: "9♣ 8♦ 7♥ 6♠ 5♣" },
  { rank: 3, name: "트리플", sample: "7♠ 7♥ 7♦ A♣ 4♠" },
  { rank: 2, name: "투페어", sample: "J♠ J♦ 6♥ 6♣ A♠" },
  { rank: 1, name: "원페어", sample: "10♠ 10♥ A♦ 9♣ 3♠" },
  { rank: 0, name: "하이카드", sample: "가장 높은 숫자 비교" },
];

const PokerHeroHandDock = ({
  myCards = [],
  holeCardSlots = 2,
  handInfo = null,
  adviceText = "",
  potOddsText = "0%",
  callAmount = 0,
  isFiveCardDraw = false,
  isDrawTurn = false,
  drawSelection = [],
  suggestedDrawIds = [],
  bestHandCardIdSet = new Set(),
  cardsHidden = false,
  onToggleHidden = () => {},
  showRankGuide = false,
  onCloseRankGuide = () => {},
  onToggleDrawCard = () => {},
  pokerCardId = () => "",
  pokerCardRank = () => "",
  pokerCardSuit = () => "",
  playingCardSuitLabel = () => "",
  renderPokerCard = () => null,
}) => {
  const category = handInfo?.ready ? Number(handInfo.category || 0) : -1;
  const strengthPercent = category >= 0 ? Math.min(100, Math.round(((category + 1) / 9) * 100)) : 12;

  return (
    <div
      data-smoke="poker-hero-hand-dock"
      className="rounded-2xl border border-amber-300/30 bg-zinc-950/75 p-3.5 text-white backdrop-blur-md"
    >
      <div className="flex flex-wrap items-center justify-between gap-2">
        <div className="flex flex-wrap items-center gap-2">
          <span className="inline-flex items-center gap-1 text-[11px] font-black uppercase tracking-[0.16em] text-amber-300">
            <Sparkles className="h-3.5 w-3.5" />
            내 핸드
          </span>
          <span className="rounded-full bg-white/10 px-2.5 py-0.5 text-[11px] font-black text-white">
            {cardsHidden
              ? "비공개 보호 중"
              : handInfo?.ready
                ? `${handInfo.label}${handInfo.summary ? ` · ${handInfo.summary}` : ""}`
                : isFiveCardDraw
                  ? `${myCards.length}장 손패`
                  : "프리플롭 대기"}
          </span>
          {isDrawTurn && (
            <span className="rounded-full bg-sky-400/25 px-2.5 py-0.5 text-[11px] font-black text-sky-100 ring-1 ring-sky-300/40">
              바꿀 카드를 탭/스와이프하세요
            </span>
          )}
        </div>

        <button
          type="button"
          onClick={onToggleHidden}
          className="inline-flex items-center gap-1 rounded-full bg-white/10 px-2.5 py-1 text-[11px] font-black text-white/90 transition hover:bg-white/20"
        >
          {cardsHidden ? <Eye className="h-3.5 w-3.5" /> : <EyeOff className="h-3.5 w-3.5" />}
          {cardsHidden ? "패 보기" : "패 숨기기"}
        </button>
      </div>

      <div className="mt-3 grid gap-3 md:grid-cols-[auto_minmax(0,1fr)] md:items-center">
        <div className="flex flex-wrap items-center justify-center gap-2 md:justify-start">
          {Array.from({ length: holeCardSlots }, (_, index) => {
            const card = myCards[index];
            const cardId = card ? pokerCardId(card) : "";
            const selected = Boolean(cardId && drawSelection.includes(cardId));
            const suggested = Boolean(cardId && isDrawTurn && suggestedDrawIds.includes(cardId));
            const isBestFive = Boolean(!cardsHidden && cardId && bestHandCardIdSet.has(cardId));
            const selectable = Boolean(card && !cardsHidden && isDrawTurn);

            if (selectable) {
              return (
                <button
                  key={cardId || index}
                  type="button"
                  onClick={() => onToggleDrawCard(card)}
                  aria-label={`${pokerCardRank(card)} ${playingCardSuitLabel(pokerCardSuit(card))} ${selected ? "교체 선택 해제" : "교체 선택"}`}
                  className={`rounded-xl p-0.5 transition focus:outline-none focus:ring-2 focus:ring-sky-300 ${
                    selected ? "-translate-y-2 ring-2 ring-sky-400" : ""
                  }`}
                >
                  {renderPokerCard({
                    card,
                    hidden: false,
                    compact: false,
                    selected,
                    suggested,
                    swipeToPlay: true,
                    onSwipePlay: () => onToggleDrawCard(card),
                  })}
                </button>
              );
            }

            return (
              <div
                key={cardId || index}
                className={`rounded-xl p-0.5 transition ${isBestFive ? "poker-winner-glow bg-amber-400/20" : ""}`}
              >
                {renderPokerCard({
                  card,
                  hidden: cardsHidden || !card,
                  compact: false,
                  selected: isBestFive,
                })}
              </div>
            );
          })}
        </div>

        <div className="min-w-0 space-y-2">
          <div>
            <div className="flex items-center justify-between text-[11px] font-black text-emerald-100/80">
              <span>족보 강도</span>
              <span>{callAmount > 0 ? `콜 ${callAmount}칩 · 팟오즈 ${potOddsText}` : "무료 체크 가능"}</span>
            </div>
            <div className="mt-1 h-2 overflow-hidden rounded-full bg-white/10">
              <div
                className="h-full rounded-full bg-gradient-to-r from-sky-400 via-emerald-400 to-amber-300 transition-all duration-300"
                style={{ width: `${cardsHidden ? 0 : strengthPercent}%` }}
              />
            </div>
          </div>
          {adviceText && !cardsHidden && (
            <p className="rounded-xl border border-white/10 bg-white/10 px-3 py-2 text-xs font-bold leading-relaxed text-emerald-50/90">
              {adviceText}
            </p>
          )}
        </div>
      </div>

      <GameActionSheet
        open={Boolean(showRankGuide)}
        onClose={onCloseRankGuide}
        title="포커 족보 순위표"
        subtitle="위일수록 강한 족보입니다. 현재 내 완성 족보가 금색으로 표시됩니다."
        maxWidthClass="sm:max-w-lg"
      >
        <div className="grid gap-2 sm:grid-cols-2">
          {HAND_RANK_LADDER.map((item) => {
            const isMine = !cardsHidden && category === item.rank;
            return (
              <div
                key={item.rank}
                className={`flex items-center justify-between gap-2 rounded-xl border px-3 py-2 text-xs ${
                  isMine
                    ? "border-amber-400 bg-amber-400/20 font-black text-ink ring-1 ring-amber-400/60"
                    : "border-line bg-control font-bold text-ink"
                }`}
              >
                <span>{item.name}</span>
                <span className="text-[11px] text-ink-muted">{item.sample}</span>
              </div>
            );
          })}
        </div>
      </GameActionSheet>
    </div>
  );
};

export default PokerHeroHandDock;

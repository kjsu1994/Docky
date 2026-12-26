import { useEffect, useId, useMemo, useRef, useState } from "react";
import { CheckCircle2, Crown, Shield } from "lucide-react";
import { GamePhaseBanner, TactilePlayingCard, useGameFx } from "../../game-motion/index.js";
import { GameBottomActionDock, GameBottomDockSpacer } from "../../components/game-shell/index.js";
import { playFoleySound } from "../../hooks/useGameSound.js";
import { getSixNimmtCardTheme, sixNimmtBullsForValue } from "./sixnimmt/sixNimmtCardPalette.js";
import { SixNimmtLodgeStage } from "./sixnimmt/SixNimmtLodgeStage.jsx";
import { useSixNimmtChoreography } from "./sixnimmt/useSixNimmtChoreography.js";
import { localizeBotArchetype } from "../../utils/botProfileLabels.js";

const get = (obj, snake, camel, fallback = undefined) => obj?.[camel] ?? obj?.[snake] ?? fallback;
const listOf = (value) => (Array.isArray(value) ? value : []);
const seatNoOf = (player) => Number(get(player, "seat_no", "seatNo", 0));

const TabletopHistoryEmptyState = ({ title, detail, nextAction }) => (
  <div className="rounded-2xl border border-dashed border-line bg-control/60 p-4 text-center">
    <div className="text-xs font-black text-ink">{title}</div>
    <div className="mt-1 text-[11px] font-bold leading-relaxed text-ink-muted">{detail}</div>
    {nextAction && (
      <span className="mt-2 inline-flex rounded-full border border-line bg-surface px-2.5 py-0.5 text-[10px] font-black text-ink-muted">
        다음: {nextAction}
      </span>
    )}
  </div>
);

const sixNimmtPhaseLabels = {
  SELECTING: "카드 동시 선택",
  RESOLVING: "낮은 숫자부터 배치",
  ROW_CHOICE: "회수할 행 선택",
  FINISHED: "게임 종료",
};

const sixNimmtEventLabels = {
  ROUND_STARTED: "새 라운드 시작",
  SELECT_CARD: "카드 선택 완료",
  REVEAL: "카드 동시 공개",
  PLACE_CARD: "행에 카드 배치",
  TAKE_ROW: "6번째 카드 · 행 회수",
  ROW_CHOICE_REQUIRED: "행 선택 필요",
  ROW_TAKEN: "최저 카드 · 행 회수",
  NEXT_TURN: "다음 턴",
  ROUND_FINISHED: "라운드 정산",
  GAME_FINISHED: "게임 종료",
};

const sixNimmtCardValue = (card) => Number(get(card, "value", "value", 0)) || 0;
const sixNimmtCardBulls = (card) => Number(get(card, "bulls", "bulls", 0)) || sixNimmtBullsForValue(sixNimmtCardValue(card));
const sixNimmtCardId = (card) => get(card, "id", "id", "") || `C${sixNimmtCardValue(card)}`;
const sixNimmtRowCards = (row) => listOf(get(row, "cards", "cards", []));
const sixNimmtRowPenalty = (row) => sixNimmtRowCards(row).reduce((sum, card) => sum + sixNimmtCardBulls(card), 0);

const BullheadPip = ({ cx, cy, r = 4.6, fill }) => (
  <g>
    <path
      d={`M${cx - r * 1.15} ${cy - r * 0.9} Q${cx - r * 0.7} ${cy - r * 0.1} ${cx - r * 0.35} ${cy - r * 0.25} L${cx + r * 0.35} ${cy - r * 0.25} Q${cx + r * 0.7} ${cy - r * 0.1} ${cx + r * 1.15} ${cy - r * 0.9} L${cx + r * 0.8} ${cy + r * 0.2} L${cx} ${cy + r * 0.95} L${cx - r * 0.8} ${cy + r * 0.2} Z`}
      fill={fill}
    />
  </g>
);

const SixNimmtCardArt = ({ value, bulls, compact = false, isTail = false }) => {
  const safeValue = Number(value) || 0;
  const safeBulls = Math.max(1, Number(bulls) || sixNimmtBullsForValue(safeValue));
  const artSrc = safeBulls >= 5
    ? "/images/six-nimmt/art/bull-gold.jpg"
    : safeBulls >= 3
      ? "/images/six-nimmt/art/bull-silver.jpg"
      : "/images/six-nimmt/art/bull-std.jpg";
  const borderTone = safeBulls >= 7
    ? "border-amber-300 ring-1 ring-amber-400/70"
    : safeBulls >= 5
      ? "border-rose-400/90"
      : safeBulls >= 3
        ? "border-sky-300/80"
        : "border-amber-200/50";
  const badgeTone = safeBulls >= 7
    ? "bg-amber-400 text-slate-950"
    : safeBulls >= 5
      ? "bg-rose-600 text-white"
      : safeBulls >= 3
        ? "bg-sky-500 text-white"
        : "bg-slate-900/85 text-amber-100";

  return (
    <div
      data-smoke="six-nimmt-card-art"
      data-bulls={safeBulls}
      className={`docky-card-3d relative flex h-full w-full flex-col justify-between overflow-hidden rounded-lg sm:rounded-xl border ${borderTone} text-white shadow-md`}
    >
      <img
        src={artSrc}
        alt=""
        aria-hidden="true"
        className="docky-card-art absolute inset-0 h-full w-full object-cover"
      />
      <div
        aria-hidden="true"
        className="pointer-events-none absolute inset-0"
        style={{
          background:
            "linear-gradient(180deg, rgba(10,14,24,0.68) 0%, rgba(10,14,24,0.18) 45%, rgba(10,14,24,0.88) 100%)",
        }}
      />
      {safeBulls >= 5 && <span className="docky-aura-ring-gold" aria-hidden="true" />}

      <div className="relative z-10 flex items-center justify-between px-1 pt-0.5 sm:px-1.5 sm:pt-1">
        <span className={`hidden sm:inline-flex rounded px-1 py-0.5 font-black leading-none tabular-nums shadow ${badgeTone} ${compact ? "text-[8.5px]" : "text-[9.5px]"}`}>
          {safeValue || "-"}
        </span>
        <span className="ml-auto text-[8.5px] sm:text-[9px] font-black text-amber-300 drop-shadow tabular-nums">
          {safeBulls}황소
        </span>
      </div>

      <div className="relative z-10 flex flex-1 items-center justify-center">
        <span
          className={`font-serif font-black leading-none tracking-tight text-white drop-shadow-[0_2px_8px_rgba(0,0,0,0.95)] tabular-nums ${
            compact ? "text-base sm:text-xl" : "text-lg sm:text-2xl"
          }`}
        >
          {safeValue || "-"}
        </span>
      </div>

      <div className="relative z-10 hidden sm:flex items-center justify-center bg-slate-950/78 px-1 py-0.5 text-[8.5px] font-black text-amber-200">
        {compact && isTail ? `끝 · ${safeBulls}벌점` : `${safeBulls}벌점`}
      </div>
    </div>
  );
};

const SixNimmtCard = ({ card, selected = false, disabled = false, compact = false, isTail = false, onClick, onDoubleClick, note }) => {
  const value = sixNimmtCardValue(card);
  const bulls = sixNimmtCardBulls(card);
  const content = (
    <div className="flex flex-col">
      <div className={`w-full overflow-hidden rounded-lg sm:rounded-xl ${compact ? "h-[46px] sm:h-[68px] lg:h-[96px] xl:h-[104px]" : "h-[50px] sm:h-[80px] lg:h-[106px] xl:h-[114px]"}`}>
        <SixNimmtCardArt value={value} bulls={bulls} compact={compact} isTail={isTail} />
      </div>
      {note && (
        <div className="mt-0.5 truncate text-center text-[9px] sm:text-[10px] font-black leading-tight text-ink-muted">
          {note}
        </div>
      )}
    </div>
  );

  if (!onClick) {
    return (
      <div
        className={`w-full rounded-lg sm:rounded-xl p-0.5 transition ${
          selected ? "ring-2 ring-amber-400" : ""
        }`}
      >
        {content}
      </div>
    );
  }

  return (
    <button
      type="button"
      disabled={disabled}
      onClick={onClick}
      onDoubleClick={onDoubleClick}
      aria-label={`${value}번 카드 · ${bulls}벌점`}
      className={`w-full rounded-xl border p-0.5 sm:p-1 text-left transition active:scale-[0.96] touch-manipulation ${
        selected
          ? "border-amber-400 bg-amber-50/90 shadow-md ring-2 ring-amber-400/50 dark:border-amber-400 dark:bg-amber-950/50"
          : "border-line bg-surface hover:-translate-y-0.5 hover:border-amber-300 dark:hover:border-amber-500/60"
      } ${disabled ? "cursor-not-allowed opacity-55" : ""}`}
    >
      {content}
    </button>
  );
};

const SixNimmtBoard = ({ gameState, players: roomPlayers = [], mySeatNo, onAction }) => {
  const [selectedCardId, setSelectedCardId] = useState("");
  const [mobileHandExpanded, setMobileHandExpanded] = useState(true);
  const fxRef = useRef(null);
  const prevPhaseRef = useRef("");
  const { haptic, confetti } = useGameFx();

  const phase = get(gameState, "phase", "phase", "");
  const rows = listOf(get(gameState, "rows", "rows", []));
  const statePlayers = listOf(get(gameState, "players", "players", []));
  const selectedSeatNos = new Set(listOf(get(gameState, "selected_seat_nos", "selectedSeatNos", [])).map(Number));
  const activeSeatNo = Number(get(gameState, "active_seat_no", "activeSeatNo", 0));
  const pendingCard = get(gameState, "pending_card", "pendingCard", null);
  const revealedCards = listOf(get(gameState, "revealed_cards", "revealedCards", []));
  const events = listOf(get(gameState, "events", "events", []));
  const roundNo = Number(get(gameState, "round_no", "roundNo", 0));
  const turnNo = Number(get(gameState, "turn_no", "turnNo", 0));

  const myPlayer = statePlayers.find((player) => Number(get(player, "seat_no", "seatNo", 0)) === Number(mySeatNo)) || null;
  const myHand = listOf(get(myPlayer, "hand", "hand", [])).slice().sort((a, b) => sixNimmtCardValue(a) - sixNimmtCardValue(b));
  const myHandKey = myHand.map(sixNimmtCardId).join("|");
  const mySelectedCard = get(myPlayer, "selected_card", "selectedCard", null);
  const mySelected = Boolean(get(myPlayer, "selected", "selected", false)) || selectedSeatNos.has(Number(mySeatNo));
  const selectedCard = myHand.find((card) => sixNimmtCardId(card) === selectedCardId) || null;
  const needsRowChoice = phase === "ROW_CHOICE" && activeSeatNo === Number(mySeatNo) && pendingCard;
  const waitingSelection = phase === "SELECTING" && !mySelected;

  const playerMetaBySeat = useMemo(() => {
    const map = new Map();
    roomPlayers.forEach((p) => {
      const s = seatNoOf(p);
      if (s) map.set(s, p);
    });
    return map;
  }, [roomPlayers]);

  const playerNameBySeat = (seatNo) =>
    playerMetaBySeat.get(Number(seatNo))?.nickname || `${seatNo}번`;

  const recommendedRowIndex = rows.reduce((best, row, index) => {
    const penalty = sixNimmtRowPenalty(row);
    return best.index < 0 || penalty < best.penalty ? { index, penalty } : best;
  }, { index: -1, penalty: Number.MAX_SAFE_INTEGER }).index;

  const reducedMotion = typeof window !== "undefined" && window.matchMedia?.("(prefers-reduced-motion: reduce)")?.matches;

  const {
    speed,
    toggleSpeed,
    displayRows: boardRows,
    bustRowIndex,
    activePlacedCardValue,
    callout,
    roundRecap,
  } = useSixNimmtChoreography({
    gameState,
    rows,
    events,
    fxRef,
    playerNameBySeat,
    reducedMotion,
  });

  useEffect(() => {
    if (!myHand.some((card) => sixNimmtCardId(card) === selectedCardId)) {
      setSelectedCardId("");
    }
  }, [myHandKey, selectedCardId]);

  useEffect(() => {
    if (mySelected || phase !== "SELECTING") {
      setSelectedCardId("");
    }
  }, [mySelected, phase]);

  useEffect(() => {
    if (phase !== prevPhaseRef.current) {
      if (phase === "FINISHED") {
        playFoleySound("win");
        haptic("win");
        confetti({ count: 54 });
      }
      prevPhaseRef.current = phase;
    }
  }, [confetti, haptic, phase]);

  const rowTail = (row) => {
    const cards = sixNimmtRowCards(row);
    return cards[cards.length - 1] || null;
  };

  const possibleRowsForCard = (card) => {
    const value = sixNimmtCardValue(card);
    return rows
      .map((row, index) => ({
        index,
        row,
        tail: sixNimmtCardValue(rowTail(row)),
        penalty: sixNimmtRowPenalty(row),
        full: sixNimmtRowCards(row).length >= 5,
      }))
      .filter((item) => item.tail < value);
  };

  const previewForCard = (card) => {
    const value = sixNimmtCardValue(card);
    let bestIndex = -1;
    let bestTail = -1;
    rows.forEach((row, index) => {
      const tailValue = sixNimmtCardValue(rowTail(row));
      if (tailValue < value && tailValue > bestTail) {
        bestTail = tailValue;
        bestIndex = index;
      }
    });
    const possibleRows = possibleRowsForCard(card);
    if (bestIndex < 0) {
      return {
        label: "행 선택 필요",
        shortNote: "행 선택",
        tone: "text-amber-700 dark:text-amber-300",
        rowIndex: -1,
        penalty: 0,
        possibleRows,
      };
    }
    const officialRows = possibleRows.filter((item) => item.index === bestIndex);
    const row = rows[bestIndex];
    const rowLen = sixNimmtRowCards(row).length;
    if (rowLen >= 5) {
      return {
        label: `${bestIndex + 1}행 회수`,
        shortNote: `${bestIndex + 1}행 회수!`,
        tone: "text-rose-700 dark:text-rose-300",
        rowIndex: bestIndex,
        penalty: sixNimmtRowPenalty(row),
        possibleRows: officialRows,
      };
    }
    return {
      label: `${bestIndex + 1}행 배치`,
      shortNote: rowLen === 4 ? `${bestIndex + 1}행 5번째` : `${bestIndex + 1}행`,
      tone: rowLen === 4 ? "text-amber-700 dark:text-amber-300" : "text-emerald-700 dark:text-emerald-300",
      rowIndex: bestIndex,
      penalty: 0,
      possibleRows: officialRows,
    };
  };

  const selectCard = async (overrideCardId) => {
    const targetId = typeof overrideCardId === "string" ? overrideCardId : selectedCardId;
    if (!targetId || !waitingSelection) return;
    playFoleySound("snCardLock");
    haptic("card");
    await onAction({ actionType: "SELECT_CARD", cardIds: [targetId] });
  };

  const chooseRow = async (rowIndex) => {
    if (!needsRowChoice) return;
    playFoleySound("snBullBust");
    haptic("bust");
    await onAction({ actionType: "CHOOSE_ROW", anchorX: rowIndex });
  };

  const sixNimmtBanner = phase === "FINISHED"
    ? { signal: `sn-fin-${roundNo}`, title: "6 nimmt! 게임 종료", subtitle: "최종 소머리 벌점이 집계되었습니다.", tone: "gold" }
    : needsRowChoice
      ? { signal: `sn-row-${roundNo}-${turnNo}`, title: "회수할 행을 선택하세요!", subtitle: `${sixNimmtCardValue(pendingCard)}번 카드 배치`, tone: "danger" }
      : { signal: "", title: "", subtitle: "", tone: "phase" };

  const selectedPreview = selectedCard ? previewForCard(selectedCard) : null;
  const phaseLabel = sixNimmtPhaseLabels[phase] || phase || "-";
  const mostDangerousRow = rows.reduce((best, row, index) => {
    const penalty = sixNimmtRowPenalty(row);
    const cardCount = sixNimmtRowCards(row).length;
    if (best.index < 0 || penalty > best.penalty || (penalty === best.penalty && cardCount > best.cardCount)) {
      return { index, penalty, cardCount };
    }
    return best;
  }, { index: -1, penalty: 0, cardCount: 0 });

  const sixNimmtFlowItems = [
    {
      label: "라운드",
      value: `${roundNo || 1}R · ${turnNo || 1}턴`,
      detail: phaseLabel,
    },
    {
      label: "제출 현황",
      value: `${selectedSeatNos.size}/${statePlayers.length || "-"}명`,
      detail: mySelected ? "내 카드 잠금 완료" : waitingSelection ? "카드 선택 필요" : "공개 대기",
    },
    {
      label: "위험 행",
      value: mostDangerousRow.index >= 0 ? `${mostDangerousRow.index + 1}행 · ${mostDangerousRow.penalty}벌점` : "-",
      detail: mostDangerousRow.index >= 0 ? `${mostDangerousRow.cardCount}/5장` : "-",
    },
    {
      label: "내 예측",
      value: mySelected ? "제출 완료" : selectedPreview ? selectedPreview.label : needsRowChoice ? "행 선택 필요" : "카드 선택",
      detail: selectedPreview?.penalty ? `${selectedPreview.penalty}벌점 위험` : "공식 규칙상 가장 가까운 행에 자동 배치",
    },
  ];

  const sortedScoreboard = [...statePlayers].sort((a, b) => {
    const aLive = Number(get(a, "total_penalty", "totalPenalty", 0)) + (phase === "FINISHED" ? 0 : Number(get(a, "round_penalty", "roundPenalty", 0)));
    const bLive = Number(get(b, "total_penalty", "totalPenalty", 0)) + (phase === "FINISHED" ? 0 : Number(get(b, "round_penalty", "roundPenalty", 0)));
    return aLive - bLive;
  });

  return (
    <div className="space-y-3">
      <GamePhaseBanner
        signal={sixNimmtBanner.signal}
        title={sixNimmtBanner.title}
        subtitle={sixNimmtBanner.subtitle}
        tone={sixNimmtBanner.tone}
      />

      <main className="grid gap-2 sm:gap-3 lg:grid-cols-[minmax(0,1.12fr)_minmax(0,0.88fr)] lg:items-start">
        <SixNimmtLodgeStage
          roundNo={roundNo}
          turnNo={turnNo}
          phaseLabel={phaseLabel}
          selectedCount={selectedSeatNos.size}
          totalPlayers={statePlayers.length}
          flowItems={sixNimmtFlowItems}
          boardRows={boardRows}
          revealedCards={revealedCards}
          needsRowChoice={needsRowChoice}
          activeSeatNo={activeSeatNo}
          pendingCard={pendingCard}
          recommendedRowIndex={recommendedRowIndex}
          waitingSelection={waitingSelection}
          selectedPreview={selectedPreview}
          bustRowIndex={bustRowIndex}
          activePlacedCardValue={activePlacedCardValue}
          callout={callout}
          roundRecap={roundRecap}
          speed={speed}
          onToggleSpeed={toggleSpeed}
          onChooseRow={chooseRow}
          playerNameBySeat={playerNameBySeat}
          fxRef={fxRef}
          reducedMotion={reducedMotion}
          renderCard={(card, opts) => <SixNimmtCard card={card} compact={opts?.compact} isTail={opts?.isTail} />}
        />

        {/* PC Sticky One-Screen Hand & Action Panel (모바일/태블릿은 하단 고정 독에 내 손패를 일체화) */}
        <section
          id="six-nimmt-hand-panel"
          className="hidden scroll-mt-24 rounded-[26px] border border-line bg-surface p-3 shadow-lg lg:sticky lg:top-2 lg:block"
          data-smoke="six-nimmt-hand-panel"
        >
          <div className="mb-2 flex flex-wrap items-center justify-between gap-2">
            <div className="flex items-center gap-2">
              <span className="text-base font-black text-ink">내 손패</span>
              <span className="rounded-full bg-control px-2 py-0.5 text-[10px] font-black tabular-nums text-ink-muted">
                {myHand.length}장
              </span>
            </div>
            {selectedPreview && (
              <div className={`shrink-0 rounded-full border border-line bg-control px-2.5 py-0.5 text-[11px] font-black ${selectedPreview.tone}`}>
                {selectedPreview.label}{selectedPreview.penalty ? ` · +${selectedPreview.penalty}벌점` : ""}
              </div>
            )}
          </div>

          {mySelected && mySelectedCard && (
            <div className="mb-2 flex items-center justify-between gap-2 rounded-xl border border-emerald-400/60 bg-emerald-50/90 px-3 py-1.5 text-xs font-black text-emerald-900 dark:border-emerald-500/40 dark:bg-emerald-950/55 dark:text-emerald-200">
              <span className="inline-flex items-center gap-1.5">
                <CheckCircle2 className="h-3.5 w-3.5" />
                제출 잠금
              </span>
              <span className="tabular-nums">
                {sixNimmtCardValue(mySelectedCard)}번 ({sixNimmtCardBulls(mySelectedCard)}벌점)
              </span>
            </div>
          )}

          {/* Compact 5-col Desktop Hand Grid */}
          <div
            className="grid grid-cols-5 gap-1.5"
            data-smoke="six-nimmt-hand-grid"
          >
            {myHand.map((card) => {
              const preview = previewForCard(card);
              const cardId = sixNimmtCardId(card);
              return (
                <TactilePlayingCard
                  key={cardId}
                  selected={cardId === selectedCardId}
                  sheen={waitingSelection}
                  interactive={waitingSelection}
                  swipeToPlay={false}
                >
                  <SixNimmtCard
                    card={card}
                    selected={cardId === selectedCardId}
                    disabled={!waitingSelection}
                    onClick={() => {
                      playFoleySound("tap");
                      haptic("tap");
                      setSelectedCardId(cardId);
                    }}
                    onDoubleClick={() => {
                      if (!waitingSelection) return;
                      setSelectedCardId(cardId);
                      selectCard(cardId);
                    }}
                    note={preview.shortNote}
                  />
                </TactilePlayingCard>
              );
            })}
          </div>

          <div id="six-nimmt-action-strip" className="mt-2.5">
            {waitingSelection ? (
              <button
                type="button"
                disabled={!selectedCardId}
                onClick={() => selectCard()}
                className="min-h-11 w-full rounded-xl bg-gradient-to-b from-slate-900 to-slate-800 px-4 text-sm font-black text-white shadow-md transition hover:brightness-110 dark:from-amber-400 dark:to-amber-500 dark:text-slate-950 disabled:cursor-not-allowed disabled:opacity-40"
              >
                {selectedCard ? `${sixNimmtCardValue(selectedCard)}번 카드 제출 (${selectedPreview?.label || ""})` : "카드를 선택하세요"}
              </button>
            ) : needsRowChoice ? (
              <div className="rounded-xl border border-rose-300/70 bg-rose-50 px-3 py-2 text-center text-xs font-black text-rose-800 dark:border-rose-500/40 dark:bg-rose-950/60 dark:text-rose-200">
                보드에서 가져갈 행을 선택하세요.
              </div>
            ) : (
              <div className="rounded-xl border border-line bg-control px-3 py-2 text-center text-xs font-black text-ink-muted">
                다른 플레이어 선택 대기 중
              </div>
            )}
          </div>
        </section>
      </main>

      {/* 모바일/태블릿 전용 하단 고정 독: 내 손패 + 선택 상태 + 제출 버튼 일체형 상시 고정 */}
      <GameBottomActionDock
        id="six-nimmt-mobile-dock"
        visible={phase !== "FINISHED"}
        breakpoint="lg"
        tone={needsRowChoice ? "danger" : waitingSelection ? "turn" : "default"}
        dataSmoke="six-nimmt-mobile-action-dock"
        statusSlot={
          <div className="flex min-w-0 flex-1 items-center justify-between gap-1.5 overflow-hidden">
            <span className="truncate text-[11px] font-black text-ink">
              {needsRowChoice
                ? "회수할 행 선택 (최소 벌점 추천)"
                : waitingSelection
                  ? selectedCard
                    ? `${sixNimmtCardValue(selectedCard)}번 선택 · ${selectedPreview?.label || ""}`
                    : `내 손패 (${myHand.length}장) · 낼 카드 선택`
                  : mySelected && mySelectedCard
                    ? `${sixNimmtCardValue(mySelectedCard)}번 잠금 완료 · 대기 중`
                    : "다른 참가자 대기 중"}
            </span>
            {!needsRowChoice && myHand.length > 0 && (
              <button
                type="button"
                onClick={() => setMobileHandExpanded((v) => !v)}
                className="shrink-0 whitespace-nowrap rounded-full border border-line bg-control px-2 py-0.5 text-[10px] font-black text-ink-muted touch-manipulation"
              >
                {mobileHandExpanded ? "손패 접기" : "손패 펼치기"}
              </button>
            )}
          </div>
        }
      >
        {needsRowChoice ? (
          <div className="grid grid-cols-4 gap-1.5">
            {rows.map((row, idx) => {
              const rowBulls = sixNimmtRowPenalty(row);
              return (
                <button
                  key={`sn-dock-row-${idx}`}
                  type="button"
                  onClick={() => chooseRow(idx)}
                  className={`min-h-12 rounded-xl border px-1.5 text-xs font-black text-white shadow-sm active:scale-95 touch-manipulation ${
                    recommendedRowIndex === idx
                      ? "border-emerald-400 bg-emerald-600"
                      : "border-rose-400/60 bg-rose-600"
                  }`}
                >
                  {idx + 1}행 ({rowBulls}점)
                </button>
              );
            })}
          </div>
        ) : (
          <div className="space-y-1.5">
            {mobileHandExpanded && myHand.length > 0 && (
              <div
                className="grid grid-cols-5 gap-1"
                data-smoke="six-nimmt-mobile-pinned-hand"
              >
                {myHand.map((card) => {
                  const preview = previewForCard(card);
                  const cardId = sixNimmtCardId(card);
                  return (
                    <SixNimmtCard
                      key={`mob-hand-${cardId}`}
                      card={card}
                      selected={cardId === selectedCardId}
                      disabled={!waitingSelection}
                      onClick={() => {
                        playFoleySound("tap");
                        haptic("tap");
                        setSelectedCardId(cardId);
                      }}
                      note={preview.shortNote}
                    />
                  );
                })}
              </div>
            )}
            <button
              type="button"
              disabled={!waitingSelection || !selectedCardId}
              onClick={() => selectCard()}
              className="min-h-11 w-full rounded-xl bg-gradient-to-b from-slate-900 to-slate-800 px-4 text-sm font-black text-white shadow-md transition active:scale-[0.98] disabled:opacity-40 dark:from-amber-400 dark:to-amber-500 dark:text-slate-950 touch-manipulation"
            >
              {waitingSelection
                ? (selectedCard ? `${sixNimmtCardValue(selectedCard)}번 카드 제출` : "위 손패에서 카드를 선택하세요")
                : "다른 플레이어 대기 중"}
            </button>
          </div>
        )}
      </GameBottomActionDock>
      <GameBottomDockSpacer breakpoint="lg" className={mobileHandExpanded && !needsRowChoice ? "h-56" : "h-28"} />

      {/* Bottom 66-Point Survival Scoreboard + Recent Log */}
      <section className="grid gap-3 lg:grid-cols-2">
        <section className="rounded-[24px] border border-line bg-surface p-4 shadow-sm">
          <div className="mb-3 flex items-center justify-between gap-2">
            <div className="flex items-center gap-1.5 text-sm font-black text-ink">
              <Shield className="h-4 w-4 text-rose-600 dark:text-rose-400" />
              벌점 현황 (66점 도달 시 종료)
            </div>
            <span className="text-[11px] font-bold text-ink-muted">낮을수록 유리</span>
          </div>
          <div className="grid gap-2">
            {sortedScoreboard.map((player, rankIdx) => {
              const seatNo = Number(get(player, "seat_no", "seatNo", 0));
              const totalPenalty = Number(get(player, "total_penalty", "totalPenalty", 0));
              const roundPenalty = Number(get(player, "round_penalty", "roundPenalty", 0));
              const livePenalty = phase === "FINISHED" ? totalPenalty : totalPenalty + roundPenalty;
              const pct = Math.min(100, Math.round((livePenalty / 66) * 100));
              const winner = Boolean(get(player, "winner", "winner", false));
              const isSelected = Boolean(get(player, "selected", "selected", false)) || selectedSeatNos.has(seatNo);
              const meta = playerMetaBySeat.get(seatNo);
              const botArchetype = meta?.__botProfile?.archetype ? localizeBotArchetype(meta.__botProfile.archetype) : "";
              const isMe = seatNo === Number(mySeatNo);

              return (
                <div
                  key={seatNo}
                  className={`rounded-2xl border px-3 py-2.5 transition ${
                    winner
                      ? "border-emerald-400/80 bg-emerald-50/80 dark:border-emerald-500/50 dark:bg-emerald-950/40"
                      : isMe
                        ? "border-amber-300/90 bg-amber-50/70 dark:border-amber-400/50 dark:bg-amber-950/35"
                        : "border-line bg-control/65"
                  }`}
                >
                  <div className="flex flex-wrap items-center justify-between gap-2">
                    <div className="flex items-center gap-1.5">
                      <span className="text-xs font-black text-ink-muted">{rankIdx + 1}위</span>
                      <span className="text-sm font-black text-ink">{playerNameBySeat(seatNo)}</span>
                      {isMe && (
                        <span className="rounded-full bg-amber-500 px-1.5 py-0.5 text-[10px] font-black text-slate-950">나</span>
                      )}
                      {botArchetype && (
                        <span className="rounded-full border border-line bg-surface px-2 py-0.5 text-[10px] font-bold text-ink-muted">
                          {botArchetype}
                        </span>
                      )}
                      {phase === "SELECTING" && (
                        <span className={`rounded-full px-2 py-0.5 text-[10px] font-black ${
                          isSelected
                            ? "bg-emerald-500/20 text-emerald-700 dark:text-emerald-300"
                            : "bg-control text-ink-muted"
                        }`}>
                          {isSelected ? "선택 완료" : "고민 중"}
                        </span>
                      )}
                      {winner && (
                        <span className="inline-flex items-center gap-1 rounded-full bg-emerald-600 px-2 py-0.5 text-[10px] font-black text-white">
                          <Crown className="h-3 w-3" />
                          승리
                        </span>
                      )}
                    </div>
                    <div className="text-xs font-black tabular-nums text-ink">
                      실시간 {livePenalty}점
                      <span className="ml-1.5 font-bold text-ink-muted">
                        (누적 {totalPenalty} + 라운드 {roundPenalty})
                      </span>
                    </div>
                  </div>
                  {/* 66-point Danger Progress Bar */}
                  <div className="mt-2 h-2 w-full overflow-hidden rounded-full bg-surface dark:bg-slate-900">
                    <div
                      className={`h-full rounded-full transition-all duration-500 ${
                        livePenalty >= 52
                          ? "bg-rose-500"
                          : livePenalty >= 30
                            ? "bg-amber-500"
                            : "bg-emerald-500"
                      }`}
                      style={{ width: `${pct}%` }}
                    />
                  </div>
                </div>
              );
            })}
          </div>
        </section>

        <section className="rounded-[24px] border border-line bg-surface p-4 shadow-sm">
          <div className="mb-3 text-sm font-black text-ink">최근 기록</div>
          <div className="max-h-[340px] space-y-2 overflow-auto pr-1">
            {[...events].slice(-12).reverse().map((event) => {
              const eventType = get(event, "event_type", "eventType", "");
              const normalizedEventType = String(eventType || "").toUpperCase();
              const seatNo = Number(get(event, "seat_no", "seatNo", 0));
              const cardValue = get(event, "card_value", "cardValue", "");
              const displayCardValue = normalizedEventType === "SELECT_CARD" ? "" : cardValue;
              const value = get(event, "value", "value", "");
              const isBust = normalizedEventType === "TAKE_ROW" || normalizedEventType === "ROW_TAKEN";
              return (
                <div
                  key={get(event, "event_no", "eventNo", eventType)}
                  className={`rounded-xl border px-3 py-2 text-xs font-bold ${
                    isBust
                      ? "border-rose-300/70 bg-rose-50/80 text-rose-900 dark:border-rose-500/40 dark:bg-rose-950/50 dark:text-rose-200"
                      : "border-line bg-control/60 text-ink-muted"
                  }`}
                >
                  <div className="font-black text-ink">{sixNimmtEventLabels[normalizedEventType] || eventType}</div>
                  <div className="mt-0.5">
                    {seatNo ? playerNameBySeat(seatNo) : "시스템"}
                    {displayCardValue ? ` · 카드 ${displayCardValue}` : ""}
                    {value ? ` · ${isBust ? `+${value}벌점` : value}` : ""}
                  </div>
                </div>
              );
            })}
            {!events.length && (
              <TabletopHistoryEmptyState
                game="six-nimmt"
                title="아직 카드 기록이 없습니다"
                detail="카드 선택이나 행 회수가 처리되면 공개 순서와 벌점 근거가 이 기록 영역에 쌓입니다."
                nextAction="첫 공개"
              />
            )}
          </div>
        </section>
      </section>
    </div>
  );
};

export { SixNimmtBoard };
export default SixNimmtBoard;

import { lazy, Suspense } from "react";
import { FastForward, Flame, ShieldAlert, Sparkles, Trophy } from "lucide-react";
import { m } from "motion/react";
import { SPRING_CARD_DEAL } from "../../../game-motion/index.js";
import { Game3DModeTogglePill, useGame3DMode } from "../shared/three3d/Game3DStageFrame.jsx";
import { SixNimmtFxCanvas } from "./SixNimmtFxCanvas.jsx";

const SixNimmt3DStage = lazy(() => import("./SixNimmt3DStage.jsx"));

const getField = (obj, snake, camel, fallback) =>
  obj?.[camel] ?? obj?.[snake] ?? fallback;

const rowCardsOf = (row) => (Array.isArray(row?.cards) ? row.cards : []);
const cardValOf = (card) => Number(getField(card, "value", "value", 0)) || 0;
const cardIdOf = (card) => getField(card, "id", "id", "") || `C${cardValOf(card)}`;
const rowPenaltyOf = (row) =>
  rowCardsOf(row).reduce((sum, c) => sum + (Number(getField(c, "bulls", "bulls", 0)) || 0), 0);

export const SixNimmtLodgeStage = ({
  roundNo,
  turnNo,
  phaseLabel,
  selectedCount,
  totalPlayers,
  flowItems,
  boardRows,
  revealedCards,
  needsRowChoice,
  activeSeatNo,
  pendingCard,
  recommendedRowIndex,
  waitingSelection,
  selectedPreview,
  bustRowIndex,
  activePlacedCardValue,
  callout,
  roundRecap,
  speed,
  onToggleSpeed,
  onChooseRow,
  playerNameBySeat,
  fxRef,
  reducedMotion,
  renderCard,
}) => {
  const showRevealBay = Array.isArray(revealedCards) && revealedCards.length > 0;
  const sn3D = useGame3DMode("six-nimmt", { reducedMotion });

  return (
    <section
      id="six-nimmt-board-panel"
      className="relative scroll-mt-24 overflow-hidden rounded-[26px] border border-amber-300/60 shadow-lg dark:border-amber-500/25"
    >
      {/* Bespoke Alpen Lodge Tabletop Light/Dark Art */}
      <img
        src="/images/six-nimmt/lodge-light.jpg"
        alt=""
        aria-hidden="true"
        className="pointer-events-none absolute inset-0 h-full w-full object-cover opacity-95 dark:hidden"
      />
      <img
        src="/images/six-nimmt/lodge-dark.jpg"
        alt=""
        aria-hidden="true"
        className="pointer-events-none absolute inset-0 hidden h-full w-full object-cover opacity-95 dark:block"
      />
      <div
        aria-hidden="true"
        className="pointer-events-none absolute inset-0 bg-gradient-to-b from-white/55 via-transparent to-amber-50/45 dark:from-black/50 dark:via-transparent dark:to-black/55"
      />

      {/* 60fps Canvas FX Layer */}
      <SixNimmtFxCanvas ref={fxRef} reducedMotion={reducedMotion} />

      <div className="relative z-10 p-2.5 sm:p-4">
        {/* Stage Header */}
        <div className="flex flex-wrap items-center justify-between gap-2">
          <div className="min-w-0">
            <div className="flex flex-wrap items-center gap-1.5">
              <span className="inline-flex items-center gap-1 rounded-full border border-rose-300/80 bg-white/90 px-2.5 py-0.5 text-[10px] font-black tracking-wide text-rose-700 dark:border-rose-400/40 dark:bg-slate-900/90 dark:text-rose-300">
                ALPEN LODGE
              </span>
              <span className="text-xs font-black text-ink-muted">
                라운드 {roundNo || 1} · 턴 {turnNo || 1}
              </span>
            </div>
            <div className="mt-0.5 text-lg font-black text-ink sm:text-xl">{phaseLabel}</div>
          </div>
          <div className="flex items-center gap-1.5">
            <Game3DModeTogglePill is3D={sn3D.is3D} onToggle={sn3D.setMode} disabled={!sn3D.webglOk} />
            <button
              type="button"
              onClick={onToggleSpeed}
              className="inline-flex items-center gap-1 rounded-xl border border-line bg-white/90 px-2.5 py-1.5 text-xs font-black text-ink shadow-sm transition hover:border-amber-400 dark:bg-slate-900/90"
              title="배치 연출 속도 전환"
            >
              <FastForward className="h-3.5 w-3.5 text-amber-600 dark:text-amber-400" />
              {speed}x
            </button>
            <div className="rounded-xl border border-line bg-white/90 px-2.5 py-1 text-right shadow-sm dark:bg-slate-900/90">
              <div className="text-[9px] font-black text-ink-muted">선택 완료</div>
              <div className="text-sm font-black tabular-nums text-ink">
                {selectedCount}/{totalPlayers}
              </div>
            </div>
          </div>
        </div>

        {/* Compact 2x2 Mobile / 4-col Desktop Flow Strip */}
        <div className="mt-2.5 grid grid-cols-2 gap-1.5 text-xs font-black sm:grid-cols-4">
          {flowItems.map((item) => (
            <div
              key={item.label}
              className="rounded-xl border border-line/80 bg-white/85 px-2.5 py-1.5 shadow-sm backdrop-blur-sm dark:bg-slate-950/75"
            >
              <div className="text-[10px] font-bold text-ink-muted">{item.label}</div>
              <div className="mt-0.5 truncate text-xs font-black text-ink sm:text-sm">{item.value}</div>
            </div>
          ))}
        </div>

        {/* Round Recap Toast */}
        {roundRecap && (
          <div className="mt-2.5 flex items-center gap-2 rounded-2xl border border-amber-400/80 bg-amber-950/90 px-3 py-2 text-xs font-black text-amber-100 shadow-md">
            <Trophy className="h-4 w-4 shrink-0 text-amber-300" />
            <span>
              {getField(roundRecap, "round_no", "roundNo", roundNo)}라운드 정산 완료 · 다음 라운드 카드가 배분되었습니다!
            </span>
          </div>
        )}

        {/* Live Action Callout */}
        {callout && (
          <div className="pointer-events-none mt-2 flex justify-center">
            <div
              className={`inline-flex max-w-full flex-wrap items-center justify-center gap-1.5 rounded-full border px-3 py-1 text-xs font-black shadow-md ${
                callout.tone === "danger"
                  ? "border-rose-400 bg-rose-950/95 text-rose-100"
                  : "border-emerald-400/70 bg-slate-900/90 text-emerald-200"
              }`}
            >
              <Sparkles className="h-3.5 w-3.5 shrink-0" />
              <span>{callout.title}</span>
              <span className="font-bold opacity-85">{callout.detail}</span>
            </div>
          </div>
        )}

        {/* Simultaneous Reveal Bay (Public Ascending Order) */}
        {showRevealBay && (
          <div className="mt-2.5 rounded-2xl border border-amber-300/70 bg-white/88 p-2.5 shadow-sm dark:border-amber-500/30 dark:bg-slate-950/80">
            <div className="mb-1.5 flex items-center justify-between gap-2 text-[11px] font-black text-amber-800 dark:text-amber-300">
              <span>동시 공개 스테이지 (낮은 숫자순 처리)</span>
              <span className="text-[10px] font-bold text-ink-muted">공식 공개 정보</span>
            </div>
            <div className="flex flex-wrap gap-1.5">
              {revealedCards.map((rc, idx) => {
                const seatNo = Number(getField(rc, "seat_no", "seatNo", 0));
                const card = rc?.card;
                const val = cardValOf(card);
                const resolved = Boolean(rc?.resolved);
                const isPending = needsRowChoice && cardValOf(pendingCard) === val;
                return (
                  <div
                    key={`${seatNo}-${val}-${idx}`}
                    className={`sn-reveal-flip flex items-center gap-1.5 rounded-xl border px-2 py-1 text-xs font-black transition ${
                      isPending
                        ? "border-rose-400 bg-rose-50 text-rose-800 ring-2 ring-rose-400/40 dark:bg-rose-950/70 dark:text-rose-200"
                        : resolved
                          ? "border-line bg-control/70 text-ink-muted opacity-65"
                          : "border-amber-300/80 bg-amber-50/90 text-amber-950 dark:border-amber-400/40 dark:bg-amber-950/60 dark:text-amber-200"
                    }`}
                  >
                    <span className="tabular-nums">{val}</span>
                    <span className="max-w-[64px] truncate text-[10px] font-bold opacity-85">
                      {playerNameBySeat(seatNo)}
                    </span>
                    {resolved && <span className="text-[10px] text-emerald-600 dark:text-emerald-400">✓</span>}
                  </div>
                );
              })}
            </div>
          </div>
        )}

        {/* ROW_CHOICE Prompt Banner */}
        {needsRowChoice && (
          <div className="mt-2.5 flex items-start gap-2 rounded-2xl border border-rose-400/80 bg-rose-50/95 p-3 text-xs font-bold leading-relaxed text-rose-900 shadow-sm dark:border-rose-500/50 dark:bg-rose-950/80 dark:text-rose-100">
            <ShieldAlert className="mt-0.5 h-4 w-4 shrink-0 text-rose-600 dark:text-rose-300" />
            <div>
              <strong>{playerNameBySeat(activeSeatNo)}</strong>님의{" "}
              <strong className="tabular-nums">{cardValOf(pendingCard)}번</strong> 카드가 모든 행보다 작습니다. 회수할 행을 선택하세요 — 위 공개 카드도 함께 참고할 수 있습니다.
            </div>
          </div>
        )}

        {/* 4 Alpine Lanes (WebGL 3D 기본 + 2D 레일 폴백) */}
        {sn3D.is3D ? (
          <div className="mt-2.5">
            <Suspense fallback={<div className="h-[280px] w-full animate-pulse rounded-3xl bg-slate-900/80" />}>
              <SixNimmt3DStage
                boardRows={boardRows}
                needsRowChoice={needsRowChoice}
                recommendedRowIndex={recommendedRowIndex}
                selectedRowIndex={selectedPreview?.rowIndex ?? -1}
                bustRowIndex={bustRowIndex}
                onChooseRow={onChooseRow}
                onSwitchTo2D={sn3D.switchTo2D}
                onWebGLFallback={sn3D.handleWebGLFallback}
              />
            </Suspense>
          </div>
        ) : (
        <div className="mt-2.5 grid gap-2 sm:gap-2.5">
          {boardRows.map((row, index) => {
            const cards = rowCardsOf(row);
            const penalty = rowPenaltyOf(row);
            const isFull = cards.length >= 5;
            const isFourthDanger = cards.length === 4;
            const isSelectedTarget = selectedPreview?.rowIndex === index;
            const automaticRowCandidate = waitingSelection && isSelectedTarget;
            const recommended = needsRowChoice && recommendedRowIndex === index;
            const isBusting = bustRowIndex === index;

            return (
              <div
                key={index}
                className={`relative overflow-hidden rounded-2xl border p-2 transition sm:p-2.5 ${
                  isBusting
                    ? "game-row-bust-shake border-rose-500 bg-rose-100/95 dark:bg-rose-950/85"
                    : isFull
                      ? "sn-row-danger-pulse border-rose-400/90 bg-rose-50/90 dark:border-rose-500/70 dark:bg-rose-950/55"
                      : isSelectedTarget
                        ? "border-amber-400 bg-amber-50/90 ring-2 ring-amber-400/35 dark:border-amber-400/80 dark:bg-amber-950/45"
                        : "border-line/90 bg-white/85 dark:border-white/10 dark:bg-slate-950/75"
                }`}
              >
                {isFull && <span className="docky-aura-ring-rose" aria-hidden="true" />}
                <div className="mb-1.5 flex flex-wrap items-center justify-between gap-1">
                  <div className="flex items-center gap-1.5">
                    <span className="inline-flex h-5 w-5 items-center justify-center rounded-md bg-slate-900 text-[10px] font-black text-white dark:bg-amber-400 dark:text-slate-950">
                      {index + 1}
                    </span>
                    <span className="text-xs font-black text-ink sm:text-sm">{index + 1}행</span>
                    {isFull && (
                      <span className="inline-flex items-center gap-0.5 rounded-full bg-rose-600 px-2 py-0.5 text-[10px] font-black text-white">
                        <Flame className="h-3 w-3" />
                        6번째 = 즉시 회수!
                      </span>
                    )}
                    {!isFull && isFourthDanger && (
                      <span className="rounded-full bg-amber-500/20 px-2 py-0.5 text-[10px] font-black text-amber-800 dark:text-amber-200">
                        5번째 임박
                      </span>
                    )}
                  </div>
                  <div className="flex flex-wrap items-center gap-1 text-[10px] font-black sm:text-[11px]">
                    <span className="rounded-full border border-line bg-control px-2 py-0.5 text-ink-muted">
                      {cards.length}/5장
                    </span>
                    <span
                      className={`rounded-full px-2 py-0.5 ${
                        penalty >= 8
                          ? "bg-rose-600 text-white"
                          : penalty >= 4
                            ? "bg-rose-100 text-rose-700 dark:bg-rose-900/70 dark:text-rose-200"
                            : "bg-amber-100 text-amber-800 dark:bg-amber-900/60 dark:text-amber-200"
                      }`}
                    >
                      {penalty}벌점
                    </span>
                    {automaticRowCandidate && (
                      <span className="rounded-full bg-sky-600 px-2 py-0.5 text-white">자동 배치</span>
                    )}
                    {recommended && (
                      <span className="rounded-full bg-emerald-600 px-2 py-0.5 text-white">최소 벌점 추천</span>
                    )}
                  </div>
                </div>

                {/* Fluid 5-Column Card Lane (Zero Overflow on 360px Mobile!) */}
                <div className="grid grid-cols-5 gap-1 sm:gap-2">
                  {cards.map((card, cardIdx) => {
                    const isTail = cardIdx === cards.length - 1;
                    const justSlapped = activePlacedCardValue === cardValOf(card);
                    return (
                      <m.div
                        key={cardIdOf(card)}
                        layout
                        transition={SPRING_CARD_DEAL}
                        className={`relative rounded-xl ${
                          justSlapped ? "sn-card-slap" : ""
                        } ${
                          isTail
                            ? "ring-2 ring-amber-400/90 ring-offset-1 ring-offset-white dark:ring-offset-slate-950"
                            : ""
                        }`}
                      >
                        {renderCard(card, { compact: true, isTail })}
                      </m.div>
                    );
                  })}
                  {Array.from({ length: Math.max(0, 5 - cards.length) }).map((_, emptyOffset) => {
                    const slotNumber = cards.length + emptyOffset + 1;
                    const isFifthSlot = slotNumber === 5;
                    return (
                      <div
                        key={`empty-${slotNumber}`}
                        className={`flex aspect-[3/4] flex-col items-center justify-center rounded-xl border border-dashed text-[10px] font-black ${
                          isFifthSlot
                            ? "border-rose-300/80 bg-rose-50/45 text-rose-500 dark:border-rose-500/40 dark:bg-rose-950/25 dark:text-rose-300"
                            : "border-line/80 bg-control/45 text-ink-subtle dark:border-white/15 dark:bg-slate-900/40"
                        }`}
                      >
                        <span>{slotNumber}</span>
                        {isFifthSlot && <span className="hidden text-[9px] sm:inline">마지막</span>}
                      </div>
                    );
                  })}
                </div>

                {needsRowChoice && (
                  <button
                    type="button"
                    onClick={() => onChooseRow(index)}
                    className={`mt-2 min-h-10 w-full rounded-xl px-3 text-xs font-black transition active:scale-[0.98] ${
                      recommended
                        ? "bg-emerald-600 text-white shadow-md hover:bg-emerald-500"
                        : "bg-slate-900 text-white hover:bg-slate-800 dark:bg-slate-100 dark:text-slate-950"
                    }`}
                  >
                    {index + 1}행 가져가기 · +{penalty}벌점 {recommended ? "(추천)" : ""}
                  </button>
                )}
              </div>
            );
          })}
        </div>
        )}
      </div>
    </section>
  );
};

export default SixNimmtLodgeStage;

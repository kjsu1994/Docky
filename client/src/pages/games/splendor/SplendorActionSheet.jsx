import React, { useEffect, useState } from "react";
import { ALL_GEMS, GEM_META, GemCutIcon } from "./splendorPalette";
import { totalTokensOf } from "./splendorRulesPreview";
import SplendorNobleTile from "./SplendorNobleTile";

/**
 * 데스크톱 중앙 모달 + 모바일 하단 슬라이드업 바텀 시트 공용 프레임.
 * 카드 구매/예약 미리보기, 10개 초과 토큰 반납, 복수 귀족 선택, 상대 금고 검사를 처리한다.
 */
function SheetFrame({ open, onClose, title, subtitle, dark = true, dismissible = true, children }) {
  useEffect(() => {
    if (!open || !dismissible) return undefined;
    const onKey = (e) => {
      if (e.key === "Escape") onClose?.();
    };
    window.addEventListener("keydown", onKey);
    return () => window.removeEventListener("keydown", onKey);
  }, [open, dismissible, onClose]);

  if (!open) return null;

  return (
    <div
      className="fixed inset-0 z-50 flex items-end sm:items-center justify-center bg-slate-950/65 p-0 sm:p-4 backdrop-blur-sm animate-fade-in"
      role="dialog"
      aria-modal="true"
      aria-label={title}
      onClick={() => dismissible && onClose?.()}
    >
      <div
        onClick={(e) => e.stopPropagation()}
        className={`relative w-full sm:max-w-lg max-h-[88vh] overflow-y-auto rounded-t-3xl sm:rounded-3xl border p-5 sm:p-6 pb-safe shadow-2xl animate-slide-up ${
          dark
            ? "border-amber-200/25 bg-slate-900/95 text-slate-100"
            : "border-stone-300 bg-white text-slate-900"
        }`}
      >
        {/* 모바일 드래그 핸들 */}
        <div className="mx-auto mb-4 h-1.5 w-12 rounded-full bg-slate-400/40 sm:hidden" />

        <div className="flex items-start justify-between gap-3">
          <div>
            <h3 className="text-lg font-extrabold tracking-tight">{title}</h3>
            {subtitle && (
              <p className={`mt-0.5 text-xs ${dark ? "text-slate-300" : "text-slate-600"}`}>
                {subtitle}
              </p>
            )}
          </div>
          {dismissible && (
            <button
              type="button"
              onClick={onClose}
              aria-label="닫기"
              className={`rounded-xl px-2.5 py-1.5 text-xs font-bold transition ${
                dark
                  ? "bg-white/10 text-slate-200 hover:bg-white/20"
                  : "bg-slate-100 text-slate-700 hover:bg-slate-200"
              }`}
            >
              닫기
            </button>
          )}
        </div>

        <div className="mt-4">{children}</div>
      </div>
    </div>
  );
}

/**
 * 카드 구매·예약 상세 모달/바텀 시트 (할인·황금 지불·귀족 방문 예고 포함).
 */
export function CardInspectSheet({
  card,
  evalInfo,
  isReserved = false,
  canAct = false,
  canReserve = false,
  goldAvailable = 0,
  busy = false,
  dark = true,
  onBuy,
  onReserve,
  onClose,
}) {
  if (!card) return null;
  const meta = GEM_META[card.bonus] || GEM_META.DIAMOND;

  return (
    <SheetFrame
      open={Boolean(card)}
      onClose={onClose}
      title={`${card.tier}단계 ${meta.label} 개발 카드`}
      subtitle={card.points > 0 ? `승점 +${card.points}점 · ${meta.label} 영구 보너스 +1` : `${meta.label} 영구 보너스 +1 (엔진 카드)`}
      dark={dark}
    >
      {/* 카드 풀일러스트 히어로 배지 */}
      <div
        className="relative flex min-h-[124px] items-end justify-between overflow-hidden rounded-2xl border-2 border-amber-300/50 bg-slate-950 p-4 text-white shadow-xl"
      >
        <img
          src={`/images/splendor/art/t${Number(card.tier || 1)}-${String(card.bonus || "diamond").toLowerCase()}.jpg`}
          alt=""
          className="pointer-events-none absolute inset-0 h-full w-full object-cover object-center"
        />
        <span
          aria-hidden="true"
          className="pointer-events-none absolute inset-0 bg-gradient-to-t from-slate-950/90 via-slate-950/40 to-slate-950/20"
        />
        <div className="relative z-10 flex items-center gap-3">
          <div className="flex h-12 w-12 items-center justify-center rounded-full border-2 border-amber-200/80 bg-slate-950/75 shadow-lg backdrop-blur-sm">
            <GemCutIcon gem={card.bonus} size={28} />
          </div>
          <div>
            <div className="text-[11px] font-bold text-amber-200/90 drop-shadow">획득 영구 보너스</div>
            <div className="text-base font-black text-white drop-shadow">{meta.label} +1</div>
          </div>
        </div>
        <div className="relative z-10 text-right">
          <div className="text-[11px] font-bold text-amber-200/90 drop-shadow">승점</div>
          <div className="font-serif text-4xl font-black leading-none tabular-nums text-amber-100 drop-shadow-[0_2px_8px_rgba(0,0,0,0.95)]">
            {card.points}
          </div>
        </div>
      </div>

      {/* 지불 상세 내역 */}
      <div className="mt-4 space-y-2">
        <div className="text-xs font-bold uppercase tracking-wider opacity-70">
          예상 지불 내역 (영구 보너스 자동 할인)
        </div>
        <div
          className={`divide-y rounded-2xl border ${
            dark ? "divide-white/10 border-white/10 bg-slate-950/50" : "divide-stone-200 border-stone-200 bg-stone-50"
          }`}
        >
          {(evalInfo?.rows || []).map((row) => {
            const gm = GEM_META[row.gem];
            return (
              <div key={row.gem} className="flex items-center justify-between gap-2 px-3.5 py-2.5 text-xs">
                <div className="flex items-center gap-2">
                  <GemCutIcon gem={row.gem} size={16} />
                  <span className="font-bold">{gm.label}</span>
                  <span className="opacity-70">원가 {row.rawCost}</span>
                </div>
                <div className="flex items-center gap-2 font-semibold tabular-nums">
                  {row.discount > 0 && (
                    <span className="rounded bg-emerald-500/20 px-1.5 py-0.5 text-[11px] text-emerald-400">
                      할인 -{row.discount}
                    </span>
                  )}
                  <span>토큰 {row.gemPay}</span>
                  {row.shortfall > 0 && (
                    <span className="rounded bg-amber-500/20 px-1.5 py-0.5 text-[11px] text-amber-400">
                      황금 {row.shortfall}
                    </span>
                  )}
                </div>
              </div>
            );
          })}
        </div>
      </div>

      {/* 귀족 방문 예고 */}
      {evalInfo?.triggersNobles?.length > 0 && (
        <div className="mt-3 rounded-2xl border border-amber-400/60 bg-amber-500/15 px-3.5 py-2.5 text-xs font-bold text-amber-300">
          이 카드를 구매하면 귀족 {evalInfo.triggersNobles.map((n) => n.name).join(", ")} 방문 조건을 즉시 달성합니다! (+3점)
        </div>
      )}

      {/* 액션 버튼 */}
      <div className="mt-5 grid grid-cols-1 sm:grid-cols-2 gap-2.5">
        <button
          type="button"
          disabled={!canAct || !evalInfo?.canBuy || busy}
          onClick={() => onBuy?.(card)}
          className={`flex min-h-[46px] items-center justify-center gap-2 rounded-2xl px-4 py-2.5 text-sm font-extrabold transition ${
            canAct && evalInfo?.canBuy && !busy
              ? "bg-emerald-500 text-slate-950 hover:bg-emerald-400 shadow-lg shadow-emerald-500/25"
              : dark
                ? "cursor-not-allowed bg-slate-800 text-slate-500"
                : "cursor-not-allowed bg-slate-200 text-slate-400"
          }`}
        >
          {evalInfo?.canBuy
            ? evalInfo.tier === "free"
              ? "무료로 즉시 구매"
              : evalInfo.goldNeeded > 0
                ? `구매하기 (황금 ${evalInfo.goldNeeded} 사용)`
                : "카드 구매하기"
            : `보석 ${evalInfo?.missingTotal || 0}개 부족`}
        </button>

        {!isReserved && (
          <button
            type="button"
            disabled={!canAct || !canReserve || busy}
            onClick={() => onReserve?.(card)}
            className={`flex min-h-[46px] items-center justify-center gap-2 rounded-2xl border px-4 py-2.5 text-sm font-extrabold transition ${
              canAct && canReserve && !busy
                ? dark
                  ? "border-amber-400/70 bg-amber-500/20 text-amber-200 hover:bg-amber-500/30"
                  : "border-amber-500 bg-amber-50 text-amber-900 hover:bg-amber-100"
                : dark
                  ? "cursor-not-allowed border-white/10 bg-slate-800/70 text-slate-500"
                  : "cursor-not-allowed border-stone-200 bg-stone-100 text-slate-400"
            }`}
          >
            {canReserve
              ? goldAvailable > 0
                ? "예약하기 (황금 +1)"
                : "예약하기 (황금 소진)"
              : "예약 3장 가득 참"}
          </button>
        )}
      </div>
    </SheetFrame>
  );
}

/**
 * 10개 초과 토큰 반납 모달/바텀 시트.
 */
export function ReturnTokensSheet({
  open,
  pendingCount = 0,
  playerTokens = {},
  busy = false,
  dark = true,
  onConfirm,
}) {
  const [selected, setSelected] = useState({});

  useEffect(() => {
    if (open) setSelected({});
  }, [open, pendingCount]);

  const pickedTotal = Object.values(selected).reduce((a, b) => a + Number(b || 0), 0);
  const remain = Math.max(0, pendingCount - pickedTotal);

  const adjust = (gem, delta) => {
    const have = Number(playerTokens?.[gem] || 0);
    setSelected((prev) => {
      const cur = Number(prev[gem] || 0);
      const next = cur + delta;
      if (next < 0 || next > have) return prev;
      if (delta > 0 && pickedTotal >= pendingCount) return prev;
      const copy = { ...prev };
      if (next === 0) delete copy[gem];
      else copy[gem] = next;
      return copy;
    });
  };

  return (
    <SheetFrame
      open={open}
      dismissible={false}
      title={`초과 보석 ${pendingCount}개 반납`}
      subtitle={`보석 토큰은 최대 10개까지 보유할 수 있습니다. (남은 선택: ${remain}개)`}
      dark={dark}
    >
      <div className="grid grid-cols-2 sm:grid-cols-3 gap-2.5">
        {ALL_GEMS.map((gem) => {
          const have = Number(playerTokens?.[gem] || 0);
          if (have <= 0) return null;
          const gm = GEM_META[gem];
          const chosen = Number(selected[gem] || 0);
          return (
            <div
              key={gem}
              className={`flex flex-col items-center rounded-2xl border p-3 ${
                chosen > 0
                  ? "border-amber-400 bg-amber-500/15"
                  : dark
                    ? "border-white/15 bg-slate-800/70"
                    : "border-stone-200 bg-stone-50"
              }`}
            >
              <div className="flex items-center gap-1.5">
                <GemCutIcon gem={gem} size={18} />
                <span className="text-xs font-bold">{gm.short}</span>
              </div>
              <div className="mt-1 text-[11px] opacity-70">보유 {have}개</div>
              <div className="mt-2.5 flex items-center gap-2">
                <button
                  type="button"
                  disabled={chosen <= 0}
                  onClick={() => adjust(gem, -1)}
                  className="h-8 w-8 rounded-full border border-white/20 bg-black/25 font-black disabled:opacity-35"
                >
                  -
                </button>
                <span className="min-w-[20px] text-center text-sm font-black tabular-nums">{chosen}</span>
                <button
                  type="button"
                  disabled={chosen >= have || remain <= 0}
                  onClick={() => adjust(gem, 1)}
                  className="h-8 w-8 rounded-full bg-amber-400 font-black text-slate-950 disabled:opacity-35"
                >
                  +
                </button>
              </div>
            </div>
          );
        })}
      </div>

      <button
        type="button"
        disabled={remain !== 0 || busy}
        onClick={() => onConfirm?.(selected)}
        className="mt-5 flex min-h-[46px] w-full items-center justify-center rounded-2xl bg-amber-400 px-4 py-2.5 text-sm font-black text-slate-950 shadow-lg transition hover:bg-amber-300 disabled:cursor-not-allowed disabled:opacity-45"
      >
        {remain === 0 ? `${pendingCount}개 반납 확정` : `${remain}개 더 선택해 주세요`}
      </button>
    </SheetFrame>
  );
}

/**
 * 복수 귀족 동시 달성 시 귀족 선택 모달/바텀 시트.
 */
export function ChooseNobleSheet({
  open,
  nobles = [],
  playerBonuses = {},
  busy = false,
  dark = true,
  onChoose,
}) {
  return (
    <SheetFrame
      open={open}
      dismissible={false}
      title="방문할 귀족을 선택하세요"
      subtitle="한 턴에는 최대 1명의 귀족만 맞이할 수 있습니다 (+3점)."
      dark={dark}
    >
      <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
        {nobles.map((noble) => (
          <SplendorNobleTile
            key={noble.id}
            noble={noble}
            playerBonuses={playerBonuses}
            selectable={!busy}
            onSelect={() => onChoose?.(noble.id)}
            dark={dark}
          />
        ))}
      </div>
    </SheetFrame>
  );
}

/**
 * 상대 플레이어 금고(보유 토큰·보너스·예약 카드·귀족) 상세 보기 모달/바텀 시트.
 */
export function OpponentVaultSheet({ player, label, dark = true, onClose }) {
  if (!player) return null;
  const tokenTotal = totalTokensOf(player.tokens);

  return (
    <SheetFrame
      open={Boolean(player)}
      onClose={onClose}
      title={`${label}의 아틀리에 금고`}
      subtitle={`승점 ${player.prestige}점 · 구매 카드 ${player.purchased_count ?? player.purchasedCount ?? 0}장 · 토큰 ${tokenTotal}/10개`}
      dark={dark}
    >
      <div className="space-y-4">
        <div>
          <div className="mb-2 text-xs font-bold opacity-70">보유 토큰 & 영구 보너스</div>
          <div className="grid grid-cols-3 sm:grid-cols-6 gap-2">
            {ALL_GEMS.map((gem) => {
              const gm = GEM_META[gem];
              const tok = Number(player.tokens?.[gem] || 0);
              const bon = gem === "GOLD" ? null : Number(player.bonuses?.[gem] || 0);
              return (
                <div
                  key={gem}
                  className={`flex flex-col items-center rounded-xl border p-2 ${
                    dark ? "border-white/10 bg-slate-800/70" : "border-stone-200 bg-stone-50"
                  }`}
                >
                  <GemCutIcon gem={gem} size={18} />
                  <span className="mt-1 text-[10px] font-semibold opacity-75">{gm.short}</span>
                  <div className="mt-1 text-xs font-black tabular-nums">칩 {tok}</div>
                  {bon !== null && (
                    <div className="text-[10px] font-bold text-emerald-400">할인 +{bon}</div>
                  )}
                </div>
              );
            })}
          </div>
        </div>

        <div>
          <div className="mb-2 text-xs font-bold opacity-70">
            예약 카드 ({(player.reserved_cards || player.reservedCards || []).length}/3)
          </div>
          {(player.reserved_cards || player.reservedCards || []).length === 0 ? (
            <div
              className={`rounded-2xl border border-dashed p-4 text-center text-xs ${
                dark ? "border-white/15 text-slate-400" : "border-stone-300 text-slate-500"
              }`}
            >
              예약해둔 카드가 없습니다.
            </div>
          ) : (
            <div className="grid grid-cols-1 sm:grid-cols-3 gap-2">
              {(player.reserved_cards || player.reservedCards || []).map((rc, idx) => (
                <div
                  key={idx}
                  className={`rounded-xl border p-3 text-xs ${
                    dark ? "border-white/15 bg-slate-800/80" : "border-stone-200 bg-stone-50"
                  }`}
                >
                  {rc.hidden || !rc.card ? (
                    <div className="flex flex-col items-center py-2 text-center">
                      <span className="font-bold text-amber-400">{rc.tier}단계 비공개 카드</span>
                      <span className="mt-0.5 text-[10px] opacity-70">덱 상단에서 비공개 예약</span>
                    </div>
                  ) : (
                    <div>
                      <div className="flex items-center justify-between">
                        <span className="font-serif text-lg font-black">{rc.card.points}점</span>
                        <GemCutIcon gem={rc.card.bonus} size={16} />
                      </div>
                      <div className="mt-1.5 flex flex-wrap gap-1">
                        {Object.entries(rc.card.cost || {}).map(([g, q]) => (
                          <span key={g} className="rounded bg-black/25 px-1.5 py-0.5 text-[10px] font-bold">
                            {GEM_META[g]?.short} {q}
                          </span>
                        ))}
                      </div>
                    </div>
                  )}
                </div>
              ))}
            </div>
          )}
        </div>
      </div>
    </SheetFrame>
  );
}

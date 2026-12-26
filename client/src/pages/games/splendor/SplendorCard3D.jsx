import React, { useCallback, useRef } from "react";
import { GEM_META, GemCutIcon, STANDARD_GEMS, TIER_META } from "./splendorPalette";

/**
 * 실제 스플렌더 실물 보드게임 레이아웃 + 온라인 카드게임(하스스톤/마블스냅급)
 * 풀블리드 르네상스 유화 일러스트 · 3D 패럴랙스 틸트 · 회전 에너지 오라 · 홀로그램 포일 카드.
 */
export default function SplendorCard3D({
  card,
  evalInfo,
  isNew = false,
  isReserved = false,
  isInteractive = true,
  onSelect,
}) {
  const ref = useRef(null);
  const meta = GEM_META[card?.bonus] || GEM_META.DIAMOND;
  const canBuy = Boolean(evalInfo?.canBuy);
  const tierStatus = evalInfo?.tier || "locked";
  const hasNobleTrigger = Boolean(evalInfo?.triggersNobles?.length);
  const tierNum = Number(card?.tier || 1);
  const artSrc = `/images/splendor/art/t${tierNum}-${String(card?.bonus || "diamond").toLowerCase()}.jpg`;

  const handlePointerMove = useCallback((e) => {
    if (!ref.current || e.pointerType === "touch") return;
    const rect = ref.current.getBoundingClientRect();
    const px = (e.clientX - rect.left) / rect.width;
    const py = (e.clientY - rect.top) / rect.height;
    const ry = ((px - 0.5) * 16).toFixed(2);
    const rx = ((0.5 - py) * 16).toFixed(2);
    ref.current.style.setProperty("--rx", `${rx}deg`);
    ref.current.style.setProperty("--ry", `${ry}deg`);
    ref.current.style.setProperty("--mx", `${(px * 100).toFixed(1)}%`);
    ref.current.style.setProperty("--my", `${(py * 100).toFixed(1)}%`);
    ref.current.style.setProperty("--px", (px - 0.5).toFixed(3));
    ref.current.style.setProperty("--py", (py - 0.5).toFixed(3));
  }, []);

  const handlePointerLeave = useCallback(() => {
    if (!ref.current) return;
    ref.current.style.setProperty("--rx", "0deg");
    ref.current.style.setProperty("--ry", "0deg");
    ref.current.style.setProperty("--px", "0");
    ref.current.style.setProperty("--py", "0");
  }, []);

  const costEntries = STANDARD_GEMS
    .map((g) => [g, Number(card?.cost?.[g] || 0)])
    .filter(([, qty]) => qty > 0);

  const auraClass = canBuy
    ? tierStatus === "gold"
      ? "splendor-playable-gold"
      : "splendor-playable-emerald"
    : "shadow-[0_12px_26px_-8px_rgba(0,0,0,0.68)] hover:shadow-[0_18px_36px_-6px_rgba(0,0,0,0.78)]";

  return (
    <div className="relative rounded-2xl p-[2px]">
      {/* 구매 가능 시 회전하는 온라인 게임급 에너지 오라 보더 */}
      {canBuy && (
        <span
          aria-hidden="true"
          className={`pointer-events-none absolute inset-0 rounded-2xl ${
            tierStatus === "gold" ? "splendor-playable-gold-ring" : "splendor-playable-emerald-ring"
          }`}
        />
      )}

      <button
        ref={ref}
        type="button"
        data-fx-anchor={`card-${card.id}`}
        onPointerMove={handlePointerMove}
        onPointerLeave={handlePointerLeave}
        onClick={() => onSelect?.(card)}
        aria-label={`${tierNum}단계 ${meta.label} 보너스 카드, ${card.points}점${canBuy ? ", 구매 가능" : ""}`}
        className={`splendor-card-3d group relative flex min-h-[96px] sm:min-h-[172px] lg:min-h-[188px] w-full flex-col justify-between overflow-hidden rounded-[11px] sm:rounded-[14px] border border-amber-200/45 bg-slate-950 text-left focus:outline-none focus-visible:ring-2 focus-visible:ring-amber-400 ${auraClass} ${
          isNew ? "splendor-card-flip-in" : ""
        } ${isInteractive ? "cursor-pointer" : "cursor-default"}`}
      >
        {/* 풀블리드 르네상스 유화 일러스트 (3D 패럴랙스 깊이 레이어) */}
        <img
          src={artSrc}
          alt=""
          loading="lazy"
          draggable="false"
          className="splendor-card-art pointer-events-none absolute inset-0 h-full w-full object-cover object-center select-none"
        />

        {/* 하단 및 상단 명암 가독성 비네트 */}
        <span
          aria-hidden="true"
          className="pointer-events-none absolute inset-0 bg-gradient-to-b from-slate-950/65 via-transparent to-slate-950/82"
        />

        {/* 내측 메탈릭 금박 프레임 + 코너 리벳 장식 */}
        <span
          aria-hidden="true"
          className="pointer-events-none absolute inset-1 sm:inset-1.5 z-10 rounded-[8px] sm:rounded-[10px] border border-amber-200/35 shadow-[inset_0_0_12px_rgba(0,0,0,0.45)]"
        />

        {/* 상단 스모크 글래스 배너 (실물 스플렌더 카드 레이아웃: 좌측 대형 승점 / 우측 3D 보석 보너스) */}
        <div className="relative z-20 flex items-center justify-between border-b border-amber-200/30 bg-slate-950/55 px-1.5 py-1 sm:px-3 sm:py-2 backdrop-blur-[5px]">
          <div className="flex items-center gap-1">
            {card.points > 0 ? (
              <span
                className="font-serif text-[17px] sm:text-[28px] lg:text-[30px] font-black leading-none tracking-tight tabular-nums text-amber-50"
                style={{ textShadow: "0 2px 8px rgba(0,0,0,0.95), 0 0 14px rgba(251,191,36,0.45)" }}
              >
                {card.points}
              </span>
            ) : (
              <span className="flex items-center rounded-full border border-amber-200/30 bg-black/45 px-1.5 py-0.5 text-[8.5px] sm:text-[10px] font-extrabold tracking-wider text-amber-200/90">
                {TIER_META[tierNum]?.roman || "I"}
              </span>
            )}
            {isReserved && (
              <span className="rounded border border-amber-300/60 bg-amber-400/90 px-1 py-0.5 text-[8.5px] sm:text-[10px] font-black text-slate-950 shadow">
                예약
              </span>
            )}
          </div>

          {/* 3D 보석 소켓 메달리온 */}
          <div
            className="splendor-gem-sheen relative flex h-6 w-6 sm:h-9 sm:w-9 items-center justify-center overflow-hidden rounded-full border sm:border-2 border-amber-200/80 bg-gradient-to-br from-slate-900 via-slate-950 to-black shadow-[0_4px_12px_rgba(0,0,0,0.75),inset_0_1px_4px_rgba(255,255,255,0.3)]"
            style={{ boxShadow: `0 0 12px ${meta.glow}, 0 3px 8px rgba(0,0,0,0.75)` }}
            title={`${meta.label} 영구 할인 보너스 +1`}
          >
            <GemCutIcon gem={card.bonus} size={14} className="relative z-10 sm:hidden drop-shadow-[0_2px_4px_rgba(0,0,0,0.85)]" />
            <GemCutIcon gem={card.bonus} size={21} className="relative z-10 hidden sm:block drop-shadow-[0_2px_4px_rgba(0,0,0,0.85)]" />
          </div>
        </div>

        {/* 하단 영역: 좌측 실물형 3D 보석 비용 칩 + 우측 구매/귀족 배지 */}
        <div className="relative z-20 flex items-end justify-between gap-1 p-1.5 sm:p-2.5">
          {/* 좌측 3D 보석 비용 원형 토큰 컬럼/클러스터 */}
          <div className="flex flex-wrap items-center gap-0.5 sm:gap-1.5 max-w-[78%] sm:max-w-[72%]">
            {costEntries.map(([gem, qty]) => {
              const gm = GEM_META[gem];
              const rowInfo = evalInfo?.rows?.find((r) => r.gem === gem);
              const fullyDiscounted = rowInfo && rowInfo.effective === 0;
              return (
                <span
                  key={gem}
                  title={`${gm.label} ${qty}개${rowInfo?.discount ? ` (영구 보너스 -${rowInfo.discount})` : ""}`}
                  className={`relative inline-flex h-[18px] w-[18px] sm:h-7 sm:w-7 items-center justify-center rounded-full border sm:border-2 bg-gradient-to-br ${gm.face} text-[9.5px] sm:text-[13px] font-black tabular-nums shadow-[0_3px_8px_rgba(0,0,0,0.8),inset_0_1px_2px_rgba(255,255,255,0.65)] ${
                    fullyDiscounted
                      ? "border-emerald-300 opacity-65 ring-1 ring-emerald-400"
                      : "border-amber-100/90"
                  }`}
                  style={{
                    color: gm.chipText,
                    textShadow: gm.chipText === "#ffffff" ? "0 1px 4px rgba(0,0,0,0.95)" : "0 1px 0 rgba(255,255,255,0.85)",
                  }}
                >
                  <span className={fullyDiscounted ? "line-through" : ""}>{qty}</span>
                </span>
              );
            })}
          </div>

          {/* 우측 하단 상태 배지 (일러스트를 가리지 않음) */}
          <div className="flex flex-col items-end gap-0.5 sm:gap-1 shrink-0">
            {hasNobleTrigger && (
              <span className="rounded-full border border-amber-100 bg-gradient-to-r from-amber-300 to-yellow-400 px-1 py-0.5 sm:px-2 text-[8px] sm:text-[10px] font-black text-amber-950 shadow-lg">
                귀족
              </span>
            )}
            {canBuy && (
              <span
                className={`rounded-full border px-1 sm:px-2 py-0.5 text-[8px] sm:text-[10px] font-black shadow-lg ${
                  tierStatus === "free"
                    ? "border-emerald-100 bg-emerald-400 text-slate-950"
                    : tierStatus === "gold"
                      ? "border-amber-100 bg-amber-400 text-slate-950"
                      : "border-emerald-200 bg-emerald-500 text-white"
                }`}
              >
                {tierStatus === "free"
                  ? "무료"
                  : tierStatus === "gold"
                    ? `금${evalInfo.goldNeeded}`
                    : "구매"}
              </span>
            )}
          </div>
        </div>
      </button>
    </div>
  );
}

/**
 * 실제 카드 뭉치 두께(3단 엣지 스택) + 르네상스 타로 문양 카드 뒷면 덱 컴포넌트.
 */
export function SplendorDeckCard({ tier, count = 0, canReserve = false, onBlindReserve }) {
  const tm = TIER_META[tier] || TIER_META[1];
  const disabled = !canReserve || count <= 0;
  const edgeDepth = count > 20 ? 3 : count > 8 ? 2 : count > 0 ? 1 : 0;

  return (
    <div className="relative h-full w-full pb-1 sm:pb-2">
      {/* 실제 카드 덱 두께 레이어 (데스크톱에서 물리 카드 뭉치 입체감) */}
      {edgeDepth >= 2 && (
        <span
          aria-hidden="true"
          className="pointer-events-none hidden sm:block absolute inset-x-2 bottom-0 top-3 rounded-2xl border border-amber-200/35 bg-stone-900 shadow-lg"
        />
      )}
      {edgeDepth >= 1 && (
        <span
          aria-hidden="true"
          className="pointer-events-none hidden sm:block absolute inset-x-1 bottom-1 top-1.5 rounded-2xl border border-amber-200/45 bg-stone-800 shadow-md"
        />
      )}

      <button
        type="button"
        disabled={disabled}
        onClick={() => onBlindReserve?.(tier)}
        data-fx-anchor={`deck-${tier}`}
        aria-label={`${tm.label} 덱 남은 ${count}장${canReserve ? ", 클릭하여 비공개 예약" : ""}`}
        className={`group relative flex min-h-[62px] sm:min-h-[196px] w-full flex-row sm:flex-col items-center justify-between gap-2 overflow-hidden rounded-2xl border-2 bg-gradient-to-br px-4 py-2.5 sm:p-3.5 text-left sm:text-center shadow-[0_14px_28px_-8px_rgba(0,0,0,0.72)] transition-all ${
          tm.deckGrad
        } ${tm.deckBorder} ${
          disabled
            ? "cursor-default opacity-65"
            : "cursor-pointer hover:-translate-y-1 hover:border-amber-300 hover:shadow-[0_18px_36px_-6px_rgba(245,158,11,0.35)] focus:outline-none focus-visible:ring-2 focus-visible:ring-amber-400"
        }`}
      >
        {/* 르네상스 카드 뒷면 다마스크 패턴 + 금박 이중 테두리 */}
        <span
          aria-hidden="true"
          className="pointer-events-none absolute inset-1.5 sm:inset-2 rounded-xl border border-amber-200/40"
        />
        <span
          aria-hidden="true"
          className="pointer-events-none hidden sm:block absolute left-1/2 top-1/2 h-28 w-28 -translate-x-1/2 -translate-y-1/2 rotate-45 rounded-2xl border border-amber-300/20 bg-amber-300/[0.04]"
        />

        <div className="relative z-10 flex sm:flex-col items-center gap-2.5 sm:gap-2">
          <span className="rounded-full border border-amber-200/40 bg-black/45 px-2.5 py-0.5 text-[10px] font-black tracking-wide text-amber-100 whitespace-nowrap shadow">
            {tm.label}
          </span>
          <div className="flex sm:flex-col items-center gap-1.5">
            <span
              className="whitespace-nowrap shrink-0 font-serif text-xl sm:text-4xl font-black tracking-wider sm:tracking-widest text-amber-200"
              style={{ textShadow: "0 2px 10px rgba(0,0,0,0.9), 0 0 18px rgba(251,191,36,0.45)" }}
            >
              {tm.roman}
            </span>
            <div className="flex items-center gap-1.5">
              {Array.from({ length: tm.dots }).map((_, idx) => (
                <span
                  key={idx}
                  className="h-2 w-2 rounded-full border border-amber-100 bg-amber-300 shadow-[0_0_8px_rgba(251,191,36,0.9)]"
                />
              ))}
            </div>
          </div>
        </div>

        <div className="relative z-10 flex sm:flex-col items-center gap-2 sm:gap-1">
          <span className="rounded-full bg-black/40 px-2.5 py-0.5 text-xs font-black tabular-nums text-white whitespace-nowrap">
            {count}장 남음
          </span>
          {!disabled && (
            <span className="rounded-lg border border-amber-300/60 bg-amber-400/20 px-2 py-0.5 text-[10px] font-black text-amber-100 group-hover:bg-amber-400 group-hover:text-slate-950 transition whitespace-nowrap">
              비공개 예약
            </span>
          )}
        </div>
      </button>
    </div>
  );
}

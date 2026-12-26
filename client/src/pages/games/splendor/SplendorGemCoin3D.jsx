import React from "react";
import { GEM_META, GemCutIcon } from "./splendorPalette";

/**
 * 실제 14g 스플렌더 세라믹 포커칩 스택을 재현한 3D 다층 보석 토큰 컴포넌트.
 * 남은 수량(1~7개)에 따라 실제 칩 측면(아이보리/골드 노치 엣지)이 물리적으로 쌓이고,
 * 선택 시 최상단 칩이 빛나는 오라와 함께 스택 위로 떠오른다.
 */
export default function SplendorGemCoin3D({
  gem,
  count = 0,
  selectedCount = 0,
  disabled = false,
  canDouble = false,
  compact = false,
  onClick,
  onDecrement,
  anchorId,
  dark = true,
}) {
  const meta = GEM_META[gem] || GEM_META.DIAMOND;
  const visibleChips = Math.min(5, Math.max(0, Number(count || 0)));
  const isGold = gem === "GOLD";
  const isSelected = selectedCount > 0;
  const chipSpacing = compact ? 2.5 : 3.2;
  const stackHeight = visibleChips > 1 ? (visibleChips - 1) * chipSpacing : 0;

  return (
    <div
      data-fx-anchor={anchorId || `bank-${gem}`}
      className="relative flex flex-col items-center select-none pt-2"
    >
      <button
        type="button"
        disabled={disabled}
        onClick={onClick}
        aria-label={`${meta.label} 보석 토큰 (남은 수량 ${count}개${isSelected ? `, ${selectedCount}개 선택됨` : ""})`}
        className={`splendor-coin-3d relative flex flex-col items-center justify-center rounded-full focus:outline-none focus-visible:ring-2 focus-visible:ring-amber-400 ${
          compact ? "h-10 w-10 sm:h-12 sm:w-12" : "h-[58px] w-[58px] sm:h-[66px] sm:w-[66px]"
        } ${disabled ? "cursor-not-allowed opacity-40" : "cursor-pointer"}`}
        style={{
          marginBottom: `${Math.max(4, stackHeight)}px`,
          transform: isSelected ? "translateY(-9px) scale(1.08)" : undefined,
        }}
      >
        {/* 테이블 바닥 앰비언트 오클루전 그림자 */}
        <span
          aria-hidden="true"
          className="pointer-events-none absolute -inset-x-1 rounded-full blur-md"
          style={{
            bottom: `${-stackHeight - 6}px`,
            height: "18px",
            background: isSelected ? meta.glow : "rgba(0,0,0,0.62)",
          }}
        />

        {/* 물리적으로 쌓인 하부 세라믹 포커칩 레이어들 (아이보리/골드 측면 스트라이프 포함) */}
        {visibleChips > 1 &&
          Array.from({ length: visibleChips - 1 }).map((_, idx) => {
            const depth = (visibleChips - 1 - idx) * chipSpacing;
            return (
              <span
                key={idx}
                aria-hidden="true"
                className="pointer-events-none absolute inset-0 rounded-full border"
                style={{
                  transform: `translateY(${depth}px)`,
                  borderColor: "rgba(255,244,214,0.42)",
                  background: `repeating-linear-gradient(90deg, ${meta.rimDark} 0px, ${meta.rimDark} 8px, rgba(254,243,199,0.75) 8px, rgba(254,243,199,0.75) 12px, ${meta.rim} 12px, ${meta.rim} 20px)`,
                  boxShadow: "0 2px 4px rgba(0,0,0,0.45)",
                }}
              />
            );
          })}

        {/* 최상단 3D 세라믹 포커칩 페이스 */}
        <span
          className={`splendor-gem-sheen relative flex h-full w-full items-center justify-center overflow-hidden rounded-full border-[3px] bg-gradient-to-br ${meta.face} transition-shadow`}
          style={{
            borderColor: isSelected
              ? "#fef08a"
              : isGold
                ? "#fde68a"
                : "rgba(255, 248, 226, 0.85)",
            boxShadow: isSelected
              ? `0 0 0 3px rgba(253, 224, 71, 0.88), 0 0 24px ${meta.glow}, inset 0 3px 6px rgba(255,255,255,0.75), inset 0 -4px 8px rgba(0,0,0,0.45)`
              : `0 6px 14px rgba(0,0,0,0.52), inset 0 3px 5px rgba(255,255,255,0.65), inset 0 -4px 7px rgba(0,0,0,0.42)`,
          }}
        >
          {/* 포커칩 외곽 방사형 엣지 인레이 링 */}
          <span
            aria-hidden="true"
            className="pointer-events-none absolute inset-1 rounded-full border-2 border-dashed border-amber-100/65"
          />

          {/* 중앙 오목한 다크 벨벳 보석 소켓 */}
          <span
            aria-hidden="true"
            className={`relative z-10 flex items-center justify-center rounded-full border border-white/45 bg-slate-950/60 shadow-[inset_0_3px_8px_rgba(0,0,0,0.85),0_1px_2px_rgba(255,255,255,0.45)] ${
              compact ? "h-7 w-7 sm:h-8 sm:w-8" : "h-9 w-9 sm:h-10 sm:w-10"
            }`}
          >
            <GemCutIcon
              gem={gem}
              size={compact ? 16 : 24}
              className="drop-shadow-[0_2px_6px_rgba(0,0,0,0.9)]"
            />
          </span>
        </span>

        {/* 남은 수량 메탈릭 배지 */}
        <span
          className={`absolute -bottom-1 -right-1 z-20 flex items-center justify-center rounded-full border-2 px-1 font-black tabular-nums shadow-lg ${
            compact ? "h-5 min-w-[20px] text-[10px]" : "h-6 min-w-[24px] text-[11px]"
          } ${
            count === 0
              ? "border-slate-500 bg-slate-800 text-slate-400"
              : dark
                ? "border-amber-300/80 bg-slate-950 text-amber-100"
                : "border-amber-600/60 bg-white text-slate-950"
          }`}
        >
          {count}
        </span>

        {/* 드래프트 선택 수량 배지 */}
        {isSelected && (
          <span className="absolute -left-1.5 -top-1.5 z-20 flex h-6 min-w-[24px] items-center justify-center rounded-full border-2 border-amber-100 bg-gradient-to-b from-amber-300 to-amber-500 px-1 text-[11px] font-black text-slate-950 shadow-lg">
            +{selectedCount}
          </span>
        )}
      </button>

      {/* 라벨 및 취소/-1 버튼 */}
      <div className="mt-1.5 flex items-center gap-1">
        <span
          className={`text-[11px] font-extrabold tracking-tight ${
            dark ? "text-amber-50/90" : "text-slate-800"
          }`}
        >
          {meta.short}
        </span>
        {isSelected && onDecrement && (
          <button
            type="button"
            onClick={(e) => {
              e.stopPropagation();
              onDecrement();
            }}
            className="rounded-full bg-rose-500 px-1.5 py-0.5 text-[10px] font-black text-white shadow hover:bg-rose-400"
            aria-label={`${meta.label} 선택 1개 취소`}
          >
            -1
          </button>
        )}
      </div>
      {!compact && canDouble && !disabled && !isGold && (
        <span
          className={`mt-0.5 rounded-full px-1.5 py-0.5 text-[9px] font-extrabold ${
            dark ? "bg-amber-400/15 text-amber-300" : "bg-amber-100 text-amber-800"
          }`}
        >
          2개 가능
        </span>
      )}
    </div>
  );
}

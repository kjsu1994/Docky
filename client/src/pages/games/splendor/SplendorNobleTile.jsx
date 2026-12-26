import React from "react";
import { GEM_META } from "./splendorPalette";

const nobleArtIndex = (id = "") => {
  const num = Number(String(id).replace(/[^\d]/g, "")) || 1;
  return (num - 1) % 5;
};

/**
 * 실제 실물 스플렌더 귀족 타일 디자인을 재현한 르네상스 초상화 타일.
 * 풀블리드 왕실 유화 초상화 + 좌측 반투명 스트립(대형 3점 + 직사각형 카드 보너스 조건) 구성.
 */
export default function SplendorNobleTile({
  noble,
  playerBonuses = {},
  selectable = false,
  onSelect,
}) {
  const reqEntries = Object.entries(noble?.requirement || {});
  const totalReq = reqEntries.reduce((sum, [, need]) => sum + Number(need || 0), 0);
  const totalMet = reqEntries.reduce(
    (sum, [gem, need]) => sum + Math.min(Number(need || 0), Number(playerBonuses?.[gem] || 0)),
    0
  );
  const remaining = Math.max(0, totalReq - totalMet);
  const ready = remaining === 0;
  const artSrc = `/images/splendor/art/noble-${nobleArtIndex(noble?.id)}.jpg`;

  const Wrapper = selectable ? "button" : "div";

  return (
    <Wrapper
      type={selectable ? "button" : undefined}
      onClick={selectable ? () => onSelect?.(noble) : undefined}
      data-fx-anchor={`noble-${noble.id}`}
      className={`group relative flex h-[56px] sm:h-[100px] min-w-[116px] sm:min-w-[168px] overflow-hidden rounded-xl sm:rounded-2xl border sm:border-2 bg-stone-950 text-left shadow-[0_10px_20px_-8px_rgba(0,0,0,0.72)] transition-all ${
        ready || selectable
          ? "splendor-noble-ready border-amber-300"
          : "border-amber-300/45 hover:border-amber-300/80"
      } ${selectable ? "cursor-pointer hover:-translate-y-1 focus:outline-none focus-visible:ring-2 focus-visible:ring-amber-400" : ""}`}
    >
      {/* 풀블리드 르네상스 왕실 초상화 유화 */}
      <img
        src={artSrc}
        alt=""
        loading="lazy"
        draggable="false"
        className="pointer-events-none absolute inset-0 h-full w-full object-cover object-center transition-transform duration-500 group-hover:scale-105"
      />

      {/* 우측 하단 이름 가독성 그라데이션 */}
      <span
        aria-hidden="true"
        className="pointer-events-none absolute inset-0 bg-gradient-to-t from-slate-950/90 via-slate-950/15 to-transparent"
      />

      {/* 내측 금박 프레임 */}
      <span
        aria-hidden="true"
        className="pointer-events-none absolute inset-1 z-10 rounded-[11px] border border-amber-200/35"
      />

      {/* 실물 스플렌더 귀족 타일 핵심: 좌측 반투명 세로 스트립 (3점 + 직사각형 카드 보너스 요구) */}
      <div className="relative z-20 flex w-[40px] sm:w-[54px] shrink-0 flex-col items-center justify-between border-r border-amber-200/35 bg-slate-950/75 py-1 sm:py-2 backdrop-blur-[5px]">
        <span
          className="font-serif text-base sm:text-2xl font-black leading-none text-amber-200"
          style={{ textShadow: "0 2px 6px rgba(0,0,0,0.95), 0 0 12px rgba(251,191,36,0.5)" }}
        >
          {noble.points}
        </span>

        {/* 직사각형 보너스 카드 요구 슬롯 */}
        <div className="flex flex-wrap sm:flex-col items-center justify-center gap-0.5 sm:gap-1">
          {reqEntries.map(([gem, need]) => {
            const have = Number(playerBonuses?.[gem] || 0);
            const met = have >= Number(need);
            const gm = GEM_META[gem];
            return (
              <span
                key={gem}
                title={`${gm.label} 영구 보너스 카드 ${have}/${need}`}
                className={`relative flex h-4 sm:h-6 min-w-[16px] sm:w-9 items-center justify-center rounded-[4px] sm:rounded-[5px] border bg-gradient-to-br px-0.5 ${gm.face} text-[8.5px] sm:text-[11px] font-black tabular-nums shadow-md ${
                  met ? "border-emerald-300 ring-1 ring-emerald-400" : "border-amber-100/80"
                }`}
                style={{
                  color: gm.chipText,
                  textShadow: gm.chipText === "#ffffff" ? "0 1px 3px rgba(0,0,0,0.95)" : "none",
                }}
              >
                {met ? "✓" : <><span className="sm:hidden">{need}</span><span className="hidden sm:inline">{have}/{need}</span></>}
              </span>
            );
          })}
        </div>
      </div>

      {/* 우측 초상화 영역 + 하단 금박 명판 */}
      <div className="relative z-20 flex flex-1 flex-col justify-end p-1.5 sm:p-2.5">
        {remaining > 0 && remaining <= 2 && (
          <span className="mb-0.5 sm:mb-1 self-end rounded-full border border-amber-200/70 bg-amber-400/90 px-1.5 py-0.5 text-[8px] sm:text-[9px] font-black text-slate-950 shadow">
            {remaining}장
          </span>
        )}
        <div className="truncate text-[10px] sm:text-xs font-black text-amber-50 drop-shadow-[0_1px_4px_rgba(0,0,0,0.95)]">
          {noble.name}
        </div>
        <div className="hidden sm:block truncate text-[10px] font-semibold text-amber-200/85 drop-shadow">
          {noble.title}
        </div>
        {selectable && (
          <div className="mt-1.5 rounded-lg bg-amber-400 px-2 py-1 text-center text-[10px] font-black text-slate-950 shadow">
            귀족 맞이하기
          </div>
        )}
      </div>
    </Wrapper>
  );
}

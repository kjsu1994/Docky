import React, { useState } from "react";
import { Compass, Hammer, ZoomIn, ZoomOut } from "lucide-react";
import { useReactiveTheme } from "../shared/useReactiveTheme.js";
import { GameActionSheet } from "../shared/GameActionSheet.jsx";
import { GameVfxOverlay } from "../shared/boardFxPrimitives.jsx";

export const CATAN_RESOURCE_ART = {
  LUMBER: "/images/catan/art/res-wood.jpg",
  BRICK: "/images/catan/art/res-brick.jpg",
  WOOL: "/images/catan/art/res-wool.jpg",
  GRAIN: "/images/catan/art/res-grain.jpg",
  ORE: "/images/catan/art/res-ore.jpg",
};

const RES_META = {
  BRICK: { label: "벽돌", accent: "border-rose-400/70", badge: "bg-rose-600 text-white" },
  LUMBER: { label: "목재", accent: "border-emerald-400/70", badge: "bg-emerald-700 text-white" },
  WOOL: { label: "양털", accent: "border-lime-400/70", badge: "bg-lime-600 text-slate-950" },
  GRAIN: { label: "곡물", accent: "border-amber-400/70", badge: "bg-amber-400 text-slate-950" },
  ORE: { label: "광석", accent: "border-slate-300/70", badge: "bg-slate-600 text-white" },
};

const BUILD_RECIPES = [
  { name: "도로", vp: "최장 교역로 (+2)", cost: { BRICK: 1, LUMBER: 1 } },
  { name: "마을", vp: "+1 승점", cost: { BRICK: 1, LUMBER: 1, WOOL: 1, GRAIN: 1 } },
  { name: "도시", vp: "+2 승점 · 자원 2배", cost: { GRAIN: 2, ORE: 3 } },
  { name: "개발 카드", vp: "기사·승점·특수", cost: { WOOL: 1, GRAIN: 1, ORE: 1 } },
];

function handle3DTiltMove(e) {
  const el = e.currentTarget;
  const r = el.getBoundingClientRect();
  const px = (e.clientX - r.left) / Math.max(1, r.width);
  const py = (e.clientY - r.top) / Math.max(1, r.height);
  el.style.setProperty("--rx", `${((0.5 - py) * 14).toFixed(2)}deg`);
  el.style.setProperty("--ry", `${((px - 0.5) * 14).toFixed(2)}deg`);
  el.style.setProperty("--mx", `${(px * 100).toFixed(1)}%`);
  el.style.setProperty("--my", `${(py * 100).toFixed(1)}%`);
}

function handle3DTiltLeave(e) {
  const el = e.currentTarget;
  el.style.setProperty("--rx", "0deg");
  el.style.setProperty("--ry", "0deg");
}

export function CatanStageShell({
  stageRef,
  vfxRef,
  phaseLabel,
  activeName,
  myTurn,
  winningPoints,
  lastRoll,
  resources,
  children,
}) {
  const dark = useReactiveTheme();
  const [guideOpen, setGuideOpen] = useState(false);
  const matUrl = dark ? "/images/catan/chart-dark.jpg" : "/images/catan/chart-light.jpg";

  return (
    <div
      ref={stageRef}
      className={`relative overflow-hidden rounded-[26px] border shadow-2xl transition-colors ${
        dark
          ? "catan-dark-stage border-amber-300/25 text-slate-100"
          : "border-amber-700/25 text-slate-900"
      }`}
      style={{
        backgroundImage: `url(${matUrl})`,
        backgroundSize: "cover",
        backgroundPosition: "center",
      }}
    >
      <div
        aria-hidden="true"
        className="pointer-events-none absolute inset-0"
        style={{
          background: dark
            ? "linear-gradient(180deg, rgba(10,18,32,0.52), rgba(10,18,32,0.78))"
            : "linear-gradient(180deg, rgba(255,250,240,0.34), rgba(240,231,210,0.58))",
        }}
      />
      <GameVfxOverlay ref={vfxRef} containerRef={stageRef} className="z-30" />

      <header
        data-fx-anchor="catan-hud"
        className={`sticky top-0 z-20 flex flex-wrap items-center justify-between gap-2 border-b px-4 py-2.5 backdrop-blur-md ${
          dark
            ? "border-amber-200/20 bg-slate-950/86 text-slate-100"
            : "border-amber-800/20 bg-white/90 text-slate-900"
        }`}
      >
        <div className="flex flex-wrap items-center gap-2">
          <span
            className={`inline-flex items-center gap-1.5 rounded-full px-3 py-1 text-xs font-black ${
              myTurn
                ? "bg-amber-400 text-slate-950 shadow"
                : dark
                  ? "bg-slate-800 text-slate-200"
                  : "bg-stone-200 text-slate-800"
            }`}
          >
            <Compass className="h-3.5 w-3.5" />
            {myTurn ? `내 차례 · ${phaseLabel}` : `${activeName} · ${phaseLabel}`}
          </span>
          <span className={`rounded-full border px-2.5 py-0.5 text-[11px] font-black ${dark ? "border-white/15 bg-white/5 text-amber-200" : "border-amber-300 bg-amber-50 text-amber-900"}`}>
            목표 {winningPoints}점
          </span>
          {!!lastRoll && (
            <span className={`rounded-full px-2.5 py-0.5 text-[11px] font-black ${Number(lastRoll) === 7 ? "bg-rose-500/25 text-rose-300" : "bg-sky-500/20 text-sky-500 dark:text-sky-300"}`}>
              최근 주사위 {lastRoll}
            </span>
          )}
        </div>
        <button
          type="button"
          onClick={() => setGuideOpen(true)}
          className={`inline-flex min-h-9 items-center gap-1.5 rounded-xl border px-3 py-1.5 text-xs font-black transition ${
            dark
              ? "border-amber-300/35 bg-amber-400/15 text-amber-200 hover:bg-amber-400/25"
              : "border-amber-400/70 bg-amber-50 text-amber-900 hover:bg-amber-100"
          }`}
        >
          <Hammer className="h-3.5 w-3.5" />
          건설 비용표
        </button>
      </header>

      <div className="relative z-10 p-3 sm:p-5">{children}</div>

      <GameActionSheet
        open={guideOpen}
        onClose={() => setGuideOpen(false)}
        title="카탄 건설 비용표"
        subtitle="현재 보유 자원으로 바로 건설 가능한 항목이 강조됩니다."
        maxWidthClass="sm:max-w-md"
      >
        <div className="space-y-2.5">
          {BUILD_RECIPES.map((recipe) => {
            const ready = Object.entries(recipe.cost).every(([k, need]) => Number(resources?.[k] || 0) >= need);
            return (
              <div
                key={recipe.name}
                className={`rounded-2xl border p-3 ${
                  ready
                    ? "border-emerald-400/60 bg-emerald-500/10"
                    : "border-line bg-control/70"
                }`}
              >
                <div className="flex items-center justify-between gap-2">
                  <div className="font-black text-ink">{recipe.name}</div>
                  <span className={`rounded-full px-2.5 py-0.5 text-[10px] font-black ${ready ? "bg-emerald-500 text-white" : "bg-surface text-ink-muted"}`}>
                    {ready ? "건설 가능!" : recipe.vp}
                  </span>
                </div>
                <div className="mt-2 flex flex-wrap gap-1.5">
                  {Object.entries(recipe.cost).map(([key, need]) => {
                    const have = Number(resources?.[key] || 0);
                    return (
                      <span
                        key={key}
                        className={`inline-flex items-center gap-1.5 rounded-xl border px-2 py-1 text-[11px] font-black ${
                          have >= need
                            ? "border-emerald-400/40 bg-emerald-500/15 text-emerald-700 dark:text-emerald-200"
                            : "border-line bg-surface text-ink-muted"
                        }`}
                      >
                        <img
                          src={CATAN_RESOURCE_ART[key]}
                          alt={RES_META[key]?.label || key}
                          className="h-5 w-4 rounded object-cover"
                        />
                        {RES_META[key]?.label} {have}/{need}
                      </span>
                    );
                  })}
                </div>
              </div>
            );
          })}
        </div>
      </GameActionSheet>
    </div>
  );
}

export function CatanResourceHandGrid({ resources, resourceBank, myTurn }) {
  const keys = ["BRICK", "LUMBER", "WOOL", "GRAIN", "ORE"];

  return (
    <div data-fx-anchor="catan-hand" className="grid grid-cols-2 gap-2.5 sm:grid-cols-3 lg:grid-cols-5 xl:grid-cols-2">
      {keys.map((key) => {
        const count = Number(resources?.[key] ?? 0);
        const bank = resourceBank?.[key] ?? "-";
        const meta = RES_META[key];
        return (
          <div
            key={key}
            onMouseMove={handle3DTiltMove}
            onMouseLeave={handle3DTiltLeave}
            className={`docky-card-3d relative flex min-h-[112px] flex-col justify-between overflow-hidden rounded-2xl border p-2.5 shadow-md ${meta.accent} ${
              count === 0 ? "opacity-75" : ""
            }`}
          >
            <img
              src={CATAN_RESOURCE_ART[key]}
              alt={meta.label}
              className="docky-card-art absolute inset-0 h-full w-full object-cover"
            />
            <div
              aria-hidden="true"
              className="pointer-events-none absolute inset-0"
              style={{
                background:
                  "linear-gradient(180deg, rgba(10,16,28,0.48) 0%, rgba(10,16,28,0.12) 44%, rgba(10,16,28,0.88) 100%)",
              }}
            />
            {myTurn && count > 0 && <span className="docky-aura-ring-emerald" aria-hidden="true" />}

            <div className="relative z-10 flex items-start justify-between gap-1">
              <span className={`rounded-full px-2 py-0.5 text-[10px] font-black shadow ${meta.badge}`}>
                {meta.label}
              </span>
              <span className="inline-flex h-8 w-8 items-center justify-center rounded-full border border-white/60 bg-slate-950/85 text-sm font-black text-white shadow tabular-nums">
                {count}
              </span>
            </div>

            <div className="relative z-10 mt-6 flex items-center justify-between text-[10px] font-bold text-slate-200">
              <span>보유 {count}장</span>
              <span className="opacity-80">은행 {bank}</span>
            </div>
          </div>
        );
      })}
    </div>
  );
}

export function CatanMapZoomControls({ zoom, onZoomChange }) {
  const levels = [1, 1.35, 1.7];
  return (
    <div className="mb-2 flex items-center justify-between gap-2">
      <span className="text-[11px] font-bold opacity-80">
        {zoom > 1 ? "지도를 드래그/스크롤해 교차점을 정밀 선택하세요" : "정점·간선·타일을 탭해 선택하세요"}
      </span>
      <div className="inline-flex items-center gap-1 rounded-xl border border-amber-400/30 bg-slate-950/75 p-1 text-[11px] font-black text-white backdrop-blur-sm">
        <button
          type="button"
          aria-label="지도 축소"
          onClick={() => onZoomChange(Math.max(1, Number((zoom - 0.35).toFixed(2))))}
          disabled={zoom <= 1}
          className="rounded-lg p-1 hover:bg-white/15 disabled:opacity-40"
        >
          <ZoomOut className="h-3.5 w-3.5" />
        </button>
        {levels.map((lv) => (
          <button
            key={lv}
            type="button"
            onClick={() => onZoomChange(lv)}
            className={`rounded-lg px-2 py-0.5 transition ${
              Math.abs(zoom - lv) < 0.05 ? "bg-amber-400 text-slate-950" : "text-slate-200 hover:bg-white/10"
            }`}
          >
            {lv === 1 ? "1x" : `${lv}x`}
          </button>
        ))}
        <button
          type="button"
          aria-label="지도 확대"
          onClick={() => onZoomChange(Math.min(1.7, Number((zoom + 0.35).toFixed(2))))}
          disabled={zoom >= 1.7}
          className="rounded-lg p-1 hover:bg-white/15 disabled:opacity-40"
        >
          <ZoomIn className="h-3.5 w-3.5" />
        </button>
      </div>
    </div>
  );
}

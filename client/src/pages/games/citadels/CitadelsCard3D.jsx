import React from "react";
import { Coins, Crown, Hammer, Sparkles } from "lucide-react";
import { useReactiveTheme } from "../shared/useReactiveTheme.js";
import { GameActionSheet } from "../shared/GameActionSheet.jsx";
import { GameVfxOverlay } from "../shared/boardFxPrimitives.jsx";

export const CITADELS_CHAR_ART = {
  ASSASSIN: "/images/citadels/art/char-1.jpg",
  THIEF: "/images/citadels/art/char-2.jpg",
  MAGICIAN: "/images/citadels/art/char-3.jpg",
  KING: "/images/citadels/art/char-4.jpg",
  BISHOP: "/images/citadels/art/char-5.jpg",
  MERCHANT: "/images/citadels/art/char-6.jpg",
  ARCHITECT: "/images/citadels/art/char-7.jpg",
  WARLORD: "/images/citadels/art/char-8.jpg",
};

export const CITADELS_DISTRICT_ART = {
  YELLOW: "/images/citadels/art/dist-noble.jpg",
  BLUE: "/images/citadels/art/dist-religious.jpg",
  GREEN: "/images/citadels/art/dist-trade.jpg",
  RED: "/images/citadels/art/dist-military.jpg",
  PURPLE: "/images/citadels/art/dist-unique.jpg",
};

const COLOR_STYLE = {
  YELLOW: {
    badge: "bg-amber-500/90 text-slate-950 border-amber-200/70",
    ring: "border-amber-400/70",
    glow: "rgba(251, 191, 36, 0.32)",
    label: "귀족",
    fxKey: "gold",
  },
  BLUE: {
    badge: "bg-sky-500/90 text-white border-sky-200/70",
    ring: "border-sky-400/70",
    glow: "rgba(56, 189, 248, 0.30)",
    label: "종교",
    fxKey: "sapphire",
  },
  GREEN: {
    badge: "bg-emerald-500/90 text-white border-emerald-200/70",
    ring: "border-emerald-400/70",
    glow: "rgba(52, 211, 153, 0.30)",
    label: "상업",
    fxKey: "emerald",
  },
  RED: {
    badge: "bg-rose-600/90 text-white border-rose-200/70",
    ring: "border-rose-400/70",
    glow: "rgba(244, 63, 94, 0.30)",
    label: "ruby",
    fxKey: "ruby",
  },
  PURPLE: {
    badge: "bg-violet-600/90 text-white border-violet-200/70",
    ring: "border-violet-400/70",
    glow: "rgba(167, 139, 250, 0.32)",
    label: "특수",
    fxKey: "violet",
  },
};

const COLOR_KO = {
  YELLOW: "귀족",
  BLUE: "종교",
  GREEN: "상업",
  RED: "군사",
  PURPLE: "특수",
};

const CHAR_RANK = {
  ASSASSIN: 1,
  THIEF: 2,
  MAGICIAN: 3,
  KING: 4,
  BISHOP: 5,
  MERCHANT: 6,
  ARCHITECT: 7,
  WARLORD: 8,
};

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

export function CitadelsStageShell({ stageRef, vfxRef, children }) {
  const dark = useReactiveTheme();
  const matUrl = dark ? "/images/citadels/court-dark.jpg" : "/images/citadels/court-light.jpg";

  return (
    <div
      ref={stageRef}
      className={`relative overflow-hidden rounded-[26px] border p-3 sm:p-5 shadow-2xl transition-colors ${
        dark
          ? "border-amber-200/20 text-slate-100"
          : "border-stone-300/90 text-slate-900"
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
            ? "radial-gradient(ellipse at 50% 0%, rgba(251,191,36,0.11), transparent 62%), linear-gradient(180deg, rgba(10,14,26,0.42), rgba(10,14,26,0.68))"
            : "radial-gradient(ellipse at 50% 0%, rgba(245,158,11,0.12), transparent 64%), linear-gradient(180deg, rgba(255,251,244,0.34), rgba(243,234,218,0.58))",
        }}
      />
      <GameVfxOverlay ref={vfxRef} containerRef={stageRef} className="z-30" />
      <div className="relative z-10 space-y-4">{children}</div>
    </div>
  );
}

export function CitadelsGlassPanel({ children, className = "", highlight = false }) {
  const dark = useReactiveTheme();
  return (
    <section
      className={`rounded-2xl border p-4 sm:p-5 backdrop-blur-md shadow-lg transition-colors ${
        highlight
          ? dark
            ? "border-amber-400/50 bg-slate-950/78 shadow-amber-500/15"
            : "border-amber-500/60 bg-white/88 shadow-amber-500/15"
          : dark
            ? "border-amber-100/15 bg-slate-950/68"
            : "border-stone-300/80 bg-white/84"
      } ${className}`}
    >
      {children}
    </section>
  );
}

export function CitadelsGoldCoins3D({ count = 0, label = "금화", anchor = "" }) {
  const coins = Math.max(1, Math.min(5, Number(count) || 0));
  return (
    <div
      data-fx-anchor={anchor || undefined}
      className="inline-flex items-center gap-2 rounded-full border border-amber-400/55 bg-gradient-to-b from-amber-400/20 to-amber-700/20 px-3 py-1.5 shadow-inner"
    >
      <span className="relative flex h-5 w-5 items-center justify-center" aria-hidden="true">
        {Array.from({ length: coins }).map((_, idx) => (
          <span
            key={idx}
            className="absolute h-4 w-4 rounded-full border border-amber-200/90 bg-gradient-to-br from-amber-200 via-amber-400 to-amber-700 shadow"
            style={{ transform: `translateY(${(coins - 1 - idx) * -1.6}px)` }}
          />
        ))}
        <Coins className="relative z-10 h-3 w-3 text-amber-950" />
      </span>
      <span className="text-xs font-black tracking-tight tabular-nums">
        {label} {count}
      </span>
    </div>
  );
}

export function CitadelsCharacterCard3D({
  code,
  name,
  help = "",
  mode = "선택",
  disabled = false,
  highlight = false,
  onClick,
}) {
  const artSrc = CITADELS_CHAR_ART[code] || CITADELS_CHAR_ART.KING;
  const rank = CHAR_RANK[code] || 0;

  return (
    <button
      type="button"
      disabled={disabled}
      onClick={onClick}
      onMouseMove={!disabled ? handle3DTiltMove : undefined}
      onMouseLeave={handle3DTiltLeave}
      data-smoke="citadels-character-button"
      data-fx-anchor={`cit-char-${code}`}
      className={`docky-card-3d group relative flex min-h-[196px] sm:min-h-[218px] w-full flex-col justify-between overflow-hidden rounded-2xl border text-left transition ${
        !disabled
          ? "border-amber-300/65 shadow-xl cursor-pointer hover:border-amber-200"
          : "border-white/15 opacity-55 cursor-not-allowed"
      } ${highlight ? "ring-2 ring-amber-400" : ""}`}
    >
      <img
        src={artSrc}
        alt={name}
        loading="lazy"
        className="docky-card-art absolute inset-0 h-full w-full object-cover object-top"
      />
      <div
        aria-hidden="true"
        className="pointer-events-none absolute inset-0"
        style={{
          background:
            "linear-gradient(180deg, rgba(10,14,26,0.45) 0%, rgba(10,14,26,0.08) 42%, rgba(10,14,26,0.88) 82%, rgba(10,14,26,0.96) 100%)",
        }}
      />
      {!disabled && <span className="docky-aura-ring-gold" aria-hidden="true" />}

      <div className="relative z-10 flex items-center justify-between gap-2 p-2.5">
        <span className="inline-flex h-8 w-8 items-center justify-center rounded-full border border-amber-200/80 bg-gradient-to-br from-amber-300 via-amber-500 to-amber-800 text-xs font-black text-slate-950 shadow-md">
          #{rank || "-"}
        </span>
        <span className="rounded-full border border-amber-200/40 bg-slate-950/70 px-2.5 py-0.5 text-[10px] font-black text-amber-200 backdrop-blur-sm">
          {mode}
        </span>
      </div>

      <div className="relative z-10 p-3 pt-6">
        <div className="flex items-center gap-1.5">
          {code === "KING" && <Crown className="h-3.5 w-3.5 text-amber-300 shrink-0" />}
          <span className="text-base font-black tracking-tight text-white drop-shadow">
            {name}
          </span>
        </div>
        {help && (
          <p className="mt-1 line-clamp-2 text-[11px] font-semibold leading-snug text-slate-200/95">
            {help}
          </p>
        )}
      </div>
    </button>
  );
}

export function CitadelsDistrictCard3D({
  cardId,
  name,
  color,
  cost = 0,
  selected = false,
  buildable = false,
  actionLabel = "",
  onClick,
  onQuickBuild,
  quickBuildBusy = false,
}) {
  const artSrc = CITADELS_DISTRICT_ART[color] || CITADELS_DISTRICT_ART.YELLOW;
  const style = COLOR_STYLE[color] || COLOR_STYLE.YELLOW;
  const colorKo = COLOR_KO[color] || color;
  const clickable = typeof onClick === "function";
  const pips = Math.max(1, Math.min(6, Number(cost) || 1));

  return (
    <div
      data-smoke="citadels-district-card"
      data-fx-anchor={`cit-card-${cardId}`}
      onMouseMove={handle3DTiltMove}
      onMouseLeave={handle3DTiltLeave}
      className={`docky-card-3d group relative flex min-h-[188px] flex-col justify-between overflow-hidden rounded-2xl border transition ${
        selected
          ? "border-amber-300 ring-2 ring-amber-400/80 shadow-xl"
          : buildable
            ? "border-emerald-300/85 shadow-xl"
            : `${style.ring} shadow-md`
      }`}
    >
      <img
        src={artSrc}
        alt={name}
        loading="lazy"
        className="docky-card-art absolute inset-0 h-full w-full object-cover"
      />
      <div
        aria-hidden="true"
        className="pointer-events-none absolute inset-0"
        style={{
          background:
            "linear-gradient(180deg, rgba(10,14,26,0.52) 0%, rgba(10,14,26,0.12) 44%, rgba(10,14,26,0.86) 78%, rgba(10,14,26,0.96) 100%)",
        }}
      />
      {selected ? (
        <span className="docky-aura-ring-gold" aria-hidden="true" />
      ) : buildable ? (
        <span className="docky-aura-ring-emerald" aria-hidden="true" />
      ) : null}

      <button
        type="button"
        disabled={!clickable}
        onClick={clickable ? onClick : undefined}
        className="relative z-10 flex flex-1 flex-col justify-between p-3 text-left focus-visible:outline-none disabled:cursor-default"
      >
        <div className="flex items-start justify-between gap-2">
          <span className={`inline-flex items-center gap-1 rounded-full border px-2.5 py-0.5 text-[10px] font-black shadow ${style.badge}`}>
            {color === "PURPLE" && <Sparkles className="h-3 w-3" />}
            {colorKo}
          </span>
          <span
            className="inline-flex h-9 w-9 shrink-0 items-center justify-center rounded-full border-2 border-amber-100/90 bg-gradient-to-br from-amber-200 via-amber-400 to-amber-700 text-sm font-black text-slate-950 shadow-lg"
            title={`건설 비용 금화 ${cost}개`}
          >
            {cost}
          </span>
        </div>

        <div className="mt-8">
          <div className="flex items-center gap-1" aria-hidden="true">
            {Array.from({ length: pips }).map((_, idx) => (
              <span
                key={idx}
                className="h-1.5 w-1.5 rounded-full bg-amber-300 shadow-[0_0_6px_rgba(251,191,36,0.8)]"
              />
            ))}
          </div>
          <div className="mt-1 break-words text-base font-black leading-tight text-white drop-shadow">
            {name}
          </div>
          {!!actionLabel && (
            <div className={`mt-1 text-[11px] font-extrabold ${buildable ? "text-emerald-300" : "text-amber-200/90"}`}>
              {actionLabel}
            </div>
          )}
        </div>
      </button>

      {typeof onQuickBuild === "function" && (
        <div className="relative z-10 border-t border-white/15 bg-slate-950/75 px-2.5 py-2 backdrop-blur-sm">
          <button
            type="button"
            disabled={!buildable || quickBuildBusy}
            onClick={onQuickBuild}
            className={`min-h-9 w-full rounded-xl px-3 text-xs font-black transition touch-manipulation ${
              buildable
                ? "bg-gradient-to-r from-emerald-500 to-teal-500 text-white shadow-md hover:brightness-110 active:scale-[0.98]"
                : "bg-white/10 text-slate-300 opacity-60 cursor-not-allowed"
            }`}
          >
            <span className="inline-flex items-center justify-center gap-1.5">
              <Hammer className="h-3.5 w-3.5" />
              {buildable ? `바로 건설 · 금화 ${cost}` : `건설 불가 · 금화 ${cost}`}
            </span>
          </button>
        </div>
      )}
    </div>
  );
}

export function CitadelsCityTileMini({
  name,
  color,
  cost = 0,
  showWarlordAction = false,
  canDestroy = false,
  destroyBusy = false,
  destroyLabel = "",
  onDestroy,
}) {
  const artSrc = CITADELS_DISTRICT_ART[color] || CITADELS_DISTRICT_ART.YELLOW;
  const style = COLOR_STYLE[color] || COLOR_STYLE.YELLOW;
  const colorKo = COLOR_KO[color] || color;

  return (
    <div className={`relative overflow-hidden rounded-xl border ${style.ring} shadow-sm`}>
      <img
        src={artSrc}
        alt={name}
        loading="lazy"
        className="absolute inset-0 h-full w-full object-cover opacity-85"
      />
      <div
        aria-hidden="true"
        className="pointer-events-none absolute inset-0"
        style={{
          background: "linear-gradient(90deg, rgba(10,14,26,0.88) 0%, rgba(10,14,26,0.68) 60%, rgba(10,14,26,0.84) 100%)",
        }}
      />
      <div className="relative z-10 px-3 py-2 text-xs font-bold text-white">
        <div className="flex items-center justify-between gap-2">
          <div className="flex min-w-0 items-center gap-2">
            <span className={`shrink-0 rounded-md border px-1.5 py-0.5 text-[10px] font-black ${style.badge}`}>
              {colorKo}
            </span>
            <span className="min-w-0 truncate font-black text-white">{name}</span>
          </div>
          <span className="inline-flex h-6 w-6 shrink-0 items-center justify-center rounded-full border border-amber-200/80 bg-amber-400 text-[11px] font-black text-slate-950 shadow">
            {cost}
          </span>
        </div>
        {showWarlordAction && (
          <button
            type="button"
            disabled={!canDestroy || destroyBusy}
            onClick={onDestroy}
            className="mt-2 min-h-8 w-full rounded-lg bg-rose-600/90 px-2 text-[11px] font-black text-white transition hover:bg-rose-500 disabled:bg-slate-800/80 disabled:text-slate-400"
          >
            {destroyLabel}
          </button>
        )}
      </div>
    </div>
  );
}

export function CitadelsCardInspectSheet({
  card,
  name,
  color,
  cost,
  hint,
  canBuild = false,
  buildable = false,
  myGold = 0,
  busy = false,
  onClose,
  onBuild,
}) {
  if (!card) return null;
  const artSrc = CITADELS_DISTRICT_ART[color] || CITADELS_DISTRICT_ART.YELLOW;
  const colorKo = COLOR_KO[color] || color;

  return (
    <GameActionSheet
      open={Boolean(card)}
      onClose={onClose}
      title={name}
      subtitle={`${colorKo} 구역 · 건설 비용 금화 ${cost}개`}
      maxWidthClass="sm:max-w-md"
    >
      <div className="space-y-4">
        <div className="relative h-52 w-full overflow-hidden rounded-2xl border border-amber-300/40 shadow-xl">
          <img src={artSrc} alt={name} className="h-full w-full object-cover" />
          <div
            aria-hidden="true"
            className="pointer-events-none absolute inset-0 bg-gradient-to-t from-slate-950/90 via-transparent to-slate-950/35"
          />
          <div className="absolute right-3 top-3 inline-flex h-11 w-11 items-center justify-center rounded-full border-2 border-amber-100 bg-gradient-to-br from-amber-200 via-amber-400 to-amber-700 text-base font-black text-slate-950 shadow-lg">
            {cost}
          </div>
          <div className="absolute bottom-3 left-3 right-3 text-white">
            <div className="text-xs font-bold text-amber-200">{colorKo} 구역</div>
            <div className="text-xl font-black">{name}</div>
          </div>
        </div>

        <div className="grid grid-cols-2 gap-2 text-xs font-bold">
          <div className="rounded-xl border border-line bg-control px-3 py-2">
            <div className="text-[10px] text-ink-muted">보유 금화</div>
            <div className="mt-0.5 text-sm font-black text-ink">{myGold} 금화</div>
          </div>
          <div className="rounded-xl border border-line bg-control px-3 py-2">
            <div className="text-[10px] text-ink-muted">상태</div>
            <div className="mt-0.5 text-sm font-black text-ink">{hint || "대기"}</div>
          </div>
        </div>

        {canBuild && (
          <button
            type="button"
            disabled={!buildable || busy}
            onClick={() => {
              onBuild?.();
              onClose?.();
            }}
            className="min-h-12 w-full rounded-2xl bg-gradient-to-r from-emerald-500 to-teal-500 px-4 text-sm font-black text-white shadow-lg transition hover:brightness-110 disabled:cursor-not-allowed disabled:opacity-45"
          >
            <span className="inline-flex items-center justify-center gap-2">
              <Hammer className="h-4 w-4" />
              {buildable ? `금화 ${cost}개로 이 구역 건설하기` : hint || "지금 건설할 수 없음"}
            </span>
          </button>
        )}
      </div>
    </GameActionSheet>
  );
}

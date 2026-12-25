import { lazy, Suspense, useMemo, useState } from "react";
import { Crown, Coins, ShieldAlert, Sparkles, Layers, EyeOff } from "lucide-react";
import { NoThanksCardFace, NoThanksChipToken } from "../../../common/NoThanksVisuals.jsx";
import { GameActionSheet } from "../shared/GameActionSheet.jsx";
import { GameBottomActionDock, GameBottomDockSpacer } from "../../../components/game-shell/index.js";
import { Game3DModeTogglePill, useGame3DMode } from "../shared/three3d/Game3DStageFrame.jsx";
import { NoThanksFxCanvas } from "./NoThanksFxCanvas.jsx";
import {
  findOpponentAdjacency,
  groupNoThanksRuns,
  previewNoThanksTake,
} from "./noThanksLogicHelpers.js";

const NoThanks3DStage = lazy(() => import("./NoThanks3DStage.jsx"));

const buildResponsivePotChips = (potChips) => {
  const visible = Math.min(Math.max(0, Number(potChips) || 0), 18);
  return Array.from({ length: visible }, (_, i) => {
    const ring = i < 6 ? 0 : i < 13 ? 1 : 2;
    const idxInRing = ring === 0 ? i : ring === 1 ? i - 6 : i - 13;
    const countInRing = ring === 0 ? Math.min(visible, 6) : ring === 1 ? Math.min(visible - 6, 7) : Math.max(1, visible - 13);
    const angle = (idxInRing / Math.max(1, countInRing)) * Math.PI * 2 + ring * 0.45;
    const rx = ring === 0 ? 28 : ring === 1 ? 54 : 72;
    const ry = ring === 0 ? 18 : ring === 1 ? 34 : 46;
    const liftY = Math.floor(i / 6) * -5;
    return {
      id: i,
      leftPct: 50 + (Math.cos(angle) * rx) / 2.2,
      topPct: 54 + (Math.sin(angle) * ry + liftY) / 1.9,
      zIndex: i + 1,
    };
  });
};

export const NoThanksVaultStage = ({
  gameState,
  mePlayer,
  myMemberId,
  isMyTurn,
  isFinished,
  remainingSec,
  turnOwnerName,
  fxRef,
  callout,
  cardAnimKey,
  potPulseKey,
  reducedMotion,
  canPass,
  canTake,
  submittingAction,
  onPass,
  onTake,
}) => {
  const currentCard = gameState?.currentCard ?? null;
  const potChips = Number(gameState?.potChips || 0);
  const deckRemaining = Number(gameState?.deckRemainingCount || 0);
  const totalPlayable = Number(gameState?.totalPlayableCards || 24);
  const removedCount = Number(gameState?.removedCardCount ?? 9);
  const removedCards = Array.isArray(gameState?.removedCards) ? gameState.removedCards : [];
  const players = Array.isArray(gameState?.players) ? gameState.players : [];

  const takePreview = useMemo(
    () => previewNoThanksTake(mePlayer?.cards || [], currentCard, potChips),
    [mePlayer?.cards, currentCard, potChips]
  );

  const oppAdjacency = useMemo(
    () => findOpponentAdjacency(players, myMemberId, currentCard),
    [players, myMemberId, currentCard]
  );

  const potTokens = useMemo(() => buildResponsivePotChips(potChips), [potChips]);
  const winnerPlayer = useMemo(() => {
    if (!isFinished) return null;
    return (
      players.find((p) => Number(p.memberId) === Number(gameState?.winnerMemberId)) ||
      [...players].sort((a, b) => (a.score ?? 999) - (b.score ?? 999))[0] ||
      null
    );
  }, [isFinished, players, gameState?.winnerMemberId]);

  const mustTake = isMyTurn && Number(mePlayer?.chips || 0) <= 0;
  const recentLogs = Array.isArray(gameState?.recentActions) ? [...gameState.recentActions].reverse().slice(0, 4) : [];
  const [impactOpen, setImpactOpen] = useState(false);
  const nt3D = useGame3DMode("no-thanks", { reducedMotion });
  const cardTierArt = Number(currentCard || 0) <= 13
    ? "/images/no-thanks/art/tier-low.jpg"
    : Number(currentCard || 0) <= 24
      ? "/images/no-thanks/art/tier-mid.jpg"
      : "/images/no-thanks/art/tier-high.jpg";

  return (
    <div
      data-gsap="no-thanks-card-stage"
      className={`relative overflow-hidden rounded-[28px] border shadow-sm transition-all ${
        isMyTurn
          ? "border-amber-400/80 ring-2 ring-amber-400/40 dark:border-amber-400/70"
          : "border-amber-200/80 dark:border-amber-500/25"
      }`}
    >
      {/* Bespoke Studio Light/Dark Tabletop Background */}
      <img
        src="/images/no-thanks/vault-light.jpg"
        alt=""
        aria-hidden="true"
        className="pointer-events-none absolute inset-0 h-full w-full object-cover opacity-95 dark:hidden"
      />
      <img
        src="/images/no-thanks/vault-dark.jpg"
        alt=""
        aria-hidden="true"
        className="pointer-events-none absolute inset-0 hidden h-full w-full object-cover opacity-95 dark:block"
      />
      <div
        aria-hidden="true"
        className="pointer-events-none absolute inset-0 bg-gradient-to-b from-white/50 via-transparent to-amber-50/60 dark:from-black/45 dark:via-transparent dark:to-black/55"
      />

      {/* 60fps Canvas FX Overlay */}
      <NoThanksFxCanvas ref={fxRef} reducedMotion={reducedMotion} />

      <div className="relative z-10 p-3.5 sm:p-5">
        {/* Top Vault Status Header */}
        <div className="flex flex-wrap items-center justify-between gap-2">
          <div className="flex flex-wrap items-center gap-2">
            <span className="inline-flex items-center gap-1.5 rounded-full border border-amber-300/80 bg-white/90 px-2.5 py-1 text-[11px] font-black tracking-wide text-amber-800 shadow-sm dark:border-amber-400/40 dark:bg-slate-900/90 dark:text-amber-300">
              <Coins className="h-3.5 w-3.5" />
              GILDED VAULT
            </span>
            <span className="inline-flex items-center gap-1 rounded-full border border-line bg-white/85 px-2.5 py-1 text-xs font-extrabold text-ink dark:bg-slate-900/85">
              <Layers className="h-3.5 w-3.5 text-amber-600 dark:text-amber-400" />
              남은 카드 {deckRemaining}/{totalPlayable}
            </span>
            <span className="inline-flex items-center gap-1 rounded-full border border-line bg-white/85 px-2.5 py-1 text-xs font-bold text-ink-muted dark:bg-slate-900/85">
              <EyeOff className="h-3.5 w-3.5" />
              제외 {removedCount}장 {isFinished ? "공개됨" : "비공개"}
            </span>
          </div>
          {!isFinished && (
            <div className="flex items-center gap-2">
              <Game3DModeTogglePill is3D={nt3D.is3D} onToggle={nt3D.setMode} disabled={!nt3D.webglOk} />
              <span
                className={`inline-flex items-center gap-1.5 rounded-full px-3 py-1 text-xs font-black shadow-sm ${
                  isMyTurn
                    ? "bg-amber-500 text-slate-950"
                    : "border border-line bg-white/90 text-ink dark:bg-slate-900/90"
                }`}
              >
                {isMyTurn ? "내 차례" : `${turnOwnerName} 차례`}
              </span>
              {remainingSec !== null && (
                <span
                  className={`rounded-full px-2.5 py-1 text-xs font-black tabular-nums ${
                    remainingSec <= 5
                      ? "bg-rose-600 text-white"
                      : "border border-line bg-white/90 text-ink dark:bg-slate-900/90"
                  }`}
                >
                  {remainingSec}초
                </span>
              )}
            </div>
          )}
        </div>

        {/* Transient Action Callout */}
        {callout && (
          <div className="pointer-events-none mt-2.5 flex justify-center">
            <div
              className={`inline-flex max-w-full flex-wrap items-center justify-center gap-2 rounded-full border px-3.5 py-1.5 text-xs font-black shadow-md ${
                callout.tone === "gold"
                  ? "border-amber-300 bg-amber-950/90 text-amber-200"
                  : callout.tone === "emerald"
                    ? "border-emerald-400/70 bg-emerald-950/90 text-emerald-200"
                    : callout.tone === "rose"
                      ? "border-rose-400/70 bg-rose-950/90 text-rose-100"
                      : "border-amber-300/80 bg-slate-900/90 text-amber-100"
              }`}
            >
              <Sparkles className="h-3.5 w-3.5 shrink-0" />
              <span>{callout.title}</span>
              <span className="font-bold opacity-85">{callout.detail}</span>
            </div>
          </div>
        )}

        {/* FINISHED FINALE SHOWCASE */}
        {isFinished ? (
          <div className="mt-4 space-y-4">
            <div className="rounded-3xl border border-amber-300/80 bg-white/90 p-4 text-center shadow-lg dark:border-amber-400/45 dark:bg-slate-950/85">
              <div className="mx-auto inline-flex items-center gap-2 rounded-full bg-amber-500/15 px-3.5 py-1 text-xs font-black text-amber-700 dark:bg-amber-400/20 dark:text-amber-300">
                <Crown className="h-4 w-4" />
                최종 우승
              </div>
              <h3 className="mt-2 text-2xl font-black text-ink">
                {winnerPlayer ? `${winnerPlayer.nickname} · ${winnerPlayer.score ?? 0}점` : "게임 종료"}
              </h3>
              <p className="mt-1 text-xs font-semibold text-ink-muted">
                낮은 점수가 승리합니다 · 연속 구간은 가장 작은 숫자만 합산되고 남은 황동 칩은 1개당 -1점입니다.
              </p>

              {/* Reveal the 9 Secret Removed Cards */}
              {removedCards.length > 0 && (
                <div className="mt-4 rounded-2xl border border-amber-200/80 bg-amber-50/75 p-3 text-left dark:border-amber-400/25 dark:bg-slate-900/85">
                  <div className="text-[11px] font-black text-amber-800 dark:text-amber-300">
                    비밀리에 제외되었던 카드 {removedCards.length}장 공개
                  </div>
                  <div className="mt-2 flex flex-wrap gap-1.5">
                    {[...removedCards]
                      .sort((a, b) => a - b)
                      .map((num) => (
                        <span
                          key={num}
                          className="inline-flex h-8 min-w-8 items-center justify-center rounded-xl border border-amber-300/80 bg-white px-2 text-xs font-black text-slate-900 shadow-sm dark:border-amber-400/40 dark:bg-slate-800 dark:text-amber-200"
                        >
                          {num}
                        </span>
                      ))}
                  </div>
                </div>
              )}

              {/* Run-by-run final standings */}
              <div className="mt-3 grid gap-2 sm:grid-cols-2">
                {[...players]
                  .sort((a, b) => (a.score ?? 999) - (b.score ?? 999))
                  .map((p, idx) => {
                    const runs = groupNoThanksRuns(p.cards);
                    return (
                      <div
                        key={p.memberId}
                        className="flex items-center justify-between gap-2 rounded-2xl border border-line bg-surface/90 px-3 py-2 text-left"
                      >
                        <div className="min-w-0">
                          <div className="flex items-center gap-1.5 text-xs font-black text-ink">
                            <span className="text-amber-600 dark:text-amber-400">{idx + 1}위</span>
                            <span className="truncate">{p.nickname}</span>
                          </div>
                          <div className="mt-1 flex flex-wrap gap-1">
                            {runs.length ? (
                              runs.map((run) => (
                                <span
                                  key={run[0]}
                                  className="rounded-md bg-control px-1.5 py-0.5 text-[10px] font-bold text-ink-muted"
                                >
                                  {run.length > 1 ? `${run[0]}~${run[run.length - 1]}` : run[0]}
                                </span>
                              ))
                            ) : (
                              <span className="text-[10px] text-ink-muted">카드 없음</span>
                            )}
                          </div>
                        </div>
                        <div className="shrink-0 text-right">
                          <div className="text-sm font-black text-ink">{p.score ?? 0}점</div>
                          <div className="text-[10px] font-bold text-amber-700 dark:text-amber-300">칩 {p.chips}</div>
                        </div>
                      </div>
                    );
                  })}
              </div>
            </div>
          </div>
        ) : (
          /* ACTIVE GAMEPLAY STAGE */
          <div className="mt-3.5 space-y-3">
          {nt3D.is3D && (
            <Suspense fallback={<div className="h-[260px] w-full animate-pulse rounded-3xl bg-slate-900/80" />}>
              <NoThanks3DStage
                currentCard={currentCard}
                potChips={potChips}
                deckRemaining={deckRemaining}
                connected={Boolean(takePreview.connected)}
                isBridge={takePreview.runEffect === "BRIDGE"}
                onSwitchTo2D={nt3D.switchTo2D}
                onWebGLFallback={nt3D.handleWebGLFallback}
              />
            </Suspense>
          )}
          <div className={`grid items-center gap-3.5 ${nt3D.is3D ? "grid-cols-1" : "md:grid-cols-[minmax(0,1fr)_minmax(0,1.05fr)]"}`}>
            {/* Left: Hero 3D Vault Card Pedestal */}
            <div className={`flex flex-col items-center ${nt3D.is3D ? "hidden" : ""}`}>
              <div className="relative">
                {/* 3D 물리 카드 덱 두께 레이어 */}
                {deckRemaining > 1 && (
                  <>
                    <div aria-hidden="true" className="absolute inset-0 translate-x-2 translate-y-2 rounded-3xl border border-amber-300/35 bg-slate-900/80 shadow-md" />
                    <div aria-hidden="true" className="absolute inset-0 translate-x-1 translate-y-1 rounded-3xl border border-amber-300/50 bg-slate-800/85 shadow-md" />
                  </>
                )}
                <div
                  key={`card-${currentCard}-${cardAnimKey}`}
                  className={`docky-card-3d nt-card-flip-in relative flex h-44 w-32 flex-col justify-between overflow-hidden rounded-3xl border-2 p-2.5 text-white shadow-2xl sm:h-60 sm:w-44 sm:p-3 ${
                    takePreview.runEffect === "BRIDGE"
                      ? "border-amber-300 ring-2 ring-amber-400/80"
                      : takePreview.connected
                        ? "border-emerald-300 ring-2 ring-emerald-400/80"
                        : "border-amber-300/70"
                  }`}
                >
                  <img
                    src={cardTierArt}
                    alt={`${currentCard ?? "-"}번 금고 카드`}
                    className="docky-card-art absolute inset-0 h-full w-full object-cover"
                  />
                  <div
                    aria-hidden="true"
                    className="pointer-events-none absolute inset-0"
                    style={{
                      background:
                        "radial-gradient(circle at 50% 44%, rgba(10,14,26,0.22), rgba(10,14,26,0.86) 82%)",
                    }}
                  />
                  {takePreview.runEffect === "BRIDGE" ? (
                    <span className="docky-aura-ring-gold" aria-hidden="true" />
                  ) : takePreview.connected ? (
                    <span className="docky-aura-ring-emerald" aria-hidden="true" />
                  ) : null}

                  <div className="relative z-10 flex items-center justify-between">
                    <span className="rounded-lg border border-amber-200/50 bg-slate-950/75 px-2 py-0.5 text-xs font-black text-amber-200">
                      #{currentCard ?? "-"}
                    </span>
                    <span className="text-[10px] font-black uppercase tracking-wider text-amber-300/90">
                      VAULT
                    </span>
                  </div>

                  <div className="relative z-10 flex flex-col items-center justify-center">
                    <span className="font-serif text-5xl font-black tracking-tight text-amber-50 drop-shadow-[0_4px_14px_rgba(0,0,0,0.9)] sm:text-6xl">
                      {currentCard ?? "?"}
                    </span>
                    <span className="mt-1 rounded-full bg-slate-950/75 px-2.5 py-0.5 text-[10px] font-black text-amber-200">
                      {takePreview.runEffect === "BRIDGE"
                        ? "브릿지 찬스!"
                        : takePreview.connected
                          ? "연속 연결 가능"
                          : `벌점 ${currentCard ?? 0}점`}
                    </span>
                  </div>

                  <div className="relative z-10 flex items-center justify-between text-[10px] font-black text-amber-200/85">
                    <span>NO THANKS</span>
                    <span>#{currentCard ?? "-"}</span>
                  </div>
                </div>
              </div>

              {/* Tactical Live Take Simulator Pill (탭 시 상세 분석 시트 오픈) */}
              {takePreview.valid && (
                <button
                  type="button"
                  onClick={() => setImpactOpen(true)}
                  className={`mt-3 flex max-w-full flex-wrap items-center justify-center gap-1.5 rounded-2xl border px-3 py-1.5 text-center text-xs font-black shadow-sm transition hover:brightness-105 ${
                    takePreview.runEffect === "BRIDGE"
                      ? "border-amber-400 bg-amber-100/95 text-amber-950 dark:border-amber-400/70 dark:bg-amber-950/90 dark:text-amber-200"
                      : takePreview.connected
                        ? "border-emerald-400 bg-emerald-100/95 text-emerald-950 dark:border-emerald-400/60 dark:bg-emerald-950/90 dark:text-emerald-200"
                        : takePreview.netDelta <= 4
                          ? "border-sky-300 bg-sky-50/95 text-sky-950 dark:border-sky-400/50 dark:bg-sky-950/85 dark:text-sky-200"
                          : "border-rose-300 bg-rose-50/95 text-rose-950 dark:border-rose-400/50 dark:bg-rose-950/85 dark:text-rose-200"
                  }`}
                >
                  <span>내 기준 수령 시:</span>
                  <span>{takePreview.label}</span>
                  <span className="rounded-full bg-black/15 px-1.5 py-0.5 text-[10px]">상세</span>
                </button>
              )}
            </div>

            {/* Right: Minted Brass Pot Medallion + Controls */}
            <div className="flex flex-col gap-3">
              <div
                key={`pot-${potPulseKey}`}
                className="nt-pot-pulse relative overflow-hidden rounded-3xl border border-amber-300/80 bg-white/85 p-3.5 shadow-inner dark:border-amber-400/35 dark:bg-slate-950/75"
              >
                <div className="flex items-center justify-between gap-2">
                  <div>
                    <div className="text-[11px] font-black uppercase tracking-wide text-amber-700 dark:text-amber-300">
                      테이블 황동 칩 팟
                    </div>
                    <div className="mt-0.5 text-2xl font-black tabular-nums text-ink">
                      {potChips}
                      <span className="ml-1 text-sm font-extrabold text-amber-600 dark:text-amber-400">칩</span>
                    </div>
                  </div>
                  <div className="text-right">
                    <div className="text-[11px] font-bold text-ink-muted">내 보유 칩</div>
                    <div
                      className={`mt-0.5 text-lg font-black tabular-nums ${
                        Number(mePlayer?.chips || 0) <= 1
                          ? "text-rose-600 dark:text-rose-400"
                          : "text-amber-700 dark:text-amber-300"
                      }`}
                    >
                      {mePlayer?.chips ?? 0}칩
                    </div>
                  </div>
                </div>

                {/* Responsive Clipped-Safe Organic Brass Chip Mound */}
                <div className="relative mt-2 h-16 w-full overflow-hidden rounded-2xl border border-amber-200/70 bg-amber-50/60 dark:border-amber-500/20 dark:bg-slate-900/70 sm:h-28">
                  {potChips === 0 ? (
                    <div className="flex h-full items-center justify-center text-xs font-bold text-ink-muted">
                      아직 올라간 칩이 없습니다
                    </div>
                  ) : (
                    <>
                      {potTokens.map((chip) => (
                        <NoThanksChipToken
                          key={chip.id}
                          className="absolute h-10 w-10 -translate-x-1/2 -translate-y-1/2 sm:h-11 sm:w-11"
                          style={{
                            left: `${chip.leftPct}%`,
                            top: `${chip.topPct}%`,
                            zIndex: chip.zIndex,
                          }}
                        />
                      ))}
                      {potChips > 18 && (
                        <span className="absolute bottom-1.5 right-2 z-30 rounded-full bg-amber-600 px-2 py-0.5 text-[10px] font-black text-white shadow">
                          +{potChips - 18}
                        </span>
                      )}
                    </>
                  )}
                </div>

                {/* Opponent Adjacency Warning */}
                {oppAdjacency.length > 0 && (
                  <div className="mt-2 flex flex-wrap items-center gap-1.5 rounded-xl border border-amber-300/70 bg-amber-50/90 px-2.5 py-1.5 text-[11px] font-bold text-amber-900 dark:border-amber-400/35 dark:bg-amber-950/60 dark:text-amber-200">
                    <ShieldAlert className="h-3.5 w-3.5 shrink-0" />
                    <span>
                      연속 노림 상대:{" "}
                      {oppAdjacency.map((o) => `${o.nickname}${o.bridge ? "(브릿지!)" : ""}`).join(", ")}
                    </span>
                  </div>
                )}
                {nt3D.is3D && takePreview.valid && (
                  <button
                    type="button"
                    onClick={() => setImpactOpen(true)}
                    className="mt-2 inline-flex w-full items-center justify-center gap-1.5 rounded-xl border border-amber-300/60 bg-amber-500/15 px-3 py-1.5 text-xs font-black text-amber-900 dark:text-amber-200"
                  >
                    <span>내 기준 수령 시: {takePreview.label}</span>
                    <span className="rounded-full bg-black/15 px-1.5 py-0.5 text-[10px]">상세</span>
                  </button>
                )}
              </div>

              {/* Primary Tactile Action Buttons (데스크톱 인라인, 모바일은 하단 영구 고정 독) */}
              <div className="hidden grid-cols-2 gap-2.5 xl:grid">
                <button
                  type="button"
                  data-smoke="no-thanks-pass-action"
                  disabled={!canPass || submittingAction}
                  onClick={onPass}
                  className={`flex min-h-14 flex-col items-center justify-center rounded-2xl border px-3 py-2 text-center transition active:scale-[0.98] ${
                    canPass && !submittingAction
                      ? "border-amber-400 bg-gradient-to-b from-amber-400 to-amber-500 text-slate-950 shadow-md hover:brightness-105"
                      : "cursor-not-allowed border-line bg-control/80 text-ink-muted opacity-65"
                  }`}
                >
                  <span className="text-sm font-black">칩 내고 넘기기</span>
                  <span className="text-[11px] font-bold opacity-85">
                    {mustTake ? "칩 없음 · 불가" : `칩 -1 (남은 ${Math.max(0, (mePlayer?.chips ?? 0) - 1)}개)`}
                  </span>
                </button>
                <button
                  type="button"
                  data-smoke="no-thanks-take-action"
                  disabled={!canTake || submittingAction}
                  onClick={onTake}
                  className={`flex min-h-14 flex-col items-center justify-center rounded-2xl border px-3 py-2 text-center transition active:scale-[0.98] ${
                    canTake && !submittingAction
                      ? mustTake
                        ? "border-rose-400 bg-gradient-to-b from-rose-500 to-rose-600 text-white shadow-md hover:brightness-105"
                        : takePreview.connected || takePreview.netDelta <= 0
                          ? "border-emerald-400 bg-gradient-to-b from-emerald-500 to-emerald-600 text-white shadow-md hover:brightness-105"
                          : "border-slate-700 bg-slate-900 text-white shadow-md hover:bg-slate-800 dark:border-slate-500 dark:bg-slate-100 dark:text-slate-950"
                      : "cursor-not-allowed border-line bg-control/80 text-ink-muted opacity-65"
                  }`}
                >
                  <span className="text-sm font-black">
                    {mustTake ? "강제 수령 (칩 0)" : "카드 + 팟 받기"}
                  </span>
                  <span className="text-[11px] font-bold opacity-90">
                    {takePreview.valid
                      ? `순 ${takePreview.netDelta > 0 ? `+${takePreview.netDelta}` : takePreview.netDelta}점 · +${potChips}칩`
                      : "카드 수령"}
                  </span>
                </button>
              </div>
            </div>
          </div>
          </div>
        )}

        {/* Recent Table Action Feed */}
        {recentLogs.length > 0 && (
          <div className="mt-3 flex flex-wrap items-center gap-1.5 border-t border-amber-300/40 pt-2.5 dark:border-amber-500/20">
            <span className="text-[10px] font-black uppercase tracking-wider text-ink-muted">최근 기록</span>
            {recentLogs.map((item) => {
              const isTake = String(item.actionType || "").includes("TAKE");
              return (
                <span
                  key={item.actionSeq}
                  className={`inline-flex items-center gap-1 rounded-full border px-2 py-0.5 text-[11px] font-bold ${
                    isTake
                      ? "border-emerald-300/70 bg-emerald-50/90 text-emerald-900 dark:border-emerald-500/35 dark:bg-emerald-950/60 dark:text-emerald-200"
                      : "border-amber-300/60 bg-white/85 text-ink dark:border-amber-500/25 dark:bg-slate-900/80"
                  }`}
                >
                  <span>{item.actorNickname}</span>
                  <span>
                    {isTake
                      ? `${item.card}번 수령${item.potChips ? `(+${item.potChips}칩)` : ""}`
                      : `칩 +1 (${item.card}번)`}
                  </span>
                </span>
              );
            })}
          </div>
        )}
      </div>

      <GameActionSheet
        open={impactOpen}
        onClose={() => setImpactOpen(false)}
        title={`#${currentCard ?? "-"}번 카드 수령 시뮬레이션`}
        subtitle="연속 구간 연결과 황동 칩 차감을 합산한 순 점수 변화입니다."
        maxWidthClass="sm:max-w-md"
      >
        <div className="space-y-3 text-xs font-bold">
          <div className="grid grid-cols-2 gap-2">
            <div className="rounded-xl border border-line bg-control p-3">
              <div className="text-[10px] text-ink-muted">카드 벌점 / 연속 효과</div>
              <div className="mt-1 text-base font-black text-ink">
                {takePreview.runEffect === "BRIDGE" ? "브릿지 연결!" : takePreview.connected ? "연속 구간 확장" : `+${currentCard ?? 0}점`}
              </div>
            </div>
            <div className="rounded-xl border border-line bg-control p-3">
              <div className="text-[10px] text-ink-muted">획득 황동 칩</div>
              <div className="mt-1 text-base font-black text-amber-600 dark:text-amber-300">+{potChips}칩 (-{potChips}점)</div>
            </div>
          </div>
          <div className="rounded-xl border border-emerald-400/40 bg-emerald-500/10 p-3 text-center text-sm font-black text-ink">
            순 점수 변화: {takePreview.netDelta > 0 ? `+${takePreview.netDelta}` : takePreview.netDelta}점 ({takePreview.label})
          </div>
        </div>
      </GameActionSheet>
      <GameBottomActionDock
        id="no-thanks-mobile-dock"
        visible={!isFinished}
        tone={mustTake ? "danger" : isMyTurn ? "amber" : "default"}
        dataSmoke="no-thanks-mobile-action-dock"
        statusSlot={
          <div className="flex min-w-0 flex-1 items-center gap-1.5 overflow-hidden">
            <span className="shrink-0 whitespace-nowrap rounded-full bg-amber-500/20 px-2 py-0.5 text-[10px] font-black text-amber-800 dark:text-amber-300">
              #{currentCard ?? "-"} · 팟 {potChips}칩
            </span>
            <span className="truncate text-[11px] font-black text-ink-muted">
              내 칩 {mePlayer?.chips ?? 0}개{takePreview.valid ? ` · 순 ${takePreview.netDelta > 0 ? `+${takePreview.netDelta}` : takePreview.netDelta}점` : ""}
            </span>
          </div>
        }
      >
        <div className="grid grid-cols-2 gap-2">
          <button
            type="button"
            disabled={!canPass || submittingAction}
            onClick={onPass}
            className={`min-h-12 rounded-xl border px-2.5 text-xs font-black transition active:scale-[0.98] touch-manipulation ${
              canPass && !submittingAction
                ? "border-amber-400 bg-gradient-to-b from-amber-400 to-amber-500 text-slate-950 shadow-sm"
                : "cursor-not-allowed border-line bg-control text-ink-muted opacity-55"
            }`}
          >
            {mustTake ? "칩 없음 (불가)" : "칩 내고 넘기기 (-1)"}
          </button>
          <button
            type="button"
            disabled={!canTake || submittingAction}
            onClick={onTake}
            className={`min-h-12 rounded-xl border px-2.5 text-xs font-black transition active:scale-[0.98] touch-manipulation ${
              canTake && !submittingAction
                ? mustTake
                  ? "border-rose-400 bg-rose-600 text-white shadow-sm"
                  : takePreview.connected || takePreview.netDelta <= 0
                    ? "border-emerald-400 bg-emerald-600 text-white shadow-sm"
                    : "border-slate-700 bg-slate-900 text-white dark:bg-slate-100 dark:text-slate-950"
                : "cursor-not-allowed border-line bg-control text-ink-muted opacity-55"
            }`}
          >
            {mustTake ? "강제 수령" : `카드 + ${potChips}칩 받기`}
          </button>
        </div>
      </GameBottomActionDock>
      <GameBottomDockSpacer />
    </div>
  );
};

export default NoThanksVaultStage;

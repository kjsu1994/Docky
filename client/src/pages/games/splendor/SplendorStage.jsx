import React, { useEffect, useMemo, useRef, useState } from "react";
import { detectDarkTheme } from "../../../game-motion/motionTokens";
import { GamePhaseBanner } from "../../../game-motion";
import { GameBottomActionDock, GameBottomDockSpacer } from "../../../components/game-shell/index.js";
import { playFoleySound } from "../../../hooks/useGameSound";
import { ALL_GEMS, GEM_META, GemCutIcon, STANDARD_GEMS } from "./splendorPalette";
import {
  canAddGemToDraft,
  evaluateCardPurchase,
  totalTokensOf,
  validateGemDraft,
} from "./splendorRulesPreview";
import SplendorGemCoin3D from "./SplendorGemCoin3D";
import SplendorCard3D, { SplendorDeckCard } from "./SplendorCard3D";
import SplendorNobleTile from "./SplendorNobleTile";
import SplendorFxCanvas from "./SplendorFxCanvas";
import {
  CardInspectSheet,
  ChooseNobleSheet,
  OpponentVaultSheet,
  ReturnTokensSheet,
} from "./SplendorActionSheet";
import { useSplendorChoreography } from "./useSplendorChoreography";

/**
 * 스플렌더 Renaissance Atelier 메인 보드 스테이지.
 * 여백(Padding/Gap), 3x4 카드 그리드, 고정 HUD 헤더, 모달/바텀 시트, 빈 화면 안내,
 * 3D 틸트 카드 & 3D 보석 스택, DOM-앵커 보석 FX 캔버스를 통합한다.
 */
export default function SplendorStage({
  state,
  mySeatNo,
  seatLabel,
  busy = false,
  onAction,
}) {
  const stageRef = useRef(null);
  const fxRef = useRef(null);
  const [dark, setDark] = useState(() => detectDarkTheme());

  useEffect(() => {
    if (typeof document === "undefined") return undefined;
    const sync = () => setDark(detectDarkTheme());
    const obs = new MutationObserver(sync);
    obs.observe(document.documentElement, { attributes: true, attributeFilter: ["data-theme", "class"] });
    return () => obs.disconnect();
  }, []);

  const [gemDraft, setGemDraft] = useState({});
  const [inspectCard, setInspectCard] = useState(null);
  const [inspectReserved, setInspectReserved] = useState(false);
  const [inspectOpponent, setInspectOpponent] = useState(null);

  const {
    speed,
    toggleSpeed,
    banner,
    clearBanner,
    newlyRevealedIds,
  } = useSplendorChoreography({ state, mySeatNo, fxRef });

  const players = state?.players || [];
  const activeSeatNo = Number(state?.active_seat_no ?? state?.activeSeatNo ?? 0);
  const phase = state?.phase || "ACTION";
  const targetPoints = Number(state?.target_points ?? state?.targetPoints ?? 15);
  const finalRound = Boolean(state?.final_round_triggered ?? state?.finalRoundTriggered);
  const pendingReturnCount = Number(state?.pending_return_count ?? state?.pendingReturnCount ?? 0);
  const pendingNobleIds = state?.pending_noble_ids || state?.pendingNobleIds || [];
  const bank = state?.bank || {};
  const market = state?.market || {};
  const deckCounts = state?.deck_counts || state?.deckCounts || {};
  const nobles = state?.nobles || [];
  const lastEvent = state?.last_event || state?.lastEvent;

  const isMyTurn = Number(mySeatNo) > 0 && activeSeatNo === Number(mySeatNo) && phase !== "FINISHED";
  const canDoMainAction = isMyTurn && phase === "ACTION" && !busy;

  const myPlayer = useMemo(
    () => players.find((p) => Number(p.seat_no ?? p.seatNo) === Number(mySeatNo)) || players[0],
    [players, mySeatNo]
  );

  const myReservedCards = myPlayer?.reserved_cards || myPlayer?.reservedCards || [];
  const myTokensTotal = totalTokensOf(myPlayer?.tokens);
  const canReserveMore = myReservedCards.length < 3;

  const draftCheck = useMemo(() => validateGemDraft(gemDraft, bank), [gemDraft, bank]);

  // 카드별 구매 가능성 캐시
  const cardEvalMap = useMemo(() => {
    const map = new Map();
    [1, 2, 3].forEach((tier) => {
      (market[String(tier)] || []).forEach((card) => {
        if (card?.id) map.set(card.id, evaluateCardPurchase(myPlayer, card, nobles));
      });
    });
    myReservedCards.forEach((rc) => {
      if (rc?.card?.id) map.set(rc.card.id, evaluateCardPurchase(myPlayer, rc.card, nobles));
    });
    return map;
  }, [market, myReservedCards, myPlayer, nobles]);

  const handleBankGemClick = (gem) => {
    if (!canDoMainAction || gem === "GOLD") return;
    if (canAddGemToDraft(gemDraft, gem, bank)) {
      const nextCount = Object.values(gemDraft).reduce((a, b) => a + b, 0);
      playFoleySound("gemClink", { pitchIndex: nextCount });
      setGemDraft((prev) => ({ ...prev, [gem]: Number(prev[gem] || 0) + 1 }));
    } else if (Number(gemDraft[gem] || 0) > 0) {
      handleBankGemDecrement(gem);
    }
  };

  const handleBankGemDecrement = (gem) => {
    setGemDraft((prev) => {
      const cur = Number(prev[gem] || 0);
      if (cur <= 1) {
        const copy = { ...prev };
        delete copy[gem];
        return copy;
      }
      return { ...prev, [gem]: cur - 1 };
    });
  };

  const handleConfirmTakeGems = async () => {
    if (!canDoMainAction || !draftCheck.valid) return;
    const payload = { actionType: "TAKE_GEMS", resources: gemDraft };
    setGemDraft({});
    await onAction?.(payload);
  };

  const handleBuyCard = async (card) => {
    if (!canDoMainAction || !card?.id) return;
    setInspectCard(null);
    setGemDraft({});
    await onAction?.({ actionType: "BUY_CARD", pieceCode: card.id });
  };

  const handleReserveOpenCard = async (card) => {
    if (!canDoMainAction || !canReserveMore || !card?.id) return;
    setInspectCard(null);
    setGemDraft({});
    await onAction?.({ actionType: "RESERVE_CARD", pieceCode: card.id });
  };

  const handleBlindReserve = async (tier) => {
    if (!canDoMainAction || !canReserveMore) return;
    setGemDraft({});
    await onAction?.({ actionType: "RESERVE_CARD", diceCount: tier });
  };

  const handleReturnTokens = async (resources) => {
    if (!isMyTurn || phase !== "RETURN_TOKENS" || busy) return;
    await onAction?.({ actionType: "RETURN_TOKENS", resources });
  };

  const handleChooseNoble = async (nobleId) => {
    if (!isMyTurn || phase !== "CHOOSE_NOBLE" || busy) return;
    await onAction?.({ actionType: "CHOOSE_NOBLE", pieceCode: nobleId });
  };

  const pendingNobles = useMemo(
    () => nobles.filter((n) => pendingNobleIds.includes(n.id)),
    [nobles, pendingNobleIds]
  );

  const matBg = dark
    ? "url('/images/splendor/atelier-dark.jpg')"
    : "url('/images/splendor/atelier-light.jpg')";

  const surfaceCard = dark
    ? "border-amber-200/18 bg-slate-950/72 text-slate-100 backdrop-blur-md"
    : "border-stone-300/80 bg-white/86 text-slate-900 backdrop-blur-md";

  return (
    <div
      ref={stageRef}
      className={`relative overflow-hidden rounded-3xl border shadow-2xl transition-colors ${
        dark ? "border-amber-300/25 bg-slate-950" : "border-amber-700/20 bg-stone-100"
      } ${isMyTurn ? "game-turn-spotlight" : ""}`}
      style={{
        backgroundImage: matBg,
        backgroundSize: "cover",
        backgroundPosition: "center",
      }}
    >
      {/* DOM-앵커 보석 파티클 & 포물선 비행 캔버스 */}
      <SplendorFxCanvas ref={fxRef} containerRef={stageRef} />

      {/* 은은한 아틀리에 황금 부유 먼지 입자 (경량 GPU 전용) */}
      <div aria-hidden="true" className="pointer-events-none absolute inset-0 z-[5] overflow-hidden">
        {[
          { left: "12%", top: "24%", delay: "0s", size: 4 },
          { left: "34%", top: "62%", delay: "1.8s", size: 3 },
          { left: "58%", top: "30%", delay: "3.1s", size: 4 },
          { left: "78%", top: "48%", delay: "0.9s", size: 3 },
          { left: "88%", top: "74%", delay: "2.6s", size: 4 },
          { left: "22%", top: "82%", delay: "4.2s", size: 3 },
        ].map((mote, i) => (
          <span
            key={i}
            className="splendor-ambient-mote absolute rounded-full bg-amber-300/75 shadow-[0_0_8px_rgba(251,191,36,0.9)]"
            style={{
              left: mote.left,
              top: mote.top,
              width: `${mote.size}px`,
              height: `${mote.size}px`,
              animationDelay: mote.delay,
            }}
          />
        ))}
      </div>

      {/* 시네마틱 이벤트 배너 (귀족 방문 / 마지막 라운드 / 종료) */}
      <GamePhaseBanner
        signal={banner?.key || ""}
        tone={banner?.tone === "rose" ? "danger" : (banner?.tone || "gold")}
        title={banner?.title || ""}
        subtitle={banner?.subtitle || ""}
        durationMs={Math.round(2400 / speed)}
      />

      {/* 1. 고정 상단 HUD 헤더 (Sticky Header) */}
      <header
        data-fx-anchor="hud-score"
        className={`sticky top-0 z-20 flex flex-wrap items-center justify-between gap-3 border-b px-4 py-3 sm:px-6 ${
          dark
            ? "border-amber-200/20 bg-slate-950/88 text-slate-100 backdrop-blur-md"
            : "border-stone-300/90 bg-white/92 text-slate-900 backdrop-blur-md"
        }`}
      >
        <div className="flex flex-wrap items-center gap-2.5">
          <span
            className={`inline-flex items-center gap-1.5 rounded-full px-3 py-1 text-xs font-black tracking-tight shadow-sm ${
              phase === "FINISHED"
                ? "bg-amber-400 text-slate-950"
                : isMyTurn
                  ? "bg-emerald-400 text-slate-950"
                  : dark
                    ? "bg-slate-800 text-slate-200"
                    : "bg-stone-200 text-slate-700"
            }`}
          >
            <span
              className={`h-2 w-2 rounded-full ${
                isMyTurn ? "animate-pulse bg-slate-950" : "bg-amber-400"
              }`}
            />
            {phase === "FINISHED"
              ? "게임 종료"
              : isMyTurn
                ? phase === "RETURN_TOKENS"
                  ? `토큰 ${pendingReturnCount}개 반납`
                  : phase === "CHOOSE_NOBLE"
                    ? "귀족 선택"
                    : "내 차례"
                : `${seatLabel?.(activeSeatNo) || `${activeSeatNo}번`} 차례`}
          </span>

          <span
            className={`rounded-full border px-2.5 py-1 text-xs font-bold tabular-nums ${
              dark ? "border-amber-300/30 bg-amber-500/10 text-amber-200" : "border-amber-300 bg-amber-50 text-amber-900"
            }`}
          >
            목표 {targetPoints}점 · {state?.round_no ?? state?.roundNo ?? 1}라운드
          </span>

          {finalRound && phase !== "FINISHED" && (
            <span className="rounded-full bg-rose-500 px-2.5 py-1 text-xs font-black text-white shadow">
              마지막 라운드
            </span>
          )}
        </div>

        <div className="flex items-center gap-2">
          {lastEvent?.message && (
            <span
              className={`hidden md:inline-block max-w-xs truncate text-xs font-medium ${
                dark ? "text-slate-300" : "text-slate-600"
              }`}
              title={lastEvent.message}
            >
              {lastEvent.message}
            </span>
          )}
          <button
            type="button"
            onClick={toggleSpeed}
            className={`rounded-xl border px-2.5 py-1 text-xs font-bold transition ${
              dark
                ? "border-white/15 bg-white/10 text-amber-200 hover:bg-white/20"
                : "border-stone-300 bg-stone-100 text-slate-700 hover:bg-stone-200"
            }`}
            title="연출 애니메이션 속도 전환"
          >
            연출 {speed}x
          </button>
        </div>
      </header>

      {/* 메인 아틀리에 본문 (넉넉한 패딩과 카드 간격) */}
      <div className="relative z-10 space-y-5 sm:space-y-6 p-4 sm:p-6 pb-24 sm:pb-6">
        {/* 2. 플레이어 현황 & 승점 레이스 바 */}
        <section aria-label="플레이어 점수 현황" className="grid grid-cols-2 lg:grid-cols-4 gap-3">
          {players.map((p) => {
            const seat = Number(p.seat_no ?? p.seatNo);
            const isMe = seat === Number(mySeatNo);
            const isActive = seat === activeSeatNo && phase !== "FINISHED";
            const label = seatLabel?.(seat) || `${seat}번 플레이어`;
            const pct = Math.min(100, Math.round((Number(p.prestige || 0) / Math.max(1, targetPoints)) * 100));
            const tokTotal = totalTokensOf(p.tokens);
            const reservedLen = (p.reserved_cards || p.reservedCards || []).length;

            return (
              <button
                key={seat}
                type="button"
                data-fx-anchor={isMe ? "seat-me-pill" : `seat-${seat}`}
                onClick={() => !isMe && setInspectOpponent({ player: p, label })}
                className={`relative flex flex-col gap-2 rounded-2xl border p-3.5 text-left transition ${surfaceCard} ${
                  isActive
                    ? "ring-2 ring-amber-400 shadow-lg"
                    : p.winner
                      ? "ring-2 ring-emerald-400"
                      : ""
                } ${!isMe ? "cursor-pointer hover:-translate-y-0.5" : "cursor-default"}`}
              >
                <div className="flex items-center justify-between gap-2">
                  <div className="min-w-0">
                    <div className="flex items-center gap-1.5">
                      <span className="truncate text-xs sm:text-sm font-extrabold">{label}</span>
                      {isMe && (
                        <span className="rounded bg-emerald-500/20 px-1.5 py-0.5 text-[10px] font-bold text-emerald-400">
                          나
                        </span>
                      )}
                      {p.winner && (
                        <span className="rounded bg-amber-400 px-1.5 py-0.5 text-[10px] font-black text-slate-950">
                          우승
                        </span>
                      )}
                    </div>
                    <div className={`mt-0.5 text-[11px] ${dark ? "text-slate-400" : "text-slate-500"}`}>
                      카드 {p.purchased_count ?? p.purchasedCount ?? 0} · 토큰 {tokTotal}/10 · 예약 {reservedLen}/3
                    </div>
                  </div>
                  <div className="shrink-0 whitespace-nowrap text-right">
                    <span className="font-serif text-xl sm:text-2xl font-black tabular-nums text-amber-400">
                      {p.prestige}
                    </span>
                    <span className="text-[11px] opacity-65">/{targetPoints}</span>
                  </div>
                </div>

                {/* 승점 진행 막대 */}
                <div className={`h-1.5 w-full overflow-hidden rounded-full ${dark ? "bg-white/10" : "bg-stone-200"}`}>
                  <div
                    className="h-full rounded-full bg-gradient-to-r from-amber-400 to-emerald-400 transition-all duration-500"
                    style={{ width: `${pct}%` }}
                  />
                </div>

                {/* 보너스 요약 미니 칩 */}
                <div className="flex flex-wrap items-center gap-1">
                  {STANDARD_GEMS.map((g) => {
                    const b = Number(p.bonuses?.[g] || 0);
                    const t = Number(p.tokens?.[g] || 0);
                    if (b === 0 && t === 0) return null;
                    return (
                      <span
                        key={g}
                        className={`inline-flex items-center gap-0.5 rounded-md border px-1.5 py-0.5 text-[10px] font-bold tabular-nums ${
                          dark ? "border-white/10 bg-black/30" : "border-stone-200 bg-stone-50"
                        }`}
                      >
                        <GemCutIcon gem={g} size={11} />
                        <span>{b > 0 ? `+${b}` : ""}</span>
                        {t > 0 && <span className="opacity-70">({t})</span>}
                      </span>
                    );
                  })}
                  {Number(p.tokens?.GOLD || 0) > 0 && (
                    <span className="inline-flex items-center gap-0.5 rounded-md border border-amber-400/40 bg-amber-500/15 px-1.5 py-0.5 text-[10px] font-bold text-amber-400">
                      <GemCutIcon gem="GOLD" size={11} />
                      <span>{p.tokens.GOLD}</span>
                    </span>
                  )}
                </div>
              </button>
            );
          })}
        </section>

        {/* 3. 귀족 갤러리 (Noble Gallery) */}
        <section aria-label="귀족 타일" className={`rounded-2xl border p-4 ${surfaceCard}`}>
          <div className="mb-3 flex items-center justify-between gap-2">
            <div>
              <h3 className="text-sm font-extrabold tracking-tight">귀족 후원자 (+3점)</h3>
              <p className={`text-[11px] ${dark ? "text-slate-400" : "text-slate-500"}`}>
                영구 보너스 조건 달성 시 턴 종료와 함께 자동 방문합니다.
              </p>
            </div>
            <span className="shrink-0 whitespace-nowrap text-xs font-bold tabular-nums opacity-70">
              {nobles.length}명 대기
            </span>
          </div>

          {nobles.length === 0 ? (
            <div className="rounded-xl border border-dashed border-amber-300/30 p-4 text-center text-xs opacity-70">
              모든 귀족이 아틀리에를 방문했습니다.
            </div>
          ) : (
            <div className="tabletop-scroll-rail flex gap-3 overflow-x-auto pb-1">
              {nobles.map((noble) => (
                <SplendorNobleTile
                  key={noble.id}
                  noble={noble}
                  playerBonuses={myPlayer?.bonuses}
                  dark={dark}
                />
              ))}
            </div>
          )}
        </section>

        {/* 4. 메인 보드 그리드: 좌측 3단계×4열 개발 카드 마켓 + 우측 3D 보석 은행 */}
        <div className="grid grid-cols-1 xl:grid-cols-12 gap-5 items-start">
          {/* 개발 카드 마켓 (3-Tier × 4-Col Card Grid) */}
          <section
            aria-label="개발 카드 마켓"
            className="xl:col-span-9 space-y-3.5"
          >
            {[3, 2, 1].map((tier) => {
              const row = market[String(tier)] || [];
              const remaining = Number(deckCounts[String(tier)] || 0);
              return (
                <div key={tier} className="grid grid-cols-2 sm:grid-cols-5 gap-3">
                  {/* 덱 뒷면 카드 (비공개 예약) */}
                  <div className="col-span-2 sm:col-span-1">
                    <SplendorDeckCard
                      tier={tier}
                      count={remaining}
                      canReserve={canDoMainAction && canReserveMore}
                      onBlindReserve={handleBlindReserve}
                      dark={dark}
                    />
                  </div>

                  {/* 공개 카드 4장 */}
                  {row.map((card) => (
                    <SplendorCard3D
                      key={card.id}
                      card={card}
                      evalInfo={cardEvalMap.get(card.id)}
                      isNew={newlyRevealedIds.has(card.id)}
                      dark={dark}
                      onSelect={(c) => {
                        setInspectReserved(false);
                        setInspectCard(c);
                      }}
                    />
                  ))}
                </div>
              );
            })}
          </section>

          {/* 3D 보석 은행 & 드래프트 트레이 */}
          <aside
            aria-label="보석 은행"
            className={`xl:col-span-3 xl:sticky xl:top-20 rounded-2xl border p-4 sm:p-5 ${surfaceCard}`}
          >
            <div className="flex items-center justify-between gap-2">
              <h3 className="text-sm font-extrabold tracking-tight">보석 은행</h3>
              <span className={`text-[11px] font-bold ${dark ? "text-amber-300" : "text-amber-700"}`}>
                내 토큰 {myTokensTotal}/10
              </span>
            </div>
            <p className={`mt-1 text-[11px] leading-relaxed ${dark ? "text-slate-300" : "text-slate-600"}`}>
              {draftCheck.hint}
            </p>

            {/* 6종 3D 스택 보석 코인 그리드 */}
            <div className="mt-4 grid grid-cols-3 gap-x-2 gap-y-4 justify-items-center">
              {ALL_GEMS.map((gem) => {
                const count = Number(bank[gem] || 0);
                const selectedQty = Number(gemDraft[gem] || 0);
                const isGold = gem === "GOLD";
                const canClick =
                  canDoMainAction
                  && !isGold
                  && (canAddGemToDraft(gemDraft, gem, bank) || selectedQty > 0);
                return (
                  <SplendorGemCoin3D
                    key={gem}
                    gem={gem}
                    count={count}
                    selectedCount={selectedQty}
                    disabled={isGold || !canClick}
                    canDouble={count >= 4}
                    onClick={() => handleBankGemClick(gem)}
                    onDecrement={selectedQty > 0 ? () => handleBankGemDecrement(gem) : undefined}
                    dark={dark}
                  />
                );
              })}
            </div>

            {/* 드래프트 트레이 확정 바 */}
            <div
              className={`mt-5 rounded-2xl border p-3.5 ${
                dark ? "border-white/10 bg-black/30" : "border-stone-200 bg-stone-50"
              }`}
            >
              <div className="flex items-center justify-between text-xs font-bold">
                <span>선택한 보석</span>
                <span className="tabular-nums text-amber-400">{draftCheck.total}개</span>
              </div>

              {draftCheck.total === 0 ? (
                <div className="mt-2 text-[11px] opacity-65">
                  위 보석 코인을 눌러 선택하세요.
                </div>
              ) : (
                <div className="mt-2 flex flex-wrap gap-1.5">
                  {Object.entries(gemDraft).map(([gem, qty]) => (
                    <button
                      key={gem}
                      type="button"
                      onClick={() => handleBankGemDecrement(gem)}
                      className="inline-flex items-center gap-1 rounded-full border border-amber-300/60 bg-amber-400/20 px-2 py-0.5 text-xs font-bold"
                    >
                      <GemCutIcon gem={gem} size={13} />
                      <span>{GEM_META[gem]?.short} ×{qty}</span>
                      <span className="opacity-70">×</span>
                    </button>
                  ))}
                </div>
              )}

              <div className="mt-3 flex gap-2">
                <button
                  type="button"
                  disabled={!canDoMainAction || !draftCheck.valid}
                  onClick={handleConfirmTakeGems}
                  className="flex-1 min-h-[42px] rounded-xl bg-amber-400 px-3 py-2 text-xs font-black text-slate-950 shadow transition hover:bg-amber-300 disabled:cursor-not-allowed disabled:opacity-40"
                >
                  보석 가져오기
                </button>
                {draftCheck.total > 0 && (
                  <button
                    type="button"
                    onClick={() => setGemDraft({})}
                    className={`min-h-[42px] rounded-xl border px-3 py-2 text-xs font-bold ${
                      dark ? "border-white/15 bg-white/10" : "border-stone-300 bg-white"
                    }`}
                  >
                    초기화
                  </button>
                )}
              </div>
            </div>
          </aside>
        </div>

        {/* 5. 내 아틀리에 금고 (My Vault: 보너스·토큰 + 예약 카드 Empty State) */}
        <section
          data-fx-anchor="my-vault"
          aria-label="내 아틀리에 금고"
          className={`rounded-2xl border p-4 sm:p-5 ${surfaceCard}`}
        >
          <div className="flex flex-wrap items-center justify-between gap-2">
            <div>
              <h3 className="text-sm sm:text-base font-extrabold tracking-tight">내 아틀리에 금고</h3>
              <p className={`text-xs ${dark ? "text-slate-400" : "text-slate-500"}`}>
                보유 영구 보너스는 모든 카드 구매 비용에서 자동으로 차감됩니다.
              </p>
            </div>
            <div className="flex items-center gap-2 text-xs font-extrabold tabular-nums">
              <span className="rounded-full bg-amber-400/20 px-3 py-1 text-amber-400">
                승점 {myPlayer?.prestige || 0}점
              </span>
              <span className="rounded-full bg-emerald-500/20 px-3 py-1 text-emerald-400">
                토큰 {myTokensTotal}/10
              </span>
            </div>
          </div>

          {/* 6종 보석별 보유 칩 + 영구 보너스 카드 */}
          <div className="mt-4 grid grid-cols-3 sm:grid-cols-6 gap-2.5">
            {ALL_GEMS.map((gem) => {
              const gm = GEM_META[gem];
              const tok = Number(myPlayer?.tokens?.[gem] || 0);
              const bon = gem === "GOLD" ? null : Number(myPlayer?.bonuses?.[gem] || 0);
              return (
                <div
                  key={gem}
                  className={`flex flex-col items-center rounded-2xl border p-3 transition ${
                    dark ? "border-white/12 bg-slate-900/75" : "border-stone-200 bg-stone-50"
                  }`}
                >
                  <div className="flex items-center gap-1.5">
                    <GemCutIcon gem={gem} size={18} />
                    <span className="text-xs font-bold">{gm.short}</span>
                  </div>
                  <div className="mt-2 flex items-baseline gap-2 tabular-nums">
                    <span className="text-lg font-black">{tok}</span>
                    <span className="text-[10px] opacity-65">칩</span>
                  </div>
                  {bon !== null ? (
                    <span
                      className={`mt-1 rounded-full px-2 py-0.5 text-[10px] font-extrabold ${
                        bon > 0
                          ? "bg-emerald-500/20 text-emerald-400"
                          : dark
                            ? "bg-white/5 text-slate-500"
                            : "bg-stone-200/70 text-slate-500"
                      }`}
                    >
                      보너스 +{bon}
                    </span>
                  ) : (
                    <span className="mt-1 rounded-full bg-amber-500/20 px-2 py-0.5 text-[10px] font-extrabold text-amber-400">
                      만능 조커
                    </span>
                  )}
                </div>
              );
            })}
          </div>

          {/* 내 예약 카드 (최대 3장 · 빈 화면 안내 Empty State 포함) */}
          <div className="mt-5">
            <div className="mb-2.5 flex items-center justify-between">
              <span className="text-xs font-extrabold uppercase tracking-wider opacity-75">
                내 예약 카드 ({myReservedCards.length}/3)
              </span>
              <span className="text-[11px] opacity-65">예약한 카드는 나만 구매할 수 있습니다</span>
            </div>

            {myReservedCards.length === 0 ? (
              <div
                className={`flex flex-col items-center justify-center rounded-2xl border border-dashed px-4 py-6 text-center ${
                  dark ? "border-amber-200/20 bg-black/20" : "border-stone-300 bg-stone-50/70"
                }`}
              >
                <div className="text-sm font-bold">아직 예약한 개발 카드가 없습니다</div>
                <p className={`mt-1 max-w-md text-xs ${dark ? "text-slate-400" : "text-slate-500"}`}>
                  탐나는 마켓 카드를 눌러 예약하거나 덱 뒷면을 누르면 황금 조커 토큰 1개와 함께 최대 3장까지 확보할 수 있습니다.
                </p>
              </div>
            ) : (
              <div className="grid grid-cols-1 sm:grid-cols-3 gap-3">
                {myReservedCards.map((rc, idx) =>
                  rc?.card ? (
                    <SplendorCard3D
                      key={rc.card.id || idx}
                      card={rc.card}
                      evalInfo={cardEvalMap.get(rc.card.id)}
                      isReserved
                      dark={dark}
                      onSelect={(c) => {
                        setInspectReserved(true);
                        setInspectCard(c);
                      }}
                    />
                  ) : null
                )}
              </div>
            )}
          </div>
        </section>
      </div>

      {/* 모바일 전용 영구 하단 고정 엄지 독 (항상 승점/토큰 상태 + 드래프트 즉시 확정) */}
      <GameBottomActionDock
        id="splendor-mobile-dock"
        visible={phase !== "FINISHED"}
        tone={draftCheck.total > 0 ? "amber" : isMyTurn ? "turn" : "default"}
        dataSmoke="splendor-mobile-action-dock"
        statusSlot={
          <div className="flex min-w-0 flex-1 items-center gap-1.5 overflow-hidden">
            <span className="shrink-0 whitespace-nowrap rounded-full bg-amber-500/20 px-2 py-0.5 text-[10px] font-black text-amber-700 dark:text-amber-300">
              승점 {myPlayer?.prestige || 0}/{targetPoints}
            </span>
            <span className="shrink-0 whitespace-nowrap rounded-full bg-control px-2 py-0.5 text-[10px] font-black text-ink-muted">
              토큰 {myTokensTotal}/10
            </span>
            <span className="truncate text-[11px] font-black text-ink">
              {draftCheck.total > 0
                ? `${draftCheck.total}개 보석 선택됨`
                : isMyTurn
                  ? "내 차례 · 보석/카드 선택"
                  : "상대 차례 대기"}
            </span>
          </div>
        }
      >
        {draftCheck.total > 0 && canDoMainAction ? (
          <div className="flex items-center justify-between gap-2">
            <div className="flex min-w-0 flex-1 items-center gap-1 overflow-x-auto">
              {Object.entries(gemDraft).map(([g, q]) => (
                <span key={g} className="inline-flex shrink-0 items-center gap-1 rounded-full bg-amber-400/20 px-2 py-1 text-xs font-black text-ink">
                  <GemCutIcon gem={g} size={13} />×{q}
                </span>
              ))}
            </div>
            <button
              type="button"
              onClick={() => setGemDraft({})}
              className="min-h-11 shrink-0 rounded-xl border border-line bg-control px-3 text-xs font-black text-ink touch-manipulation"
            >
              취소
            </button>
            <button
              type="button"
              disabled={!draftCheck.valid}
              onClick={handleConfirmTakeGems}
              className="min-h-11 shrink-0 rounded-xl bg-amber-400 px-4 text-xs font-black text-slate-950 shadow-sm disabled:opacity-40 touch-manipulation"
            >
              보석 가져오기
            </button>
          </div>
        ) : (
          <div className="grid grid-cols-2 gap-2">
            <button
              type="button"
              onClick={() => stageRef.current?.querySelector('[data-fx-anchor="splendor-bank"]')?.scrollIntoView({ behavior: "smooth", block: "center" })}
              className="min-h-11 rounded-xl border border-line bg-control px-3 text-xs font-black text-ink transition hover:bg-surface touch-manipulation"
            >
              보석 은행 보기
            </button>
            <button
              type="button"
              onClick={() => stageRef.current?.querySelector('[data-fx-anchor="splendor-market"]')?.scrollIntoView({ behavior: "smooth", block: "start" })}
              className="min-h-11 rounded-xl bg-ink px-3 text-xs font-black text-ink-inverse transition touch-manipulation"
            >
              개발 카드 보기
            </button>
          </div>
        )}
      </GameBottomActionDock>
      <GameBottomDockSpacer />

      {/* 모달 / 바텀 시트들 */}
      <CardInspectSheet
        card={inspectCard}
        evalInfo={inspectCard ? cardEvalMap.get(inspectCard.id) : null}
        isReserved={inspectReserved}
        canAct={canDoMainAction}
        canReserve={canReserveMore}
        goldAvailable={Number(bank.GOLD || 0)}
        busy={busy}
        dark={dark}
        onBuy={handleBuyCard}
        onReserve={handleReserveOpenCard}
        onClose={() => setInspectCard(null)}
      />

      <ReturnTokensSheet
        open={isMyTurn && phase === "RETURN_TOKENS"}
        pendingCount={pendingReturnCount}
        playerTokens={myPlayer?.tokens}
        busy={busy}
        dark={dark}
        onConfirm={handleReturnTokens}
      />

      <ChooseNobleSheet
        open={isMyTurn && phase === "CHOOSE_NOBLE"}
        nobles={pendingNobles}
        playerBonuses={myPlayer?.bonuses}
        busy={busy}
        dark={dark}
        onChoose={handleChooseNoble}
      />

      <OpponentVaultSheet
        player={inspectOpponent?.player}
        label={inspectOpponent?.label}
        dark={dark}
        onClose={() => setInspectOpponent(null)}
      />
    </div>
  );
}

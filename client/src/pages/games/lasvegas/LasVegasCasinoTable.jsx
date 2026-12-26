import { useMemo } from "react";
import { Crown, Flame, Sparkles, Zap } from "lucide-react";
import { CasinoEmptyLaneArt, CasinoTableSign, MoneyCard } from "../../../common/LasVegasVisuals.jsx";
import UserAvatar from "../../../common/UserAvatar.jsx";
import { AnimatedNumber } from "../../../game-motion/index.js";
import { LasVegasColoredDie } from "./LasVegasColoredDie.jsx";
import {
    formatCompactWon,
    getLasVegasPlayerPalette,
    LAS_VEGAS_CASINO_THEMES,
} from "./lasVegasPalette.js";
import { evaluateCasinoStandings, previewBetImpact } from "./lasVegasRulesPreview.js";

const formatWon = (value) => `${Number(value || 0).toLocaleString("ko-KR")}원`;

/**
 * 시네마틱 벨벳 펠트 카지노 테이블 카드.
 * - 좌석별 고대비 컬러 주사위 + 실시간 1위/2위/독식/동점 상쇄 판정 배지
 * - 내 차례 배팅 후보일 때 전술 프리뷰("1위 탈환 +9만", "동점 폭파!") 표시 및 카드 직접 탭 배팅 지원
 * - 기존 스모크 계약(`data-smoke="las-vegas-casino-panel"`, `data-gsap="las-vegas-casino"`, `data-gsap="las-vegas-dice-stack"`) 100% 보존.
 */
export const LasVegasCasinoTable = ({
    casino,
    statePlayers = [],
    myMemberId = null,
    compactMobile = false,
    dimmedByBetChoice = false,
    isHot = false,
    isLastPlaced = false,
    canBetThisCasino = false,
    betDiceCount = 0,
    isHoveredBetFace = false,
    highlightedMemberId = null,
    isSlamming = false,
    isTieShaking = false,
    onBetCasino = null,
    onInspectCasino = null,
}) => {
    const casinoNo = Number(casino?.casinoNo || 0);
    const theme = LAS_VEGAS_CASINO_THEMES[casinoNo] || LAS_VEGAS_CASINO_THEMES[1];
    const standings = useMemo(
        () => evaluateCasinoStandings(casino, statePlayers),
        [casino, statePlayers],
    );
    const betImpact = useMemo(
        () => (canBetThisCasino ? previewBetImpact(casino, myMemberId, betDiceCount, statePlayers) : null),
        [betDiceCount, canBetThisCasino, casino, myMemberId, statePlayers],
    );

    const hasHighlightedPlayer = highlightedMemberId !== null
        && standings.rows.some((r) => Number(r.memberId) === Number(highlightedMemberId));
    const isDimmedByHighlight = (highlightedMemberId !== null && !hasHighlightedPlayer && !canBetThisCasino)
        || (dimmedByBetChoice && !hasHighlightedPlayer);

    const handleCardClick = () => {
        if (canBetThisCasino && typeof onBetCasino === "function") {
            onBetCasino(casinoNo);
            return;
        }
        if (typeof onInspectCasino === "function") {
            onInspectCasino(casinoNo);
        }
    };

    const cardRingClass = isHoveredBetFace
        ? "border-amber-300 ring-4 ring-amber-400/80 scale-[1.02] shadow-[0_18px_42px_-12px_rgba(250,204,21,0.55)]"
        : canBetThisCasino
            ? "lv-marquee-pulse border-amber-300/90 ring-2 ring-amber-400/70 hover:scale-[1.015] cursor-pointer"
            : hasHighlightedPlayer
                ? "border-amber-300 ring-2 ring-amber-400/75 shadow-[0_14px_34px_-12px_rgba(250,204,21,0.45)]"
                : isLastPlaced
                    ? "border-amber-300/85 ring-2 ring-amber-300/60"
                    : standings.hasTieCancellation
                        ? "border-rose-400/60 ring-1 ring-rose-400/40"
                        : `${theme.border} hover:border-white/40`;

    return (
        <article
            data-smoke="las-vegas-casino-panel"
            data-gsap="las-vegas-casino"
            data-casino-no={casinoNo}
            onClick={handleCardClick}
            role={canBetThisCasino ? "button" : undefined}
            tabIndex={canBetThisCasino ? 0 : undefined}
            onKeyDown={(e) => {
                if (canBetThisCasino && (e.key === "Enter" || e.key === " ")) {
                    e.preventDefault();
                    handleCardClick();
                }
            }}
            aria-label={
                canBetThisCasino
                    ? `${casinoNo}번 카지노 ${theme.name}에 주사위 ${betDiceCount}개 바로 배팅 (${betImpact?.label || ""})`
                    : `${casinoNo}번 카지노 ${theme.name} 총 상금 ${formatWon(standings.totalMoney)}`
            }
            className={`docky-card-3d relative flex flex-col justify-between overflow-hidden border bg-gradient-to-br ${theme.felt} text-white shadow-xl transition-all duration-300 ${
                compactMobile
                    ? "min-h-[140px] rounded-xl p-2"
                    : "rounded-2xl p-2.5 sm:rounded-[1.5rem] sm:p-3.5"
            } ${cardRingClass} ${
                isSlamming ? "lv-dice-slam" : ""
            } ${isTieShaking ? "lv-tie-shake" : ""} ${isDimmedByHighlight ? "opacity-50 saturate-75" : "opacity-100"}`}
        >
            {/* 네온 스트립 카지노 건축 배너 일러스트 (고대비 어두운 스크림으로 숫자/지폐 가독성 보장) */}
            <div aria-hidden="true" className={`pointer-events-none absolute inset-x-0 top-0 overflow-hidden ${compactMobile ? "h-12" : "h-24"}`}>
                <img
                    src={`/images/las-vegas/art/casino-${Math.max(1, Math.min(6, casinoNo || 1))}.jpg`}
                    alt=""
                    className={`h-full w-full object-cover ${compactMobile ? "opacity-25" : "opacity-30"}`}
                />
                <div
                    className={`absolute inset-0 ${
                        compactMobile
                            ? "bg-gradient-to-b from-slate-950/60 via-slate-950/90 to-slate-950"
                            : "bg-gradient-to-b from-slate-950/45 via-slate-950/80 to-transparent"
                    }`}
                />
            </div>
            {canBetThisCasino && <span className="docky-aura-ring-gold" aria-hidden="true" />}
            {/* 펠트 상단 은은한 하이라이트 라인 */}
            <div
                className="pointer-events-none absolute inset-x-0 top-0 h-[2px] opacity-80"
                style={{ background: `linear-gradient(90deg, transparent, ${theme.accent}, transparent)` }}
                aria-hidden="true"
            />

            {compactMobile ? (
                <>
                    <div className="relative z-10 space-y-1.5">
                        {/* 모바일 한화면 1행: 주사위 번호 + 총상금 */}
                        <header className="flex items-center justify-between gap-1">
                            <div className="flex min-w-0 items-center gap-1.5">
                                <CasinoTableSign value={casinoNo} hot={isHot || isLastPlaced || canBetThisCasino} className="h-7 w-7 shrink-0" />
                                <div className="min-w-0">
                                    <div className="flex items-center gap-1 whitespace-nowrap text-[11px] font-black leading-none text-white">
                                        <span>{casinoNo}번</span>
                                        <span className="sr-only">{casinoNo}번 카지노 {theme.name}</span>
                                        {isHot && <Flame className="h-3 w-3 shrink-0 text-amber-300" />}
                                    </div>
                                    <div className="mt-0.5 truncate text-[9px] font-semibold leading-none text-amber-100/75">
                                        {theme.name}
                                    </div>
                                </div>
                            </div>
                            <span className="shrink-0 whitespace-nowrap rounded-full border border-emerald-400/70 bg-emerald-950/90 px-2 py-0.5 text-[10.5px] font-black tabular-nums text-emerald-100 shadow-sm">
                                {formatCompactWon(standings.totalMoney)}
                            </span>
                        </header>

                        {/* 모바일 한화면 2행: 고대비 지폐 미니 칩 레인 (뒷배경 비침 0%, data-smoke="las-vegas-money-card" 유지) */}
                        <div className="flex flex-wrap items-center gap-1">
                            {standings.moneyCards.length ? standings.moneyCards.map((amount, idx) => (
                                <span
                                    key={`${casinoNo}-compact-money-${idx}-${amount}`}
                                    data-smoke="las-vegas-money-card"
                                    className="inline-flex items-center gap-1 rounded-md border border-amber-300/75 bg-slate-950/95 px-1.5 py-0.5 text-[10.5px] font-black tabular-nums text-amber-100 shadow-sm"
                                >
                                    <span className="inline-flex h-3.5 min-w-3.5 items-center justify-center rounded bg-amber-400 px-0.5 text-[8.5px] font-black leading-none text-slate-950">
                                        {standings.soloSweep ? "독" : `${idx + 1}`}
                                    </span>
                                    <span className="tracking-tight text-white">{formatCompactWon(amount)}</span>
                                </span>
                            )) : (
                                <span className="rounded-md bg-slate-950/75 px-1.5 py-0.5 text-[10px] font-bold text-white/60">지폐 대기</span>
                            )}
                        </div>

                        {/* 모바일 한화면 3행: 배팅 임팩트 OR 상태 배지 */}
                        {canBetThisCasino && betImpact ? (
                            <div className={`flex items-center justify-between gap-1 rounded-lg px-1.5 py-0.5 text-[9px] font-black shadow-sm ${betImpact.tone}`}>
                                <span className="inline-flex items-center gap-0.5 whitespace-nowrap">
                                    <Sparkles className="h-2.5 w-2.5 shrink-0" />
                                    탭·{betDiceCount}개
                                </span>
                                <span className="truncate rounded bg-black/20 px-1 py-0.5 text-[8.5px] font-black">
                                    {betImpact.label}
                                </span>
                            </div>
                        ) : (standings.hasTieCancellation || standings.soloSweep || isLastPlaced) ? (
                            <div className="flex flex-wrap items-center gap-1">
                                {standings.hasTieCancellation && (
                                    <span className="inline-flex items-center gap-0.5 rounded-full bg-rose-500/30 px-1.5 py-0.5 text-[8.5px] font-black text-rose-100">
                                        <Zap className="h-2.5 w-2.5" /> 동점 상쇄
                                    </span>
                                )}
                                {standings.soloSweep && (
                                    <span className="inline-flex items-center gap-0.5 rounded-full bg-amber-400/25 px-1.5 py-0.5 text-[8.5px] font-black text-amber-100">
                                        <Crown className="h-2.5 w-2.5" /> 독식 예정
                                    </span>
                                )}
                                {isLastPlaced && !standings.hasTieCancellation && !standings.soloSweep && (
                                    <span className="inline-flex items-center rounded-full bg-amber-400/25 px-1.5 py-0.5 text-[8.5px] font-black text-amber-100">
                                        직전 배팅
                                    </span>
                                )}
                            </div>
                        ) : null}
                    </div>

                    {/* 모바일 한화면 4행: 가로 컬러 주사위 칩 (최대 6인도 1~2줄에 압축) */}
                    <div className="relative z-10 mt-1.5 flex min-h-[30px] flex-wrap items-center gap-1">
                        {!standings.rows.length ? (
                            <div
                                data-smoke="las-vegas-casino-empty-lane"
                                data-lane="dice"
                                className="flex h-7 w-full items-center justify-center rounded-lg border border-dashed border-white/20 bg-black/20 text-[9.5px] font-bold text-white/55"
                            >
                                주사위 대기 · 탭해 상세
                            </div>
                        ) : standings.rows.map((row) => {
                            const isMe = Number(row.memberId) === Number(myMemberId || 0);
                            const isRowSpot = highlightedMemberId !== null && Number(highlightedMemberId) === Number(row.memberId);
                            const palette = getLasVegasPlayerPalette(row.seatNo);
                            return (
                                <div
                                    key={`${casinoNo}-compact-dice-${row.memberId}`}
                                    data-gsap="las-vegas-dice-stack"
                                    className={`inline-flex items-center gap-1 rounded-lg border px-1.5 py-0.5 text-[10px] font-black tabular-nums ${
                                        row.isTiedOut
                                            ? "border-rose-400/60 bg-rose-950/75 text-rose-200 line-through opacity-85"
                                            : isRowSpot
                                                ? "border-amber-300 bg-amber-400/35 text-white ring-1 ring-amber-300"
                                                : row.rank === 1
                                                    ? "border-amber-300/65 bg-amber-400/20 text-white"
                                                    : isMe
                                                        ? "border-sky-400/65 bg-sky-500/25 text-white"
                                                        : "border-white/20 bg-black/30 text-white"
                                    }`}
                                >
                                    <span
                                        className="flex h-3.5 w-3.5 shrink-0 items-center justify-center rounded text-[8.5px] font-black text-white ring-1 ring-white/70"
                                        style={{ backgroundColor: row.isTiedOut ? "#e11d48" : palette.fill }}
                                    >
                                        {row.seatNo}
                                    </span>
                                    <span>×{row.count}</span>
                                    {row.rank === 1 && !row.isTiedOut && (
                                        <Crown className="h-2.5 w-2.5 shrink-0 text-amber-300" />
                                    )}
                                    {isMe && !row.isTiedOut && (
                                        <span className="h-1.5 w-1.5 rounded-full bg-sky-300" aria-label="나" />
                                    )}
                                </div>
                            );
                        })}
                    </div>
                </>
            ) : (
            <>
            <div className="relative z-10">
                {/* 카지노 마퀴 헤더 (모바일 360px 2열에서도 텍스트 세로 눌림 ZERO) */}
                <header className="mb-2 flex flex-col gap-1.5 sm:mb-2.5 sm:flex-row sm:items-center sm:justify-between sm:gap-2">
                    <div className="flex min-w-0 items-center gap-1.5 sm:gap-2">
                        <CasinoTableSign value={casinoNo} hot={isHot || isLastPlaced || canBetThisCasino} className="h-9 w-9 shrink-0 sm:h-12 sm:w-12" />
                        <div className="min-w-0 flex-1">
                            <div className="flex items-center gap-1 whitespace-nowrap text-[10px] font-black text-amber-200/90">
                                <span>{casinoNo}번 카지노</span>
                                {isHot && (
                                    <span className="inline-flex items-center gap-0.5 rounded-full bg-amber-400/20 px-1 py-0.5 text-[8px] font-black text-amber-300 sm:px-1.5 sm:text-[9px]">
                                        <Flame className="h-2.5 w-2.5" />
                                        빅팟
                                    </span>
                                )}
                            </div>
                            <div className="truncate text-xs font-black text-white sm:text-sm">{theme.name}</div>
                        </div>
                    </div>
                    <div className="inline-flex w-fit shrink-0 items-center gap-1 whitespace-nowrap rounded-full border border-emerald-400/35 bg-emerald-500/20 px-2 py-0.5 text-[10px] font-black tabular-nums text-emerald-200 sm:px-2.5 sm:py-1 sm:text-xs">
                        <span className="text-[9px] text-emerald-300/80 sm:hidden">상금</span>
                        <AnimatedNumber value={Number(standings.totalMoney) || 0} format={formatWon} />
                    </div>
                </header>

                {/* 배팅 가능 시 전술 임팩트 배너 OR 직전 배팅 / 동점 경고 */}
                {canBetThisCasino && betImpact ? (
                    <div className={`mb-2 flex flex-wrap items-center justify-between gap-1 rounded-xl px-2 py-1 text-[10px] font-black shadow-md sm:px-2.5 sm:py-1.5 sm:text-[11px] ${betImpact.tone}`}>
                        <span className="inline-flex items-center gap-1 whitespace-nowrap">
                            <Sparkles className="h-3 w-3 shrink-0" />
                            탭 · {betDiceCount}개 배팅
                        </span>
                        <span className="shrink-0 whitespace-nowrap rounded-full bg-black/20 px-1.5 py-0.5 text-[9px] font-black">
                            {betImpact.label}
                        </span>
                    </div>
                ) : (
                    <div className="mb-2 flex flex-wrap items-center gap-1 empty:hidden">
                        {isLastPlaced && (
                            <span className="inline-flex items-center gap-1 rounded-full border border-amber-300/50 bg-amber-400/20 px-2 py-0.5 text-[9px] font-black text-amber-100 sm:text-[10px]">
                                직전 배팅 위치
                            </span>
                        )}
                        {standings.hasTieCancellation && (
                            <span className="inline-flex items-center gap-1 rounded-full border border-rose-400/60 bg-rose-500/25 px-2 py-0.5 text-[9px] font-black text-rose-100 sm:text-[10px]">
                                <Zap className="h-2.5 w-2.5 text-rose-300" />
                                동점 상쇄 중
                            </span>
                        )}
                        {standings.soloSweep && (
                            <span className="inline-flex items-center gap-1 rounded-full border border-amber-300/50 bg-amber-500/20 px-2 py-0.5 text-[9px] font-black text-amber-200 sm:text-[10px]">
                                <Crown className="h-2.5 w-2.5" />
                                단독 독식 예정
                            </span>
                        )}
                    </div>
                )}

                {/* 머니 카드 레인 (1위/2위 순위 라벨 포함) */}
                <div className="mb-2.5 flex min-h-[2.6rem] flex-wrap gap-1.5 sm:mb-3 sm:min-h-[3.2rem] sm:gap-2">
                    {!standings.moneyCards.length && <CasinoEmptyLaneArt lane="money" casinoNo={casinoNo} />}
                    {standings.moneyCards.map((amount, idx) => (
                        <div key={`${casinoNo}-money-${idx}-${amount}`} className="relative">
                            <MoneyCard
                                amount={amount}
                                compact
                                rankLabel={standings.soloSweep ? "독식" : `${idx + 1}위`}
                                className="game-card-sheen"
                            />
                        </div>
                    ))}
                </div>
            </div>

            {/* 컬러 주사위 스택 레인 */}
            <div className="space-y-1.5">
                {!standings.rows.length && <CasinoEmptyLaneArt lane="dice" casinoNo={casinoNo} />}
                {standings.rows.map((row) => {
                    const isMe = Number(row.memberId) === Number(myMemberId || 0);
                    const isRowSpot = highlightedMemberId !== null && Number(row.memberId) === Number(highlightedMemberId);
                    const palette = getLasVegasPlayerPalette(row.seatNo);
                    const rowTone = row.isTiedOut
                        ? "border-rose-400/50 bg-rose-950/55 text-rose-100"
                        : isRowSpot
                            ? "border-amber-300 bg-amber-500/25 text-white ring-1 ring-amber-300/70"
                            : row.rank === 1
                                ? "border-amber-300/45 bg-amber-400/15 text-white"
                                : isMe
                                    ? "border-sky-400/45 bg-sky-500/20 text-white"
                                    : "border-white/15 bg-white/10 text-slate-100";

                    return (
                        <div
                            key={`${casinoNo}-dice-${row.memberId}`}
                            data-gsap="las-vegas-dice-stack"
                            className={`rounded-xl border px-2 py-1.5 text-xs font-bold transition-all ${rowTone}`}
                        >
                            <div className="flex items-center justify-between gap-1.5">
                                <div className="flex min-w-0 items-center gap-1.5">
                                    <LasVegasColoredDie
                                        face={casinoNo}
                                        seatNo={row.seatNo}
                                        size={22}
                                        tiedOut={row.isTiedOut}
                                        className="sm:h-[26px] sm:w-[26px]"
                                    />
                                    <div className="flex min-w-0 items-center gap-1">
                                        <span className={`truncate text-[11px] font-black sm:text-xs ${row.isTiedOut ? "line-through opacity-80" : ""}`}>
                                            {row.nickname}
                                        </span>
                                        {isMe && (
                                            <span className="shrink-0 rounded bg-sky-500 px-1 py-0.5 text-[8px] font-black leading-none text-white">
                                                나
                                            </span>
                                        )}
                                        {row.bot && (
                                            <span className="hidden shrink-0 rounded bg-violet-500/80 px-1 py-0.5 text-[8px] font-black leading-none text-white sm:inline">
                                                AI
                                            </span>
                                        )}
                                    </div>
                                </div>
                                <span
                                    className={`inline-flex shrink-0 items-center rounded-full px-1.5 py-0.5 text-[10px] font-black tabular-nums text-white shadow-sm ring-1 ring-white/40 sm:px-2 sm:text-[11px] ${
                                        row.isTiedOut ? "bg-rose-600/90" : ""
                                    }`}
                                    style={row.isTiedOut ? undefined : { backgroundColor: palette.fill }}
                                >
                                    {row.count}개
                                </span>
                            </div>
                            <div className="mt-1 flex items-center justify-between gap-1 pl-7 text-[9px] font-extrabold leading-none sm:pl-8 sm:text-[10px]">
                                {row.isTiedOut ? (
                                    <span className="whitespace-nowrap text-rose-300">동점 탈락</span>
                                ) : row.projectedAmount > 0 ? (
                                    <span className={`whitespace-nowrap ${row.rank === 1 ? "text-amber-300" : "text-emerald-300"}`}>
                                        {row.isSoloSweep ? "독식" : `${row.rank}위`} · +{formatCompactWon(row.projectedAmount)}
                                    </span>
                                ) : (
                                    <span className="whitespace-nowrap text-slate-300/80">권외</span>
                                )}
                            </div>
                        </div>
                    );
                })}
            </div>
            </>
            )}
        </article>
    );
};

export default LasVegasCasinoTable;

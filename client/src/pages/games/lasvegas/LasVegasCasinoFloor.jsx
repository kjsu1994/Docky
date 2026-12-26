import { useEffect, useMemo, useRef, useState } from "react";
import { AnimatePresence, m } from "motion/react";
import { Crown, FastForward, LayoutGrid, Rows3, Sparkles, TimerReset, X, Zap } from "lucide-react";
import { AnimatedNumber, GamePhaseBanner, TactileDice3D, useGameFx } from "../../../game-motion/index.js";
import { useReactiveTheme } from "../shared/useReactiveTheme.js";
import { GameActionSheet } from "../shared/GameActionSheet.jsx";
import { GameBottomDockSpacer } from "../../../components/game-shell/index.js";
import { LasVegasFxCanvas } from "./LasVegasFxCanvas.jsx";
import { LasVegasCasinoTable } from "./LasVegasCasinoTable.jsx";
import { LasVegasDiceTray } from "./LasVegasDiceTray.jsx";
import { useLasVegasChoreography } from "./useLasVegasChoreography.js";
import {
    formatCompactWon,
    getLasVegasPlayerPalette,
    LAS_VEGAS_CASINO_THEMES,
} from "./lasVegasPalette.js";
import { evaluateCasinoStandings } from "./lasVegasRulesPreview.js";

const formatWon = (value) => `${Number(value || 0).toLocaleString("ko-KR")}원`;
const MOBILE_VIEW_STORAGE_KEY = "docky.las_vegas.mobile_view_v1";

const readStoredMobileCompact = () => {
    if (typeof window === "undefined") return true;
    try {
        const raw = window.localStorage?.getItem(MOBILE_VIEW_STORAGE_KEY);
        if (raw === "detailed") return false;
        return true;
    } catch {
        return true;
    }
};

const isSmallMobileViewport = () => {
    if (typeof window === "undefined" || !window.matchMedia) return false;
    return window.matchMedia("(max-width: 639px)").matches;
};

/**
 * 벨라지오 그랜드 스트립 카지노 플로어 시네마틱 메인 스테이지.
 * - 마헤의 MaheIslandStage와 동일한 설계 철학:
 *   1) 전용 60fps Canvas FX + 4막 연출 디렉터 + 1x/2x 속도 토글 + 탭 스킵
 *   2) 6개 펠트 테이블 + 컬러 주사위 + 실시간 1위/2위/독식/동점 상쇄 미리보기 + 직접 탭 배팅
 *   3) 플레이어 퀵-스포터 범례 + 카지노 상세 인스펙터 + 라운드 정산 쇼타임 컷인
 * - 모든 컷인은 pointer-events-none(또는 명시적 닫기/스킵)으로 모바일 조작을 가리지 않는다.
 */
export const LasVegasCasinoFloor = ({
    boardRef = null,
    state = null,
    selectedRoom = null,
    roomStatus = "WAITING",
    myMemberId = null,
    myTurn = false,
    canRoll = false,
    canBet = false,
    isFinished = false,
    secondsLeft = null,
    lastPlacedText = "",
    hotCasinoNo = null,
    lastPlacedCasinoNo = null,
    currentRoll = [],
    currentRollCountByFace = {},
    casinoRows = [],
    highlightedMemberId = null,
    onHighlightMember = () => {},
    onRoll = () => {},
    onBet = () => {},
}) => {
    const internalBoardRef = useRef(null);
    const resolvedBoardRef = boardRef || internalBoardRef;
    const fxCanvasRef = useRef(null);
    const [hoveredBetFace, setHoveredBetFace] = useState(null);
    const [inspectedCasinoNo, setInspectedCasinoNo] = useState(null);
    const [mobileCompactPref, setMobileCompactPref] = useState(readStoredMobileCompact);
    const [isMobileScreen, setIsMobileScreen] = useState(isSmallMobileViewport);

    useEffect(() => {
        if (typeof window === "undefined" || !window.matchMedia) return undefined;
        const mq = window.matchMedia("(max-width: 639px)");
        const sync = () => setIsMobileScreen(mq.matches);
        sync();
        mq.addEventListener?.("change", sync);
        return () => mq.removeEventListener?.("change", sync);
    }, []);

    const isCompactMobile = isMobileScreen && mobileCompactPref && !isFinished;

    const toggleMobileCompact = () => {
        setMobileCompactPref((prev) => {
            const next = !prev;
            try {
                window.localStorage?.setItem(MOBILE_VIEW_STORAGE_KEY, next ? "compact" : "detailed");
            } catch {
                // Ignore storage errors
            }
            return next;
        });
    };

    const { playFoley, haptic, confetti, reducedMotion } = useGameFx();
    const statePlayers = useMemo(() => (Array.isArray(state?.players) ? state.players : []), [state?.players]);
    const roundNo = Number(state?.roundNo || 0);
    const roundCount = Number(state?.roundCount || selectedRoom?.roundCount || 0);
    const isFinalRound = roundCount > 0 && roundNo >= roundCount && !isFinished;

    const turnPlayer = useMemo(
        () => statePlayers.find((p) => Number(p.memberId) === Number(state?.turnMemberId)) || null,
        [state?.turnMemberId, statePlayers],
    );

    const choreography = useLasVegasChoreography({
        roomStatus,
        roundNo,
        currentRoll,
        casinos: casinoRows,
        players: statePlayers,
        lastPlacedMemberId: state?.lastPlacedMemberId ?? null,
        lastPlacedCasinoNo,
        lastPlacedDiceCount: state?.lastPlacedDiceCount ?? 0,
        lastPlacedAt: state?.lastPlacedAt ?? null,
        lastRoundSettlement: state?.lastRoundSettlement ?? null,
        isFinished,
        reducedMotion,
        playFoley,
        haptic,
        confetti,
        boardRef: resolvedBoardRef,
        fxCanvasRef,
    });

    const rollSig = Array.isArray(currentRoll) ? currentRoll.join(",") : "";
    const banner = isFinished
        ? { signal: `lv-fin-${roundNo}`, title: "라스베가스 최종 정산!", subtitle: "모든 라운드 수익이 집계되었습니다.", tone: "gold" }
        : myTurn && String(roomStatus).toUpperCase() === "PLAYING"
            ? {
                signal: `lv-turn-${roundNo}-${rollSig ? "bet" : "roll"}`,
                title: rollSig ? "카지노에 배팅하세요" : "내 차례 · 주사위 굴리기",
                subtitle: isFinalRound ? `파이널 라운드 ${roundNo}/${roundCount}` : `라운드 ${roundNo || 1}/${roundCount || "-"}`,
                tone: isFinalRound ? "gold" : "turn",
            }
            : { signal: "", title: "", subtitle: "", tone: "phase" };

    const sortedLegendPlayers = useMemo(
        () => [...statePlayers].sort((a, b) => Number(a.seatNo || 0) - Number(b.seatNo || 0)),
        [statePlayers],
    );

    const inspectedCasino = useMemo(() => {
        if (!inspectedCasinoNo) return null;
        const found = casinoRows.find((c) => Number(c.casinoNo) === Number(inspectedCasinoNo));
        if (!found) return null;
        return {
            casinoNo: Number(found.casinoNo),
            theme: LAS_VEGAS_CASINO_THEMES[found.casinoNo] || LAS_VEGAS_CASINO_THEMES[1],
            standings: evaluateCasinoStandings(found, statePlayers),
        };
    }, [casinoRows, inspectedCasinoNo, statePlayers]);

    const winnerPlayer = useMemo(() => {
        if (!isFinished) return null;
        const winId = Number(state?.winnerMemberId || 0);
        if (winId) {
            const matched = statePlayers.find((p) => Number(p.memberId) === winId);
            if (matched) return matched;
        }
        return [...statePlayers].sort((a, b) => Number(b.totalMoney || 0) - Number(a.totalMoney || 0))[0] || null;
    }, [isFinished, state?.winnerMemberId, statePlayers]);

    const dark = useReactiveTheme();
    const stripMatUrl = dark ? "/images/las-vegas/strip-dark.jpg" : "/images/las-vegas/strip-light.jpg";

    const stageFrameClass = isFinalRound
        ? "border-amber-300/75 shadow-[0_24px_64px_-16px_rgba(245,158,11,0.42)] ring-2 ring-amber-400/50"
        : myTurn && !isFinished
            ? "border-amber-300/60 shadow-[0_24px_60px_-18px_rgba(16,185,129,0.45)] ring-2 ring-amber-300/45"
            : dark
                ? "border-emerald-400/25 shadow-2xl"
                : "border-amber-600/35 shadow-xl";

    return (
        <>
            <GamePhaseBanner
                signal={banner.signal}
                title={banner.title}
                subtitle={banner.subtitle}
                tone={banner.tone}
                durationMs={banner.tone === "turn" ? 1400 : 2200}
            />

            <div
                ref={resolvedBoardRef}
                data-las-vegas-stage="grand-strip-floor"
                data-mobile-compact={isCompactMobile ? "true" : "false"}
                className={`relative overflow-hidden border text-white transition-all duration-500 ${
                    isCompactMobile
                        ? "rounded-[1.35rem] p-2"
                        : "rounded-[1.8rem] p-3 sm:p-4"
                } ${stageFrameClass}`}
                style={{
                    backgroundImage: `url(${stripMatUrl})`,
                    backgroundSize: "cover",
                    backgroundPosition: "center",
                }}
            >
                <div
                    aria-hidden="true"
                    className="pointer-events-none absolute inset-0"
                    style={{
                        background: dark
                            ? "linear-gradient(180deg, rgba(6,18,22,0.58), rgba(7,12,24,0.78))"
                            : "linear-gradient(180deg, rgba(15,38,34,0.68), rgba(15,23,42,0.78))",
                    }}
                />
                {/* 60fps 전용 2D Canvas FX 레이어 */}
                <LasVegasFxCanvas
                    ref={fxCanvasRef}
                    disabled={reducedMotion}
                    isFinalRound={isFinalRound}
                />

                {/* 스트립 마퀴 상단 헤더 바 (모바일 컴팩트 시 1줄 초슬림 HUD) */}
                <div className={`relative z-10 flex items-center justify-between gap-1.5 ${isCompactMobile ? "mb-1.5" : "mb-3 flex-wrap gap-2"}`}>
                    <div className={`flex min-w-0 items-center font-black ${isCompactMobile ? "gap-1 text-[11px] overflow-x-auto" : "flex-wrap gap-1.5 text-xs"}`}>
                        <span className={`inline-flex shrink-0 items-center gap-1 whitespace-nowrap rounded-full border ${
                            isCompactMobile ? "px-2 py-0.5" : "px-2.5 py-1"
                        } ${
                            isFinalRound
                                ? "border-amber-300/70 bg-amber-400/20 text-amber-200"
                                : "border-white/20 bg-white/10 text-emerald-50"
                        }`}>
                            {isFinalRound && <Crown className="h-3 w-3 text-amber-300" />}
                            {isCompactMobile ? `R${roundNo}/${roundCount}` : `라운드 ${roundNo} / ${roundCount}`}
                            {!isCompactMobile && isFinalRound ? " · 파이널" : ""}
                        </span>

                        {!(isCompactMobile && myTurn && !isFinished) && (
                            <span className={`inline-flex min-w-0 items-center gap-1 rounded-full border border-white/15 bg-white/10 text-white ${
                                isCompactMobile ? "px-2 py-0.5" : "px-2.5 py-1"
                            }`}>
                                {turnPlayer && (
                                    <span
                                        className="inline-block h-2 w-2 shrink-0 rounded-full ring-1 ring-white/75 sm:h-2.5 sm:w-2.5"
                                        style={{ backgroundColor: getLasVegasPlayerPalette(turnPlayer.seatNo).fill }}
                                    />
                                )}
                                <span className="max-w-[74px] truncate sm:max-w-none">
                                    {isCompactMobile ? (turnPlayer?.nickname || "-") : `차례 ${turnPlayer?.nickname || "-"}`}
                                </span>
                            </span>
                        )}

                        {myTurn && !isFinished && (
                            <span className={`shrink-0 animate-pulse whitespace-nowrap rounded-full bg-amber-400 text-slate-950 shadow-sm ${
                                isCompactMobile ? "px-2 py-0.5 text-[10px]" : "px-2.5 py-1"
                            }`}>
                                내 차례
                            </span>
                        )}

                        {secondsLeft !== null && !isFinished && (
                            <span className={`inline-flex shrink-0 items-center gap-0.5 whitespace-nowrap rounded-full tabular-nums ${
                                isCompactMobile ? "px-1.5 py-0.5 text-[10px]" : "gap-1 px-2.5 py-1"
                            } ${
                                secondsLeft <= 5
                                    ? "animate-pulse bg-rose-500/85 text-white ring-2 ring-rose-300/70"
                                    : "border border-amber-300/35 bg-amber-400/15 text-amber-100"
                            }`}>
                                <TimerReset className="h-3 w-3" />
                                {secondsLeft}s
                            </span>
                        )}
                    </div>

                    {/* 모바일 한눈에/상세 토글 + 연출 속도/스킵 컨트롤 */}
                    <div className="flex shrink-0 items-center gap-1">
                        {choreography.isPlayingChoreography && (
                            <button
                                type="button"
                                onClick={choreography.skipChoreography}
                                className="inline-flex min-h-6 items-center whitespace-nowrap rounded-full bg-amber-400 px-2 py-0.5 text-[10px] font-black text-slate-950 shadow-sm transition hover:bg-amber-300 sm:min-h-7 sm:px-2.5 sm:text-[11px]"
                            >
                                스킵
                            </button>
                        )}
                        {!isFinished && (
                            <button
                                type="button"
                                onClick={toggleMobileCompact}
                                data-smoke="las-vegas-mobile-view-toggle"
                                aria-pressed={mobileCompactPref}
                                title={mobileCompactPref ? "상세 카드로 전환" : "한 화면 컴팩트 모드로 전환"}
                                className="inline-flex min-h-6 items-center gap-1 whitespace-nowrap rounded-full border border-white/25 bg-white/12 px-2 py-0.5 text-[10px] font-black text-white transition hover:bg-white/20 sm:hidden"
                            >
                                {mobileCompactPref ? <Rows3 className="h-3 w-3 text-amber-300" /> : <LayoutGrid className="h-3 w-3 text-amber-300" />}
                                {mobileCompactPref ? "상세" : "한눈에"}
                            </button>
                        )}
                        <button
                            type="button"
                            onClick={choreography.toggleSpeed}
                            className="inline-flex min-h-6 items-center gap-0.5 rounded-full border border-white/20 bg-white/10 px-2 py-0.5 text-[10px] font-black text-amber-100 transition hover:bg-white/20 sm:min-h-7 sm:gap-1 sm:px-2.5 sm:text-[11px]"
                            title="라스베가스 연출 속도 전환"
                            aria-label={`연출 속도 ${choreography.speedMultiplier}배`}
                        >
                            <FastForward className="h-3 w-3 text-amber-300" />
                            {choreography.speedMultiplier}x
                        </button>
                    </div>
                </div>

                {/* 최종 우승자 배너 (FINISHED) */}
                {isFinished && winnerPlayer && (
                    <div className="relative z-10 mb-3 flex flex-wrap items-center justify-between gap-2 rounded-2xl border border-amber-300/70 bg-gradient-to-r from-amber-500/30 via-yellow-500/20 to-emerald-500/20 px-3.5 py-2.5 shadow-lg">
                        <div className="flex items-center gap-2 text-sm font-black text-amber-100">
                            <Crown className="h-5 w-5 text-amber-300" />
                            <span>최종 우승 · {winnerPlayer.nickname}</span>
                        </div>
                        <div className="rounded-full bg-amber-400 px-3 py-1 text-xs font-black tabular-nums text-slate-950">
                            <AnimatedNumber value={Number(winnerPlayer.totalMoney || 0)} format={formatWon} />
                        </div>
                    </div>
                )}

                {/* 직전 행동 / AI 행동 로그 바 (모바일 컴팩트 모드에서는 하단 독에 통합해 세로 공간 확보) */}
                <div
                    data-gsap="las-vegas-recent-action"
                    className={`relative z-10 mb-2.5 h-8 items-center overflow-hidden rounded-xl border border-amber-300/30 bg-amber-400/12 px-3 text-xs font-black text-amber-100 ${
                        isCompactMobile ? "hidden sm:flex" : "flex"
                    }`}
                >
                    <span className="truncate">
                        {lastPlacedText || "주사위를 굴려 6개 카지노의 지폐 보상을 노려보세요."}
                    </span>
                </div>

                {/* 모바일 컴팩트 모드: 1줄 가로 스크롤 플레이어 칩 바 (카지노 바로 위에서 색·보유금·남은주사위 즉시 확인) */}
                {isCompactMobile && sortedLegendPlayers.length > 0 && (
                    <div
                        className="relative z-10 mb-1.5 flex items-center gap-1 overflow-x-auto pb-0.5"
                        data-smoke="las-vegas-player-legend"
                    >
                        {sortedLegendPlayers.map((player) => {
                            const mId = Number(player.memberId || 0);
                            const isMe = mId === Number(myMemberId || 0);
                            const isTurn = mId === Number(state?.turnMemberId || 0) && !isFinished;
                            const isSpot = highlightedMemberId !== null && Number(highlightedMemberId) === mId;
                            const palette = getLasVegasPlayerPalette(player.seatNo);
                            return (
                                <button
                                    key={`lv-compact-legend-${mId || player.seatNo}`}
                                    type="button"
                                    onClick={() => onHighlightMember((prev) => (prev === mId ? null : mId))}
                                    className={`inline-flex h-7 shrink-0 items-center gap-1 rounded-full border px-2 text-[10px] font-black transition ${
                                        isSpot
                                            ? "border-amber-300 bg-amber-400/30 text-white ring-1 ring-amber-300"
                                            : isTurn
                                                ? "border-emerald-400/70 bg-emerald-500/25 text-white"
                                                : isMe
                                                    ? "border-sky-400/60 bg-sky-500/20 text-white"
                                                    : "border-white/15 bg-black/30 text-slate-100"
                                    }`}
                                >
                                    <span
                                        className="flex h-3.5 w-3.5 shrink-0 items-center justify-center rounded text-[9px] font-black text-white ring-1 ring-white/70"
                                        style={{ backgroundColor: palette.fill }}
                                    >
                                        {player.seatNo || "?"}
                                    </span>
                                    <span className="max-w-[52px] truncate">{isMe ? "나" : player.nickname}</span>
                                    <span className="tabular-nums text-amber-200">{formatCompactWon(player.totalMoney || 0)}</span>
                                    <span className="tabular-nums text-white/70">·{Number(player.remainingDice ?? 0)}</span>
                                </button>
                            );
                        })}
                    </div>
                )}

                {/* 주사위 딜러 트레이 & 배팅 액션 */}
                {!isFinished && (
                    <div className="relative z-10">
                        <LasVegasDiceTray
                            roomStatus={roomStatus}
                            myTurn={myTurn}
                            canRoll={canRoll}
                            canBet={canBet}
                            compactMobile={isCompactMobile}
                            lastPlacedText={lastPlacedText}
                            currentRoll={currentRoll}
                            currentRollCountByFace={currentRollCountByFace}
                            casinos={casinoRows}
                            players={statePlayers}
                            myMemberId={myMemberId}
                            turnPlayer={turnPlayer}
                            onRoll={onRoll}
                            onBet={onBet}
                            onHoverBetFace={setHoveredBetFace}
                        />
                    </div>
                )}

                {/* 6개 그랜드 스트립 벨벳 카지노 테이블 그리드 */}
                <div className={`relative z-10 grid grid-cols-2 md:gap-3 xl:grid-cols-3 ${isCompactMobile ? "gap-1.5" : "gap-2.5"}`}>
                    {casinoRows.map((casino) => {
                        const cNo = Number(casino.casinoNo || 0);
                        const betCount = Number(currentRollCountByFace?.[cNo] || currentRollCountByFace?.[String(cNo)] || 0);
                        const canBetHere = canBet && betCount > 0;
                        return (
                            <LasVegasCasinoTable
                                key={cNo}
                                casino={casino}
                                statePlayers={statePlayers}
                                myMemberId={myMemberId}
                                compactMobile={isCompactMobile}
                                dimmedByBetChoice={canBet && !canBetHere}
                                isHot={cNo === Number(hotCasinoNo)}
                                isLastPlaced={cNo === Number(lastPlacedCasinoNo)}
                                canBetThisCasino={canBetHere}
                                betDiceCount={betCount}
                                isHoveredBetFace={Number(hoveredBetFace) === cNo}
                                highlightedMemberId={highlightedMemberId}
                                isSlamming={Number(choreography.slamCasinoNo) === cNo}
                                isTieShaking={Number(choreography.tieShakeCasinoNo) === cNo}
                                onBetCasino={(targetNo) => {
                                    setHoveredBetFace(null);
                                    onBet(targetNo);
                                }}
                                onInspectCasino={(targetNo) => {
                                    setInspectedCasinoNo((prev) => (prev === targetNo ? null : targetNo));
                                }}
                            />
                        );
                    })}
                </div>

                {/* 한눈에 보는 플레이어 컬러 주사위 퀵-스포터 범례 (상세 모드 / 데스크톱) */}
                {!isCompactMobile && sortedLegendPlayers.length > 0 && (
                    <div
                        className="relative z-10 mt-3 rounded-2xl border border-white/15 bg-black/30 px-2.5 py-2"
                        data-smoke="las-vegas-player-legend"
                    >
                        <div className="mb-1.5 flex items-center justify-between gap-2 text-[10px] font-black text-amber-100/80">
                            <span>플레이어 컬러 주사위 & 보유금 (눌러서 위치 강조)</span>
                            {highlightedMemberId !== null && (
                                <button
                                    type="button"
                                    onClick={() => onHighlightMember(null)}
                                    className="rounded-full bg-white/15 px-2 py-0.5 text-[10px] font-black text-white hover:bg-white/25"
                                >
                                    강조 해제
                                </button>
                            )}
                        </div>
                        <div className="flex flex-wrap gap-1.5">
                            {sortedLegendPlayers.map((player) => {
                                const mId = Number(player.memberId || 0);
                                const isMe = mId === Number(myMemberId || 0);
                                const isTurn = mId === Number(state?.turnMemberId || 0) && !isFinished;
                                const isSpot = highlightedMemberId !== null && Number(highlightedMemberId) === mId;
                                const palette = getLasVegasPlayerPalette(player.seatNo);
                                return (
                                    <button
                                        key={`lv-legend-${mId || player.seatNo}`}
                                        type="button"
                                        onMouseEnter={() => onHighlightMember(mId)}
                                        onMouseLeave={() => onHighlightMember((prev) => (prev === mId ? null : prev))}
                                        onClick={() => onHighlightMember((prev) => (prev === mId ? null : mId))}
                                        className={`inline-flex min-h-8 items-center gap-1.5 rounded-full border px-2.5 py-1 text-[11px] font-black transition ${
                                            isSpot
                                                ? "border-amber-300 bg-amber-400/25 text-white ring-2 ring-amber-300/60"
                                                : isTurn
                                                    ? "border-emerald-400/60 bg-emerald-500/20 text-white"
                                                    : isMe
                                                        ? "border-sky-400/50 bg-sky-500/20 text-white"
                                                        : "border-white/15 bg-white/10 text-slate-100 hover:bg-white/15"
                                        }`}
                                    >
                                        <span
                                            className="flex h-4 w-4 shrink-0 items-center justify-center rounded-md text-[10px] font-black text-white ring-1 ring-white/70"
                                            style={{ backgroundColor: palette.fill }}
                                        >
                                            {player.seatNo || "?"}
                                        </span>
                                        <span className="max-w-[74px] truncate">{player.nickname}</span>
                                        {isMe && (
                                            <span className="rounded bg-sky-500 px-1 py-0.5 text-[8px] font-black leading-none text-white">나</span>
                                        )}
                                        {player.bot && (
                                            <span className="rounded bg-violet-500/85 px-1 py-0.5 text-[8px] font-black leading-none text-white">AI</span>
                                        )}
                                        <span className="rounded-full bg-black/35 px-1.5 py-0.5 text-[10px] font-extrabold tabular-nums text-amber-200">
                                            {formatCompactWon(player.totalMoney || 0)} · {Number(player.remainingDice ?? 0)}개
                                        </span>
                                    </button>
                                );
                            })}
                        </div>
                    </div>
                )}

                {/* 카지노 상세 인스펙터 모달 / 모바일 바텀 시트 */}
                <GameActionSheet
                    open={Boolean(inspectedCasino)}
                    onClose={() => setInspectedCasinoNo(null)}
                    title={inspectedCasino ? `${inspectedCasino.casinoNo}번 ${inspectedCasino.theme.name}` : ""}
                    subtitle={inspectedCasino ? `총 상금 ${formatWon(inspectedCasino.standings.totalMoney)}` : ""}
                    maxWidthClass="sm:max-w-md"
                >
                    {inspectedCasino && (
                        <div data-smoke="las-vegas-casino-inspector" className="space-y-3">
                            <div className="relative h-32 w-full overflow-hidden rounded-2xl border border-amber-300/40 shadow-lg">
                                <img
                                    src={`/images/las-vegas/art/casino-${inspectedCasino.casinoNo}.jpg`}
                                    alt={inspectedCasino.theme.name}
                                    className="h-full w-full object-cover"
                                />
                                <div className="absolute inset-0 bg-gradient-to-t from-slate-950/85 via-transparent to-transparent" />
                                <div className="absolute bottom-2.5 left-3 right-3 flex items-center justify-between text-xs font-black text-white">
                                    <span>지폐: {inspectedCasino.standings.moneyCards.map((mAmt) => formatCompactWon(mAmt)).join(" · ") || "대기"}</span>
                                    <span className="rounded-full bg-emerald-500/90 px-2.5 py-0.5 text-white">
                                        {formatCompactWon(inspectedCasino.standings.totalMoney)}
                                    </span>
                                </div>
                            </div>
                            <div className="text-[11px] font-bold text-ink-muted">
                                {inspectedCasino.standings.soloSweep ? "단독 독식 시 전액 획득" : "동점 제거 후 1위부터 순차 획득"}
                            </div>
                            <div className="space-y-1.5">
                                {inspectedCasino.standings.rows.length ? inspectedCasino.standings.rows.map((r) => {
                                    const pal = getLasVegasPlayerPalette(r.seatNo);
                                    return (
                                        <div key={`ins-${r.memberId}`} className="flex items-center justify-between rounded-xl border border-line bg-control px-3 py-2 text-xs font-bold">
                                            <div className="flex items-center gap-2">
                                                <span className="flex h-5 w-5 items-center justify-center rounded-md text-[10px] font-black text-white" style={{ backgroundColor: pal.fill }}>
                                                    {r.seatNo}
                                                </span>
                                                <span className={r.isTiedOut ? "line-through text-rose-500" : "text-ink"}>{r.nickname}</span>
                                            </div>
                                            <div className="flex items-center gap-1.5">
                                                <span className="tabular-nums text-ink-muted">{r.count}개</span>
                                                {r.isTiedOut ? (
                                                    <span className="rounded-full bg-rose-500/20 px-2 py-0.5 text-[10px] font-black text-rose-500">동점 상쇄</span>
                                                ) : r.projectedAmount > 0 ? (
                                                    <span className="rounded-full bg-amber-400 px-2 py-0.5 text-[10px] font-black text-slate-950">
                                                        +{formatCompactWon(r.projectedAmount)}
                                                    </span>
                                                ) : (
                                                    <span className="text-[10px] text-ink-muted">권외</span>
                                                )}
                                            </div>
                                        </div>
                                    );
                                }) : (
                                    <div className="rounded-xl border border-dashed border-line px-3 py-3 text-center text-xs text-ink-muted">
                                        아직 배팅된 주사위가 없습니다.
                                    </div>
                                )}
                            </div>
                        </div>
                    )}
                </GameActionSheet>

                {/* 시네마틱 컷인 레이어 (Act 1: 모바일 3D 주사위 쇼 / Act 2: 전술 컷인 / Act 3: 라운드 정산 쇼타임) */}
                <AnimatePresence>
                    {isCompactMobile && choreography.rollShowcase && !choreography.settlementShowtime && (
                        <m.div
                            key={choreography.rollShowcase.key}
                            initial={{ opacity: 0, scale: 0.9, y: 12 }}
                            animate={{ opacity: 1, scale: 1, y: 0 }}
                            exit={{ opacity: 0, scale: 0.92, y: 16 }}
                            transition={{ type: "spring", stiffness: 360, damping: 26 }}
                            className="pointer-events-none absolute inset-x-3 top-1/2 z-40 -translate-y-1/2 flex justify-center"
                            data-smoke="las-vegas-mobile-roll-showcase"
                        >
                            <div className="w-full max-w-[330px] rounded-2xl border border-amber-300/75 bg-slate-950/95 px-3.5 py-3 shadow-[0_24px_60px_rgba(0,0,0,0.75)] backdrop-blur-xl">
                                <div className="mb-2.5 flex items-center justify-between gap-2 text-[11px] font-black">
                                    <span className="inline-flex min-w-0 items-center gap-1.5 text-amber-200">
                                        {turnPlayer && (
                                            <span
                                                className="inline-block h-2.5 w-2.5 shrink-0 rounded-full ring-1 ring-white/80"
                                                style={{ backgroundColor: getLasVegasPlayerPalette(turnPlayer.seatNo).fill }}
                                            />
                                        )}
                                        <span className="truncate">
                                            {myTurn ? "내 주사위 굴림" : `${turnPlayer?.nickname || "플레이어"} 굴림`}
                                        </span>
                                    </span>
                                    <span className="shrink-0 rounded-full bg-amber-400/20 px-2 py-0.5 text-[10px] font-black text-amber-200">
                                        {choreography.rollShowcase.dice.length}개
                                    </span>
                                </div>
                                <div className="flex flex-wrap items-center justify-center gap-2.5 py-1">
                                    {choreography.rollShowcase.dice.map((face, idx) => (
                                        <TactileDice3D
                                            key={`${choreography.rollShowcase.rollKey}-${idx}`}
                                            value={face}
                                            size={42}
                                            tone={myTurn ? "gold" : "ivory"}
                                            rollKey={choreography.rollShowcase.rollKey}
                                            index={idx}
                                            dataSmoke="las-vegas-mobile-roll-die"
                                        />
                                    ))}
                                </div>
                            </div>
                        </m.div>
                    )}

                    {choreography.tacticalCutIn && !choreography.settlementShowtime && !choreography.rollShowcase && (
                        <m.div
                            key={choreography.tacticalCutIn.key}
                            initial={{ opacity: 0, y: 14, scale: 0.92 }}
                            animate={{ opacity: 1, y: 0, scale: 1 }}
                            exit={{ opacity: 0, y: 10, scale: 0.95 }}
                            transition={{ type: "spring", stiffness: 380, damping: 24 }}
                            className="pointer-events-none absolute inset-x-4 bottom-16 z-40 flex justify-center"
                        >
                            <div className={`game-banner-sweep flex items-center gap-2.5 rounded-2xl border px-4 py-2.5 shadow-2xl backdrop-blur-xl ${
                                choreography.tacticalCutIn.kind === "tie"
                                    ? "border-rose-300/80 bg-rose-950/95 text-rose-50"
                                    : "border-amber-300/80 bg-slate-950/95 text-amber-50"
                            }`}>
                                {choreography.tacticalCutIn.kind === "tie" ? (
                                    <Zap className="h-5 w-5 shrink-0 text-rose-300" />
                                ) : (
                                    <Crown className="h-5 w-5 shrink-0 text-amber-300" />
                                )}
                                <div className="min-w-0">
                                    <div className="truncate text-sm font-black">{choreography.tacticalCutIn.title}</div>
                                    <div className="truncate text-[11px] font-semibold opacity-85">{choreography.tacticalCutIn.subtitle}</div>
                                </div>
                            </div>
                        </m.div>
                    )}

                    {choreography.settlementShowtime && (
                        <m.div
                            key={choreography.settlementShowtime.key}
                            initial={{ opacity: 0, scale: 0.9, y: 14 }}
                            animate={{ opacity: 1, scale: 1, y: 0 }}
                            exit={{ opacity: 0, scale: 0.94, y: -12 }}
                            transition={{ type: "spring", stiffness: 320, damping: 24 }}
                            className="absolute inset-x-3 top-[14%] z-50 mx-auto max-w-[440px] rounded-2xl border-2 border-amber-300/85 bg-slate-950/95 p-4 text-white shadow-[0_24px_70px_rgba(0,0,0,0.75)] backdrop-blur-xl"
                            data-smoke="las-vegas-settlement-showtime"
                        >
                            <div className="flex items-center justify-between gap-2">
                                <div className="flex items-center gap-2 text-sm font-black text-amber-300">
                                    <Sparkles className="h-4 w-4" />
                                    라운드 {choreography.settlementShowtime.roundNo} 정산 쇼타임!
                                </div>
                                <button
                                    type="button"
                                    onClick={choreography.skipChoreography}
                                    className="rounded-full bg-white/15 px-2.5 py-1 text-[10px] font-black text-white hover:bg-white/25"
                                >
                                    닫기
                                </button>
                            </div>
                            <div className="mt-2.5 grid grid-cols-2 gap-1.5 sm:grid-cols-3">
                                {choreography.settlementShowtime.casinos.map((item) => (
                                    <div
                                        key={`settle-card-${item.casinoNo}`}
                                        className="rounded-xl border border-white/15 bg-white/10 px-2.5 py-2 text-[11px]"
                                    >
                                        <div className="flex items-center justify-between font-black text-amber-200">
                                            <span>{item.casinoNo}번</span>
                                            {item.soloSweep && <span className="text-[9px] text-amber-300">독식</span>}
                                        </div>
                                        {item.payouts?.length ? (
                                            <div className="mt-1 space-y-0.5">
                                                {item.payouts.map((pay, idx) => (
                                                    <div key={`pay-${item.casinoNo}-${pay.memberId}-${idx}`} className="flex items-center justify-between gap-1 text-[10px] font-bold">
                                                        <span className="truncate text-white">{pay.nickname}</span>
                                                        <span className="shrink-0 font-black text-emerald-300">+{formatCompactWon(pay.amount)}</span>
                                                    </div>
                                                ))}
                                            </div>
                                        ) : (
                                            <div className="mt-1 text-[10px] font-black text-rose-300">전원 동점 상쇄!</div>
                                        )}
                                    </div>
                                ))}
                            </div>
                        </m.div>
                    )}
                </AnimatePresence>
            </div>

            <GameBottomDockSpacer />
        </>
    );
};

export default LasVegasCasinoFloor;

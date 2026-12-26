import { useCallback, useEffect, useRef, useState } from "react";
import { evaluateCasinoStandings } from "./lasVegasRulesPreview.js";
import { getLasVegasPlayerPalette } from "./lasVegasPalette.js";

const SPEED_KEY = "docky.lasvegas.cinemaSpeed";

const readSpeed = () => {
    try {
        if (typeof window === "undefined") return 1;
        return window.localStorage.getItem(SPEED_KEY) === "2" ? 2 : 1;
    } catch {
        return 1;
    }
};

const getCasinoCenterPct = (boardEl, casinoNo) => {
    if (!boardEl) return { xPct: 50, yPct: 50 };
    const card = boardEl.querySelector(`[data-casino-no="${casinoNo}"]`);
    if (!card) return { xPct: 50, yPct: 50 };
    const br = boardEl.getBoundingClientRect();
    const cr = card.getBoundingClientRect();
    if (!br.width || !br.height) return { xPct: 50, yPct: 50 };
    return {
        xPct: ((cr.left + cr.width / 2 - br.left) / br.width) * 100,
        yPct: ((cr.top + cr.height / 2 - br.top) / br.height) * 100,
    };
};

/**
 * 라스베가스 4막 시네마틱 연출 디렉터.
 * - Act 1: 주사위 컵 스캐터 (diceCup Foley)
 * - Act 2: 카지노 착지 충격파 + 동점 상쇄("⚡ 동점 상쇄 발동!") / 1위 탈환("👑 1위 탈환!") 전술 컷인
 * - Act 3: 라운드 정산 쇼타임 (lastRoundSettlement 기반 — 동점 탈락 + 지폐 획득 + cashRegister + 코인 분수)
 * - Act 4: 최종 우승 잭팟 스포트라이트
 * - 모든 연출은 비차단(pointer-events-none / 스킵 버튼) + 1x/2x 속도 토글 + reducedMotion 완벽 준수.
 */
export const useLasVegasChoreography = ({
    roomStatus = "WAITING",
    roundNo = 0,
    currentRoll = [],
    casinos = [],
    players = [],
    lastPlacedMemberId = null,
    lastPlacedCasinoNo = null,
    lastPlacedDiceCount = 0,
    lastPlacedAt = null,
    lastRoundSettlement = null,
    isFinished = false,
    reducedMotion = false,
    playFoley = () => {},
    haptic = () => {},
    confetti = () => {},
    boardRef = null,
    fxCanvasRef = null,
}) => {
    const [speedMultiplier, setSpeedMultiplier] = useState(readSpeed);
    const [slamCasinoNo, setSlamCasinoNo] = useState(null);
    const [tieShakeCasinoNo, setTieShakeCasinoNo] = useState(null);
    const [tacticalCutIn, setTacticalCutIn] = useState(null);
    const [settlementShowtime, setSettlementShowtime] = useState(null);
    const [rollShowcase, setRollShowcase] = useState(null);

    const timersRef = useRef([]);
    const prevRollSigRef = useRef("");
    const prevPlacedSigRef = useRef("");
    const seenSettlementRoundRef = useRef(0);
    const prevFinishedRef = useRef(isFinished);
    const mountedRef = useRef(false);

    const clearTimers = useCallback(() => {
        timersRef.current.forEach((id) => window.clearTimeout(id));
        timersRef.current = [];
    }, []);

    const schedule = useCallback((fn, ms) => {
        const scaled = reducedMotion ? 0 : Math.max(40, Math.round(ms / speedMultiplier));
        const id = window.setTimeout(fn, scaled);
        timersRef.current.push(id);
        return id;
    }, [reducedMotion, speedMultiplier]);

    const toggleSpeed = useCallback(() => {
        setSpeedMultiplier((prev) => {
            const next = prev === 1 ? 2 : 1;
            try {
                window.localStorage.setItem(SPEED_KEY, String(next));
            } catch {
                // ignore
            }
            return next;
        });
    }, []);

    const skipChoreography = useCallback(() => {
        clearTimers();
        setSlamCasinoNo(null);
        setTieShakeCasinoNo(null);
        setTacticalCutIn(null);
        setSettlementShowtime(null);
        setRollShowcase(null);
    }, [clearTimers]);

    useEffect(() => () => clearTimers(), [clearTimers]);

    // 초기 마운트 시 기존 상태에 대한 중복 연출 방지
    useEffect(() => {
        if (!mountedRef.current) {
            mountedRef.current = true;
            prevRollSigRef.current = Array.isArray(currentRoll) ? currentRoll.join(",") : "";
            prevPlacedSigRef.current = `${lastPlacedAt || ""}:${lastPlacedMemberId || 0}:${lastPlacedCasinoNo || 0}:${lastPlacedDiceCount || 0}`;
            if (lastRoundSettlement?.roundNo) {
                seenSettlementRoundRef.current = Number(lastRoundSettlement.roundNo);
            }
            prevFinishedRef.current = isFinished;
        }
    }, [currentRoll, isFinished, lastPlacedAt, lastPlacedCasinoNo, lastPlacedDiceCount, lastPlacedMemberId, lastRoundSettlement]);

    // Act 1: 주사위 컵 스캐터 + 모바일 3D 주사위 굴림 쇼케이스 트리거
    const rollSig = Array.isArray(currentRoll) ? currentRoll.join(",") : "";
    useEffect(() => {
        if (!mountedRef.current) return;
        if (!rollSig) {
            setRollShowcase(null);
            prevRollSigRef.current = "";
            return;
        }
        if (rollSig !== prevRollSigRef.current && String(roomStatus).toUpperCase() === "PLAYING") {
            playFoley("diceCup");
            haptic("dice");
            const sortedDice = [...currentRoll].map(Number).filter((n) => n >= 1 && n <= 6).sort((a, b) => a - b);
            if (sortedDice.length > 0 && !reducedMotion) {
                const showcaseKey = `roll-${Date.now()}-${rollSig}`;
                setRollShowcase({
                    key: showcaseKey,
                    rollKey: `${roundNo}-${rollSig}-${Date.now()}`,
                    dice: sortedDice,
                });
                schedule(() => {
                    setRollShowcase((prev) => (prev?.key === showcaseKey ? null : prev));
                }, 1150);
            }
        }
        prevRollSigRef.current = rollSig;
    }, [currentRoll, haptic, playFoley, reducedMotion, rollSig, roomStatus, roundNo, schedule]);

    // Act 2: 카지노 착지 충격파 + 동점 상쇄 / 1위 탈환 전술 컷인
    const placedSig = `${lastPlacedAt || ""}:${lastPlacedMemberId || 0}:${lastPlacedCasinoNo || 0}:${lastPlacedDiceCount || 0}`;
    useEffect(() => {
        if (!mountedRef.current) return;
        if (!lastPlacedCasinoNo || placedSig === prevPlacedSigRef.current) {
            prevPlacedSigRef.current = placedSig;
            return;
        }
        prevPlacedSigRef.current = placedSig;

        const targetCasino = (casinos || []).find((c) => Number(c.casinoNo) === Number(lastPlacedCasinoNo));
        const actor = (players || []).find((p) => Number(p.memberId) === Number(lastPlacedMemberId));
        const palette = getLasVegasPlayerPalette(actor?.seatNo || 1);
        const center = getCasinoCenterPct(boardRef?.current, lastPlacedCasinoNo);

        setSlamCasinoNo(Number(lastPlacedCasinoNo));
        fxCanvasRef?.current?.emitDiceSlam?.(center.xPct, center.yPct, palette.fill);
        playFoley("chip");
        haptic("chip");

        if (targetCasino) {
            const standings = evaluateCasinoStandings(targetCasino, players);
            const actorRow = standings.rows.find((r) => Number(r.memberId) === Number(lastPlacedMemberId));

            if (actorRow?.isTiedOut) {
                setTieShakeCasinoNo(Number(lastPlacedCasinoNo));
                fxCanvasRef?.current?.emitTieClash?.(center.xPct, center.yPct);
                playFoley("tieClash");
                haptic("bust");
                setTacticalCutIn({
                    key: `tie-${Date.now()}`,
                    kind: "tie",
                    title: `${lastPlacedCasinoNo}번 카지노 동점 상쇄 발동!`,
                    subtitle: `${actor?.nickname || "플레이어"}님이 동점을 만들어 같은 개수 주사위가 탈락 위기입니다`,
                });
            } else if (actorRow?.rank === 1 && standings.rows.length > 1) {
                setTacticalCutIn({
                    key: `lead-${Date.now()}`,
                    kind: "lead",
                    title: `${lastPlacedCasinoNo}번 카지노 1위 등극!`,
                    subtitle: `${actor?.nickname || "플레이어"}님이 ${actorRow.count}개로 선두에 섰습니다`,
                });
            }
        }

        schedule(() => {
            setSlamCasinoNo(null);
            setTieShakeCasinoNo(null);
        }, 720);
        schedule(() => {
            setTacticalCutIn(null);
        }, 1650);
    }, [boardRef, casinos, fxCanvasRef, haptic, lastPlacedCasinoNo, lastPlacedMemberId, placedSig, playFoley, players, schedule]);

    // Act 3: 라운드 정산 쇼타임 (lastRoundSettlement 기반)
    useEffect(() => {
        if (!mountedRef.current) return;
        const settledRound = Number(lastRoundSettlement?.roundNo || 0);
        if (!settledRound || settledRound <= seenSettlementRoundRef.current) return;
        if (!Array.isArray(lastRoundSettlement?.casinos) || !lastRoundSettlement.casinos.length) return;

        seenSettlementRoundRef.current = settledRound;
        playFoley("cashRegister");
        haptic("win");
        setSettlementShowtime({
            key: `settle-${settledRound}-${Date.now()}`,
            roundNo: settledRound,
            casinos: lastRoundSettlement.casinos,
        });

        // 정산된 카지노들에서 순차 황금 코인 분수 발사
        lastRoundSettlement.casinos.forEach((item, idx) => {
            schedule(() => {
                const pt = getCasinoCenterPct(boardRef?.current, item.casinoNo);
                if (item.payouts?.length) {
                    fxCanvasRef?.current?.emitCashFountain?.(pt.xPct, pt.yPct);
                } else if (item.cancelledMemberIds?.length) {
                    fxCanvasRef?.current?.emitTieClash?.(pt.xPct, pt.yPct);
                }
            }, idx * 140);
        });

        schedule(() => {
            setSettlementShowtime(null);
        }, 2800);
    }, [boardRef, fxCanvasRef, haptic, lastRoundSettlement, playFoley, schedule]);

    // Act 4: 최종 우승 잭팟 피날레
    useEffect(() => {
        if (!mountedRef.current) return;
        if (isFinished && !prevFinishedRef.current) {
            playFoley("win");
            haptic("win");
            confetti({ count: 64 });
            fxCanvasRef?.current?.emitJackpotSweep?.();
        }
        prevFinishedRef.current = isFinished;
    }, [confetti, fxCanvasRef, haptic, isFinished, playFoley]);

    const isPlayingChoreography = Boolean(slamCasinoNo || tacticalCutIn || settlementShowtime || rollShowcase);

    return {
        speedMultiplier,
        toggleSpeed,
        skipChoreography,
        isPlayingChoreography,
        slamCasinoNo,
        tieShakeCasinoNo,
        tacticalCutIn,
        settlementShowtime,
        rollShowcase,
        roundNo,
    };
};

export default useLasVegasChoreography;

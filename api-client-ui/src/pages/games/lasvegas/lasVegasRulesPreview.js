import { formatCompactWon } from "./lasVegasPalette.js";

/**
 * 백엔드 LasVegasGameService.settleRound()와 100% 동일한 순수 규칙 시뮬레이터.
 * - 각 카지노의 실시간 1위/2위/독식/동점 상쇄 상태를 계산하고,
 * - 내가 주사위를 배팅했을 때의 전술 임팩트("1위 탈환!", "동점 폭파!", "독식!")를 즉시 미리 보여준다.
 */
export const evaluateCasinoStandings = (casino, players = []) => {
    const moneyCards = [...(Array.isArray(casino?.moneyCards) ? casino.moneyCards : [])]
        .map(Number)
        .filter((n) => Number.isFinite(n) && n > 0)
        .sort((a, b) => b - a);

    const diceByPlayer = casino?.diceByPlayer && typeof casino.diceByPlayer === "object"
        ? casino.diceByPlayer
        : {};

    const playerMap = new Map();
    (players || []).forEach((p) => {
        const id = Number(p?.memberId || 0);
        if (id) playerMap.set(id, p);
    });

    const entries = Object.entries(diceByPlayer)
        .map(([id, count]) => ({
            memberId: Number(id),
            count: Number(count || 0),
        }))
        .filter((entry) => entry.memberId > 0 && entry.count > 0);

    const freq = new Map();
    entries.forEach((e) => freq.set(e.count, (freq.get(e.count) || 0) + 1));

    const soloSweep = entries.length === 1;
    const totalMoney = moneyCards.reduce((sum, n) => sum + n, 0);

    const uniqueRanked = entries
        .filter((e) => (freq.get(e.count) || 0) === 1)
        .sort((a, b) => b.count - a.count);

    const rankByMemberId = new Map();
    const payoutByMemberId = new Map();

    if (soloSweep && uniqueRanked.length === 1) {
        const soloId = uniqueRanked[0].memberId;
        rankByMemberId.set(soloId, 1);
        payoutByMemberId.set(soloId, totalMoney);
    } else {
        uniqueRanked.forEach((entry, idx) => {
            rankByMemberId.set(entry.memberId, idx + 1);
            payoutByMemberId.set(entry.memberId, idx < moneyCards.length ? moneyCards[idx] : 0);
        });
    }

    const rows = entries
        .map((entry) => {
            const player = playerMap.get(entry.memberId);
            const isTiedOut = (freq.get(entry.count) || 0) > 1;
            const rank = isTiedOut ? null : (rankByMemberId.get(entry.memberId) ?? null);
            const projectedAmount = isTiedOut ? 0 : (payoutByMemberId.get(entry.memberId) || 0);
            return {
                memberId: entry.memberId,
                nickname: player?.nickname || `P${entry.memberId}`,
                seatNo: Number(player?.seatNo || 1),
                bot: Boolean(player?.bot),
                profileUrl: player?.profileUrl || "",
                level: player?.level ?? null,
                rewardTier: player?.rewardTier || "",
                frameCode: player?.frameCode || "",
                count: entry.count,
                isTiedOut,
                rank,
                projectedAmount,
                isSoloSweep: soloSweep && rank === 1,
            };
        })
        .sort((a, b) => b.count - a.count || a.seatNo - b.seatNo);

    const tiedCount = rows.filter((r) => r.isTiedOut).length;

    return {
        moneyCards,
        totalMoney,
        rows,
        soloSweep,
        hasTieCancellation: tiedCount > 0,
        tiedMemberIds: rows.filter((r) => r.isTiedOut).map((r) => r.memberId),
        payoutByMemberId,
        rankByMemberId,
    };
};

export const previewBetImpact = (casino, myMemberId, addDiceCount, players = []) => {
    const myId = Number(myMemberId || 0);
    const add = Number(addDiceCount || 0);
    if (!myId || add <= 0) return null;

    const before = evaluateCasinoStandings(casino, players);
    const nextDice = { ...(casino?.diceByPlayer || {}) };
    nextDice[String(myId)] = Number(nextDice[String(myId)] || 0) + add;
    const after = evaluateCasinoStandings({ ...casino, diceByPlayer: nextDice }, players);

    const beforeMe = before.rows.find((r) => r.memberId === myId);
    const afterMe = after.rows.find((r) => r.memberId === myId);
    const beforeOwn = beforeMe?.projectedAmount || 0;
    const afterOwn = afterMe?.projectedAmount || 0;

    let beforeOpponentTotal = 0;
    before.rows.forEach((r) => {
        if (r.memberId !== myId) beforeOpponentTotal += r.projectedAmount;
    });
    let afterOpponentTotal = 0;
    after.rows.forEach((r) => {
        if (r.memberId !== myId) afterOpponentTotal += r.projectedAmount;
    });
    const deniedOpponent = Math.max(0, beforeOpponentTotal - afterOpponentTotal);

    if (afterMe?.isSoloSweep) {
        return {
            kind: "solo",
            label: `독식 +${formatCompactWon(afterOwn)}`,
            tone: "bg-amber-400 text-slate-950",
        };
    }
    if (afterMe?.isTiedOut) {
        if (deniedOpponent >= 50000) {
            return {
                kind: "tie-bomb",
                label: `동점 폭파! (-${formatCompactWon(deniedOpponent)})`,
                tone: "bg-rose-500 text-white",
            };
        }
        return {
            kind: "tie-warn",
            label: "동점 상쇄 주의!",
            tone: "bg-rose-600 text-white",
        };
    }
    if (beforeMe?.isTiedOut && !afterMe?.isTiedOut && afterOwn > 0) {
        return {
            kind: "escape",
            label: `동점 탈출 +${formatCompactWon(afterOwn)}`,
            tone: "bg-emerald-400 text-slate-950",
        };
    }
    if (afterMe?.rank === 1 && beforeMe?.rank !== 1) {
        return {
            kind: "steal-first",
            label: `1위 탈환 +${formatCompactWon(afterOwn)}`,
            tone: "bg-amber-400 text-slate-950",
        };
    }
    if (afterMe?.rank === 1) {
        return {
            kind: "hold-first",
            label: `1위 굳히기 (${formatCompactWon(afterOwn)})`,
            tone: "bg-emerald-500 text-white",
        };
    }
    if (afterOwn > beforeOwn) {
        return {
            kind: "gain",
            label: `${afterMe?.rank || 2}위 확보 +${formatCompactWon(afterOwn)}`,
            tone: "bg-sky-400 text-slate-950",
        };
    }
    return {
        kind: "stack",
        label: `+${add}개 추가`,
        tone: "bg-slate-800 text-amber-200",
    };
};

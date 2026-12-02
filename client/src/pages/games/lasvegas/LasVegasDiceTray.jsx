import { useMemo } from "react";
import { Dices, Sparkles } from "lucide-react";
import { TactileDice3D } from "../../../game-motion/index.js";
import { getLasVegasPlayerPalette, LAS_VEGAS_CASINO_THEMES } from "./lasVegasPalette.js";
import { previewBetImpact } from "./lasVegasRulesPreview.js";

/**
 * 시네마틱 카지노 주사위 트레이 & 모바일 하단 고정 액션 독.
 * - 굴린 주사위를 눈금별 3D 입체 주사위로 보여주고, 각 배팅 버튼에 실시간 전술 임팩트("1위 탈환 +9만", "동점 폭파!")를 표기한다.
 * - 버튼 호버 시 해당 카지노 테이블이 황금 점등되어 시선과 조작이 자연스럽게 연결된다.
 * - 스모크 계약(`las-vegas-action-availability-panel`, `las-vegas-roll-action`, `las-vegas-bet-action`, `las-vegas-dice-face`) 100% 유지.
 */
export const LasVegasDiceTray = ({
    roomStatus = "WAITING",
    myTurn = false,
    canRoll = false,
    canBet = false,
    currentRoll = [],
    currentRollCountByFace = {},
    casinos = [],
    players = [],
    myMemberId = null,
    turnPlayer = null,
    onRoll = () => {},
    onBet = () => {},
    onHoverBetFace = () => {},
}) => {
    const normalizedStatus = String(roomStatus || "WAITING").toUpperCase();
    const faceEntries = useMemo(
        () => Object.entries(currentRollCountByFace || {})
            .map(([face, count]) => ({ face: Number(face), count: Number(count || 0) }))
            .filter((e) => e.face >= 1 && e.face <= 6 && e.count > 0)
            .sort((a, b) => a.face - b.face),
        [currentRollCountByFace],
    );
    const rolledDiceCount = faceEntries.reduce((sum, e) => sum + e.count, 0);
    const rollKey = Array.isArray(currentRoll) ? currentRoll.join("-") : "";
    const turnPalette = getLasVegasPlayerPalette(turnPlayer?.seatNo || 1);

    const impactByFace = useMemo(() => {
        const map = new Map();
        if (!canBet) return map;
        faceEntries.forEach(({ face, count }) => {
            const casino = (casinos || []).find((c) => Number(c.casinoNo) === face);
            if (casino) {
                map.set(face, previewBetImpact(casino, myMemberId, count, players));
            }
        });
        return map;
    }, [canBet, casinos, faceEntries, myMemberId, players]);

    const sortedRoll = useMemo(
        () => [...(Array.isArray(currentRoll) ? currentRoll : [])].sort((a, b) => Number(a) - Number(b)),
        [currentRoll],
    );

    const renderActionButtons = (compact = false) => (
        <div className="flex flex-wrap items-stretch gap-2">
            <button
                type="button"
                className={`inline-flex min-h-11 items-center justify-center gap-2 rounded-xl bg-gradient-to-r from-amber-400 via-yellow-400 to-amber-500 px-4 py-2 text-xs font-black text-slate-950 shadow-lg shadow-amber-500/25 transition hover:brightness-105 active:scale-95 disabled:cursor-not-allowed disabled:opacity-40 sm:text-sm ${
                    canRoll ? "lv-marquee-pulse" : ""
                }`}
                disabled={!canRoll}
                onClick={onRoll}
                data-smoke={compact ? undefined : "las-vegas-roll-action"}
            >
                <Dices className="h-4 w-4" />
                주사위 굴리기
            </button>

            {canBet && faceEntries.map(({ face, count }) => {
                const impact = impactByFace.get(face);
                const casinoTitle = LAS_VEGAS_CASINO_THEMES[face]?.name || `${face}번`;
                return (
                    <button
                        key={`bet-face-${face}-${compact ? "dock" : "main"}`}
                        type="button"
                        onMouseEnter={() => onHoverBetFace(face)}
                        onMouseLeave={() => onHoverBetFace(null)}
                        onFocus={() => onHoverBetFace(face)}
                        onBlur={() => onHoverBetFace(null)}
                        onClick={() => {
                            onHoverBetFace(null);
                            onBet(face);
                        }}
                        data-smoke={compact ? undefined : "las-vegas-bet-action"}
                        className="group inline-flex min-h-11 flex-col items-start justify-center rounded-xl border border-amber-300/45 bg-slate-950/90 px-3 py-1.5 text-left text-white shadow-md transition hover:border-amber-300 hover:bg-slate-900 active:scale-95"
                    >
                        <div className="flex items-center gap-1.5 whitespace-nowrap text-xs font-black">
                            <span>{face}번 배팅 ({count}개)</span>
                            <span className="hidden text-[10px] font-bold text-slate-400 sm:inline">· {casinoTitle}</span>
                        </div>
                        {impact && (
                            <span className={`mt-0.5 rounded-full px-1.5 py-0.5 text-[9px] font-black leading-none ${impact.tone}`}>
                                {impact.label}
                            </span>
                        )}
                    </button>
                );
            })}
        </div>
    );

    return (
        <>
            <div
                className={`mb-3 space-y-2.5 rounded-2xl border p-3 transition-all duration-300 ${
                    myTurn && normalizedStatus === "PLAYING"
                        ? "game-turn-spotlight border-amber-300/65 bg-slate-950/65 shadow-lg backdrop-blur-md"
                        : "border-white/15 bg-slate-950/45 backdrop-blur-sm"
                }`}
                data-smoke="las-vegas-action-availability-panel"
                data-room-status={normalizedStatus}
                data-my-turn={myTurn ? "true" : "false"}
                data-can-roll={canRoll ? "true" : "false"}
                data-can-bet={canBet ? "true" : "false"}
                data-rolled-dice={rolledDiceCount}
            >
                <div className="flex flex-wrap items-center justify-between gap-2">
                    <div className="flex items-center gap-2 text-xs font-black text-amber-100">
                        <span
                            className="inline-block h-2.5 w-2.5 rounded-full ring-2 ring-white/70"
                            style={{ backgroundColor: turnPalette.fill }}
                        />
                        <span>
                            {canRoll
                                ? "내 차례 · 주사위를 굴려 카지노 후보를 여세요"
                                : canBet
                                    ? "배팅 선택 · 아래 버튼이나 빛나는 카지노 카드를 직접 탭하세요"
                                    : turnPlayer
                                        ? `${turnPlayer.nickname}님의 차례를 관전 중입니다`
                                        : "카지노 테이블 대기 중"}
                        </span>
                    </div>
                    {canBet && (
                        <span className="inline-flex items-center gap-1 rounded-full bg-amber-400/20 px-2 py-0.5 text-[10px] font-black text-amber-200">
                            <Sparkles className="h-3 w-3" />
                            같은 눈 모두 배치
                        </span>
                    )}
                </div>

                {renderActionButtons(false)}

                {sortedRoll.length > 0 && (
                    <div className="flex flex-wrap items-center gap-2 rounded-xl border border-white/15 bg-black/30 px-3 py-2">
                        <span className="text-[10px] font-black uppercase tracking-wider text-amber-200">
                            굴림 결과 ({sortedRoll.length}개)
                        </span>
                        <div className="flex flex-wrap items-center gap-2">
                            {sortedRoll.map((face, idx) => (
                                <button
                                    key={`${rollKey}-${idx}`}
                                    type="button"
                                    disabled={!canBet}
                                    onMouseEnter={() => canBet && onHoverBetFace(face)}
                                    onMouseLeave={() => onHoverBetFace(null)}
                                    onClick={() => canBet && onBet(face)}
                                    className={canBet ? "cursor-pointer transition hover:-translate-y-1 active:scale-95" : "cursor-default"}
                                    aria-label={canBet ? `${face}번 주사위 클릭으로 ${face}번 카지노 배팅` : `주사위 눈 ${face}`}
                                >
                                    <TactileDice3D
                                        value={face}
                                        size={36}
                                        tone="ivory"
                                        rollKey={rollKey}
                                        index={idx}
                                        dataSmoke="las-vegas-dice-face"
                                    />
                                </button>
                            ))}
                        </div>
                    </div>
                )}
            </div>
        </>
    );
};

export default LasVegasDiceTray;

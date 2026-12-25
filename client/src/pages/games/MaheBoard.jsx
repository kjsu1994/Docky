import { lazy, Suspense, useEffect, useMemo, useRef, useState } from "react";
import { Box, Crown, Dices, FastForward, Shield } from "lucide-react";
import { notifyError } from "../../utils/toast.js";
import { getTabletopSeatNo } from "../../adapters/tabletopGameAdapter.js";
import { useGameGsapMotion } from "../../hooks/useGameGsapMotion.js";
import { AnimatedNumber, GamePhaseBanner, TactileDice3D, useGameFx } from "../../game-motion/index.js";
import { GameBottomActionDock, GameBottomDockSpacer } from "../../components/game-shell/index.js";
import { MaheIslandStage } from "./mahe/MaheIslandStage.jsx";
import { getMaheTurtlePalette, MaheTurtleArt } from "./mahe/MaheAnimatedTurtle.jsx";
import { useMaheChoreography } from "./mahe/useMaheChoreography.js";

const Mahe3DStage = lazy(() => import("./mahe/Mahe3DStage.jsx").then((m) => ({ default: m.Mahe3DStage })));

const MAHE_VIEW_MODE_KEY = "docky.mahe.viewMode";
const readMaheViewMode = () => {
  try {
    if (typeof window === "undefined") return "3d";
    return window.localStorage.getItem(MAHE_VIEW_MODE_KEY) === "2d" ? "2d" : "3d";
  } catch {
    return "3d";
  }
};

const get = (obj, snake, camel, fallback = undefined) => obj?.[camel] ?? obj?.[snake] ?? fallback;
const listOf = (value) => (Array.isArray(value) ? value : []);
const seatNoOf = (player) => Number(getTabletopSeatNo(player) || 0);
const MAHE_GSAP_SELECTORS = [
  '[data-gsap="mahe-dice-face"]',
];
const MAHE_MOTION_FROM = { y: -3, scale: 0.96 };
const MAHE_MOTION_TO = { y: 0, scale: 1, duration: 0.16, stagger: 0.012, ease: "power3.out" };

const TabletopHistoryEmptyArt = ({ tone = "slate", gameLabel = "기록", nextLabel = "첫 행동" }) => {
  const palette = {
    slate: { bg: "#0f172a", node: "#38bdf8", accent: "#f59e0b", line: "#e2e8f0", soft: "#dbeafe" },
    blokus: { bg: "#111827", node: "#06b6d4", accent: "#a855f7", line: "#e0f2fe", soft: "#cffafe" },
    mahe: { bg: "#064e3b", node: "#22c55e", accent: "#facc15", line: "#dcfce7", soft: "#bbf7d0" },
    catan: { bg: "#451a03", node: "#f59e0b", accent: "#0ea5e9", line: "#fef3c7", soft: "#fde68a" },
    "six-nimmt": { bg: "#7f1d1d", node: "#f97316", accent: "#84cc16", line: "#fff7ed", soft: "#fed7aa" },
  }[tone] || {
    bg: "#0f172a",
    node: "#38bdf8",
    accent: "#f59e0b",
    line: "#e2e8f0",
    soft: "#dbeafe",
  };
  const nodes = [
    { key: "start", x: 48, y: 66, label: "시작", fill: palette.node },
    { key: "action", x: 128, y: 38, label: nextLabel, fill: palette.accent },
    { key: "log", x: 208, y: 70, label: "기록", fill: "#64748b" },
  ];
  return (
    <svg
      viewBox="0 0 260 116"
      role="img"
      aria-label={`${gameLabel} 첫 기록 대기 안내`}
      className="h-auto w-full"
      data-smoke="tabletop-history-empty-art"
    >
      <rect x="8" y="8" width="244" height="100" rx="18" fill={palette.bg} />
      <path d="M48 66C78 20 112 28 140 48s55 44 88 6" fill="none" stroke={palette.line} strokeWidth="5" strokeLinecap="round" opacity=".82" />
      <rect x="28" y="84" width="204" height="12" rx="6" fill={palette.soft} opacity=".22" />
      {nodes.map((node) => (
        <g key={node.key} data-smoke="tabletop-history-empty-node" data-history-node={node.key}>
          <circle cx={node.x} cy={node.y} r="17" fill={node.fill} stroke="#ffffff" strokeWidth="4" />
          <text x={node.x} y={node.y + 4} textAnchor="middle" fontSize="8" fontWeight="900" fill="#ffffff">{node.label}</text>
        </g>
      ))}
      <text x="22" y="26" fontSize="9" fontWeight="900" fill="#bfdbfe">최근 행동</text>
      <text x="238" y="26" textAnchor="end" fontSize="9" fontWeight="900" fill="#e2e8f0">{gameLabel}</text>
    </svg>
  );
};

const TabletopHistoryEmptyState = ({
  game = "tabletop",
  title = "아직 기록이 없습니다",
  detail = "첫 행동이 끝나면 이 영역에 최근 기록이 표시됩니다.",
  nextAction = "첫 행동",
}) => {
  const gameLabel = game === "mahe" ? "마헤" : title;
  const items = [
    { label: "현재 상태", value: "기록 대기", detail: "아직 서버가 전달한 행동 로그가 없습니다." },
    { label: "다음 변화", value: nextAction, detail: "첫 행동이 처리되면 최근 기록, 주체, 결과가 같은 위치에 표시됩니다." },
  ];
  return (
    <div
      className="overflow-hidden rounded-xl border border-line bg-control/60 p-2"
      data-smoke="tabletop-history-empty-state"
      data-history-game={game}
    >
      <div className="grid gap-2 sm:grid-cols-[minmax(0,190px)_1fr]">
        <div className="overflow-hidden rounded-lg bg-slate-950">
          <TabletopHistoryEmptyArt tone={game} gameLabel={gameLabel} nextLabel={nextAction} />
        </div>
        <div className="min-w-0 p-1">
          <div className="text-xs font-black text-ink">{title}</div>
          <div className="mt-1 text-[11px] font-bold leading-relaxed text-ink-muted">{detail}</div>
          <div className="mt-2 grid gap-1.5">
            {items.map((item) => (
              <div key={item.label} className="rounded-lg border border-line/60 bg-surface px-2 py-1.5" data-smoke="tabletop-history-empty-item">
                <div className="text-[9px] font-black text-ink-subtle">{item.label}</div>
                <div className="text-[11px] font-black text-ink">{item.value}</div>
                <div className="text-[10px] font-bold leading-snug text-ink-muted">{item.detail}</div>
              </div>
            ))}
          </div>
        </div>
      </div>
    </div>
  );
};

const maheEventLabels = {
  ROLL_DIE: "주사위",
  STOP_ROLLING: "멈춤",
  CHOOSE_DICE_COUNT: "주사위 개수 지정",
  MOVE: "이동",
  SCORE: "알 획득",
  BUST: "버스트",
};

const maheRiskToneClasses = {
  ready: "border-line bg-control/70 text-ink-muted",
  safe: "border-emerald-500/25 bg-emerald-500/10 text-emerald-700 dark:text-emerald-300",
  caution: "border-amber-500/30 bg-amber-500/10 text-amber-700 dark:text-amber-300",
  danger: "border-rose-500/35 bg-rose-500/15 text-rose-700 dark:text-rose-300",
  bust: "border-rose-500/45 bg-rose-500/20 text-rose-800 dark:text-rose-200",
};

const buildMaheDiceSumRows = (diceCount) => {
  const sums = new Map();
  const walk = (depth, sum) => {
    if (depth === diceCount) {
      sums.set(sum, (sums.get(sum) || 0) + 1);
      return;
    }
    for (let face = 1; face <= 6; face += 1) {
      walk(depth + 1, sum + face);
    }
  };
  walk(0, 0);
  return Array.from(sums.entries())
    .map(([sum, ways]) => ({ sum, ways }))
    .sort((left, right) => left.sum - right.sum);
};

const maheDiceSumsByCount = {
  1: buildMaheDiceSumRows(1),
  2: buildMaheDiceSumRows(2),
  3: buildMaheDiceSumRows(3),
};

const summarizeMaheDiceChoice = (diceCount, activePosition, trackSize) => {
  const rows = maheDiceSumsByCount[diceCount] || [];
  const totalWays = rows.reduce((sum, row) => sum + row.ways, 0);
  const safeRows = rows.filter((row) => row.sum <= 7);
  const safeWays = safeRows.reduce((sum, row) => sum + row.ways, 0);
  const bustWays = totalWays - safeWays;
  const scoreWays = safeRows.reduce((sum, row) => {
    const steps = row.sum * diceCount;
    return sum + (activePosition + steps >= trackSize ? row.ways : 0);
  }, 0);
  const safeSteps = safeRows.map((row) => row.sum * diceCount);
  const expectedSafeSteps = safeWays
    ? safeRows.reduce((sum, row) => sum + row.sum * diceCount * row.ways, 0) / safeWays
    : 0;

  return {
    diceCount,
    safePercent: totalWays ? Math.round((safeWays / totalWays) * 100) : 0,
    bustPercent: totalWays ? Math.round((bustWays / totalWays) * 100) : 0,
    scorePercent: totalWays ? Math.round((scoreWays / totalWays) * 100) : 0,
    minSafeSteps: safeSteps.length ? Math.min(...safeSteps) : 0,
    maxSafeSteps: safeSteps.length ? Math.max(...safeSteps) : 0,
    expectedSafeSteps: Math.round(expectedSafeSteps * 10) / 10,
  };
};

const MaheScoreTurtleBadge = ({ seatNo, isActive = false, isWinner = false, isMe = false, isHighlighted = false }) => (
  <span data-smoke="mahe-turtle-art" className="inline-flex items-center">
    <MaheTurtleArt
      seatNo={seatNo}
      compact
      mood={isWinner ? "happy" : "idle"}
      isActive={isActive}
      isMe={isMe}
      isHighlighted={isHighlighted}
    />
  </span>
);

const MaheBoard = ({ gameState, players: roomPlayers = [], mySeatNo, onAction }) => {
  const maheBoardRef = useRef(null);
  const oceanFxRef = useRef(null);
  const [highlightedSeatNo, setHighlightedSeatNo] = useState(null);
  const trackSize = Number(get(gameState, "track_size", "trackSize", 21));
  const variantName = get(gameState, "variant_name", "variantName", "본게임");
  const phase = gameState?.phase || "ROLLING";
  const activeSeatNo = Number(get(gameState, "active_seat_no", "activeSeatNo", 0));
  const decisionSeatNo = Number(get(gameState, "decision_seat_no", "decisionSeatNo", 0));
  const currentEgg = get(gameState, "current_egg", "currentEgg", null);
  const dice = get(gameState, "dice", "dice", []);
  const diceSum = Number(get(gameState, "dice_sum", "diceSum", 0));
  const turtles = get(gameState, "turtles", "turtles", []);
  const stacks = get(gameState, "stacks", "stacks", []);
  const scores = get(gameState, "scores", "scores", []);
  const eggDeck = get(gameState, "egg_deck", "eggDeck", []);
  const finalEggRound = Boolean(get(gameState, "final_egg_round", "finalEggRound", false));
  const moveHistory = get(gameState, "move_history", "moveHistory", []);
  const activeTurtle = turtles.find((turtle) => Number(get(turtle, "seat_no", "seatNo", 0)) === activeSeatNo);
  const activePosition = Number(activeTurtle?.position || 0);
  const projectedDiceCount = dice.length || 1;
  const projectedSteps = diceSum > 0 && diceSum <= 7 ? diceSum * projectedDiceCount : 0;
  const projectedDestination = projectedSteps ? (activePosition + projectedSteps) % trackSize : activePosition;
  const projectedScores = projectedSteps ? activePosition + projectedSteps >= trackSize : false;
  const safeRemaining = Math.max(0, 7 - diceSum);
  const diceRollsLeft = Math.max(0, 3 - dice.length);
  const nextSafeRolls = dice.length > 0 && diceRollsLeft > 0
    ? [1, 2, 3, 4, 5, 6].filter((value) => value <= safeRemaining)
    : [];
  const nextBustRolls = dice.length > 0 && diceRollsLeft > 0
    ? [1, 2, 3, 4, 5, 6].filter((value) => value > safeRemaining)
    : [];
  const stopSteps = diceSum > 0 && diceSum <= 7 ? diceSum * dice.length : 0;
  const stopScores = stopSteps > 0 && activePosition + stopSteps >= trackSize;
  const isBust = diceSum > 7;
  const riskLevel = isBust
    ? "bust"
    : dice.length === 0
      ? "ready"
      : safeRemaining <= 1
        ? "danger"
        : safeRemaining <= 3
          ? "caution"
          : "safe";
  const riskLabel = isBust
    ? "합계 초과"
    : dice.length === 0
      ? "첫 주사위는 안전"
      : diceRollsLeft === 0
        ? "세 번째 주사위 자동 이동"
        : `다음 주사위 위험 ${nextBustRolls.length}/6`;

  const stackByPosition = useMemo(() => {
    const next = new Map();
    stacks.forEach((stack) => next.set(Number(stack.position), get(stack, "seat_nos", "seatNos", [])));
    return next;
  }, [stacks]);

  const activeStackSeatNos = stackByPosition.get(activePosition) || (activeSeatNo ? [activeSeatNo] : []);
  const activeStackIndex = activeStackSeatNos.indexOf(activeSeatNo);
  const activeMovingSeatNos = activeStackIndex >= 0 ? activeStackSeatNos.slice(activeStackIndex) : (activeSeatNo ? [activeSeatNo] : []);
  const activeStackTopSeatNo = activeStackSeatNos.length ? activeStackSeatNos[activeStackSeatNos.length - 1] : activeSeatNo;
  const projectedScorerSeatNo = activeMovingSeatNos.length ? activeMovingSeatNos[activeMovingSeatNos.length - 1] : activeSeatNo;
  const activeIsCarried = activeStackTopSeatNo && activeStackTopSeatNo !== activeSeatNo;
  const canRoll = phase === "ROLLING" && activeSeatNo === mySeatNo;
  const canChoose = phase === "CHOOSE_DICE_COUNT" && decisionSeatNo === mySeatNo;
  const isMyTurn = canRoll || canChoose;
  const winners = scores.filter((score) => Boolean(get(score, "winner", "winner", false)));
  const winnerSeats = useMemo(
    () => winners.map((w) => Number(get(w, "seat_no", "seatNo", 0))).filter(Boolean),
    [winners],
  );
  const playerName = (seatNo) => roomPlayers.find((player) => seatNoOf(player) === Number(seatNo))?.nickname || `${seatNo}번`;
  const scoreBySeatNo = new Map(scores.map((score) => [Number(get(score, "seat_no", "seatNo", 0)), score]));

  const maheRewardPressureRows = (turtles.length ? turtles : scores.map((score) => ({
    seatNo: get(score, "seat_no", "seatNo", 0),
    seat_no: get(score, "seat_no", "seatNo", 0),
    position: 0,
  })))
    .map((turtle) => {
      const seatNo = Number(get(turtle, "seat_no", "seatNo", 0));
      const position = Number(get(turtle, "position", "position", 0)) || 0;
      const stackSeatNos = (stackByPosition.get(position) || [seatNo]).map(Number).filter(Boolean);
      const stackIndex = stackSeatNos.indexOf(seatNo);
      const score = scoreBySeatNo.get(seatNo) || {};
      const cards = listOf(get(score, "cards", "cards", []));
      return {
        seatNo,
        name: playerName(seatNo),
        position,
        score: Number(get(score, "score", "score", 0)) || 0,
        cardsCount: cards.length,
        stackDepth: stackSeatNos.length,
        stackIndex: stackIndex >= 0 ? stackIndex : 0,
        topSeatNo: stackSeatNos.length ? stackSeatNos[stackSeatNos.length - 1] : seatNo,
        isLeader: false,
      };
    })
    .filter((row) => row.seatNo);

  const maheRewardLeaderScore = Math.max(0, ...maheRewardPressureRows.map((row) => Number(row.score || 0)));
  maheRewardPressureRows.forEach((row) => {
    row.isLeader = Number(row.score || 0) === maheRewardLeaderScore && maheRewardLeaderScore > 0;
  });

  const activeStackOrderText = activeStackSeatNos.length
    ? activeStackSeatNos.map((seatNo) => playerName(seatNo)).join(" → ")
    : "-";
  const activeMovingText = activeMovingSeatNos.length
    ? activeMovingSeatNos.map((seatNo) => playerName(seatNo)).join(", ")
    : "-";
  const carriedChoiceText = activeIsCarried
    ? `${playerName(activeStackTopSeatNo)}님이 맨 위에 있어 ${playerName(activeSeatNo)}님의 주사위 개수를 정합니다.`
    : `${playerName(activeSeatNo)}님이 직접 주사위를 굴립니다.`;
  const winnerText = winners.map((score) => playerName(get(score, "seat_no", "seatNo", 0))).join(", ");
  const winningScore = winners.length ? Number(get(winners[0], "score", "score", 0)) : 0;
  const turnMessage = phase === "FINISHED"
    ? "모든 알 카드가 정산되었습니다."
    : phase === "CHOOSE_DICE_COUNT"
      ? carriedChoiceText
      : `${playerName(activeSeatNo)}님이 주사위를 굴립니다.`;
  const bustReturnText = activeMovingSeatNos.length > 1
    ? `합계가 8 이상이면 ${activeMovingText} 모두 출발 해변으로 돌아갑니다.`
    : "합계가 8 이상이면 현재 거북이가 출발 해변으로 돌아갑니다.";
  const scoreRecipientText = projectedScorerSeatNo
    ? `결승선을 넘으면 맨 위 ${playerName(projectedScorerSeatNo)}님이 알을 받습니다.`
    : "결승선을 넘으면 맨 위 거북이가 알을 받습니다.";
  const finalEggText = finalEggRound
    ? "마지막 7점 황금 알을 획득하면 게임이 끝납니다."
    : eggDeck.length === 0
      ? "현재 알이 사라지면 마지막 7점 황금 알이 공개됩니다."
      : "";
  const mahePhaseLabel = phase === "FINISHED" ? "게임 종료"
    : phase === "CHOOSE_DICE_COUNT" ? "주사위 개수 선택"
      : "주사위 굴리기";

  const maheTurnGuidance = (() => {
    if (phase === "FINISHED") {
      return winnerText ? `${winnerText} 승리, 총 ${winningScore}점입니다.` : "모든 알 카드가 정산되었습니다.";
    }
    if (phase === "CHOOSE_DICE_COUNT") {
      return canChoose
        ? "업힌 거북이의 맨 위 플레이어로서 주사위 개수를 선택하세요."
        : `${playerName(decisionSeatNo)}님의 주사위 개수 선택을 기다리는 중입니다.`;
    }
    if (!canRoll) {
      return `${playerName(activeSeatNo)}님의 주사위 선택을 기다리는 중입니다.`;
    }
    if (!dice.length) {
      return "주사위 1개부터 굴립니다. 이후 더 굴릴지 멈출지 선택하세요.";
    }
    if (isBust) {
      return `${bustReturnText} 서버가 이동 실패를 정리합니다.`;
    }
    return `지금 멈추면 ${stopSteps}칸 이동합니다. 더 굴리면 ${riskLabel}입니다.`;
  })();

  const maheQuickFacts = [
    { label: "단계", value: mahePhaseLabel },
    { label: "차례", value: phase === "FINISHED" ? "종료" : isMyTurn ? "내 차례" : playerName(activeSeatNo || decisionSeatNo) },
    { label: "합계", value: String(diceSum || 0) },
    { label: "알", value: `${currentEgg ?? "-"}점` },
  ];

  const maheRewardLeader = maheRewardPressureRows.slice().sort((left, right) => (
    Number(right.score || 0) - Number(left.score || 0)
    || Number(right.cardsCount || 0) - Number(left.cardsCount || 0)
    || Number(right.position || 0) - Number(left.position || 0)
  ))[0] || null;
  const maheClosestToGoal = maheRewardPressureRows.slice().sort((left, right) => Number(right.position || 0) - Number(left.position || 0))[0] || null;

  const maheBottomSummaryItems = [
    {
      key: "turn",
      label: "차례",
      value: mahePhaseLabel,
      detail: turnMessage,
      tone: phase === "FINISHED"
        ? "border-amber-500/25 bg-amber-500/10 text-amber-800 dark:text-amber-200"
        : isMyTurn
          ? "border-emerald-500/25 bg-emerald-500/10 text-emerald-800 dark:text-emerald-200"
          : "border-line bg-control/60 text-ink",
    },
    {
      key: "risk",
      label: "위험",
      value: riskLabel,
      detail: isBust ? bustReturnText : `멈추면 ${stopSteps || 0}칸 · 실패 눈 ${nextBustRolls.length}/6`,
      tone: riskLevel === "bust" || riskLevel === "danger"
        ? "border-rose-500/30 bg-rose-500/10 text-rose-800 dark:text-rose-200"
        : riskLevel === "caution"
          ? "border-amber-500/30 bg-amber-500/10 text-amber-800 dark:text-amber-200"
          : "border-cyan-500/25 bg-cyan-500/10 text-cyan-800 dark:text-cyan-200",
    },
    {
      key: "egg",
      label: "알",
      value: `${currentEgg ?? "-"}점`,
      detail: `${eggDeck.length}장 남음${stopScores || projectedScores ? ` · ${scoreRecipientText}` : ""}${finalEggText ? ` · ${finalEggText}` : ""}`,
      tone: stopScores || projectedScores || finalEggRound
        ? "border-amber-500/30 bg-amber-500/10 text-amber-800 dark:text-amber-200"
        : "border-line bg-surface text-ink",
    },
    {
      key: "leader",
      label: "선두",
      value: maheRewardLeader ? `${maheRewardLeader.name} ${maheRewardLeader.score}점` : "대기",
      detail: maheClosestToGoal
        ? `결승선에 가까운 말: ${maheClosestToGoal.name} · ${maheClosestToGoal.position}/${trackSize}`
        : "점수판이 도착하면 선두와 결승선 거리가 표시됩니다.",
      tone: "border-emerald-500/25 bg-emerald-500/10 text-emerald-800 dark:text-emerald-200",
    },
  ];

  // 전역 모션/오디오 컨텍스트 + 마헤 시네마틱 디렉터 연동
  const { playFoley, haptic, confetti, reducedMotion } = useGameFx();
  const [viewMode, setViewMode] = useState(readMaheViewMode);
  const [webglUnavailable, setWebglUnavailable] = useState(false);
  const use3DStage = viewMode === "3d" && !reducedMotion && !webglUnavailable;
  const setPreferredViewMode = (mode) => {
    setViewMode(mode);
    try {
      window.localStorage.setItem(MAHE_VIEW_MODE_KEY, mode);
    } catch {
      // ignore storage errors
    }
  };
  const choreography = useMaheChoreography({
    turtles,
    stacks,
    moveHistory,
    trackSize,
    phase,
    activeSeatNo,
    decisionSeatNo,
    dice,
    diceSum,
    playerName,
    reducedMotion,
    playFoley,
    haptic,
    confetti,
    oceanFxRef,
  });

  // 연출용 가상 출발 해변 거북이 목록 (칸별 점프/버스트 복귀가 실시간 반영됨)
  const visualStartSeatNos = useMemo(() => {
    const seats = [];
    choreography.visualPositions.forEach((pos, seatNo) => {
      if (Number(pos) === 0) seats.push(Number(seatNo));
    });
    return seats.sort((a, b) => a - b);
  }, [choreography.visualPositions]);

  const visualPositionBySeatNo = useMemo(() => {
    const map = new Map();
    turtles.forEach((t) => {
      const s = Number(get(t, "seat_no", "seatNo", 0));
      if (s) map.set(s, Number(t.position || 0));
    });
    choreography.visualPositions.forEach((pos, seatNo) => {
      map.set(Number(seatNo), Number(pos || 0));
    });
    return map;
  }, [choreography.visualPositions, turtles]);

  const turtleQuickSpotRows = useMemo(() => {
    const seatSet = new Set();
    scores.forEach((s) => {
      const n = Number(get(s, "seat_no", "seatNo", 0));
      if (n) seatSet.add(n);
    });
    turtles.forEach((t) => {
      const n = Number(get(t, "seat_no", "seatNo", 0));
      if (n) seatSet.add(n);
    });
    return Array.from(seatSet)
      .sort((a, b) => a - b)
      .map((seatNo) => {
        const position = visualPositionBySeatNo.get(seatNo) ?? 0;
        const stackAtPos = position > 0 ? (choreography.visualStacks.get(position) || [seatNo]) : visualStartSeatNos;
        const stackDepth = position > 0 ? stackAtPos.length : 1;
        const stackIndex = position > 0 ? stackAtPos.map(Number).indexOf(seatNo) : 0;
        return {
          seatNo,
          name: playerName(seatNo),
          position,
          stackDepth,
          isTopOfStack: stackDepth > 1 && stackIndex === stackDepth - 1,
          isMe: seatNo === Number(mySeatNo),
          isActive: seatNo === activeSeatNo && phase !== "FINISHED",
          palette: getMaheTurtlePalette(seatNo),
        };
      });
  }, [activeSeatNo, choreography.visualStacks, mySeatNo, phase, playerName, scores, turtles, visualPositionBySeatNo, visualStartSeatNos]);

  const startActive = activePosition === 0;
  const startProjected = Boolean(projectedSteps) && projectedDestination === 0;
  const startSpaceLabel = visualStartSeatNos.length
    ? [
        `출발점 · 아래에서 위 순서 ${visualStartSeatNos.map((seatNo) => playerName(seatNo)).join(" → ")}`,
        startActive ? "현재 차례 거북이 위치" : "",
        startProjected ? `${projectedSteps}칸 이동 시 도착 예정` : "",
        startProjected && projectedScores ? "알 획득 가능" : "",
      ].filter(Boolean).join(" · ")
    : [
        "출발점 · 비어 있음",
        startActive ? "현재 차례 거북이 위치" : "",
        startProjected ? `${projectedSteps}칸 이동 시 도착 예정` : "",
      ].filter(Boolean).join(" · ");

  const diceChoiceSummaries = useMemo(
    () => [1, 2, 3].map((count) => summarizeMaheDiceChoice(count, activePosition, trackSize)),
    [activePosition, trackSize],
  );
  const choiceSummaryByCount = useMemo(
    () => new Map(diceChoiceSummaries.map((summary) => [summary.diceCount, summary])),
    [diceChoiceSummaries],
  );
  const nextRollOutcomes = useMemo(() => {
    if (phase !== "ROLLING" || !dice.length || diceRollsLeft <= 0 || isBust) {
      return [];
    }
    const nextDiceCount = dice.length + 1;
    return [1, 2, 3, 4, 5, 6].map((face) => {
      const nextSum = diceSum + face;
      const bust = nextSum > 7;
      const steps = bust ? 0 : nextSum * nextDiceCount;
      return {
        face,
        bust,
        steps,
        sum: nextSum,
        scores: steps > 0 && activePosition + steps >= trackSize,
      };
    });
  }, [activePosition, dice.length, diceRollsLeft, diceSum, isBust, phase, trackSize]);

  const maheMotionSignal = useMemo(() => [
    phase,
    activeSeatNo,
    decisionSeatNo,
    dice.join(","),
    diceSum,
    projectedDestination,
    projectedSteps,
    turtles.map((turtle) => `${get(turtle, "seat_no", "seatNo", 0)}:${turtle.position || 0}`).join("|"),
    scores.map((score) => `${get(score, "seat_no", "seatNo", 0)}:${score.score || 0}`).join("|"),
  ].join("::"), [activeSeatNo, decisionSeatNo, dice, diceSum, phase, projectedDestination, projectedSteps, scores, turtles]);

  useGameGsapMotion({
    scopeRef: maheBoardRef,
    signal: maheMotionSignal,
    selectors: MAHE_GSAP_SELECTORS,
    from: MAHE_MOTION_FROM,
    to: MAHE_MOTION_TO,
  });

  // 게임 종료 팡파르 & 콘페티
  const prevPhaseRef = useRef(phase);
  const diceRollKey = `${activeSeatNo}-${dice.join("-")}`;
  useEffect(() => {
    if (phase !== prevPhaseRef.current) {
      if (phase === "FINISHED") {
        playFoley("win");
        haptic("win");
        confetti({ count: 58 });
        oceanFxRef.current?.emitEggBeam?.(50, 43.5);
      }
      prevPhaseRef.current = phase;
    }
  }, [confetti, haptic, phase, playFoley]);

  const maheBanner = phase === "FINISHED"
    ? { signal: `mahe-fin-${eggDeck.length}`, title: "마헤 레이스 종료!", subtitle: "황금 알 점수가 집계되었습니다.", tone: "gold" }
    : isBust
      ? { signal: `mahe-bust-${activeSeatNo}-${dice.join(",")}`, title: `합계 ${diceSum} 버스트!`, subtitle: "출발 해변으로 돌아갑니다.", tone: "danger" }
      : isMyTurn
        ? { signal: `mahe-turn-${activeSeatNo}-${phase}`, title: "내 차례 · 주사위 결정", subtitle: phase === "CHOOSE_DICE_COUNT" ? "굴릴 주사위 개수를 지정하세요" : "더 굴리거나 안전하게 멈추세요", tone: "turn" }
        : { signal: "", title: "", subtitle: "", tone: "phase" };

  const roll = async () => onAction({ action_type: "ROLL_DIE" });
  const stop = async () => onAction({ action_type: "STOP_ROLLING" });
  const choose = async (diceCount) => onAction({ action_type: "CHOOSE_DICE_COUNT", dice_count: diceCount });

  const renderDiceChoiceButton = (count) => {
    const summary = choiceSummaryByCount.get(count) || summarizeMaheDiceChoice(count, activePosition, trackSize);
    const tone = summary.bustPercent >= 70
      ? "bg-rose-600 hover:bg-rose-700"
      : summary.bustPercent > 0
        ? "bg-amber-500 hover:bg-amber-600"
        : "bg-emerald-600 hover:bg-emerald-700";
    const choiceLabel = [
      `${count}개 선택`,
      `안전 ${summary.safePercent}%`,
      `실패 ${summary.bustPercent}%`,
      `성공 ${summary.minSafeSteps}-${summary.maxSafeSteps}칸`,
      summary.scorePercent > 0 ? `득점 가능 ${summary.scorePercent}%` : `성공 평균 ${summary.expectedSafeSteps}칸`,
      canChoose ? "선택 가능" : "선택 대기",
    ].join(" · ");
    return (
      <button
        key={count}
        type="button"
        className={`min-h-[78px] rounded-xl px-2.5 py-2.5 text-left text-white shadow-sm transition active:scale-[0.98] disabled:opacity-40 ${tone}`}
        disabled={!canChoose}
        onClick={() => choose(count).catch(() => notifyError("주사위 개수 선택 실패"))}
        aria-label={choiceLabel}
        title={choiceLabel}
      >
        <div className="flex flex-wrap items-center justify-between gap-1">
          <span className="shrink-0 whitespace-nowrap text-sm font-black">{count}개</span>
          <span className="shrink-0 whitespace-nowrap rounded-full bg-white/20 px-1.5 py-0.5 text-[9px] font-black leading-none">
            안전 {summary.safePercent}%
          </span>
        </div>
        <div className="mt-1.5 text-[10px] font-bold leading-snug text-white/90">
          실패 {summary.bustPercent}% · {summary.minSafeSteps}-{summary.maxSafeSteps}칸
        </div>
        <div className="text-[10px] font-bold leading-snug text-white/90">
          {summary.scorePercent > 0 ? `득점 ${summary.scorePercent}%` : `평균 ${summary.expectedSafeSteps}칸`}
        </div>
      </button>
    );
  };

  const renderNextRollPreview = () => {
    if (!nextRollOutcomes.length) {
      return null;
    }
    const nextDiceCount = dice.length + 1;
    return (
      <div className="mt-2 rounded-xl border border-line bg-surface px-3 py-2 shadow-sm">
        <div className="mb-1 flex flex-wrap items-center justify-between gap-1 text-[11px] font-black text-ink">
          <span>다음 주사위 결과</span>
          {nextDiceCount === 3 && <span className="text-amber-600 dark:text-amber-300">세 번째는 안전하면 즉시 이동</span>}
        </div>
        <div className="grid grid-cols-3 gap-1.5">
          {nextRollOutcomes.map((outcome) => {
            const outcomeLabel = [
              `다음 눈 ${outcome.face}`,
              `합계 ${outcome.sum}`,
              outcome.bust ? "실패" : `${outcome.steps}칸 이동`,
              outcome.scores ? "알 획득 가능" : "",
            ].filter(Boolean).join(" · ");
            const outcomeTone = outcome.bust
              ? "border-rose-500/25 bg-rose-500/10 text-rose-700 dark:text-rose-300"
              : outcome.scores
                ? "border-amber-500/30 bg-amber-500/15 text-amber-800 dark:text-amber-200"
                : "border-emerald-500/25 bg-emerald-500/10 text-emerald-700 dark:text-emerald-300";
            return (
              <div
                key={outcome.face}
                className={`rounded-lg border px-2 py-1.5 text-[10px] font-black leading-tight ${outcomeTone}`}
                role="img"
                aria-label={outcomeLabel}
                title={outcomeLabel}
              >
                <div className="flex items-center justify-between gap-1">
                  <span>{outcome.face}</span>
                  <span>합 {outcome.sum}</span>
                </div>
                <div className="mt-0.5 text-[9px] font-bold">
                  {outcome.bust ? "실패" : `${outcome.steps}칸`}
                  {outcome.scores ? " · 알 가능" : ""}
                </div>
              </div>
            );
          })}
        </div>
      </div>
    );
  };

  return (
    <>
      <GamePhaseBanner
        signal={maheBanner.signal}
        title={maheBanner.title}
        subtitle={maheBanner.subtitle}
        tone={maheBanner.tone}
        durationMs={maheBanner.tone === "turn" ? 1400 : 2200}
      />
      <div ref={maheBoardRef} className="grid gap-4 xl:grid-cols-[minmax(0,1fr)_360px]">
        <div
          id="mahe-board-panel"
          className={`relative scroll-mt-24 overflow-hidden rounded-[1.5rem] border border-line/80 bg-surface p-3 shadow-panel transition-shadow duration-300 sm:p-4 ${
            isMyTurn ? "game-turn-spotlight" : ""
          }`}
        >
          <img
            src="/images/mahe/lagoon-light.jpg"
            alt=""
            aria-hidden="true"
            className="pointer-events-none absolute inset-0 h-full w-full object-cover opacity-25 dark:hidden"
          />
          <img
            src="/images/mahe/lagoon-dark.jpg"
            alt=""
            aria-hidden="true"
            className="pointer-events-none absolute inset-0 hidden h-full w-full object-cover opacity-35 dark:block"
          />
          <div className="relative z-10 mb-3 flex flex-wrap items-center justify-between gap-2">
            <div className="flex items-center gap-2 text-sm font-black text-ink">
              <Shield className="h-4 w-4 text-emerald-600 dark:text-emerald-400" />
              마헤 열대 섬 트랙
            </div>
            <div className="flex flex-wrap items-center gap-1.5">
              {choreography.isPlayingChoreography && (
                <button
                  type="button"
                  onClick={choreography.skipChoreography}
                  className="inline-flex min-h-7 items-center rounded-full bg-ink px-2.5 py-0.5 text-[11px] font-black text-surface shadow-sm"
                >
                  연출 스킵
                </button>
              )}
              <button
                type="button"
                onClick={choreography.toggleSpeed}
                className="inline-flex min-h-7 items-center gap-1 rounded-full border border-line bg-control px-2.5 py-0.5 text-[11px] font-black text-ink transition hover:bg-surface"
                title="마헤 연출 속도 전환"
                aria-label={`연출 속도 ${choreography.speedMultiplier}배`}
              >
                <FastForward className="h-3 w-3 text-cyan-600 dark:text-cyan-400" />
                {choreography.speedMultiplier}x
              </button>
              <div className="rounded-full border border-emerald-500/25 bg-emerald-500/10 px-3 py-1 text-xs font-black text-emerald-700 dark:text-emerald-300">
                {phase === "FINISHED" ? "게임 종료" : `${playerName(activeSeatNo)} 차례`}
              </div>
              <div className="rounded-full border border-amber-500/25 bg-amber-500/10 px-3 py-1 text-xs font-black text-amber-700 dark:text-amber-300">
                {variantName}
              </div>
            </div>
          </div>

          <div
            className="mb-3 rounded-2xl border border-emerald-500/20 bg-emerald-500/10 px-3 py-2.5"
            role="status"
            aria-live="polite"
            aria-atomic="true"
          >
            <div className="flex flex-col gap-2 sm:flex-row sm:items-center">
              <div className="flex min-w-0 flex-1 items-center gap-2.5">
                <div className="shrink-0 rounded-xl bg-emerald-600 p-2 text-white shadow-sm">
                  <Dices className="h-4 w-4" />
                </div>
                <div className="min-w-0 flex-1 break-keep text-xs font-black leading-relaxed text-ink sm:text-sm">
                  {maheTurnGuidance}
                </div>
              </div>
              <div className="flex shrink-0 flex-wrap gap-1.5 pl-10 sm:pl-0">
                {maheQuickFacts.slice(2).map((item) => (
                  <span key={item.label} className="rounded-full border border-line/70 bg-surface/90 px-2.5 py-1 text-[11px] font-black text-ink-muted">
                    {item.label} {item.value}
                  </span>
                ))}
              </div>
            </div>
          </div>

          {/* 시네마틱 열대 섬 디오라마 메인 무대 (3D 기본 + 2D 즉시 전환/자동 폴백) */}
          {(() => {
            const stageProps = {
              trackSize,
              activePosition,
              activeSeatNo,
              mySeatNo,
              highlightedSeatNo,
              onHighlightSeat: setHighlightedSeatNo,
              projectedSteps,
              projectedDestination,
              projectedScores,
              currentEgg,
              eggDeckLength: eggDeck.length,
              finalEggRound,
              dice,
              diceSum,
              isBust,
              phase,
              winnerSeats,
              startSeatNos: visualStartSeatNos,
              startSpaceLabel,
              startActive,
              startProjected,
              visualStacks: choreography.visualStacks,
              playerName,
              oceanFxRef,
              reducedMotion,
              isPlayingChoreography: choreography.isPlayingChoreography,
              hoppingSeats: choreography.hoppingSeats,
              hopTick: choreography.hopTick,
              landingSquashPos: choreography.landingSquashPos,
              stackPopup: choreography.stackPopup,
              bustEffect: choreography.bustEffect,
              eggFlight: choreography.eggFlight,
              finishArchGlow: choreography.finishArchGlow,
              cutInEvent: choreography.cutInEvent,
              dizzySeats: choreography.dizzySeats,
              celebratingSeats: choreography.celebratingSeats,
              tensionLevel: choreography.tensionLevel,
              onSkipChoreography: choreography.skipChoreography,
            };
            if (use3DStage) {
              return (
                <Suspense fallback={<MaheIslandStage {...stageProps} />}>
                  <Mahe3DStage
                    {...stageProps}
                    onSwitchTo2D={() => setPreferredViewMode("2d")}
                    onWebGLFallback={() => setWebglUnavailable(true)}
                  />
                </Suspense>
              );
            }
            return (
              <div className="relative">
                {!reducedMotion && !webglUnavailable && (
                  <button
                    type="button"
                    onClick={() => setPreferredViewMode("3d")}
                    data-smoke="mahe-view-toggle"
                    className="absolute right-3 top-3 z-30 inline-flex h-8 items-center gap-1 rounded-full border border-cyan-400/50 bg-slate-950/75 px-2.5 text-[10px] font-black text-cyan-200 shadow-md backdrop-blur-md transition hover:bg-slate-900"
                  >
                    <Box className="h-3.5 w-3.5 text-cyan-300" />
                    <span>3D 보기</span>
                  </button>
                )}
                <MaheIslandStage {...stageProps} />
              </div>
            );
          })()}

          {/* 한눈에 보는 거북이 위치 범례 & 스포트라이트 칩 (탭/호버 시 해당 거북이 황금 강조) */}
          {turtleQuickSpotRows.length > 0 && (
            <div className="mt-3 rounded-2xl border border-line/70 bg-control/60 px-2.5 py-2" data-smoke="mahe-turtle-legend">
              <div className="mb-1.5 flex items-center justify-between gap-2 text-[10px] font-black text-ink-muted">
                <span>거북이 현재 위치 (눌러서 강조)</span>
                {highlightedSeatNo !== null && (
                  <button
                    type="button"
                    onClick={() => setHighlightedSeatNo(null)}
                    className="rounded-full bg-surface px-2 py-0.5 text-[10px] font-black text-ink shadow-sm"
                  >
                    강조 해제
                  </button>
                )}
              </div>
              <div className="flex flex-wrap gap-1.5">
                {turtleQuickSpotRows.map((row) => {
                  const isSpot = highlightedSeatNo === row.seatNo;
                  return (
                    <button
                      key={`legend-seat-${row.seatNo}`}
                      type="button"
                      onMouseEnter={() => setHighlightedSeatNo(row.seatNo)}
                      onMouseLeave={() => setHighlightedSeatNo((prev) => (prev === row.seatNo ? null : prev))}
                      onClick={() => setHighlightedSeatNo((prev) => (prev === row.seatNo ? null : row.seatNo))}
                      className={`inline-flex min-h-8 items-center gap-1.5 rounded-full border px-2.5 py-1 text-[11px] font-black transition ${
                        isSpot
                          ? "border-amber-400 bg-amber-500/20 text-ink ring-2 ring-amber-400/50"
                          : row.isActive
                            ? "border-emerald-500/40 bg-emerald-500/15 text-ink"
                            : row.isMe
                              ? "border-sky-500/40 bg-sky-500/15 text-ink"
                              : "border-line/70 bg-surface text-ink"
                      }`}
                    >
                      <span
                        className="flex h-4 w-4 shrink-0 items-center justify-center rounded-full text-[10px] font-black text-white shadow-sm"
                        style={{ backgroundColor: row.palette.shell }}
                      >
                        {row.seatNo}
                      </span>
                      <span className="max-w-[68px] truncate">{row.name}</span>
                      {row.isMe && (
                        <span className="rounded bg-sky-600 px-1 py-0.5 text-[9px] font-black leading-none text-white">나</span>
                      )}
                      <span className="rounded-full bg-control px-1.5 py-0.5 text-[10px] font-extrabold text-ink-muted">
                        {row.position > 0 ? `${row.position}칸` : "해변"}
                        {row.stackDepth > 1 ? `·${row.stackDepth}단` : ""}
                      </span>
                    </button>
                  );
                })}
              </div>
            </div>
          )}

          {/* 모바일 전용 영구 하단 고정 엄지 독 (Zero-CLS: 버튼 위치 절대 불변) */}
          <GameBottomActionDock
            id="mahe-action-strip"
            tone={isBust ? "danger" : canRoll ? "turn" : "default"}
            dataSmoke="mahe-mobile-action-dock"
            statusSlot={
              <div className="flex min-w-0 flex-1 items-center gap-1.5 overflow-hidden">
                <div className={`flex shrink-0 items-center gap-1 ${isBust ? "game-row-bust-shake" : ""}`}>
                  {[0, 1, 2].map((index) => (
                    <span
                      key={index}
                      data-gsap="mahe-dice-face"
                      className={`inline-flex h-6 w-6 items-center justify-center rounded-md border text-xs font-black tabular-nums ${
                        dice[index]
                          ? isBust
                            ? "border-rose-400/70 bg-rose-500/20 text-rose-700 dark:text-rose-200"
                            : "border-emerald-500/50 bg-emerald-500/15 text-emerald-800 dark:text-emerald-200"
                          : "border-line bg-control text-ink-subtle"
                      }`}
                    >
                      {dice[index] || "-"}
                    </span>
                  ))}
                </div>
                <span className={`shrink-0 whitespace-nowrap rounded-full px-2 py-0.5 text-[11px] font-black tabular-nums ${isBust ? "bg-rose-500/15 text-rose-700 dark:text-rose-300" : "bg-control text-ink"}`}>
                  합 {diceSum || 0}
                </span>
                <span className={`min-w-0 truncate rounded-full border px-2 py-0.5 text-[10px] font-black ${maheRiskToneClasses[riskLevel]}`}>
                  {stopSteps > 0 ? `${riskLabel} · ${stopSteps}칸` : riskLabel}
                </span>
              </div>
            }
            detailTitle="주사위 위험도 · 업고 가기 상세"
            detailSubtitle={turnMessage}
            detailSlot={
              <div className="space-y-2.5 text-xs font-bold">
                <div className="rounded-xl bg-control px-3 py-2 text-ink" role="status" aria-live="polite">
                  {turnMessage}
                </div>
                {activeStackSeatNos.length > 1 && (
                  <div className="rounded-xl border border-teal-500/25 bg-teal-500/10 px-3 py-2 text-teal-800 dark:text-teal-200">
                    <div className="font-black">업고 가기</div>
                    <div className="mt-0.5">아래→위 {activeStackOrderText} · 이번 이동 {activeMovingText}</div>
                    {activeIsCarried && <div>선택권: {playerName(activeStackTopSeatNo)}</div>}
                  </div>
                )}
                <div className={`rounded-xl border px-3 py-2 ${maheRiskToneClasses[riskLevel]}`}>
                  <div className="flex items-center justify-between">
                    <span className="font-black">{riskLabel}</span>
                    <span>안전 한도 {safeRemaining}</span>
                  </div>
                  {dice.length > 0 && diceRollsLeft > 0 && (
                    <div className="mt-1">안전 눈 {nextSafeRolls.join(", ") || "없음"} · 실패 눈 {nextBustRolls.join(", ") || "없음"}</div>
                  )}
                  <div className="mt-1">{bustReturnText}</div>
                </div>
                {renderNextRollPreview()}
                {(projectedScores || stopScores) && (
                  <div className="rounded-xl border border-amber-500/30 bg-amber-500/10 px-3 py-2 text-amber-800 dark:text-amber-200">
                    {scoreRecipientText}
                  </div>
                )}
                {finalEggText && (
                  <div className="rounded-xl border border-amber-500/30 bg-amber-500/15 px-3 py-2 text-amber-800 dark:text-amber-200">
                    {finalEggText}
                  </div>
                )}
              </div>
            }
          >
            {phase === "CHOOSE_DICE_COUNT" ? (
              <div className="grid grid-cols-3 gap-2">
                {[1, 2, 3].map(renderDiceChoiceButton)}
              </div>
            ) : (
              <div className="grid grid-cols-2 gap-2">
                <button
                  type="button"
                  data-smoke="mahe-mobile-roll-btn"
                  className="min-h-12 rounded-xl bg-ink px-3 py-2.5 text-sm font-black text-surface shadow-sm transition active:scale-[0.98] disabled:opacity-40 touch-manipulation"
                  disabled={!canRoll || dice.length >= 3}
                  onClick={() => roll().catch(() => notifyError("주사위 굴리기 실패"))}
                >
                  굴리기
                </button>
                <button
                  type="button"
                  data-smoke="mahe-mobile-stop-btn"
                  className="min-h-12 rounded-xl bg-amber-500 px-3 py-2.5 text-sm font-black text-slate-950 shadow-sm transition hover:bg-amber-400 active:scale-[0.98] disabled:opacity-40 touch-manipulation"
                  disabled={!canRoll || !dice.length}
                  onClick={() => stop().catch(() => notifyError("이동 실패"))}
                >
                  멈추기{stopSteps > 0 ? ` (${stopSteps}칸)` : ""}
                </button>
              </div>
            )}
          </GameBottomActionDock>
        </div>

        <aside className="space-y-4 xl:sticky xl:top-16 xl:self-start">
          <div data-smoke="mahe-side-dice-panel" className="hidden rounded-[1.5rem] border border-line/80 bg-surface p-3 shadow-panel sm:p-4 xl:block">
            <div className="flex items-center justify-between gap-2">
              <div className="text-sm font-black text-ink">주사위 컨트롤</div>
              <div className={`rounded-full px-2.5 py-0.5 text-xs font-black tabular-nums ${isBust ? "bg-rose-500/15 text-rose-700 dark:text-rose-300" : "bg-control text-ink"}`}>
                합계 <AnimatedNumber value={diceSum} />
              </div>
            </div>

            {/* 데스크톱 Zero-CLS: 주사위 + 실행 버튼을 카드 최상단에 영구 고정 */}
            <div className={`mt-2.5 flex items-center justify-between gap-2 ${isBust ? "game-row-bust-shake" : ""}`}>
              <div className="flex gap-2">
                {[0, 1, 2].map((index) => (
                  <div key={index} data-gsap="mahe-dice-face" className="flex h-11 w-11 items-center justify-center rounded-xl border border-line bg-control text-lg font-black text-ink">
                    {dice[index] ? (
                      <TactileDice3D
                        value={dice[index]}
                        size={34}
                        tone={isBust ? "crimson" : "emerald"}
                        rollKey={diceRollKey}
                        index={index}
                        dataSmoke="mahe-dice-3d"
                      />
                    ) : "-"}
                  </div>
                ))}
              </div>
              <div className="text-right text-[11px] font-bold text-ink-muted">
                <div>공개 알 <span className="font-black text-amber-600 dark:text-amber-300">{currentEgg ?? "-"}점</span></div>
                <div>남은 알 {eggDeck.length}장</div>
              </div>
            </div>

            {phase === "CHOOSE_DICE_COUNT" ? (
              <div className="mt-3 grid grid-cols-3 gap-2">
                {[1, 2, 3].map(renderDiceChoiceButton)}
              </div>
            ) : (
              <div className="mt-3 grid grid-cols-2 gap-2">
                <button
                  type="button"
                  data-smoke="mahe-desktop-roll-btn"
                  className="min-h-11 rounded-xl bg-ink px-3 py-2.5 text-sm font-black text-surface shadow-sm transition hover:opacity-90 active:scale-[0.98] disabled:opacity-40"
                  disabled={!canRoll || dice.length >= 3}
                  onClick={() => roll().catch(() => notifyError("주사위 굴리기 실패"))}
                >
                  굴리기
                </button>
                <button
                  type="button"
                  data-smoke="mahe-desktop-stop-btn"
                  className="min-h-11 rounded-xl bg-amber-500 px-3 py-2.5 text-sm font-black text-slate-950 shadow-sm transition hover:bg-amber-400 active:scale-[0.98] disabled:opacity-40"
                  disabled={!canRoll || !dice.length}
                  onClick={() => stop().catch(() => notifyError("이동 실패"))}
                >
                  멈추기{stopSteps > 0 ? ` (${stopSteps}칸)` : ""}
                </button>
              </div>
            )}

            <div className="mt-2.5 rounded-xl bg-control/70 px-3 py-2 text-xs font-bold leading-relaxed text-ink-muted" role="status" aria-live="polite" aria-atomic="true">
              {turnMessage}
            </div>
            {activeStackSeatNos.length > 1 && (
              <div className="mt-2 rounded-xl border border-teal-500/25 bg-teal-500/10 px-3 py-2 text-xs font-bold leading-relaxed text-teal-800 dark:text-teal-200">
                <div className="font-black">업고 가기</div>
                <div>아래→위 {activeStackOrderText}</div>
                <div>이번 이동 {activeMovingText}</div>
                {activeIsCarried && <div>맨 위 거북이 {playerName(activeStackTopSeatNo)}님이 주사위 개수를 정합니다.</div>}
                {(projectedScores || stopScores) && <div>{scoreRecipientText}</div>}
              </div>
            )}
            <div className={`mt-2 rounded-xl border px-3 py-2 text-xs font-bold leading-relaxed ${maheRiskToneClasses[riskLevel]}`}>
              <div className="flex flex-wrap items-center justify-between gap-2">
                <span className="font-black">{riskLabel}</span>
                <span>안전 한도 {safeRemaining}</span>
              </div>
              {dice.length > 0 && diceRollsLeft > 0 && (
                <div className="mt-1">
                  안전 눈 {nextSafeRolls.join(", ") || "없음"} · 실패 눈 {nextBustRolls.join(", ") || "없음"}
                </div>
              )}
              {stopSteps > 0 && (
                <div className="mt-1">
                  지금 멈추면 {stopSteps}칸 이동{stopScores ? ` · ${playerName(projectedScorerSeatNo)}님 ${currentEgg ?? 0}점 알 획득 가능` : ""}
                </div>
              )}
              <div className="mt-1">{bustReturnText}</div>
            </div>
            {renderNextRollPreview()}
            {projectedSteps > 0 && (
              <div className="mt-2 rounded-xl border border-amber-500/25 bg-amber-500/10 px-3 py-2 text-xs font-bold text-amber-800 dark:text-amber-200">
                예상 이동 {projectedSteps}칸 · 도착 {projectedDestination || "출발 해변"}
                {projectedScores ? ` · ${playerName(projectedScorerSeatNo)}님 ${currentEgg ?? 0}점 획득 가능` : ""}
              </div>
            )}
            {finalEggText && (
              <div className="mt-2 rounded-xl border border-amber-500/30 bg-amber-500/15 px-3 py-2 text-xs font-bold leading-relaxed text-amber-800 dark:text-amber-200">
                {finalEggText}
              </div>
            )}
          </div>

          <div id="mahe-status-panel" className="scroll-mt-24 rounded-[1.5rem] border border-line/80 bg-surface p-4 shadow-panel">
            <div className="mb-3 flex flex-col gap-1 sm:flex-row sm:items-center sm:justify-between">
              <div className="text-sm font-black text-ink">점수</div>
              <div className="text-[11px] font-bold text-ink-muted">동점이면 알 카드 수가 많은 플레이어가 앞섭니다.</div>
            </div>
            {phase === "FINISHED" && winners.length > 0 && (
              <div className="mb-3 flex flex-wrap items-center justify-between gap-2 rounded-xl border border-amber-500/35 bg-amber-500/15 px-3 py-2">
                <div className="flex items-center gap-2 text-sm font-black text-amber-800 dark:text-amber-200">
                  <Crown className="h-4 w-4 text-amber-500" />
                  최종 승자 · {winnerText}
                </div>
                <div className="text-xs font-black text-amber-700 dark:text-amber-300">총 {winningScore}점</div>
              </div>
            )}
            <div className="space-y-2">
              {scores.map((score) => {
                const seatNo = Number(get(score, "seat_no", "seatNo", 0));
                const isJustScored = choreography.eggFlight?.scorerSeatNo === seatNo;
                const isMe = seatNo === Number(mySeatNo);
                const isSpot = highlightedSeatNo === seatNo;
                const pos = visualPositionBySeatNo.get(seatNo) ?? 0;
                const stackAtPos = pos > 0 ? (choreography.visualStacks.get(pos) || [seatNo]) : [];
                return (
                  <div
                    key={seatNo || score.label}
                    data-gsap="mahe-score-row"
                    onMouseEnter={() => setHighlightedSeatNo(seatNo)}
                    onMouseLeave={() => setHighlightedSeatNo((prev) => (prev === seatNo ? null : prev))}
                    onClick={() => setHighlightedSeatNo((prev) => (prev === seatNo ? null : seatNo))}
                    className={`flex cursor-pointer items-center justify-between rounded-xl border px-3 py-2 transition-all duration-200 ${
                      isSpot
                        ? "border-amber-400 bg-amber-500/15 ring-2 ring-amber-400/60"
                        : isJustScored
                          ? "border-amber-400 bg-amber-500/15 ring-2 ring-amber-400/50"
                          : seatNo === activeSeatNo && phase !== "FINISHED"
                            ? "border-emerald-500/35 bg-emerald-500/10"
                            : "border-line/60 bg-control/60 hover:border-line"
                    }`}
                  >
                    <div className="flex min-w-0 items-center gap-2">
                      <MaheScoreTurtleBadge
                        seatNo={seatNo}
                        isActive={seatNo === activeSeatNo}
                        isWinner={Boolean(score.winner)}
                        isMe={isMe}
                        isHighlighted={isSpot}
                      />
                      <div className="min-w-0">
                        <div className="flex flex-wrap items-center gap-1 text-xs font-black text-ink">
                          <span className="truncate">{playerName(seatNo)}</span>
                          {isMe && (
                            <span className="rounded bg-sky-600 px-1 py-0.5 text-[9px] font-black leading-none text-white">나</span>
                          )}
                          <span className="rounded-full bg-surface px-1.5 py-0.5 text-[9px] font-extrabold text-ink-muted ring-1 ring-line/60">
                            {pos > 0 ? `${pos}번 칸` : "출발 해변"}
                            {stackAtPos.length > 1 ? ` · ${stackAtPos.length}단` : ""}
                          </span>
                        </div>
                        <div className="mt-0.5 text-[10px] font-bold text-ink-muted">
                          알 {(score.cards || []).length}장 · {(score.cards || []).join(", ") || "-"}
                        </div>
                      </div>
                    </div>
                    <div className="flex shrink-0 items-center gap-1 text-sm font-black tabular-nums text-ink">
                      {score.winner && <Crown className="h-4 w-4 text-amber-500" />}
                      <AnimatedNumber value={Number(score.score || 0)} />
                    </div>
                  </div>
                );
              })}
            </div>
          </div>

          <div className="rounded-[1.5rem] border border-line/80 bg-surface p-4 shadow-panel">
            <div className="mb-3 text-sm font-black text-ink">최근 기록</div>
            <div className="space-y-2">
              {moveHistory.slice(-5).reverse().map((move) => (
                <div key={get(move, "turn_number", "turnNumber", 0)} className="rounded-xl border border-line/60 bg-control/60 px-3 py-2 text-xs font-bold text-ink-muted">
                  {get(move, "turn_number", "turnNumber", 0)} · {maheEventLabels[get(move, "action_type", "actionType", "")] || get(move, "action_type", "actionType", "")} · {playerName(get(move, "active_seat_no", "activeSeatNo", 0))}
                  {Number(get(move, "steps", "steps", 0)) > 0 ? ` · ${get(move, "steps", "steps", 0)}칸` : ""}
                  {Number(get(move, "value", "value", 0)) > 0 ? ` · ${get(move, "value", "value", 0)}점` : ""}
                </div>
              ))}
              {!moveHistory.length && (
                <TabletopHistoryEmptyState
                  game="mahe"
                  title="아직 이동 기록이 없습니다"
                  detail="첫 주사위 선택이 처리되면 이동 칸, 거북이, 알 카드 흐름이 이 기록 영역에 쌓입니다."
                  nextAction="첫 이동"
                />
              )}
            </div>
          </div>
        </aside>
      </div>

      <section data-smoke="mahe-bottom-summary" className="rounded-[1.5rem] border border-line/80 bg-surface p-3 shadow-panel sm:p-4">
        <div className="mb-2 flex flex-wrap items-center justify-between gap-2">
          <div className="text-sm font-black text-ink">마헤 흐름 요약</div>
          <div className="rounded-full bg-control px-2.5 py-1 text-[10px] font-black text-ink-muted">하단 참고</div>
        </div>
        <div className="grid gap-2 sm:grid-cols-2 xl:grid-cols-4">
          {maheBottomSummaryItems.map((item) => (
            <div key={item.key} className={`rounded-xl border px-3 py-2 ${item.tone}`} data-smoke="mahe-bottom-summary-item" data-summary-key={item.key}>
              <div className="text-[10px] font-black opacity-75">{item.label}</div>
              <div className="mt-0.5 truncate text-sm font-black">{item.value}</div>
              <div className="mt-0.5 line-clamp-1 text-[10px] font-bold opacity-75">{item.detail}</div>
            </div>
          ))}
        </div>
      </section>
      <GameBottomDockSpacer />
    </>
  );
};

export { MaheBoard };
export default MaheBoard;

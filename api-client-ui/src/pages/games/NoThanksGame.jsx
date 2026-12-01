import { useEffect, useMemo, useRef, useState } from "react";
import { Link } from "react-router-dom";
import { notifyError, notifySuccess } from "../../utils/toast.js";
import { MessageSquare, Play, TimerReset } from "lucide-react";
import { useAuth } from "../../contexts/AuthContext.jsx";
import { confirmAction } from "../../common/confirmAction.jsx";
import { buildTalkPayload, chatAdapter, compareMessagesByChronology, getMemberId, normalizeMessage } from "../../adapters/chatAdapter.js";
import { buildStompConnectHeaders, createStompClient, notifyRealtimeError } from "../../adapters/realtimeAdapter.js";
import { realtimeReplayAdapter } from "../../adapters/realtimeReplayAdapter.js";
import {
  buildNoThanksActionPayload,
  getNoThanksChatRoomId,
  getNoThanksPlayerId,
  getNoThanksRoomId,
  isNoThanksReadyPlayer,
  noThanksGameAdapter,
  noThanksGameErrorMessage,
  noThanksRoomStatusLabel,
  normalizeNoThanksState,
} from "../../adapters/noThanksGameAdapter.js";
import { useGameSound, playFoleySound, triggerGameHaptic } from "../../hooks/useGameSound.js";
import GameRoomPlayersPanel from "../../common/GameRoomPlayersPanel.jsx";
import GameRoomChatPanel from "../../common/GameRoomChatPanel.jsx";
import UserAvatar from "../../common/UserAvatar.jsx";
import { NoThanksCardFace, NoThanksChipToken } from "../../common/NoThanksVisuals.jsx";
import { clearPageGuideContext, setPageGuideContext } from "../../common/pageGuideContext.js";
import { GameActionCueBar, GameChatEmptyState, GameFlowMeter, GameResultSpotlight, GameUxGlyph } from "./GameUxAssets.jsx";
import { useGameGsapMotion } from "../../hooks/useGameGsapMotion.js";
import { AnimatePresence } from "motion/react";
import {
  AnimatedNumber,
  GameMotionControls,
  GameMotionProvider,
  GamePhaseBanner,
  TactilePlayingCard,
  useGameFx,
} from "../../game-motion/index.js";
import { clearGameResumeRoom, rememberGameResumeRoom } from "../../utils/gameResumeStorage.js";
import { NoThanksVaultStage } from "./nothanks/NoThanksVaultStage.jsx";
import { useNoThanksChoreography } from "./nothanks/useNoThanksChoreography.js";
import { groupNoThanksRuns, previewNoThanksTake } from "./nothanks/noThanksLogicHelpers.js";

const ROOM_STORAGE_KEY = "no_thanks_last_room_id";
const ROOM_TITLE_STORAGE_KEY = "no_thanks_last_room_title";
const CHAT_ROOM_READ_EVENT = "chat-room-read";
const NO_THANKS_SOUND_VOLUME_MULTIPLIER = 16;
const NO_THANKS_GSAP_SELECTORS = [
  '[data-gsap="no-thanks-card-stage"]',
  '[data-smoke="no-thanks-current-card-art"]',
  '[data-smoke="no-thanks-action-availability-node"]',
  '[data-smoke="no-thanks-score-lens-node"]',
  '[data-smoke="no-thanks-player-state-card"]',
];
const NO_THANKS_MOTION_FROM = { opacity: 0.8, y: 12, rotationY: -7, scale: 0.985 };
const NO_THANKS_MOTION_TO = { opacity: 1, y: 0, rotationY: 0, scale: 1, duration: 0.32, stagger: 0.025, ease: "power2.out" };

const roomIdOf = getNoThanksRoomId;
const chatRoomIdOf = getNoThanksChatRoomId;
const rememberResumeRoom = (room) => {
  const roomId = roomIdOf(room);
  if (!roomId) return;
  rememberGameResumeRoom(ROOM_STORAGE_KEY, roomId, room?.title || "노 땡스 최근 방");
};
const clearResumeRoom = (roomId) => {
  clearGameResumeRoom(ROOM_STORAGE_KEY, roomId || null);
};
const parseIntSafe = (value, fallback = 0) => {
  const parsed = Number.parseInt(String(value ?? ""), 10);
  return Number.isFinite(parsed) ? parsed : fallback;
};
const buildNoThanksPotChipStack = (count) => {
  const visibleCount = Math.min(Math.max(0, Number(count) || 0), 30);
  return Array.from({ length: visibleCount }, (_, index) => ({
    id: `stack-${index}`,
    index,
    offsetX: (index % 6) * 44,
    offsetY: Math.floor(index / 6) * 38,
    rotate: index % 2 === 0 ? -5 : 5,
  }));
};
const normalizeNumberDraft = (raw) => {
  const digits = String(raw ?? "").replace(/[^\d]/g, "");
  if (!digits) return "";
  return digits.replace(/^0+(\d)/, "$1");
};
const clampNumberText = (raw, min, max, fallback) => {
  const normalized = normalizeNumberDraft(raw);
  if (!normalized) return String(fallback);
  const clamped = Math.min(max, Math.max(min, parseIntSafe(normalized, fallback)));
  return String(clamped);
};
const isReadyPlayer = isNoThanksReadyPlayer;
const playerIdOf = (player) => Number(getNoThanksPlayerId(player) || 0);
const cardsLabel = (cards) => (Array.isArray(cards) && cards.length ? cards.join(", ") : "-");
const noThanksLobbyPlayers = (room) => (Array.isArray(room?.players) ? room.players : []);
const noThanksRoomStatusTone = (status) => {
  const normalized = String(status || "WAITING").toUpperCase();
  if (normalized === "PLAYING") return "bg-emerald-100 text-emerald-700";
  if (normalized === "FINISHED" || normalized === "CANCELLED") return "bg-slate-200 text-slate-600";
  return "bg-amber-100 text-amber-700";
};
const noThanksLobbyRoomReadiness = (room) => {
  const status = String(room?.roomStatus || "WAITING").toUpperCase();
  const players = noThanksLobbyPlayers(room);
  const hostMemberId = Number(room?.hostMemberId || 0);
  const guests = players.filter((player) => playerIdOf(player) !== hostMemberId);
  const readyGuests = guests.filter(isReadyPlayer).length;
  const minPlayers = parseIntSafe(room?.minPlayers, 2);
  const maxPlayers = parseIntSafe(room?.maxPlayers, 6);
  if (status !== "WAITING") {
    return {
      done: status === "PLAYING",
      value: noThanksRoomStatusLabel(status),
      detail: status === "PLAYING" ? "이미 카드 선택이 시작된 방입니다." : "종료된 방은 새 방을 만드는 편이 좋습니다.",
    };
  }
  if (players.length < minPlayers) {
    return {
      done: false,
      value: `인원 ${players.length}/${minPlayers}`,
      detail: `${Math.max(0, minPlayers - players.length)}명이 더 들어오면 시작 조건을 맞춥니다.`,
    };
  }
  if (!guests.length) {
    return {
      done: true,
      value: "방장 시작 가능",
      detail: maxPlayers > 1 ? "추가 인원을 기다리거나 바로 시작할 수 있습니다." : "혼자 진행 가능한 방입니다.",
    };
  }
  return {
    done: readyGuests === guests.length,
    value: `게스트 준비 ${readyGuests}/${guests.length}`,
    detail: readyGuests === guests.length ? "준비 조건을 만족했습니다." : "아직 준비하지 않은 게스트가 있습니다.",
  };
};
const noThanksLobbyRoomCardStatusTone = (status, joinable) => {
  const normalized = String(status || "WAITING").toUpperCase();
  if (normalized === "PLAYING") {
    return {
      bg: "#f0f9ff",
      panel: "#bae6fd",
      ink: "#0369a1",
      accent: "#0284c7",
      soft: "#ecfeff",
      label: "진행",
    };
  }
  if (normalized === "FINISHED") {
    return {
      bg: "#f8fafc",
      panel: "#e2e8f0",
      ink: "#475569",
      accent: "#64748b",
      soft: "#f1f5f9",
      label: "종료",
    };
  }
  if (!joinable) {
    return {
      bg: "#fff1f2",
      panel: "#ffe4e6",
      ink: "#be123c",
      accent: "#e11d48",
      soft: "#fff7ed",
      label: "마감",
    };
  }
  return {
    bg: "#fff7ed",
    panel: "#fed7aa",
    ink: "#9a3412",
    accent: "#f97316",
    soft: "#fef3c7",
    label: "입장",
  };
};

const NoThanksLobbyRoomCardArt = ({
  status,
  playersCount,
  minPlayers,
  maxPlayers,
  startChipCount,
  turnTimeSeconds,
  readiness,
  joinable,
  roomFull,
  className = "",
}) => {
  const normalizedStatus = String(status || "WAITING").toUpperCase();
  const safeMaxPlayers = Math.max(1, parseIntSafe(maxPlayers, 6) || 6);
  const safePlayers = Math.max(0, parseIntSafe(playersCount, 0));
  const visibleSeats = Math.max(1, Math.min(safeMaxPlayers, 6));
  const filledSeats = Math.min(safePlayers, visibleSeats);
  const safeMinPlayers = Math.max(1, Math.min(safeMaxPlayers, parseIntSafe(minPlayers, 2) || 2));
  const tone = noThanksLobbyRoomCardStatusTone(normalizedStatus, joinable && !roomFull);
  const seatPoints = [
    [30, 34],
    [54, 25],
    [82, 25],
    [112, 35],
    [104, 83],
    [42, 84],
  ];
  const statusLabel = roomFull ? "마감" : tone.label;
  const readinessLabel = readiness?.done ? "준비" : "대기";
  const chipLabel = `칩${Math.max(1, parseIntSafe(startChipCount, 11) || 11)}`;
  const timerLabel = `${Math.max(5, parseIntSafe(turnTimeSeconds, 15) || 15)}초`;

  return (
    <svg
      viewBox="0 0 150 112"
      role="img"
      aria-label={`노땡스 방 카드 ${safePlayers}/${safeMaxPlayers}명 ${statusLabel}`}
      className={className}
      data-smoke="no-thanks-lobby-room-card-art"
      data-room-status={normalizedStatus}
      data-joinable={joinable ? "true" : "false"}
    >
      <rect x="1" y="1" width="148" height="110" rx="18" fill={tone.bg} stroke={tone.panel} strokeWidth="2" />
      <g data-smoke="no-thanks-lobby-room-card-node">
        <rect x="51" y="30" width="46" height="58" rx="9" fill="#ffffff" stroke={tone.accent} strokeWidth="2" />
        <rect x="44" y="36" width="46" height="58" rx="9" fill={tone.soft} stroke={tone.panel} strokeWidth="2" />
        <rect x="58" y="22" width="46" height="58" rx="9" fill="#ffffff" stroke={tone.accent} strokeWidth="2" />
        <text x="81" y="48" textAnchor="middle" fontSize="18" fontWeight="900" fill={tone.ink}>{safePlayers}/{safeMaxPlayers}</text>
        <text x="81" y="65" textAnchor="middle" fontSize="9" fontWeight="900" fill="#64748b">카드방</text>
      </g>
      {seatPoints.slice(0, visibleSeats).map(([cx, cy], index) => (
        <g key={`${cx}-${cy}`} data-smoke="no-thanks-lobby-room-card-seat">
          <circle cx={cx} cy={cy} r="7" fill={index < filledSeats ? tone.accent : "#e2e8f0"} />
          <circle cx={cx} cy={cy} r="2.8" fill={index < filledSeats ? "#ffffff" : "#94a3b8"} />
        </g>
      ))}
      <g data-smoke="no-thanks-lobby-room-card-node">
        <rect x="12" y="10" width="48" height="24" rx="12" fill="#ffffff" stroke={tone.panel} />
        <text x="36" y="20" textAnchor="middle" fontSize="8" fontWeight="800" fill="#64748b">상태</text>
        <text x="36" y="30" textAnchor="middle" fontSize="10" fontWeight="900" fill={tone.ink}>{statusLabel}</text>
      </g>
      <g data-smoke="no-thanks-lobby-room-card-node">
        <rect x="98" y="10" width="38" height="24" rx="12" fill="#ffffff" stroke={tone.panel} />
        <text x="117" y="20" textAnchor="middle" fontSize="8" fontWeight="800" fill="#64748b">{readinessLabel}</text>
        <text x="117" y="30" textAnchor="middle" fontSize="10" fontWeight="900" fill={tone.ink}>{chipLabel}</text>
      </g>
      <g data-smoke="no-thanks-lobby-room-card-node">
        <rect x="17" y="82" width="39" height="20" rx="10" fill="#ffffff" stroke={tone.panel} />
        <text x="36.5" y="95" textAnchor="middle" fontSize="9" fontWeight="900" fill={tone.ink}>{timerLabel}</text>
        <rect x="95" y="82" width="41" height="20" rx="10" fill={safePlayers >= safeMinPlayers ? "#dcfce7" : "#fef3c7"} stroke={safePlayers >= safeMinPlayers ? "#86efac" : "#fcd34d"} />
        <text x="115.5" y="95" textAnchor="middle" fontSize="9" fontWeight="900" fill={safePlayers >= safeMinPlayers ? "#166534" : "#92400e"}>{safeMinPlayers}명+</text>
      </g>
    </svg>
  );
};

const NoThanksLobbyEmptyArt = ({ className = "" }) => {
  const nodes = [
    { key: "create", x: 42, y: 94, label: "생성" },
    { key: "code", x: 108, y: 35, label: "코드" },
    { key: "refresh", x: 172, y: 94, label: "새로고침" },
  ];

  return (
    <svg
      viewBox="0 0 220 132"
      role="img"
      aria-label="노땡스 빈 로비 다음 행동 안내"
      className={className}
      data-smoke="no-thanks-lobby-empty-art"
    >
      <rect x="1" y="1" width="218" height="130" rx="22" fill="#fff7ed" stroke="#fed7aa" strokeWidth="2" />
      <path d="M37 102C50 70 78 52 111 52C145 52 173 70 186 102" fill="#ffffff" stroke="#fb923c" strokeWidth="2" />
      <rect x="76" y="35" width="44" height="62" rx="9" fill="#ffffff" stroke="#fb923c" strokeWidth="2" />
      <rect x="93" y="28" width="44" height="62" rx="9" fill="#ffedd5" stroke="#f97316" strokeWidth="2" />
      <rect x="111" y="39" width="44" height="62" rx="9" fill="#ffffff" stroke="#ea580c" strokeWidth="2" />
      <text x="133" y="68" textAnchor="middle" fill="#9a3412" fontSize="20" fontWeight="900">?</text>
      <text x="133" y="86" textAnchor="middle" fill="#c2410c" fontSize="10" fontWeight="900">방 없음</text>
      {[62, 82, 103, 152, 172].map((cx, index) => (
        <g key={cx} data-smoke="no-thanks-lobby-empty-node">
          <circle cx={cx} cy={index % 2 ? 108 : 101} r="9" fill="#f97316" />
          <circle cx={cx} cy={index % 2 ? 108 : 101} r="4" fill="#fff7ed" />
        </g>
      ))}
      <g data-smoke="no-thanks-lobby-empty-node">
        <rect x="42" y="23" width="45" height="24" rx="12" fill="#111827" />
        <text x="64.5" y="39" textAnchor="middle" fill="#fed7aa" fontSize="11" fontWeight="900">대기방</text>
      </g>
      {nodes.map((node, index) => (
        <g key={node.key} data-smoke="no-thanks-lobby-empty-node" data-empty-key={node.key}>
          <circle cx={node.x} cy={node.y} r="15" fill={index === 0 ? "#f97316" : index === 1 ? "#22c55e" : "#38bdf8"} />
          <text x={node.x} y={node.y + 4} textAnchor="middle" fill="#ffffff" fontSize="9" fontWeight="900">{node.label}</text>
        </g>
      ))}
    </svg>
  );
};

const NoThanksLobbyEmptyState = ({ loading, onRefresh }) => {
  const items = loading
    ? [
      { key: "loading", label: "목록 확인", value: "카드방 조회 중", detail: "현재 공개 방 목록을 불러오고 있습니다." },
      { key: "create", label: "새 방 만들기", value: "칩 설정 유지", detail: "왼쪽 생성 설정은 그대로 준비되어 있습니다." },
      { key: "code", label: "방코드 입장", value: "초대 코드 대기", detail: "코드를 받았다면 바로 입력할 수 있습니다." },
    ]
    : [
      { key: "create", label: "새 방 만들기", value: "첫 카드방 열기", detail: "시작 칩과 제한 시간을 확인한 뒤 직접 대기방을 만듭니다." },
      { key: "code", label: "방코드 입장", value: "초대 합류", detail: "방장이 공유한 NT 코드가 있으면 위 입력칸으로 바로 들어갑니다." },
      { key: "refresh", label: "새로고침", value: "목록 다시 확인", detail: "방금 열린 카드방이 있는지 다시 조회합니다." },
    ];

  return (
    <div
      className="rounded-2xl border border-amber-200/80 bg-gradient-to-br from-amber-50/90 via-surface to-sky-50/70 p-4 dark:border-amber-500/25 dark:from-slate-900/90 dark:via-surface dark:to-slate-900/90"
      data-smoke="no-thanks-lobby-empty-state"
      data-loading={loading ? "true" : "false"}
      role={loading ? "status" : undefined}
      aria-live={loading ? "polite" : undefined}
    >
      <div className="grid gap-4 lg:grid-cols-[220px_minmax(0,1fr)] lg:items-center">
        <NoThanksLobbyEmptyArt className="h-32 w-full" />
        <div className="min-w-0">
          <div className="text-sm font-black text-ink">{loading ? "대기 카드방을 불러오는 중입니다." : "대기방 없음"}</div>
          <div className="mt-1 text-xs font-bold leading-relaxed text-ink-muted">
            {loading ? "목록이 도착하면 바로 입장 후보와 칩 설정을 보여줍니다." : "지금은 공개 노땡스 방이 없습니다. 새 방을 만들거나 초대 코드로 합류하고, 목록을 다시 확인하세요."}
          </div>
          <div className="mt-3 grid gap-2 sm:grid-cols-3">
            {items.map((item) => (
              <div key={item.key} className="rounded-xl border border-line bg-surface/90 px-3 py-2" data-smoke="no-thanks-lobby-empty-item" data-empty-key={item.key}>
                <div className="text-[11px] font-black text-amber-700 dark:text-amber-300">{item.label}</div>
                <div className="mt-1 text-xs font-black text-ink">{item.value}</div>
                <div className="mt-1 text-[11px] font-bold leading-relaxed text-ink-muted">{item.detail}</div>
              </div>
            ))}
          </div>
          <button
            type="button"
            className="mt-3 inline-flex items-center gap-2 rounded-xl bg-slate-900 px-3 py-2 text-xs font-black text-white dark:bg-amber-400 dark:text-slate-950 disabled:cursor-not-allowed disabled:opacity-50"
            onClick={onRefresh}
            disabled={loading}
            data-smoke="no-thanks-lobby-empty-refresh"
          >
            <TimerReset className="h-3.5 w-3.5" />
            목록 새로고침
          </button>
        </div>
      </div>
    </div>
  );
};

const noThanksActionLabels = {
  TAKE: "카드 가져가기",
  PASS: "칩 내고 넘기기",
};

const initialNoThanksActionFeedback = () => ({
  status: "idle",
  label: "행동 대기",
  message: "아직 실행한 행동이 없습니다.",
  detail: "카드를 가져가거나 칩을 내고 넘기면 전송 상태와 점수 근거가 여기에 남습니다.",
});

const noThanksActionLabel = (actionType) => {
  const normalized = String(actionType || "").toUpperCase();
  return noThanksActionLabels[normalized] || normalized.replace(/_/g, " ") || "게임 행동";
};

const noThanksFeedbackStatusLabel = (status) => {
  if (status === "pending") return "전송 중";
  if (status === "done") return "전송 완료";
  if (status === "error") return "실패";
  return "대기";
};

const scoreNoThanksCards = (cards = []) => {
  const sorted = [...new Set(cards.map(Number).filter(Number.isFinite))].sort((a, b) => a - b);
  return sorted.reduce((score, card, index) => (
    index > 0 && card === sorted[index - 1] + 1 ? score : score + card
  ), 0);
};

const noThanksPlayerName = (players, memberId) => {
  const id = Number(memberId || 0);
  return players.find((player) => playerIdOf(player) === id)?.nickname || (id ? `플레이어 ${id}` : "-");
};

const buildNoThanksResultText = ({ winnerMemberId, winnerNickname, sortedPlayers }) => {
  if (!winnerMemberId) return "최종 점수는 카드 묶음 점수에서 남은 칩을 뺀 값으로 낮을수록 유리합니다.";
  const winner = sortedPlayers.find((player) => playerIdOf(player) === Number(winnerMemberId)) || sortedPlayers[0];
  const runnerUp = sortedPlayers.find((player) => playerIdOf(player) !== Number(winnerMemberId));
  const scoreText = winner?.score == null ? "가장 낮은 점수" : `${winner.score}점`;
  if (!runnerUp || runnerUp.score == null || winner?.score == null) {
    return `${winnerNickname || winner?.nickname || "우승자"}님이 ${scoreText}으로 우승했습니다.`;
  }
  return `${winnerNickname || winner?.nickname || "우승자"}님이 ${scoreText}으로 2위보다 ${Number(runnerUp.score) - Number(winner.score)}점 낮아 우승했습니다.`;
};

const summarizeNoThanksRuns = (cards = []) => {
  const sorted = [...new Set(cards.map(Number).filter(Number.isFinite))].sort((a, b) => a - b);
  const runs = [];
  sorted.forEach((card) => {
    const lastRun = runs[runs.length - 1];
    if (lastRun && card === lastRun[lastRun.length - 1] + 1) {
      lastRun.push(card);
      return;
    }
    runs.push([card]);
  });
  const runLabels = runs.map((run) => (run.length > 1 ? `${run[0]}-${run[run.length - 1]}` : `${run[0]}`));
  const longestRun = runs.reduce((longest, run) => Math.max(longest, run.length), 0);
  return {
    runCount: runs.length,
    longestRun,
    label: runLabels.length ? runLabels.join(" / ") : "카드 없음",
  };
};

const NoThanksActionAvailabilityPanel = ({
  roomStatus,
  isMyTurn,
  myChips,
  currentCard,
  potChips,
  myCards,
  onTake,
  onPass,
}) => {
  const playable = roomStatus === "PLAYING";
  const canTake = playable && isMyTurn;
  const canPass = playable && isMyTurn && myChips > 0;
  const preview = previewNoThanksTake(myCards, currentCard, potChips);

  return (
    <div
      className="rounded-2xl border border-line bg-surface/95 p-3 shadow-sm"
      data-smoke="no-thanks-action-availability-panel"
      data-room-status={roomStatus || "UNKNOWN"}
      data-my-turn={isMyTurn ? "true" : "false"}
      data-can-take={canTake ? "true" : "false"}
      data-can-pass={canPass ? "true" : "false"}
      data-current-card={currentCard ?? ""}
      data-pot-chips={potChips ?? 0}
    >
      <div className="mb-2 flex items-center justify-between gap-2 text-[11px] font-black text-ink-muted">
        <span>빠른 선택</span>
        {preview.valid && (
          <span className={preview.connected ? "text-emerald-600 dark:text-emerald-400" : "text-amber-700 dark:text-amber-300"}>
            {preview.netDelta > 0 ? `+${preview.netDelta}점` : `${preview.netDelta}점`}
          </span>
        )}
      </div>
      <div className="grid grid-cols-2 gap-2">
        <button
          className="min-h-11 w-full rounded-xl bg-slate-900 px-3 py-2 text-xs font-black text-white transition hover:bg-slate-800 dark:bg-slate-100 dark:text-slate-950 disabled:cursor-not-allowed disabled:opacity-45"
          disabled={!canTake}
          onClick={onTake}
          data-smoke="no-thanks-take-action"
        >
          카드 가져가기
        </button>
        <button
          className="min-h-11 w-full rounded-xl bg-amber-500 px-3 py-2 text-xs font-black text-slate-950 transition hover:bg-amber-400 disabled:cursor-not-allowed disabled:opacity-45"
          disabled={!canPass}
          onClick={onPass}
          data-smoke="no-thanks-pass-action"
        >
          칩 내고 넘기기
        </button>
      </div>
    </div>
  );
};

const NoThanksPlayerStateCard = ({ player, isCurrent, isWinner, isMe, currentCard }) => {
  const cards = Array.isArray(player?.cards) ? player.cards.map(Number).filter(Number.isFinite).sort((a, b) => a - b) : [];
  const chips = parseIntSafe(player?.chips, 0);
  const cardScore = scoreNoThanksCards(cards);
  const serverScore = player?.score == null ? Number.NaN : Number(player.score);
  const finalScore = Number.isFinite(serverScore) ? serverScore : cardScore - chips;
  const runGroups = groupNoThanksRuns(cards);
  const memberId = playerIdOf(player);
  const nickname = player?.nickname || (memberId ? `플레이어 ${memberId}` : "플레이어");
  const curCard = Number(currentCard);
  const holdsLeft = Number.isFinite(curCard) && cards.includes(curCard - 1);
  const holdsRight = Number.isFinite(curCard) && cards.includes(curCard + 1);
  const isAdjacentThreat = holdsLeft || holdsRight;
  const turnLabel = isCurrent ? "현재 차례" : isWinner ? "우승" : isMe ? "나" : player?.bot ? "AI" : "대기";
  const rowTone = isCurrent
    ? "border-amber-400/90 bg-amber-50/80 ring-2 ring-amber-400/35 dark:border-amber-400/70 dark:bg-amber-950/35"
    : isWinner
      ? "border-emerald-400/80 bg-emerald-50/85 dark:border-emerald-400/50 dark:bg-emerald-950/35"
      : isMe
        ? "border-sky-300/80 bg-sky-50/60 dark:border-sky-400/45 dark:bg-sky-950/30"
        : "border-line bg-surface";

  return (
    <section
      className={`rounded-2xl border px-3.5 py-3 shadow-sm transition ${rowTone}`}
      data-smoke="no-thanks-player-state-card"
      data-player-current={isCurrent ? "true" : "false"}
      data-player-me={isMe ? "true" : "false"}
    >
      <div className="flex flex-wrap items-center justify-between gap-2">
        <div className="flex min-w-0 items-center gap-2">
          <div className="truncate text-sm font-black text-ink">{nickname}</div>
          <span className={`inline-flex shrink-0 rounded-full px-2 py-0.5 text-[10px] font-black ${
            isCurrent
              ? "bg-amber-500 text-slate-950"
              : isWinner
                ? "bg-emerald-600 text-white"
                : "border border-line bg-control text-ink-muted"
          }`}>
            {turnLabel}
          </span>
          {player?.bot && player?.botArchetype && (
            <span className="hidden rounded-full border border-line bg-control px-2 py-0.5 text-[10px] font-bold text-ink-muted sm:inline-flex">
              {player.botArchetype}
            </span>
          )}
          {isAdjacentThreat && (
            <span className="inline-flex rounded-full bg-amber-500/20 px-2 py-0.5 text-[10px] font-black text-amber-800 dark:text-amber-200">
              {holdsLeft && holdsRight ? "브릿지 노림!" : "연속 노림"}
            </span>
          )}
        </div>
        <div className="flex items-center gap-2 text-xs font-black tabular-nums">
          <span className={`rounded-lg border px-2 py-0.5 ${
            chips <= 0
              ? "border-rose-300 bg-rose-50 text-rose-700 dark:border-rose-500/40 dark:bg-rose-950/60 dark:text-rose-200"
              : "border-amber-300/70 bg-amber-50/90 text-amber-800 dark:border-amber-500/35 dark:bg-amber-950/50 dark:text-amber-200"
          }`}>
            칩 {chips}
          </span>
          <span className="rounded-lg border border-line bg-control px-2 py-0.5 text-ink">
            {finalScore}점
          </span>
        </div>
      </div>

      {/* Grouped Run Pills: lowest number scores, consecutive numbers shown connected/free */}
      <div className="mt-2.5 flex flex-wrap items-center gap-1.5" data-smoke="no-thanks-player-state-item">
        {runGroups.length === 0 ? (
          <span className="text-[11px] font-bold text-ink-muted">보유 카드 없음 · 카드합 0점</span>
        ) : (
          runGroups.map((run) => (
            <span
              key={run[0]}
              className="inline-flex items-center overflow-hidden rounded-lg border border-line bg-control text-[11px] font-black"
              title={run.length > 1 ? `${run[0]}점만 계산 (${run.slice(1).join(", ")} 무료 연결)` : `${run[0]}점`}
            >
              <span className="bg-slate-900 px-1.5 py-0.5 text-white dark:bg-amber-400 dark:text-slate-950">
                {run[0]}
              </span>
              {run.slice(1).map((n) => (
                <span key={n} className="border-l border-line/70 px-1.5 py-0.5 text-emerald-700 dark:text-emerald-300">
                  {n}
                </span>
              ))}
            </span>
          ))
        )}
      </div>
    </section>
  );
};

const NoThanksJoinCodeArt = ({ joinCode, className = "" }) => {
  const codeText = String(joinCode || "").trim().toUpperCase();
  const visibleCode = codeText ? codeText.slice(0, 8) : "방코드";
  const nodes = [
    { key: "code", label: "코드", x: 58 },
    { key: "card", label: "카드", x: 180 },
    { key: "seat", label: "좌석", x: 302 },
  ];

  return (
    <svg
      viewBox="0 0 360 132"
      role="img"
      aria-label="노땡스 방 코드 입장 흐름"
      className={className}
      data-smoke="no-thanks-join-code-art"
    >
      <rect width="360" height="132" rx="22" fill="#fff7ed" />
      <rect x="24" y="18" width="312" height="50" rx="16" fill="#ffffff" stroke="#fdba74" strokeWidth="2" />
      <text x="42" y="38" fill="#9a3412" fontSize="11" fontWeight="900">노땡스 초대 코드</text>
      <text x="42" y="59" fill="#0f172a" fontSize="20" fontWeight="900">{visibleCode}</text>
      <g transform="translate(284 25)">
        <rect x="0" y="6" width="26" height="34" rx="6" fill={codeText ? "#f97316" : "#cbd5e1"} />
        <text x="13" y="28" textAnchor="middle" fill="#ffffff" fontSize="13" fontWeight="900">?</text>
        <circle cx="34" cy="26" r="11" fill={codeText ? "#0f172a" : "#64748b"} />
        <text x="34" y="30" textAnchor="middle" fill="#ffffff" fontSize="9" fontWeight="900">1</text>
      </g>
      <path d="M66 96 H294" fill="none" stroke="#fed7aa" strokeWidth="8" strokeLinecap="round" />
      <path d="M66 96 H294" fill="none" stroke={codeText ? "#f97316" : "#94a3b8"} strokeWidth="3" strokeLinecap="round" />
      {nodes.map((node, index) => (
        <g key={node.key} data-smoke="no-thanks-join-code-node">
          <circle cx={node.x} cy="96" r="18" fill={codeText ? "#9a3412" : "#e2e8f0"} stroke={codeText ? "#fed7aa" : "#94a3b8"} strokeWidth="2" />
          <text x={node.x} y="100" textAnchor="middle" fill={codeText ? "#fff7ed" : "#334155"} fontSize="11" fontWeight="900">{index + 1}</text>
          <text x={node.x} y="125" textAnchor="middle" fill="#9a3412" fontSize="10" fontWeight="900">{node.label}</text>
        </g>
      ))}
    </svg>
  );
};

const NoThanksJoinCodePanel = ({ joinCode, setJoinCode, joinByCode }) => {
  const hasCode = String(joinCode || "").trim().length > 0;

  return (
    <form
      onSubmit={joinByCode}
      aria-label="노땡스 방 코드 입장"
      className="mt-4 overflow-hidden rounded-2xl border border-line bg-surface shadow-sm"
      data-smoke="no-thanks-join-code-panel"
    >
      <div className="p-3">
        <NoThanksJoinCodeArt joinCode={joinCode} className="mb-3 h-28 w-full" />
        <div className="min-w-0">
          <div className="flex items-center gap-2 text-sm font-black text-ink">
            <GameUxGlyph type="signal" className="h-4 w-4 text-amber-600 dark:text-amber-400" />
            카드방 코드 입장
          </div>
          <div className="mt-1 text-xs font-bold leading-relaxed text-ink-muted">
            초대 코드를 입력하면 같은 노땡스 방과 카드 선택 대기 흐름으로 이어집니다.
          </div>
          <div className="mt-3 grid grid-cols-[minmax(0,1fr)_auto] gap-2">
            <input
              aria-label="방 코드"
              className="min-h-11 min-w-0 rounded-xl border border-line bg-control px-3 py-2 text-sm font-bold uppercase text-ink placeholder:text-ink-subtle"
              placeholder="방코드"
              value={joinCode}
              maxLength={8}
              onChange={(e) => setJoinCode(e.target.value.toUpperCase().replace(/[^A-Z0-9]/g, ""))}
              data-smoke="no-thanks-join-code-input"
            />
            <button
              type="submit"
              className="rounded-xl bg-amber-500 px-4 py-2 text-sm font-black text-slate-950 hover:bg-amber-400"
              data-smoke="no-thanks-join-code-submit"
            >
              입장
            </button>
          </div>
          <div className={`mt-2 rounded-xl px-3 py-2 text-[11px] font-bold leading-relaxed ${hasCode ? "bg-amber-500/15 text-amber-800 dark:text-amber-200" : "bg-control text-ink-muted"}`} data-smoke="no-thanks-join-code-status">
            {hasCode ? "입력한 코드로 노땡스 방을 찾을 준비가 됐습니다." : "방장이 공유한 코드를 입력하면 대기 중인 카드방을 찾습니다."}
          </div>
        </div>
      </div>
    </form>
  );
};

const NoThanksFxBridge = ({ roomStatus, isMyTurn, currentCard, potChips, boardRef }) => {
  const { haptic, impactAtElement, burstAtElement, confetti } = useGameFx();
  const prevPotRef = useRef(potChips);
  const prevCardRef = useRef(currentCard);
  const prevStatusRef = useRef(roomStatus);

  useEffect(() => {
    if (potChips > prevPotRef.current && roomStatus === "PLAYING") {
      haptic("chip");
      const stageEl = boardRef?.current?.querySelector?.('[data-gsap="no-thanks-card-stage"]');
      if (stageEl) impactAtElement(stageEl, { tone: "gold", radius: 68 });
    }
    prevPotRef.current = potChips;
  }, [boardRef, haptic, impactAtElement, potChips, roomStatus]);

  useEffect(() => {
    if (currentCard !== prevCardRef.current && prevCardRef.current != null && roomStatus === "PLAYING") {
      haptic("card");
      const stageEl = boardRef?.current?.querySelector?.('[data-gsap="no-thanks-card-stage"]');
      if (stageEl) burstAtElement(stageEl, { tone: "cyan", count: 14 });
    }
    prevCardRef.current = currentCard;
  }, [boardRef, burstAtElement, currentCard, haptic, roomStatus]);

  useEffect(() => {
    if (roomStatus === "FINISHED" && prevStatusRef.current !== "FINISHED") {
      haptic("win");
      confetti({ count: 56 });
    }
    prevStatusRef.current = roomStatus;
  }, [confetti, haptic, roomStatus]);

  return (
    <GamePhaseBanner
      visible={roomStatus === "PLAYING" && isMyTurn}
      tone="amber"
      badge="내 차례"
      title={currentCard ? `${currentCard}번 카드 결정` : "노땡스 진행 중"}
      subtitle={`테이블 팟 ${potChips}칩`}
      durationMs={1400}
    />
  );
};

export const NoThanksGame = () => {
  const { user } = useAuth();
  const [rooms, setRooms] = useState([]);
  const [selectedRoom, setSelectedRoom] = useState(null);
  const [gameState, setGameState] = useState(null);
  const [chatMessages, setChatMessages] = useState([]);
  const [chatInput, setChatInput] = useState("");
  const [joinCode, setJoinCode] = useState("");
  const [secondsLeft, setSecondsLeft] = useState(null);
  const [actionFeedback, setActionFeedback] = useState(initialNoThanksActionFeedback);
  const [chipAnimations, setChipAnimations] = useState([]);
  const [visualPotChips, setVisualPotChips] = useState(0);
  const [rematching, setRematching] = useState(false);
  const [createForm, setCreateForm] = useState({ title: "", startChipCount: "11", turnTimeSeconds: "15" });
  const [settingsForm, setSettingsForm] = useState({ startChipCount: "11", turnTimeSeconds: "15" });
  const [startBotCount, setStartBotCount] = useState(0);

  const stompRef = useRef(null);
  const stompInitRef = useRef(null);
  const gameSubRef = useRef(null);
  const chatSubRef = useRef(null);
  const realtimeRoomRef = useRef(null);
  const lastGameEventIdRef = useRef(null);
  const lastGameServerSentAtRef = useRef(0);
  const mountedRef = useRef(false);
  const chatScrollRef = useRef(null);
  const gameBoardRef = useRef(null);
  const audioContextRef = useRef(null);
  const isActionSoundPlayingRef = useRef(false);
  const visualPotMetaRef = useRef({ initialized: false, currentCard: null, potChips: 0 });
  const chipAnimationIdRef = useRef(0);
  const lastReadMarkAtRef = useRef(0);

  const myMemberId = Number(getMemberId(user) || user?.id || 0);
  const roomStatus = gameState?.roomStatus || selectedRoom?.roomStatus || null;
  const statePlayers = Array.isArray(gameState?.players) ? gameState.players : [];
  const roomPlayers = Array.isArray(selectedRoom?.players) ? selectedRoom.players : [];
  const players = statePlayers.length ? statePlayers : roomPlayers;
  const startBotMax = selectedRoom && String(roomStatus || "WAITING").toUpperCase() === "WAITING"
    ? Math.max(0, parseIntSafe(selectedRoom.maxPlayers, 6) - players.length)
    : 0;
  const effectiveStartBotCount = Math.min(
    Math.max(0, parseIntSafe(startBotCount, 0)),
    startBotMax
  );
  const startBotOptions = Array.from({ length: startBotMax + 1 }, (_, index) => index);
  const hostMemberId = Number(selectedRoom?.hostMemberId || 0);
  const isHost = Boolean(selectedRoom && hostMemberId === myMemberId);
  const turnMemberId = Number(gameState?.turnMemberId || 0);
  const turnName = turnMemberId ? noThanksPlayerName(players, turnMemberId) : null;
  const isMyTurn = Boolean(myMemberId && turnMemberId === myMemberId);
  const currentCard = gameState?.currentCard ?? null;
  const potChips = parseIntSafe(gameState?.potChips, 0);
  const deckRemaining = parseIntSafe(gameState?.deckRemainingCount, 0);
  const winnerMemberId = Number(gameState?.winnerMemberId || 0);
  const gameChatRoomId = roomIdOf(selectedRoom);
  const chatRoomId = null;
  const myPlayer = players.find((player) => playerIdOf(player) === myMemberId) || null;
  const myChips = parseIntSafe(myPlayer?.chips, 0);
  useEffect(() => {
    const normalizedStatus = String(roomStatus || "WAITING").toUpperCase();
    setPageGuideContext({
      game: "no-thanks",
      context: selectedRoom ? (gameState || normalizedStatus === "PLAYING" || normalizedStatus === "FINISHED" ? "play" : "waiting-room") : "lobby",
    });
    return clearPageGuideContext;
  }, [gameState, roomStatus, selectedRoom]);
  const readyMemberIds = useMemo(() => new Set(players.filter(isReadyPlayer).map(playerIdOf)), [players]);
  const hostNickname = players.find((player) => playerIdOf(player) === hostMemberId)?.nickname || "-";
  const lobbySetup = useMemo(() => {
    const title = String(createForm.title || "").trim();
    const startChipCount = parseIntSafe(createForm.startChipCount, 11);
    const turnTimeSeconds = parseIntSafe(createForm.turnTimeSeconds, 15);
    const code = String(joinCode || "").trim().toUpperCase();
    const waitingRoomCount = Array.isArray(rooms) ? rooms.filter((room) => String(room?.roomStatus || "WAITING").toUpperCase() === "WAITING").length : 0;
    return {
      statusText: code ? "코드 입장 준비" : "호스트 설정 준비",
      items: [
        {
          label: "방 제목",
          value: title ? "제목 입력됨" : "자동 제목 가능",
          detail: title || "제목이 비어 있어도 기본 노땡스 방으로 만들 수 있습니다.",
          icon: "state",
          tone: title ? "done" : "waiting",
          progress: title ? Math.min(100, Math.max(18, (title.length / 24) * 100)) : 8,
        },
        {
          label: "시작 칩",
          value: `${startChipCount}개`,
          detail: "초기 칩이 많을수록 카드를 넘길 여지가 늘어납니다.",
          icon: "coin",
          tone: startChipCount >= 8 ? "active" : "waiting",
          progress: (startChipCount / 20) * 100,
        },
        {
          label: "턴 시간",
          value: `${turnTimeSeconds}초`,
          detail: "각 플레이어가 카드 가져가기 또는 넘기기를 판단할 시간입니다.",
          icon: "turn",
          tone: turnTimeSeconds >= 10 ? "done" : "waiting",
          progress: (turnTimeSeconds / 60) * 100,
        },
        {
          label: "코드 입장",
          value: code ? "코드 입력됨" : `${waitingRoomCount}개 대기방`,
          detail: code ? `${code} 코드로 바로 합류합니다.` : "코드가 없으면 대기방 카드에서 입장할 수 있습니다.",
          icon: "signal",
          tone: code ? "done" : waitingRoomCount ? "active" : "waiting",
          progress: code ? Math.min(100, Math.max(24, (code.length / 8) * 100)) : 8,
        },
      ],
      ruleHint: "이 셋업 패널은 입력값 설명만 담당합니다. 방 생성, 코드 입장, 카드/칩/점수 규칙은 기존 서버 로직을 그대로 따릅니다.",
    };
  }, [createForm.startChipCount, createForm.title, createForm.turnTimeSeconds, joinCode, rooms]);
  const roomStatusNormalized = String(roomStatus || "WAITING").toUpperCase();
  const startReadiness = useMemo(() => {
    if (!selectedRoom) return null;
    const roomPlayersForReadiness = Array.isArray(players) ? players : [];
    const guests = roomPlayersForReadiness.filter((player) => playerIdOf(player) !== hostMemberId);
    const readyGuestCount = guests.filter((player) => readyMemberIds.has(playerIdOf(player))).length;
    const minPlayers = parseIntSafe(selectedRoom.minPlayers, 2);
    const maxPlayers = parseIntSafe(selectedRoom.maxPlayers, 6);
    const startChipCount = parseIntSafe(selectedRoom.startChipCount, 11);
    const turnTimeSeconds = parseIntSafe(selectedRoom.turnTimeSeconds, 15);
    const startPlayerCount = roomPlayersForReadiness.length + effectiveStartBotCount;
    const startUsesBots = effectiveStartBotCount > 0;
    const enoughPlayers = startPlayerCount >= minPlayers;
    const soloAiStartAvailable = roomPlayersForReadiness.length === 1 && startUsesBots && minPlayers > 1;
    const playerRequirementMet = enoughPlayers;
    const withinMaxPlayers = maxPlayers <= 0 || startPlayerCount <= maxPlayers;
    const guestsReady = !guests.length || readyGuestCount === guests.length;
    const startSignalReady = roomStatusNormalized === "WAITING" && playerRequirementMet && withinMaxPlayers && guestsReady;
    const playerProgress = minPlayers > 0 ? (startPlayerCount / minPlayers) * 100 : 100;
    const guestProgress = guests.length > 0 ? (readyGuestCount / guests.length) * 100 : 100;
    const waitingReason = roomStatusNormalized !== "WAITING"
      ? "대기 상태에서만 시작할 수 있습니다."
      : !playerRequirementMet
        ? `${Math.max(0, minPlayers - roomPlayersForReadiness.length)}명이 더 필요합니다.`
        : !withinMaxPlayers
          ? `현재 인원이 정원 ${maxPlayers}명을 초과했습니다.`
          : !guestsReady
            ? "아직 준비하지 않은 게스트가 있습니다."
            : "시작 가능";
    return {
      canStart: Boolean(isHost && startSignalReady),
      botCount: effectiveStartBotCount,
      playerCount: startPlayerCount,
      soloAiStartAvailable,
      startUsesBots,
      statusText: isHost
        ? (startSignalReady ? (soloAiStartAvailable ? "AI와 시작 가능" : "방장 시작 가능") : waitingReason)
        : (startSignalReady ? "방장 시작 대기" : waitingReason),
      items: [
        {
          label: "인원 조건",
          value: `${roomPlayersForReadiness.length}/${maxPlayers || "-"}명`,
          detail: soloAiStartAvailable
            ? `부족한 ${Math.max(0, minPlayers - roomPlayersForReadiness.length)}자리는 AI가 채웁니다.`
            : !enoughPlayers
            ? `${Math.max(0, minPlayers - roomPlayersForReadiness.length)}명이 더 필요합니다.`
            : withinMaxPlayers
              ? `최소 ${minPlayers}명 조건을 충족했습니다.`
              : `정원 ${maxPlayers}명을 초과했습니다.`,
          icon: "player",
          tone: playerRequirementMet && withinMaxPlayers ? "done" : "waiting",
          progress: playerProgress,
        },
        {
          label: "게스트 준비",
          value: guests.length ? `${readyGuestCount}/${guests.length}명 준비` : "게스트 없음",
          detail: guests.length
            ? (guestsReady ? "게스트 준비가 완료되었습니다." : "아직 준비하지 않은 게스트가 있습니다.")
            : soloAiStartAvailable ? "방장 혼자 AI와 바로 시작할 수 있습니다." : (minPlayers <= 1 ? "1인 시작 가능한 방입니다." : "초대 또는 입장으로 최소 인원을 채웁니다."),
          icon: "turn",
          tone: guests.length ? (guestsReady ? "done" : "waiting") : "neutral",
          progress: guestProgress,
        },
        {
          label: "시작 권한",
          value: isHost ? (startSignalReady ? (soloAiStartAvailable ? "AI 시작 가능" : "시작 가능") : "방장 대기") : "방장 전용",
          detail: isHost ? "방장만 현재 방을 시작할 수 있습니다." : "모든 조건이 맞으면 방장이 시작합니다.",
          icon: "signal",
          tone: isHost && startSignalReady ? "done" : startSignalReady ? "active" : "waiting",
        },
        {
          label: "칩 설정",
          value: `시작 칩 ${startChipCount}`,
          detail: `턴 ${turnTimeSeconds}초 · 카드 선택 전 확인`,
          icon: "coin",
          tone: "active",
        },
      ],
      ruleHint: "노땡스는 최소 인원과 게스트 준비가 맞으면 방장이 시작합니다. 시작 후 카드, 칩, 점수 계산은 기존 서버 상태를 그대로 따릅니다.",
    };
  }, [effectiveStartBotCount, hostMemberId, isHost, players, readyMemberIds, roomStatusNormalized, selectedRoom]);
  const canStart = Boolean(startReadiness?.canStart);
  const startStatusText = startReadiness?.statusText || "시작 대기";
  const winnerNickname = winnerMemberId ? players.find((player) => playerIdOf(player) === winnerMemberId)?.nickname || `플레이어 ${winnerMemberId}` : null;
  const sortedPlayers = [...players].sort((a, b) => {
    const aScore = a?.score ?? Number.MAX_SAFE_INTEGER;
    const bScore = b?.score ?? Number.MAX_SAFE_INTEGER;
    if (aScore !== bScore) return aScore - bScore;
    return parseIntSafe(b?.chips, 0) - parseIntSafe(a?.chips, 0);
  });
  const potChipStack = buildNoThanksPotChipStack(visualPotChips);
  const potChipAnimationById = useMemo(() => new Map(chipAnimations.map((chip) => [chip.id, chip])), [chipAnimations]);
  const selectedRoomId = roomIdOf(selectedRoom);
  const actionFeedbackTone = actionFeedback.status === "error"
    ? "error"
    : actionFeedback.status === "pending"
      ? "pending"
      : actionFeedback.status === "done"
        ? "done"
        : "idle";
  const actionFeedbackItems = useMemo(() => {
    const statusLabel = roomStatus ? noThanksRoomStatusLabel(roomStatus) : "대기";
    const turnText = roomStatus === "FINISHED"
      ? "게임 종료"
      : isMyTurn
        ? "내 차례"
        : turnMemberId
          ? `${noThanksPlayerName(players, turnMemberId)} 차례`
          : "차례 대기";
    const scoreBasis = currentCard
      ? `노출 카드 ${currentCard}, 칩 보상 ${potChips}개`
      : `덱 ${deckRemaining}장, 칩 보상 ${potChips}개`;
    return [
      {
        label: "전송 상태",
        value: noThanksFeedbackStatusLabel(actionFeedback.status),
        detail: actionFeedback.label,
        icon: actionFeedback.status === "error" ? "recent" : "signal",
        tone: actionFeedbackTone,
      },
      {
        label: "최근 행동",
        value: actionFeedback.message,
        detail: actionFeedback.detail,
        icon: "decision",
        tone: actionFeedback.status === "error" ? "error" : actionFeedback.status === "done" ? "done" : "neutral",
      },
      {
        label: "차례",
        value: turnText,
        detail: statusLabel,
        icon: "turn",
        tone: isMyTurn ? "done" : "neutral",
      },
      {
        label: "점수 근거",
        value: actionFeedback.status === "done" ? "실시간 갱신 대기" : actionFeedback.status === "error" ? "재시도 필요" : "상태 확인",
        detail: scoreBasis,
        icon: "score",
        tone: actionFeedback.status === "error" ? "error" : actionFeedback.status === "pending" ? "pending" : "neutral",
      },
    ];
  }, [actionFeedback, actionFeedbackTone, currentCard, deckRemaining, isMyTurn, players, potChips, roomStatus, turnMemberId]);

  const noThanksMotionSignal = useMemo(() => [
    roomStatusNormalized,
    currentCard ?? "",
    potChips,
    deckRemaining,
    turnMemberId || "",
    winnerMemberId || "",
    sortedPlayers.map((player) => `${playerIdOf(player)}:${parseIntSafe(player?.chips, 0)}:${Array.isArray(player?.cards) ? player.cards.join(".") : ""}`).join("|"),
  ].join("::"), [currentCard, deckRemaining, potChips, roomStatusNormalized, sortedPlayers, turnMemberId, winnerMemberId]);

  useGameGsapMotion({
    scopeRef: gameBoardRef,
    signal: noThanksMotionSignal,
    selectors: NO_THANKS_GSAP_SELECTORS,
    from: NO_THANKS_MOTION_FROM,
    to: NO_THANKS_MOTION_TO,
  });

  useGameSound({ myTurn: roomStatus === "PLAYING" && isMyTurn });

  const normalizeCreateField = (field, min, max, fallback) => {
    setCreateForm((prev) => ({ ...prev, [field]: clampNumberText(prev[field], min, max, fallback) }));
  };

  const normalizeSettingsField = (field, min, max, fallback) => {
    setSettingsForm((prev) => ({ ...prev, [field]: clampNumberText(prev[field], min, max, fallback) }));
  };

  const getAudioContext = () => {
    if (typeof window === "undefined") return null;
    if (audioContextRef.current) return audioContextRef.current;
    const AudioContextCtor = window.AudioContext || window.webkitAudioContext;
    if (!AudioContextCtor) return null;
    audioContextRef.current = new AudioContextCtor();
    return audioContextRef.current;
  };

  const playActionSound = (actionType) => {
    const context = getAudioContext();
    if (!context || isActionSoundPlayingRef.current) return;
    if (context.state === "suspended") {
      context.resume().catch(() => {});
    }

    const now = context.currentTime;
    const master = context.createGain();
    const primary = context.createOscillator();
    const accent = context.createOscillator();
    const gain = context.createGain();

    try {
      isActionSoundPlayingRef.current = true;
      if (actionType === "TAKE") {
        master.gain.setValueAtTime(0.20 * NO_THANKS_SOUND_VOLUME_MULTIPLIER, now);
        gain.gain.setValueAtTime(0.0001, now);
        gain.gain.exponentialRampToValueAtTime(0.36, now + 0.01);
        gain.gain.exponentialRampToValueAtTime(0.0001, now + 0.12);

        primary.type = "triangle";
        primary.frequency.setValueAtTime(880, now);
        primary.frequency.exponentialRampToValueAtTime(660, now + 0.12);

        accent.type = "sine";
        accent.frequency.setValueAtTime(1320, now);
        accent.frequency.exponentialRampToValueAtTime(990, now + 0.08);
      } else {
        master.gain.setValueAtTime(0.14 * NO_THANKS_SOUND_VOLUME_MULTIPLIER, now);
        gain.gain.setValueAtTime(0.0001, now);
        gain.gain.exponentialRampToValueAtTime(0.24, now + 0.008);
        gain.gain.exponentialRampToValueAtTime(0.0001, now + 0.09);

        primary.type = "square";
        primary.frequency.setValueAtTime(620, now);
        primary.frequency.exponentialRampToValueAtTime(420, now + 0.09);

        accent.type = "triangle";
        accent.frequency.setValueAtTime(930, now);
        accent.frequency.exponentialRampToValueAtTime(700, now + 0.06);
      }

      primary.connect(gain);
      accent.connect(gain);
      gain.connect(master);
      master.connect(context.destination);

      primary.start(now);
      accent.start(now);
      primary.stop(now + (actionType === "TAKE" ? 0.12 : 0.09));
      accent.stop(now + (actionType === "TAKE" ? 0.08 : 0.06));

      window.setTimeout(() => {
        isActionSoundPlayingRef.current = false;
      }, actionType === "TAKE" ? 140 : 110);
    } catch {
      isActionSoundPlayingRef.current = false;
    }
  };

  const ensureSocket = async () => {
    if (stompRef.current) return stompRef.current;
    if (stompInitRef.current) return stompInitRef.current;
    const connectHeaders = buildStompConnectHeaders();
    if (!connectHeaders.Authorization) return null;
    stompInitRef.current = createStompClient({
      endpoint: "/ws/chat",
      connectHeaders,
      reconnectDelay: 3000,
      heartbeatIncoming: 4000,
      heartbeatOutgoing: 4000,
    }).then((client) => {
      if (!mountedRef.current) return null;
      client.onStompError = (frame) => {
        void notifyRealtimeError({
          scope: "no-thanks-game",
          error: frame,
          fallbackMessage: "게임 실시간 연결 오류가 발생했습니다. 잠시 후 다시 시도해주세요.",
        });
      };
      client.beforeConnect = () => {
        client.connectHeaders = buildStompConnectHeaders();
      };
      client.onConnect = () => {
        bindLatestRealtimeRoom(client);
      };
      client.activate();
      stompRef.current = client;
      return client;
    }).finally(() => {
      stompInitRef.current = null;
    });
    return stompInitRef.current;
  };

  const fetchRooms = async () => {
    setRooms(await noThanksGameAdapter.fetchRooms());
  };

  const fetchState = async (roomId) => {
    const snapshot = await noThanksGameAdapter.fetchRoomState(roomId);
    setGameState(snapshot);
    return snapshot;
  };

  const fetchMyRooms = async () => {
    return noThanksGameAdapter.fetchMyActiveRooms();
  };

  const refreshSelectedRoom = async (roomId) => {
    const myRooms = await fetchMyRooms();
    const matched = myRooms.find((room) => Number(roomIdOf(room)) === Number(roomId)) || null;
    if (matched) setSelectedRoom(matched);
    return matched;
  };

  const fetchChatMessages = async (roomId) => {
    try {
      setChatMessages(await chatAdapter.fetchRoomMessages(roomId));
    } catch {
      setChatMessages([]);
    }
  };

  const markChatRoomAsRead = async (roomId) => {
    if (!roomId) return;
    const now = Date.now();
    if (now - lastReadMarkAtRef.current < 1000) return;
    lastReadMarkAtRef.current = now;
    await chatAdapter.markRoomRead(roomId);
    window.dispatchEvent(new CustomEvent(CHAT_ROOM_READ_EVENT, { detail: { roomId: String(roomId) } }));
  };

  const subscribeGameRoom = (client, roomId) => {
    if (gameSubRef.current) gameSubRef.current.unsubscribe();
    gameSubRef.current = client.subscribe(`/sub/game/no-thanks/room/${roomId}`, (message) => {
      let payload;
      try {
        payload = normalizeNoThanksState(JSON.parse(message.body || "{}"));
      } catch {
        fetchState(roomId).catch(() => {});
        return;
      }
      applyGameRealtimePayload(payload, roomId);
    });
  };

  const applyGameRealtimePayload = (payload, roomId) => {
    if (!payload) return false;
    const sentAt = Date.parse(payload.serverSentAt || "");
    if (Number.isFinite(sentAt) && sentAt < lastGameServerSentAtRef.current) return false;
    if (Number.isFinite(sentAt)) lastGameServerSentAtRef.current = sentAt;
    if (payload.eventId) lastGameEventIdRef.current = payload.eventId;
    setGameState(payload);
    refreshSelectedRoom(roomId).catch(() => {});
    return true;
  };

  const replayGameRoomEvents = async (roomId) => {
    const afterMessageId = lastGameEventIdRef.current;
    if (!afterMessageId) return;
    const replay = await realtimeReplayAdapter.fetchGameRoom("no-thanks", roomId, { afterMessageId, limit: 50 });
    if (replay.fullSyncRequired) {
      await fetchState(roomId);
      return;
    }
    replay.events.forEach((event) => {
      const payload = normalizeNoThanksState(event.payload);
      if (!payload?.eventId && event.messageId) payload.eventId = event.messageId;
      applyGameRealtimePayload(payload, roomId);
    });
  };

  const subscribeChatRoom = () => {};

  const bindRealtimeRoom = (client, roomId, targetChatRoomId) => {
    if (!client?.connected || !roomId) return;
    subscribeGameRoom(client, roomId);
    replayGameRoomEvents(roomId).catch(() => {
      fetchState(roomId).catch(() => {});
    });
  };

  const bindLatestRealtimeRoom = (client) => {
    const target = realtimeRoomRef.current;
    if (!target) return;
    bindRealtimeRoom(client, target.roomId, target.chatRoomId);
  };

  const openRoom = async (room) => {
    setSelectedRoom(room);
    const roomId = roomIdOf(room);
    if (!roomId) return;
    rememberResumeRoom(room);

    const snapshot = await fetchState(roomId);
    const snapshotChatRoomId = null;
    setChatMessages([]);
    realtimeRoomRef.current = { roomId, chatRoomId: snapshotChatRoomId };
    const client = await ensureSocket();
    if (client?.connected) {
      bindRealtimeRoom(client, roomId, snapshotChatRoomId);
    }
  };

  useEffect(() => {
    fetchRooms().catch(() => notifyError("방 목록을 불러오지 못했습니다."));
  }, []);

  useEffect(() => {
    (async () => {
      try {
        const myRooms = await fetchMyRooms();
        const storedId = Number(localStorage.getItem(ROOM_STORAGE_KEY) || 0);
        const room = myRooms.find((item) => Number(roomIdOf(item)) === storedId) || myRooms[0];
        if (room) {
          await openRoom(room);
        } else {
          clearResumeRoom();
        }
      } catch {
      }
    })();
  }, []);

  useEffect(() => {
    if (!selectedRoom) return;
    setSettingsForm({
      startChipCount: String(selectedRoom.startChipCount || 11),
      turnTimeSeconds: String(selectedRoom.turnTimeSeconds || 15),
    });
  }, [selectedRoom]);

  useEffect(() => {
    if (!selectedRoom) {
      setStartBotCount(0);
      return;
    }
    const humanCount = Array.isArray(selectedRoom.players) ? selectedRoom.players.length : 0;
    const minPlayers = parseIntSafe(selectedRoom.minPlayers, 2);
    const maxPlayers = parseIntSafe(selectedRoom.maxPlayers, 6);
    const openSeats = Math.max(0, maxPlayers - humanCount);
    const defaultBots = humanCount === 1 && minPlayers > 1 ? Math.max(0, minPlayers - humanCount) : 0;
    setStartBotCount(Math.min(defaultBots, openSeats));
  }, [selectedRoom]);

  useEffect(() => {
    setActionFeedback(initialNoThanksActionFeedback());
  }, [selectedRoomId]);

  useEffect(() => {
    if (!gameState?.turnDeadlineAt) {
      setSecondsLeft(null);
      return;
    }
    const tick = () => {
      const ms = new Date(gameState.turnDeadlineAt).getTime() - Date.now();
      setSecondsLeft(Math.max(0, Math.ceil(ms / 1000)));
    };
    tick();
    const timer = setInterval(tick, 500);
    return () => clearInterval(timer);
  }, [gameState?.turnDeadlineAt]);

  useEffect(() => {
    if (chatScrollRef.current) chatScrollRef.current.scrollTop = chatScrollRef.current.scrollHeight;
  }, [chatMessages]);

  useEffect(() => {
    if (!chatRoomId || !selectedRoom) return;
    markChatRoomAsRead(chatRoomId).catch(() => {});

    const onVisible = () => {
      if (document.visibilityState === "visible") {
        markChatRoomAsRead(chatRoomId).catch(() => {});
      }
    };
    const onFocus = () => markChatRoomAsRead(chatRoomId).catch(() => {});

    window.addEventListener("focus", onFocus);
    document.addEventListener("visibilitychange", onVisible);
    return () => {
      window.removeEventListener("focus", onFocus);
      document.removeEventListener("visibilitychange", onVisible);
    };
  }, [chatRoomId, selectedRoom]);

  useEffect(() => {
    const previousMeta = visualPotMetaRef.current;
    const previous = Number(previousMeta.potChips || 0);
    const currentKey = currentCard ?? null;
    const cardChanged = previousMeta.initialized && String(previousMeta.currentCard ?? "") !== String(currentKey ?? "");

    if (!previousMeta.initialized || cardChanged) {
      setChipAnimations([]);
      setVisualPotChips(potChips);
      visualPotMetaRef.current = { initialized: true, currentCard: currentKey, potChips };
      return undefined;
    }

    if (potChips > previous) {
      const additions = Math.min(potChips - previous, 4);
      const nextAnimations = Array.from({ length: additions }, (_, index) => {
        chipAnimationIdRef.current += 1;
        const targetIndex = Math.min(previous + index, 29);
        return {
          id: `stack-${targetIndex}`,
          sequence: chipAnimationIdRef.current,
          delay: index * 90,
          rotate: targetIndex % 2 === 0 ? -5 : 5,
          targetX: (targetIndex % 6) * 44,
          targetY: Math.floor(targetIndex / 6) * 38,
        };
      });
      setVisualPotChips(potChips);
      setChipAnimations(nextAnimations);
      const timer = window.setTimeout(() => setChipAnimations([]), 720);
      visualPotMetaRef.current = { initialized: true, currentCard: currentKey, potChips };
      return () => window.clearTimeout(timer);
    }

    setVisualPotChips(potChips);
    setChipAnimations([]);
    visualPotMetaRef.current = { initialized: true, currentCard: currentKey, potChips };
  }, [currentCard, potChips]);

  useEffect(() => {
    mountedRef.current = true;
    return () => {
      mountedRef.current = false;
      if (gameSubRef.current) gameSubRef.current.unsubscribe();
      if (chatSubRef.current) chatSubRef.current.unsubscribe();
      if (stompRef.current) stompRef.current.deactivate();
      realtimeRoomRef.current = null;
      stompInitRef.current = null;
    };
  }, []);

  const createRoom = async (event) => {
    event.preventDefault();
    const formData = new FormData(event.currentTarget);
    const title = String(formData.get("title") ?? createForm.title ?? "");
    const startChipCount = parseIntSafe(formData.get("startChipCount") || createForm.startChipCount, 11);
    const turnTimeSeconds = parseIntSafe(formData.get("turnTimeSeconds") || createForm.turnTimeSeconds, 15);
    try {
      const room = await noThanksGameAdapter.createRoom({
        title,
        startChipCount,
        turnTimeSeconds,
      });
      await openRoom(room);
      await fetchRooms();
      notifySuccess("방 생성 완료");
    } catch (error) {
      notifyError(noThanksGameErrorMessage(error, "방 생성 실패"));
    }
  };

  const joinRoom = async (roomId) => {
    try {
      const room = await noThanksGameAdapter.joinRoom(roomId);
      await openRoom(room);
      await fetchRooms();
      notifySuccess("방 입장 완료");
    } catch (error) {
      notifyError(noThanksGameErrorMessage(error, "방 입장 실패"));
    }
  };

  const joinByCode = async (event) => {
    event.preventDefault();
    const code = joinCode.trim().toUpperCase();
    if (!code) {
      notifyError("방 코드를 입력해주세요.");
      return;
    }
    try {
      const room = await noThanksGameAdapter.joinByCode(code);
      setJoinCode("");
      await openRoom(room);
      await fetchRooms();
      notifySuccess("방 코드로 입장했습니다.");
    } catch (error) {
      notifyError(noThanksGameErrorMessage(error, "방 코드 입장 실패"));
    }
  };

  const saveSettings = async () => {
    if (!selectedRoom) return;
    try {
      const room = await noThanksGameAdapter.updateSettings(roomIdOf(selectedRoom), {
        startChipCount: parseIntSafe(settingsForm.startChipCount, 11),
        turnTimeSeconds: parseIntSafe(settingsForm.turnTimeSeconds, 15),
      });
      setSelectedRoom(room);
      await fetchRooms();
      notifySuccess("방 설정 저장 완료");
    } catch (error) {
      notifyError(noThanksGameErrorMessage(error, "방 설정 저장 실패"));
    }
  };

  const toggleReady = async () => {
    if (!selectedRoom) return;
    try {
      await noThanksGameAdapter.toggleReady(roomIdOf(selectedRoom));
    } catch (error) {
      notifyError(noThanksGameErrorMessage(error, "준비 상태 변경 실패"));
    }
  };

  const startGame = async () => {
    if (!selectedRoom) return;
    if (!canStart) {
      notifyError(startStatusText);
      return;
    }
    try {
      const roomId = roomIdOf(selectedRoom);
      await noThanksGameAdapter.startGame(
        roomId,
        effectiveStartBotCount > 0 ? { botCount: effectiveStartBotCount } : undefined
      );
      await fetchState(roomId);
      await fetchRooms();
    } catch (error) {
      notifyError(noThanksGameErrorMessage(error, "게임 시작 실패"));
    }
  };

  const refreshSelectedSession = async () => {
    if (!selectedRoom) return;
    const roomId = roomIdOf(selectedRoom);
    try {
      await fetchState(roomId);
      await refreshSelectedRoom(roomId);
      await fetchRooms();
      notifySuccess("종료 세션 상태를 새로고침했습니다.");
    } catch (error) {
      notifyError(noThanksGameErrorMessage(error, "종료 세션 상태를 새로고침하지 못했습니다."));
    }
  };

  const rematchGame = async () => {
    if (!selectedRoom) return;
    setRematching(true);
    try {
      const room = await noThanksGameAdapter.rematch(roomIdOf(selectedRoom));
      setSelectedRoom(room);
      await fetchRooms();
      notifySuccess("방이 다시 열렸습니다.");
    } catch (error) {
      notifyError(noThanksGameErrorMessage(error, "방 다시 열기 실패"));
    } finally {
      setRematching(false);
    }
  };

  const forceFinishGame = async () => {
    if (!selectedRoom) return;
    const confirmed = await confirmAction({
      title: "진행 중인 게임을 종료할까요?",
      description: "현재 판을 종료하고 대기방으로 돌아갑니다.",
      confirmText: "종료",
    });
    if (!confirmed) return;
    try {
      const room = await noThanksGameAdapter.forceFinish(roomIdOf(selectedRoom));
      setSelectedRoom(room);
      await fetchRooms();
      notifySuccess("게임 종료 완료");
    } catch (error) {
      notifyError(noThanksGameErrorMessage(error, "게임 종료 실패"));
    }
  };

  const leaveRoom = async () => {
    if (!selectedRoom) return;
    try {
      await noThanksGameAdapter.leaveRoom(roomIdOf(selectedRoom));
      setSelectedRoom(null);
      setGameState(null);
      setChatMessages([]);
      clearResumeRoom(roomIdOf(selectedRoom));
      realtimeRoomRef.current = null;
      if (gameSubRef.current) gameSubRef.current.unsubscribe();
      if (chatSubRef.current) chatSubRef.current.unsubscribe();
      await fetchRooms();
      notifySuccess("방 퇴장 완료");
    } catch (error) {
      notifyError(noThanksGameErrorMessage(error, "방 퇴장 실패"));
    }
  };

  const publishAction = async (actionType) => {
    if (!selectedRoom) return;
    const actionLabel = noThanksActionLabel(actionType);
    setActionFeedback({
      status: "pending",
      label: actionLabel,
      message: `${actionLabel} 전송 중`,
      detail: "실시간 연결을 확인하고 게임 서버로 선택을 보내는 중입니다.",
    });
    const client = await ensureSocket();
    if (!client?.connected) {
      notifyError("실시간 연결이 아직 준비되지 않았습니다.");
      setActionFeedback({
        status: "error",
        label: actionLabel,
        message: `${actionLabel} 실패`,
        detail: "실시간 연결이 준비되지 않았습니다. 잠시 후 다시 시도하세요.",
      });
      return;
    }
    triggerGameHaptic(actionType === "TAKE" ? "card" : "chip");
    try {
      client.publish({
        destination: `/pub/game/no-thanks/${roomIdOf(selectedRoom)}/action`,
        body: JSON.stringify(buildNoThanksActionPayload({ actionType })),
      });
      setActionFeedback({
        status: "done",
        label: actionLabel,
        message: `${actionLabel} 전송 완료`,
        detail: "서버가 실시간 상태를 다시 보내면 카드, 칩, 점수 패널에 반영됩니다.",
      });
    } catch {
      notifyError("행동 전송에 실패했습니다.");
      setActionFeedback({
        status: "error",
        label: actionLabel,
        message: `${actionLabel} 실패`,
        detail: "전송 중 오류가 발생했습니다. 연결 상태를 확인하고 다시 시도하세요.",
      });
    }
  };

  const sendChat = async () => {
    if (!chatInput.trim() || !gameChatRoomId || !myMemberId) return;
    const client = await ensureSocket();
    if (!client?.connected) {
      notifyError("채팅 연결이 아직 준비되지 않았습니다.");
      return;
    }
    const message = chatInput.trim();
    client.publish({
      destination: `/pub/game/no-thanks/room/${gameChatRoomId}/chat`,
      body: JSON.stringify({ message, type: "TALK" }),
      headers: { "content-type": "application/json" },
    });
    setChatInput("");
  };

  const vaultFxRef = useRef(null);
  const reducedMotion = typeof window !== "undefined" && window.matchMedia?.("(prefers-reduced-motion: reduce)")?.matches;
  const { callout: vaultCallout, cardAnimKey, potPulseKey } = useNoThanksChoreography({
    gameState,
    fxRef: vaultFxRef,
    reducedMotion,
  });
  const canTakeVault = roomStatusNormalized === "PLAYING" && isMyTurn;
  const canPassVault = roomStatusNormalized === "PLAYING" && isMyTurn && myChips > 0;
  const turnOwnerName = turnMemberId ? noThanksPlayerName(players, turnMemberId) : "대기";

  return (
    <GameMotionProvider className="game-shell animate-fade-in space-y-6 pb-20 md:pb-6">
      <style>{`
        @keyframes no-thanks-chip-drop {
          0% { transform: translate(68px, -70px) scale(0.7) rotate(0deg); opacity: 0; }
          20% { opacity: 1; }
          100% { transform: translate(var(--chip-x), var(--chip-y)) scale(1) rotate(var(--chip-rotate)); opacity: 1; }
        }
      `}</style>
      {!selectedRoom && (
        <section className="rounded-[1.5rem] border border-line/80 bg-surface p-5 shadow-panel sm:rounded-[2rem] sm:p-7">
          <div className="flex flex-wrap items-center justify-between gap-3">
            <div className="inline-flex items-center gap-2 rounded-full border border-line bg-control px-4 py-1 text-[11px] font-black uppercase tracking-[0.2em] text-ink-muted">
              <Play className="h-3.5 w-3.5 text-emerald-500" />
              노땡스
            </div>
            <div className="flex items-center gap-2">
              <GameMotionControls />
              <Link to="/app/games" className="hidden min-h-10 items-center justify-center rounded-xl border border-line bg-control px-4 text-sm font-black text-ink transition hover:bg-slate-900 hover:text-white sm:inline-flex">
                게임 목록
              </Link>
            </div>
          </div>
          <div className="mt-4 flex flex-wrap items-center gap-3.5" data-smoke="no-thanks-route-artwork">
            <div className="h-14 w-20 shrink-0 overflow-hidden rounded-2xl border border-line/80 bg-control shadow-card sm:h-16 sm:w-28">
              <img src="/images/studio/cover-no-thanks.jpg" alt="노땡스 스튜디오 커버" className="h-full w-full object-cover" />
            </div>
            <div className="flex flex-wrap gap-1.5 text-[11px] font-bold text-ink-muted">
              <span data-smoke="tabletop-game-artwork" className="rounded-full border border-line/70 bg-control px-2.5 py-1">No Thanks</span>
              <span className="rounded-full border border-line/70 bg-control px-2.5 py-1">칩 {createForm.startChipCount}</span>
              <span className="rounded-full border border-line/70 bg-control px-2.5 py-1">{createForm.turnTimeSeconds}초</span>
            </div>
          </div>
          <div className="mt-4 flex items-center gap-2">
            <h1 className="text-3xl font-black tracking-tight text-ink sm:text-4xl">노땡스</h1>
          </div>
        </section>
      )}

      {!selectedRoom && (
        <section className="grid gap-4 xl:grid-cols-[1.1fr_0.9fr]">
          <form onSubmit={createRoom} className="surface-panel p-5">
            <div className="flex items-center gap-2">
              <div className="text-lg font-black text-ink">방 만들기</div>
            </div>
            <div className="mt-4 space-y-3">
              <label className="block space-y-1.5">
                <span className="block text-[11px] font-black text-ink-muted">방 제목</span>
                <input name="title" className="w-full rounded-xl border border-line bg-control px-3 py-2 text-sm font-bold text-ink placeholder:text-ink-subtle focus:border-primary-500 focus:bg-surface focus:outline-none focus:ring-4 focus:ring-focus/20" placeholder="방 제목" value={createForm.title} onChange={(e) => setCreateForm((prev) => ({ ...prev, title: e.target.value }))} />
              </label>
              <div className="grid grid-cols-2 gap-3">
                <label className="space-y-1.5">
                  <span className="block text-[11px] font-black text-ink-muted">시작 칩</span>
                  <input name="startChipCount" type="text" inputMode="numeric" className="w-full rounded-xl border border-line bg-control px-3 py-2 text-sm font-bold text-ink placeholder:text-ink-subtle focus:border-primary-500 focus:bg-surface focus:outline-none focus:ring-4 focus:ring-focus/20" placeholder="개수" value={createForm.startChipCount} onChange={(e) => setCreateForm((prev) => ({ ...prev, startChipCount: normalizeNumberDraft(e.target.value) }))} onBlur={() => normalizeCreateField("startChipCount", 5, 20, 11)} />
                </label>
                <label className="space-y-1.5">
                  <span className="block text-[11px] font-black text-ink-muted">턴 제한</span>
                  <input name="turnTimeSeconds" type="text" inputMode="numeric" className="w-full rounded-xl border border-line bg-control px-3 py-2 text-sm font-bold text-ink placeholder:text-ink-subtle focus:border-primary-500 focus:bg-surface focus:outline-none focus:ring-4 focus:ring-focus/20" placeholder="초 단위" value={createForm.turnTimeSeconds} onChange={(e) => setCreateForm((prev) => ({ ...prev, turnTimeSeconds: normalizeNumberDraft(e.target.value) }))} onBlur={() => normalizeCreateField("turnTimeSeconds", 5, 60, 15)} />
                </label>
              </div>
              <button type="submit" className="w-full rounded-xl bg-slate-900 px-4 py-2.5 text-sm font-black text-white dark:bg-amber-400 dark:text-slate-950">노땡스 방 만들기</button>
            </div>
          </form>

          <section className="surface-panel p-5">
            <div className="flex items-center justify-between">
              <div className="text-lg font-black text-ink">대기 중인 방</div>
              <button className="rounded-xl border border-line bg-control px-3 py-1.5 text-xs font-black text-ink" onClick={() => fetchRooms().catch(() => {})}>새로고침</button>
            </div>
            <NoThanksJoinCodePanel
              joinCode={joinCode}
              setJoinCode={setJoinCode}
              joinByCode={joinByCode}
            />
            <div className="mt-4 space-y-2.5">
              {!rooms.length && (
                <NoThanksLobbyEmptyState loading={false} onRefresh={() => fetchRooms().catch(() => {})} />
              )}
              {rooms.map((room) => {
                const roomId = roomIdOf(room);
                const players = noThanksLobbyPlayers(room);
                const playersCount = parseIntSafe(room.memberCount, players.length);
                const maxPlayers = parseIntSafe(room.maxPlayers, 6);
                const minPlayers = parseIntSafe(room.minPlayers, 3);
                const status = String(room.roomStatus || "WAITING").toUpperCase();
                const roomFull = maxPlayers > 0 && playersCount >= maxPlayers;
                const joinable = status === "WAITING" && !roomFull;
                const joinDisabled = !joinable;
                const readiness = noThanksLobbyRoomReadiness(room);
                const hostPlayer = players.find((player) => playerIdOf(player) === Number(room.hostMemberId || 0));
                return (
                  <div
                    key={roomId}
                    className="surface-card p-4"
                    data-smoke="no-thanks-lobby-room-card"
                    data-room-status={status}
                    data-joinable={joinable ? "true" : "false"}
                    data-member-count={playersCount}
                    data-max-players={maxPlayers || ""}
                  >
                    <div className="grid gap-3 lg:grid-cols-[132px_minmax(0,1fr)_132px] lg:items-center">
                      <NoThanksLobbyRoomCardArt
                        status={status}
                        playersCount={playersCount}
                        minPlayers={minPlayers}
                        maxPlayers={maxPlayers}
                        startChipCount={room.startChipCount}
                        turnTimeSeconds={room.turnTimeSeconds}
                        readiness={readiness}
                        joinable={joinable}
                        roomFull={roomFull}
                        className="h-24 w-full"
                      />
                      <div className="min-w-0">
                        <div className="flex flex-wrap items-center gap-2">
                          <div className="break-words text-sm font-black text-ink">{room.title}</div>
                          <span className={`inline-flex rounded-full px-2 py-0.5 text-[10px] font-black ${noThanksRoomStatusTone(status)}`}>
                            {noThanksRoomStatusLabel(status)}
                          </span>
                        </div>
                        <div className="mt-1 flex flex-wrap gap-1.5 text-[11px] font-black">
                          <span className={`rounded-full border border-line px-2 py-1 ${roomFull ? "bg-rose-50 text-rose-700 dark:bg-rose-950/60 dark:text-rose-200" : "bg-control text-ink-muted"}`}>
                            {playersCount}/{maxPlayers || "-"}명{roomFull ? " · 가득 참" : ""}
                          </span>
                          <span className="rounded-full border border-line bg-control px-2 py-1 text-ink-muted">최소 {minPlayers || "-"}명</span>
                          <span className="rounded-full border border-line bg-control px-2 py-1 text-ink-muted">코드 {room.roomCode}</span>
                          <span className="rounded-full border border-line bg-control px-2 py-1 text-ink-muted">시작 칩 {parseIntSafe(room.startChipCount, 11)}</span>
                          <span className="rounded-full border border-line bg-control px-2 py-1 text-ink-muted">턴 {parseIntSafe(room.turnTimeSeconds, 15)}초</span>
                        </div>
                        <div className="mt-2 flex flex-wrap items-center gap-2 text-[11px] font-bold text-ink-muted">
                          <span>방장 {hostPlayer?.nickname || "-"}</span>
                          <span>칩 관리 카드 게임</span>
                        </div>
                      </div>
                      <button
                        type="button"
                        className="min-h-11 w-full rounded-xl bg-slate-900 px-4 py-2 text-sm font-black text-white disabled:cursor-not-allowed disabled:opacity-50"
                        disabled={joinDisabled}
                        onClick={() => joinRoom(roomId)}
                        aria-label={`${room.title} ${playersCount}/${maxPlayers || "-"}명 ${roomFull ? "가득 참" : status !== "WAITING" ? "진행 중" : "입장"}`}
                        title={`${room.title} · ${playersCount}/${maxPlayers || "-"}명 · 시작 칩 ${parseIntSafe(room.startChipCount, 11)}`}
                        data-smoke="no-thanks-lobby-room-primary"
                      >
                        {roomFull ? "가득 참" : status !== "WAITING" ? "진행 중" : "입장"}
                      </button>
                    </div>
                  </div>
                );
              })}
            </div>
          </section>
        </section>
      )}

      {selectedRoom && (
        <section className="space-y-4">
          <div className="surface-panel p-5">
            <div className="flex flex-wrap items-center justify-between gap-3">
              <div>
                <div className="flex items-center gap-2">
                  <div className="text-lg font-black text-ink">{selectedRoom.title}</div>
                </div>
                <div className="text-xs font-bold text-ink-muted">방 코드 {selectedRoom.roomCode}</div>
              </div>
              <div className="flex flex-wrap items-center gap-2">
                <GameMotionControls />
                <Link to="/app/games" className="hidden rounded-xl border border-line bg-control px-3 py-1.5 text-xs font-black text-ink transition hover:bg-slate-900 hover:text-white sm:inline-flex">
                  게임 목록
                </Link>
                {isHost && roomStatusNormalized === "PLAYING" && <button className="rounded-xl bg-amber-100 px-3 py-1.5 text-xs font-black text-amber-700" onClick={forceFinishGame}>강제 종료</button>}
                {roomStatusNormalized === "WAITING" && !isHost && (
                  <button className="rounded-xl bg-slate-100 px-3 py-1.5 text-xs font-black text-slate-700" onClick={toggleReady}>
                    <span className="sr-only">준비 토글</span>
                    {readyMemberIds.has(myMemberId) ? "준비 취소" : "준비하기"}
                  </button>
                )}
                {isHost && roomStatusNormalized === "WAITING" && (
                  <button
                    className="rounded-xl bg-emerald-600 px-3 py-1.5 text-xs font-black text-white disabled:cursor-not-allowed disabled:opacity-50"
                    onClick={startGame}
                    disabled={!canStart}
                    aria-label={canStart ? `${selectedRoom.title} ${startReadiness?.startUsesBots ? "AI와 시작" : "게임 시작"}` : `${selectedRoom.title} 시작 대기: ${startStatusText}`}
                    title={canStart ? (startReadiness?.startUsesBots ? "AI와 시작" : "게임 시작") : startStatusText}
                  >
                    {canStart ? (startReadiness?.startUsesBots ? "AI와 시작" : "시작") : "시작 대기"}
                  </button>
                )}
                <button className="rounded-xl border border-rose-200 bg-rose-50 px-3 py-1.5 text-xs font-black text-rose-600 dark:border-rose-500/35 dark:bg-rose-950/60 dark:text-rose-200" onClick={leaveRoom}>퇴장</button>
              </div>
            </div>

            {isHost && roomStatusNormalized === "FINISHED" && (
              <div className="mt-3 flex justify-end">
                <button className="rounded-xl bg-amber-500 px-3 py-1.5 text-xs font-black text-white" onClick={rematchGame}>한 판 더 하기</button>
              </div>
            )}

            <div className="mt-3 grid grid-cols-3 gap-2 text-xs">
              <div className="rounded-xl border border-line bg-control px-3 py-2"><div className="font-black text-ink">방장</div><div className="truncate text-ink-muted">{hostNickname}</div></div>
              <div className="rounded-xl border border-line bg-control px-3 py-2"><div className="font-black text-ink">인원</div><div className="text-ink-muted">{players.length}/{parseIntSafe(selectedRoom.maxPlayers, 6)}명</div></div>
              <div className="rounded-xl border border-line bg-control px-3 py-2"><div className="font-black text-ink">상태</div><div className="text-ink-muted">{noThanksRoomStatusLabel(roomStatus)}</div></div>
            </div>

            {isHost && roomStatusNormalized === "WAITING" && (
              <div className="mt-4 grid grid-cols-1 gap-2 rounded-2xl border border-line bg-control p-3 md:grid-cols-4">
                <label className="space-y-1.5">
                  <span className="block text-[11px] font-black text-ink-muted">추가 AI</span>
                  <select
                    className="min-h-11 w-full rounded-xl border border-line bg-surface px-3 py-2 text-sm font-bold text-ink focus:border-primary-500 focus:outline-none focus:ring-4 focus:ring-focus/20"
                    value={effectiveStartBotCount}
                    onChange={(event) => setStartBotCount(parseIntSafe(event.target.value, 0))}
                    aria-label="추가 AI 수"
                    title="추가 AI 수"
                  >
                    {startBotOptions.map((count) => (
                      <option key={count} value={count}>AI {count}명</option>
                    ))}
                  </select>
                </label>
                <label className="space-y-1.5">
                  <span className="block text-[11px] font-black text-ink-muted">시작 칩</span>
                  <input type="text" inputMode="numeric" className="min-h-11 w-full rounded-xl border border-line bg-surface px-3 py-2 text-sm font-bold text-ink focus:border-primary-500 focus:outline-none focus:ring-4 focus:ring-focus/20" value={settingsForm.startChipCount} onChange={(e) => setSettingsForm((prev) => ({ ...prev, startChipCount: normalizeNumberDraft(e.target.value) }))} onBlur={() => normalizeSettingsField("startChipCount", 5, 20, 11)} />
                </label>
                <label className="space-y-1.5">
                  <span className="block text-[11px] font-black text-ink-muted">턴 제한</span>
                  <input type="text" inputMode="numeric" className="min-h-11 w-full rounded-xl border border-line bg-surface px-3 py-2 text-sm font-bold text-ink focus:border-primary-500 focus:outline-none focus:ring-4 focus:ring-focus/20" value={settingsForm.turnTimeSeconds} onChange={(e) => setSettingsForm((prev) => ({ ...prev, turnTimeSeconds: normalizeNumberDraft(e.target.value) }))} onBlur={() => normalizeSettingsField("turnTimeSeconds", 5, 60, 15)} />
                </label>
                <button className="min-h-11 self-end rounded-xl bg-slate-900 px-3 py-2 text-sm font-black text-white" onClick={saveSettings}>설정 저장</button>
              </div>
            )}
          </div>

          {roomStatusNormalized === "WAITING" ? (
            <div className="grid grid-cols-1 gap-4 2xl:grid-cols-[minmax(0,1fr)_minmax(280px,340px)]">
              <GameRoomPlayersPanel
                players={players}
                selectedRoom={selectedRoom}
                roomStatus={roomStatus}
                myMemberId={myMemberId}
                hostMemberId={hostMemberId}
                maxPlayers={parseIntSafe(selectedRoom.maxPlayers, 6)}
                getMemberId={playerIdOf}
                getReady={(player) => readyMemberIds.has(playerIdOf(player)) || isReadyPlayer(player)}
                dataSmoke="no-thanks-player-roster"
              />

              <GameRoomChatPanel
                gameCode="no-thanks"
                roomId={gameChatRoomId}
                resetKey={roomStatusNormalized}
                title="방 채팅"
              />
            </div>
          ) : (
          <div ref={gameBoardRef} className="grid grid-cols-1 gap-4 2xl:grid-cols-[minmax(0,1fr)_minmax(280px,340px)]">
            <div className="space-y-4">
              <NoThanksFxBridge
                roomStatus={roomStatus}
                isMyTurn={isMyTurn}
                currentCard={currentCard}
                potChips={potChips}
                boardRef={gameBoardRef}
              />
              <NoThanksVaultStage
                gameState={gameState}
                mePlayer={myPlayer}
                myMemberId={myMemberId}
                isMyTurn={isMyTurn}
                isFinished={roomStatusNormalized === "FINISHED"}
                remainingSec={secondsLeft}
                turnOwnerName={turnOwnerName}
                fxRef={vaultFxRef}
                callout={vaultCallout}
                cardAnimKey={cardAnimKey}
                potPulseKey={potPulseKey}
                reducedMotion={reducedMotion}
                canPass={canPassVault}
                canTake={canTakeVault}
                submittingAction={actionFeedback.status === "pending"}
                onPass={() => publishAction("PASS")}
                onTake={() => publishAction("TAKE")}
              />

              <NoThanksActionAvailabilityPanel
                roomStatus={roomStatus}
                isMyTurn={isMyTurn}
                myChips={myChips}
                currentCard={currentCard}
                potChips={potChips}
                myCards={myPlayer?.cards}
                onTake={() => publishAction("TAKE")}
                onPass={() => publishAction("PASS")}
              />

              {!!sortedPlayers.length && (
                <div className="grid gap-2.5 md:grid-cols-2">
                  {sortedPlayers.map((player, index) => {
                    const memberId = playerIdOf(player);
                    return (
                      <NoThanksPlayerStateCard
                        key={memberId || `no-thanks-player-${index}`}
                        player={player}
                        currentCard={currentCard}
                        isCurrent={memberId > 0 && memberId === Number(turnMemberId || 0)}
                        isWinner={memberId > 0 && memberId === Number(winnerMemberId || 0)}
                        isMe={memberId > 0 && memberId === Number(myMemberId || 0)}
                      />
                    );
                  })}
                </div>
              )}

              {roomStatusNormalized === "PLAYING" && (
                <div className="fixed inset-x-0 bottom-0 z-30 border-t border-amber-300/60 bg-surface/95 px-3 py-2.5 backdrop-blur md:hidden dark:border-amber-500/30">
                  <div className="mx-auto grid max-w-md grid-cols-2 gap-2">
                    <button
                      type="button"
                      disabled={!canPassVault}
                      onClick={() => publishAction("PASS")}
                      className="min-h-11 rounded-xl bg-amber-500 px-3 py-2 text-xs font-black text-slate-950 shadow-sm disabled:opacity-45"
                    >
                      칩 내고 넘기기 ({myChips}칩)
                    </button>
                    <button
                      type="button"
                      disabled={!canTakeVault}
                      onClick={() => publishAction("TAKE")}
                      className="min-h-11 rounded-xl bg-slate-900 px-3 py-2 text-xs font-black text-white shadow-sm dark:bg-slate-100 dark:text-slate-950 disabled:opacity-45"
                    >
                      {myChips <= 0 && isMyTurn ? "강제 수령" : `카드 ${currentCard ?? ""} + ${potChips}칩`}
                    </button>
                  </div>
                </div>
              )}
            </div>

            <GameRoomChatPanel
              gameCode="no-thanks"
              roomId={gameChatRoomId}
              resetKey={roomStatusNormalized}
              title="방 채팅"
            />
          </div>
          )}
        </section>
      )}
    </GameMotionProvider>
  );
};

export default NoThanksGame;


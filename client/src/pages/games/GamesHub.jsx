import { Link } from "react-router-dom";
import { useCallback, useEffect, useId, useMemo, useRef, useState } from "react";
import { ArrowRight, BookOpen, CircleHelp, Dices, Sparkles, X } from "lucide-react";
import { GameUxGlyph } from "./GameUxAssets.jsx";
import { getBoardGameRuleGuide } from "../../common/boardGameRules.js";
import { BusinessPrivacyFooter } from "../../components/BusinessPrivacyFooter.jsx";
import { useAuth } from "../../contexts/AuthContext.jsx";
import {
  GAME_RESUME_SYNC_EVENT,
  isLocalResumeRoomExpired,
  resumeSavedAtStorageKey,
  resumeStatusStorageKey,
  syncGameResumeWithServer,
} from "../../utils/gameResumeStorage.js";

const STUDIO_GAME_COVERS = {
  poker: "/images/studio/cover-poker.jpg",
  dice: "/images/studio/cover-las-vegas.jpg",
  cards: "/images/studio/cover-no-thanks.jpg",
  catan: "/images/studio/cover-catan.jpg",
  blokus: "/images/studio/cover-blokus.jpg",
  mahe: "/images/studio/cover-mahe.jpg",
  dalmuti: "/images/studio/cover-dalmuti.jpg",
  "six-nimmt": "/images/studio/cover-six-nimmt.jpg",
  telestrations: "/images/studio/cover-telestrations.jpg",
  mafia: "/images/studio/cover-mafia.jpg",
  splendor: "/images/studio/cover-splendor.jpg",
  citadels: "/images/studio/cover-citadels.jpg",
};

const boardGameManual = (game, tags = [], options = {}) => {
  const ruleGuide = getBoardGameRuleGuide({ game, ...options });
  return {
    subtitle: ruleGuide.summary,
    tags,
    sections: ruleGuide.sections,
  };
};

const boardGames = [
  {
    title: "스플렌더",
    description: "(2~4인) 3D 보석 토큰과 개발 카드 할인 엔진을 키워 귀족과 승점을 선점하는 전략 보드게임입니다.",
    to: "/app/games/splendor",
    tone: "from-emerald-900 via-slate-900 to-amber-700",
    players: "2~4인",
    minPlayers: 2,
    maxPlayers: 4,
    mode: "엔진 빌딩 · AI 봇",
    preview: "splendor",
    resumeStorageKey: "splendor_last_room_id",
    highlights: ["신규", "3D 카드·보석", "AI 봇"],
    manual: boardGameManual("splendor", ["2~4인", "보석 엔진", "귀족 방문"]),
    featured: true,
  },
  {
    title: "포커",
    description: "(1~8인) 텍사스 홀덤과 5장 드로우 / 족보 보조와 AI 봇을 지원합니다.",
    to: "/app/poker",
    tone: "from-emerald-800 via-slate-900 to-rose-900",
    players: "1~8인",
    minPlayers: 1,
    maxPlayers: 8,
    mode: "홀덤 · 드로우",
    preview: "poker",
    resumeStorageKey: "poker_last_room_id",
    highlights: ["AI 봇", "족보 보조", "5장 드로우"],
    manual: boardGameManual("poker", ["1~8인", "홀덤", "5장 드로우"]),
    featured: true,
  },
  {
    title: "Las Vegas",
    description: "(2~6인) 실시간 방 입장형 보드게임 / 주사위를 배팅하여 더 많은 금액을 쟁취하세요.",
    to: "/app/games/las-vegas",
    tone: "from-amber-500 via-orange-500 to-rose-500",
    players: "2~6인",
    minPlayers: 2,
    maxPlayers: 6,
    mode: "주사위 배팅",
    preview: "dice",
    resumeStorageKey: "las_vegas_last_room_id",
    highlights: ["실시간 방", "주사위 배팅"],
    manual: boardGameManual("las-vegas", ["2~6인", "주사위 배팅", "동점 탈락"]),
    featured: false,
  },
  {
    title: "No Thanks",
    description: "(3~6인) 실시간 방 입장형 보드게임 / 카드와 토큰을 적절히 교환하여 더 낮은 점수를 획득하세요.",
    to: "/app/games/no-thanks",
    tone: "from-slate-700 via-slate-900 to-emerald-700",
    players: "3~6인",
    minPlayers: 3,
    maxPlayers: 6,
    mode: "카드 판단",
    preview: "cards",
    resumeStorageKey: "no_thanks_last_room_id",
    highlights: ["실시간 방", "카드 선택"],
    manual: boardGameManual("no-thanks", ["3~6인", "낮은 점수", "칩 관리"]),
    featured: false,
  },
  {
    title: "카탄",
    description: "(3~6인) 방 입장형 전략 보드게임 / 기본판과 구현된 공식 확장·시나리오를 선택할 수 있습니다.",
    to: "/app/games/catan",
    tone: "from-amber-500 via-lime-500 to-sky-500",
    players: "3~6인",
    minPlayers: 3,
    maxPlayers: 6,
    mode: "전략",
    preview: "catan",
    resumeStorageKey: "catan_last_room_id",
    highlights: ["기본판", "5~6인", "공식 확장"],
    manual: boardGameManual("catan", ["3~6인", "자원 생산", "건설 전략"]),
    featured: true,
  },
  {
    title: "블로커스",
    description: "(2~4인) 코너 접촉 배치 게임 / 본게임과 공식 인원 변형을 지원합니다.",
    to: "/app/games/blokus",
    tone: "from-cyan-500 via-blue-500 to-fuchsia-500",
    players: "2~4인",
    minPlayers: 2,
    maxPlayers: 4,
    mode: "배치",
    preview: "blokus",
    resumeStorageKey: "blokus_last_room_id",
    highlights: ["본게임", "듀오", "팀전"],
    manual: boardGameManual("blokus", ["2~4인", "도형 배치", "코너 연결"]),
    featured: true,
  },
  {
    title: "마헤",
    description: "(2~7인) 거북이 경주 게임 / 주사위 선택과 업고 가기 흐름을 지원합니다.",
    to: "/app/games/mahe",
    tone: "from-emerald-500 via-teal-500 to-yellow-400",
    players: "2~7인",
    minPlayers: 2,
    maxPlayers: 7,
    mode: "경주",
    preview: "mahe",
    resumeStorageKey: "mahe_last_room_id",
    highlights: ["본게임", "업고 가기", "확률 안내"],
    manual: boardGameManual("mahe", ["2~7인", "거북이 경주", "위험 선택"]),
    featured: true,
  },
  {
    title: "달무티",
    description: "(4~8인) 계급형 클라이밍 카드게임 / 세금과 혁명 규칙을 서버 판정으로 지원합니다.",
    to: "/app/games/dalmuti",
    tone: "from-violet-500 via-rose-500 to-amber-500",
    players: "4~8인",
    minPlayers: 4,
    maxPlayers: 8,
    mode: "계급 카드",
    preview: "dalmuti",
    resumeStorageKey: "dalmuti_last_room_id",
    highlights: ["본게임", "세금", "혁명"],
    manual: boardGameManual("dalmuti", ["4~8인", "계급 카드", "세금과 혁명"]),
    featured: true,
  },
  {
    title: "6 nimmt!",
    description: "(2~10인) 동시 카드 선택과 4개 행 벌점 관리를 서버 판정으로 지원합니다.",
    to: "/app/games/six-nimmt",
    tone: "from-rose-500 via-amber-500 to-lime-500",
    players: "2~10인",
    minPlayers: 2,
    maxPlayers: 10,
    mode: "벌점 카드",
    preview: "six-nimmt",
    resumeStorageKey: "six_nimmt_last_room_id",
    highlights: ["동시 선택", "벌점 예측", "66벌점 종료"],
    manual: boardGameManual("six-nimmt", ["2~10인", "동시 선택", "벌점 관리"]),
    featured: true,
  },
  {
    title: "텔레스트레이션",
    description: "(3~8인) 문장과 그림을 번갈아 넘기고 마지막 공개 리플레이로 함께 확인합니다.",
    to: "/app/games/telestrations",
    tone: "from-sky-500 via-fuchsia-500 to-amber-400",
    players: "3~8인",
    minPlayers: 3,
    maxPlayers: 8,
    mode: "그림 릴레이",
    preview: "telestrations",
    resumeStorageKey: "telestrations_last_room_id",
    highlights: ["동시 제출", "캔버스", "리플레이"],
    manual: boardGameManual("telestrations", ["3~8인", "그림 릴레이", "리플레이"]),
    featured: true,
  },
  {
    title: "마피아",
    description: "(5~12인) 사회자 TTS가 밤·낮·투표를 진행하고 경찰/의사 조합을 선택할 수 있습니다.",
    to: "/app/games/mafia",
    tone: "from-zinc-950 via-indigo-950 to-rose-900",
    players: "5~12인",
    minPlayers: 5,
    maxPlayers: 12,
    mode: "비밀 역할",
    preview: "mafia",
    resumeStorageKey: "mafia_last_room_id",
    highlights: ["사회자 TTS", "경찰/의사 선택", "투표"],
    manual: boardGameManual("mafia", ["5~12인", "비밀 역할", "팀 추리"]),
    featured: true,
  },
  {
    title: "시티델",
    description: "(2~7인) 비밀 캐릭터 선택과 도시 건설을 서버 판정으로 진행합니다.",
    to: "/app/games/citadels",
    tone: "from-zinc-900 via-red-900 to-amber-600",
    players: "2~7인",
    minPlayers: 2,
    maxPlayers: 7,
    mode: "비밀 역할",
    preview: "citadels",
    resumeStorageKey: "citadels_last_room_id",
    highlights: ["캐릭터 드래프트", "도시 건설", "AI 봇"],
    manual: boardGameManual("citadels", ["2~7인", "비밀 역할", "도시 건설"]),
    featured: true,
  },
];

const gameExperienceProfiles = {
  poker: { genre: "카드 심리전", motionKind: "poker-pot" },
  dice: { genre: "주사위 배팅", motionKind: "casino-dice" },
  cards: { genre: "카드 판단", motionKind: "no-thanks" },
  catan: { genre: "자원 전략", motionKind: "catan-trade" },
  blokus: { genre: "추상 배치", motionKind: "blokus-grid" },
  mahe: { genre: "확률 경주", motionKind: "mahe-turtle" },
  dalmuti: { genre: "계급 카드", motionKind: "dalmuti-crown" },
  "six-nimmt": { genre: "벌점 예측", motionKind: "six-row" },
  telestrations: { genre: "그림 릴레이", motionKind: "sketch-pass" },
  mafia: { genre: "사회 추리", motionKind: "mafia-night" },
  splendor: { genre: "보석 엔진", motionKind: "splendor-gem" },
  citadels: { genre: "비밀 역할", motionKind: "citadels-build" },
};

const gameHubResumeStorageKeys = Object.freeze(
  boardGames.reduce((keys, game) => {
    if (game.resumeStorageKey) keys[game.preview] = game.resumeStorageKey;
    return keys;
  }, {})
);

const normalizeGameHubResumeRoomId = (value) => {
  const trimmed = String(value || "").trim();
  if (!trimmed || trimmed === "null" || trimmed === "undefined") return "";
  return trimmed;
};

const gameHubResumeTitleStorageKey = (storageKey) => {
  const key = String(storageKey || "").trim();
  if (!key.endsWith("_id")) return "";
  return key.replace(/_id$/, "_title");
};

const normalizeGameHubResumeTitle = (value) => {
  const trimmed = String(value || "").trim();
  if (!trimmed || trimmed === "null" || trimmed === "undefined") return "";
  return trimmed;
};

const readGameHubResumeEntries = (games = boardGames) => {
  if (typeof window === "undefined" || !window.localStorage) return [];
  return games.flatMap((game) => {
    const storageKey = gameHubResumeStorageKeys[game.preview] || game.resumeStorageKey;
    if (!storageKey) return [];
    try {
      if (isLocalResumeRoomExpired(storageKey)) return [];
      const roomId = normalizeGameHubResumeRoomId(window.localStorage.getItem(storageKey));
      if (!roomId) return [];
      const titleKey = gameHubResumeTitleStorageKey(storageKey);
      const statusKey = resumeStatusStorageKey(storageKey);
      const savedAtKey = resumeSavedAtStorageKey(storageKey);
      const resumeTitle = titleKey ? normalizeGameHubResumeTitle(window.localStorage.getItem(titleKey)) : "";
      const savedAtMs = Number(savedAtKey ? window.localStorage.getItem(savedAtKey) : 0);
      return [
        {
          ...game,
          roomId,
          resumeStorageKey: storageKey,
          resumeTitle,
          resumeStatus: String(statusKey ? window.localStorage.getItem(statusKey) || "" : "").trim().toUpperCase(),
          resumeSavedAt: Number.isFinite(savedAtMs) && savedAtMs > 0 ? savedAtMs : 0,
          resumeValue: resumeTitle || "최근 방",
          resumeKind: "room",
        },
      ];
    } catch {
      return [];
    }
  });
};

const gameRoutePreloads = {
  "/app/poker": () => import("./TabletopGame.jsx"),
  "/app/games/las-vegas": () => import("./LasVegasGame.jsx"),
  "/app/games/no-thanks": () => import("./NoThanksGame.jsx"),
  "/app/games/catan": () => import("./TabletopGame.jsx"),
  "/app/games/blokus": () => import("./TabletopGame.jsx"),
  "/app/games/mahe": () => import("./TabletopGame.jsx"),
  "/app/games/dalmuti": () => import("./TabletopGame.jsx"),
  "/app/games/six-nimmt": () => import("./TabletopGame.jsx"),
  "/app/games/telestrations": () => import("./TabletopGame.jsx"),
  "/app/games/mafia": () => import("./TabletopGame.jsx"),
  "/app/games/splendor": () => import("./TabletopGame.jsx"),
  "/app/games/citadels": () => import("./CitadelsGame.jsx"),
};

const preloadedRoutes = new Set();

const preloadGameRoute = (to) => {
  const preload = gameRoutePreloads[to];
  if (!preload || preloadedRoutes.has(to)) return;
  preloadedRoutes.add(to);
  preload().catch(() => preloadedRoutes.delete(to));
};

const gameHubFilterOptions = [
  {
    key: "all",
    label: "전체",
    detail: "모든 보드게임을 봅니다.",
    predicate: () => true,
  },
  {
    key: "solo",
    label: "AI 혼자 가능",
    detail: "혼자 방을 만들고 AI와 바로 시작할 수 있습니다.",
    predicate: () => true,
  },
  {
    key: "small",
    label: "2~4인",
    detail: "소규모 테이블에서 바로 돌릴 수 있는 게임입니다.",
    predicate: (game) => Number(game.minPlayers || 0) <= 4 && Number(game.maxPlayers || 0) >= 2,
  },
  {
    key: "party",
    label: "5인 이상",
    detail: "다인 파티·토론·대규모 경쟁에 맞는 게임입니다.",
    predicate: (game) => Number(game.maxPlayers || 0) >= 5,
  },
];

const formatResumeRelativeTime = (savedAtMs) => {
  if (!savedAtMs) return "";
  const diffMin = Math.max(0, Math.floor((Date.now() - savedAtMs) / 60000));
  if (diffMin < 1) return "방금 전";
  if (diffMin < 60) return `${diffMin}분 전`;
  const diffHour = Math.floor(diffMin / 60);
  if (diffHour < 24) return `${diffHour}시간 전`;
  return `${Math.floor(diffHour / 24)}일 전`;
};

const GameHubResumePanel = ({ entries }) => {
  const [expanded, setExpanded] = useState(false);
  const sortedEntries = [...entries].sort((a, b) => {
    const playingDiff = (b.resumeStatus === "PLAYING" ? 1 : 0) - (a.resumeStatus === "PLAYING" ? 1 : 0);
    if (playingDiff !== 0) return playingDiff;
    return (b.resumeSavedAt || 0) - (a.resumeSavedAt || 0);
  });
  const visibleEntries = expanded ? sortedEntries : sortedEntries.slice(0, 4);
  if (!entries.length) return null;

  return (
    <section
      className="rounded-2xl border border-emerald-500/30 bg-emerald-500/10 p-3"
      data-smoke="game-hub-resume-panel"
      data-active-tab="board"
      data-resume-count={entries.length}
    >
      <div className="flex flex-wrap items-center justify-between gap-2">
        <div className="inline-flex items-center gap-2 text-xs font-black text-emerald-800 dark:text-emerald-200">
          <GameUxGlyph type="stage" className="h-3.5 w-3.5" />
          진행 중인 방 바로 복귀
        </div>
        <div className="flex items-center gap-1.5">
          {entries.length > 4 && (
            <button
              type="button"
              onClick={() => setExpanded((prev) => !prev)}
              className="rounded-full border border-emerald-500/30 bg-surface px-2.5 py-0.5 text-[10px] font-black text-emerald-700 transition hover:bg-control dark:text-emerald-300"
            >
              {expanded ? "접기" : `모두 보기 (+${entries.length - 4})`}
            </button>
          )}
          <span className="rounded-full border border-emerald-500/30 bg-surface px-2 py-0.5 text-[10px] font-black text-emerald-700 dark:text-emerald-300">
            {entries.length}개
          </span>
        </div>
      </div>

      <div className="mt-2 grid gap-2 sm:grid-cols-2 xl:grid-cols-4">
        {visibleEntries.map((entry) => {
          const compactLabel = entry.resumeTitle || "최근 방";
          const isPlaying = entry.resumeStatus === "PLAYING";
          const relativeTime = formatResumeRelativeTime(entry.resumeSavedAt);
          return (
            <Link
              key={entry.resumeStorageKey}
              to={entry.to}
              aria-label={`${entry.title} ${compactLabel} 복귀하기`}
              className="group flex items-center justify-between gap-2.5 rounded-xl border border-line bg-surface px-3 py-2.5 transition hover:border-emerald-500/50 hover:shadow-sm touch-manipulation"
              data-smoke="game-hub-resume-item"
              data-game-title={entry.title}
              data-resume-kind="room"
              data-room-title={entry.resumeTitle || ""}
              data-storage-key={entry.resumeStorageKey}
              onMouseEnter={() => preloadGameRoute(entry.to)}
              onFocus={() => preloadGameRoute(entry.to)}
            >
              <div className="min-w-0">
                <div className="flex items-center gap-1.5">
                  <span className="truncate text-[10px] font-black text-emerald-700 dark:text-emerald-300">{entry.title}</span>
                  {entry.resumeStatus && (
                    <span
                      className={`shrink-0 whitespace-nowrap rounded-full px-1.5 py-0.5 text-[9px] font-black ${
                        isPlaying
                          ? "bg-amber-500/20 text-amber-800 dark:text-amber-300"
                          : "bg-control text-ink-muted"
                      }`}
                    >
                      {isPlaying ? "진행 중" : "대기 중"}
                    </span>
                  )}
                </div>
                <span className="block truncate text-sm font-black text-ink">{compactLabel}</span>
                {relativeTime && (
                  <span className="block text-[10px] font-semibold text-ink-subtle">{relativeTime}</span>
                )}
              </div>
              <span className="inline-flex shrink-0 items-center gap-1 whitespace-nowrap rounded-lg bg-emerald-600 px-2.5 py-1.5 text-[11px] font-black text-white">
                복귀
                <ArrowRight className="h-3 w-3" />
              </span>
            </Link>
          );
        })}
      </div>
    </section>
  );
};

const GameCard = ({ game, onOpenManual }) => {
  const titleId = `game-card-${game.preview}-title`;
  const descId = `game-card-${game.preview}-desc`;
  const highlightText = (game.highlights || []).join(", ");
  const experience = gameExperienceProfiles[game.preview] || { genre: game.mode };
  const studioCover = STUDIO_GAME_COVERS[game.preview] || "";

  return (
    <article
      className="game-card-sheen group relative min-w-0 overflow-hidden rounded-[1.25rem] border border-line/85 bg-surface shadow-card transition-all duration-200 hover:-translate-y-0.5 hover:border-primary-500/45 hover:shadow-panel sm:rounded-[1.5rem]"
      onPointerEnter={() => preloadGameRoute(game.to)}
      data-smoke="game-card"
      data-game-title={game.title}
      data-min-players={game.minPlayers}
      data-max-players={game.maxPlayers}
      data-motion-preview={game.preview}
      data-motion-kind={experience.motionKind || game.preview}
      data-touch-preview-mode="direct"
    >
      <Link
        to={game.to}
        aria-labelledby={titleId}
        aria-describedby={descId}
        aria-label={`${game.title} 입장하기 · ${game.players} · ${game.mode}${highlightText ? ` · ${highlightText}` : ""}`}
        className="block h-full min-w-0 rounded-[calc(1.25rem-1px)] focus-visible:outline-none focus-visible:ring-4 focus-visible:ring-focus/30 touch-manipulation sm:rounded-[calc(1.5rem-1px)]"
        onFocus={() => preloadGameRoute(game.to)}
        data-smoke="game-card-entry-link"
      >
        <div className="flex h-full min-w-0 flex-col bg-surface p-2 sm:p-3">
          <div className="relative overflow-hidden rounded-[0.95rem] bg-slate-950 sm:rounded-[1.1rem]" aria-hidden="true">
            <div className="absolute left-2 top-2 z-10 rounded-full border border-white/50 bg-white/95 px-2 py-0.5 text-[10px] font-extrabold text-slate-900 shadow-sm backdrop-blur-md dark:border-white/15 dark:bg-slate-950/90 dark:text-white">
              {game.featured ? "인기" : experience.genre}
            </div>
            <div className="relative h-28 min-w-0 overflow-hidden sm:h-36">
              {studioCover ? (
                <img
                  src={studioCover}
                  alt=""
                  loading="lazy"
                  decoding="async"
                  className="studio-cover-img h-full w-full object-cover transition-transform duration-300 group-hover:scale-[1.05]"
                />
              ) : (
                <div className={`h-full w-full bg-gradient-to-br ${game.tone}`} />
              )}
              <div className="pointer-events-none absolute inset-0 bg-gradient-to-t from-slate-950/45 via-transparent to-transparent" />
            </div>
          </div>

          <div className="px-1 pt-2.5 sm:px-1.5 sm:pt-3">
            <div className="flex flex-wrap items-center gap-1 text-[10px] font-bold sm:gap-1.5 sm:text-[11px]">
              <span className="inline-flex items-center gap-1 whitespace-nowrap rounded-full bg-control px-2 py-0.5 text-ink-muted">
                <Dices className="h-3 w-3 text-primary-600 dark:text-primary-400" />
                {game.players}
              </span>
              <span className="whitespace-nowrap rounded-full border border-line/70 bg-surface px-2 py-0.5 text-ink">
                {game.mode}
              </span>
            </div>
            <h2
              id={titleId}
              className="mt-1.5 truncate text-[15px] font-black leading-tight tracking-tight text-ink sm:mt-2 sm:text-lg"
            >
              {game.title}
            </h2>
            <p id={descId} className="mt-0.5 line-clamp-1 hidden text-xs font-medium text-ink-muted sm:block">
              {game.description}
            </p>
          </div>

          <div className="flex-1" />

          <div className="mt-2.5 px-1 pb-0.5 sm:mt-3 sm:px-1.5">
            <div className="inline-flex min-h-10 w-full items-center justify-center gap-1.5 rounded-xl bg-ink px-3 py-2 text-xs font-extrabold text-ink-inverse transition-colors duration-200 group-hover:bg-primary-600 group-hover:text-white">
              입장하기
              <ArrowRight className="h-3.5 w-3.5 transition-transform duration-200 group-hover:translate-x-0.5" />
            </div>
          </div>
        </div>
      </Link>

      <button
        type="button"
        className="absolute right-2.5 top-2.5 z-20 inline-flex h-9 w-9 items-center justify-center rounded-full border border-white/60 bg-white/95 text-slate-800 shadow-md backdrop-blur-md transition hover:scale-105 hover:bg-slate-900 hover:text-white focus-visible:outline-none focus-visible:ring-4 focus-visible:ring-focus/40 touch-manipulation dark:border-white/15 dark:bg-slate-950/90 dark:text-white dark:hover:bg-white dark:hover:text-slate-950 sm:right-4 sm:top-4"
        aria-label={`${game.title} 설명서 열기`}
        title={`${game.title} 규칙·설명서`}
        onClick={(event) => {
          event.preventDefault();
          event.stopPropagation();
          onOpenManual(game);
        }}
      >
        <CircleHelp className="h-4 w-4" />
      </button>
    </article>
  );
};

const GameManualModal = ({ game, onClose }) => {
  const titleId = useId();
  const descriptionId = useId();
  const closeButtonRef = useRef(null);

  useEffect(() => {
    if (!game) return undefined;
    const previousFocus = document.activeElement instanceof HTMLElement ? document.activeElement : null;
    const handleKeyDown = (event) => {
      if (event.key === "Escape") {
        event.preventDefault();
        onClose();
      }
    };
    const previousOverflow = document.body.style.overflow;
    document.body.style.overflow = "hidden";
    const focusTimer = window.setTimeout(() => closeButtonRef.current?.focus(), 0);
    window.addEventListener("keydown", handleKeyDown);
    return () => {
      window.clearTimeout(focusTimer);
      document.body.style.overflow = previousOverflow;
      window.removeEventListener("keydown", handleKeyDown);
      if (previousFocus?.isConnected) previousFocus.focus();
    };
  }, [game, onClose]);

  if (!game?.manual) return null;

  const manualStudioCover = game?.preview ? STUDIO_GAME_COVERS[game.preview] : "";

  return (
    <div
      className="fixed inset-0 z-[100] flex items-end justify-center bg-slate-950/65 p-3 backdrop-blur-md sm:items-center sm:p-6"
      role="presentation"
      onMouseDown={(event) => {
        if (event.target === event.currentTarget) onClose();
      }}
    >
      <section
        className="flex max-h-[calc(100vh-1.5rem)] w-full max-w-4xl flex-col overflow-hidden rounded-[1.5rem] border border-line bg-surface text-ink shadow-2xl sm:max-h-[calc(100vh-3rem)] sm:rounded-[1.75rem]"
        role="dialog"
        aria-modal="true"
        aria-labelledby={titleId}
        aria-describedby={descriptionId}
        data-smoke="game-manual-modal"
      >
        <header className="relative overflow-hidden border-b border-line bg-surface">
          {manualStudioCover ? (
            <div className="pointer-events-none absolute inset-0 opacity-20 dark:opacity-25" aria-hidden="true">
              <img src={manualStudioCover} alt="" className="h-full w-full object-cover blur-[2px]" />
              <div className="absolute inset-0 bg-gradient-to-r from-surface via-surface/90 to-surface/65" />
            </div>
          ) : null}
          <div className="relative px-4 py-4 sm:px-6 sm:py-5">
            <div className="flex items-start justify-between gap-3">
              <div className="min-w-0">
                <div className="inline-flex items-center gap-2 rounded-full border border-line bg-control/90 px-3 py-1 text-[11px] font-black text-ink-muted backdrop-blur">
                  <BookOpen className="h-3.5 w-3.5 text-blue-600 dark:text-sky-400" />
                  게임 설명서
                </div>
                <h2 id={titleId} className="mt-3 break-words text-2xl font-black tracking-tight text-ink sm:text-3xl">
                  {game.title}
                </h2>
                <p id={descriptionId} className="mt-1.5 text-sm font-semibold leading-relaxed text-ink-muted sm:text-base">
                  {game.manual.subtitle}
                </p>
              </div>
              <button
                ref={closeButtonRef}
                type="button"
                className="inline-flex h-11 w-11 shrink-0 items-center justify-center rounded-full border border-line bg-control/90 text-ink-muted transition hover:bg-ink hover:text-surface focus-visible:outline-none focus-visible:ring-4 focus-visible:ring-sky-200"
                onClick={onClose}
                aria-label="설명서 닫기"
              >
                <X className="h-5 w-5" />
              </button>
            </div>
            {!!game.manual.tags?.length && (
              <div className="mt-4 flex flex-wrap gap-1.5">
                {game.manual.tags.map((tag) => (
                  <span key={tag} className="rounded-full bg-ink px-2.5 py-1 text-[10px] font-black text-surface">
                    {tag}
                  </span>
                ))}
              </div>
            )}
          </div>
        </header>
        <div className="min-h-0 flex-1 overflow-y-auto px-4 py-4 sm:px-6 sm:py-5">
          <div className="grid gap-3 sm:grid-cols-2">
            {game.manual.sections.map((section, sectionIndex) => (
              <section
                key={`${game.preview}-${section.title}`}
                className={`rounded-2xl border border-line/80 bg-control/60 p-4 ${sectionIndex === 0 ? "sm:col-span-2" : ""}`}
              >
                <h3 className="text-sm font-black text-ink">{section.title}</h3>
                <ol className="mt-3 space-y-2">
                  {section.items.map((item, index) => (
                    <li key={`${section.title}-${index}`} className="flex gap-2.5 text-sm font-medium leading-relaxed text-ink-muted">
                      <span className="mt-0.5 inline-flex h-5 w-5 shrink-0 items-center justify-center rounded-full border border-line bg-surface text-[10px] font-black text-ink-subtle shadow-sm">
                        {index + 1}
                      </span>
                      <span className="min-w-0 break-words">{item}</span>
                    </li>
                  ))}
                </ol>
              </section>
            ))}
          </div>
        </div>
        <footer className="border-t border-line bg-surface px-4 py-3.5 sm:px-6">
          <div className="flex flex-col gap-2 sm:flex-row sm:items-center sm:justify-between">
            <p className="text-xs font-semibold leading-relaxed text-ink-muted">
              설명서는 입문 안내입니다. 실제 가능한 행동과 판정은 게임 화면의 버튼 상태와 서버 규칙을 따릅니다.
            </p>
            <Link
              to={game.to}
              className="inline-flex min-h-11 items-center justify-center gap-2 rounded-full bg-ink px-5 py-2 text-sm font-black text-surface transition hover:bg-blue-600 hover:text-white focus-visible:outline-none focus-visible:ring-4 focus-visible:ring-sky-200"
              onClick={onClose}
            >
              입장하기
              <ArrowRight className="h-4 w-4" />
            </Link>
          </div>
        </footer>
      </section>
    </div>
  );
};

export const GamesHub = () => {
  const { user } = useAuth();
  const [activeFilter, setActiveFilter] = useState("all");
  const [manualGame, setManualGame] = useState(null);
  const [resumeEntries, setResumeEntries] = useState(() => readGameHubResumeEntries(boardGames));
  const closeManual = useCallback(() => setManualGame(null), []);

  const filterCounts = useMemo(
    () =>
      Object.fromEntries(
        gameHubFilterOptions.map((option) => [option.key, boardGames.filter(option.predicate).length])
      ),
    []
  );

  const selectedFilterOption = useMemo(
    () => gameHubFilterOptions.find((option) => option.key === activeFilter) || gameHubFilterOptions[0],
    [activeFilter]
  );

  const filteredGames = useMemo(
    () => boardGames.filter(selectedFilterOption.predicate),
    [selectedFilterOption]
  );

  const refreshResumeEntries = useCallback(() => {
    setResumeEntries(readGameHubResumeEntries(boardGames));
  }, []);

  useEffect(() => {
    refreshResumeEntries();
    if (typeof window === "undefined") return undefined;
    const syncAndRefresh = () => {
      syncGameResumeWithServer().then((changed) => {
        if (changed) refreshResumeEntries();
      });
    };
    syncAndRefresh();
    const resumeKeys = new Set(
      Object.values(gameHubResumeStorageKeys).flatMap((key) => [key, gameHubResumeTitleStorageKey(key)].filter(Boolean))
    );
    const handleStorage = (event) => {
      if (!event.key || resumeKeys.has(event.key)) {
        refreshResumeEntries();
      }
    };
    window.addEventListener("storage", handleStorage);
    window.addEventListener(GAME_RESUME_SYNC_EVENT, refreshResumeEntries);
    window.addEventListener("focus", syncAndRefresh);
    return () => {
      window.removeEventListener("storage", handleStorage);
      window.removeEventListener(GAME_RESUME_SYNC_EVENT, refreshResumeEntries);
      window.removeEventListener("focus", syncAndRefresh);
    };
  }, [refreshResumeEntries, user]);

  return (
    <div className="animate-fade-in space-y-4 pb-6" data-compact-auto-preview="direct">
      <section className="surface-panel overflow-hidden px-4 py-3.5 sm:px-5 sm:py-4">
        <div className="flex flex-col gap-3 md:flex-row md:items-center md:justify-between">
          <div className="flex min-w-0 items-center gap-3">
            <div className="h-11 w-16 shrink-0 overflow-hidden rounded-xl border border-line bg-control shadow-sm">
              <img
                src="/images/studio/games-hub-hero.jpg"
                alt="Docky 보드게임 라운지"
                className="h-full w-full object-cover"
                loading="eager"
                decoding="async"
              />
            </div>
            <div className="min-w-0">
              <div className="flex flex-wrap items-center gap-2">
                <h1 className="whitespace-nowrap text-lg font-black tracking-tight text-ink sm:text-2xl">보드게임 라운지</h1>
                <span className="inline-flex items-center gap-1 whitespace-nowrap rounded-full border border-line bg-control px-2.5 py-0.5 text-[11px] font-bold text-ink-muted">
                  <Sparkles className="h-3 w-3 text-primary-600 dark:text-primary-400" />
                  보드게임 {boardGames.length}종
                </span>
              </div>
              <p className="mt-0.5 truncate text-xs font-semibold text-ink-muted">
                원하는 보드게임을 눌러 바로 방을 만들거나 AI와 함께 즉시 시작하세요.
              </p>
            </div>
          </div>

          <div
            className="flex flex-wrap items-center gap-1.5"
            data-smoke="game-hub-filter-panel"
            data-active-filter={activeFilter}
          >
            {gameHubFilterOptions.map((option) => {
              const selected = option.key === activeFilter;
              return (
                <button
                  key={option.key}
                  type="button"
                  className={`inline-flex min-h-9 items-center gap-1.5 whitespace-nowrap rounded-full border px-3 py-1 text-xs font-black transition touch-manipulation ${
                    selected
                      ? "border-ink bg-ink text-ink-inverse shadow-sm"
                      : "border-line bg-control text-ink-muted hover:bg-surface hover:text-ink"
                  }`}
                  onClick={() => setActiveFilter(option.key)}
                  aria-label={`${option.label} 필터: ${option.detail}`}
                  title={option.detail}
                  data-smoke="game-hub-filter-option"
                  data-selected={selected ? "true" : "false"}
                >
                  <span>{option.label}</span>
                  <span
                    className={`rounded-full px-1.5 py-0.5 text-[10px] font-black ${
                      selected ? "bg-ink-inverse/15 text-ink-inverse" : "bg-surface text-ink-muted"
                    }`}
                  >
                    {filterCounts[option.key] || 0}
                  </span>
                </button>
              );
            })}
          </div>
        </div>
      </section>

      <GameHubResumePanel entries={resumeEntries} />

      <section className="space-y-3">
        <div className="flex flex-row items-center justify-between gap-2 px-0.5">
          <h2 className="text-base font-black text-ink sm:text-lg">전체 보드게임</h2>
          <span className="rounded-full bg-control px-2.5 py-0.5 text-[11px] font-black text-ink-muted">
            {filteredGames.length}개
          </span>
        </div>
        {filteredGames.length ? (
          <div className="grid grid-cols-2 gap-2 sm:grid-cols-2 sm:gap-4 xl:grid-cols-4">
            {filteredGames.map((game) => (
              <GameCard key={game.to} game={game} onOpenManual={setManualGame} />
            ))}
          </div>
        ) : (
          <div className="rounded-2xl border border-dashed border-line bg-control p-4 text-sm font-bold text-ink-muted">
            이 조건에 맞는 게임이 없습니다.
            <button
              type="button"
              className="ml-2 font-black text-ink underline"
              onClick={() => setActiveFilter("all")}
            >
              전체 보기
            </button>
          </div>
        )}
      </section>

      <BusinessPrivacyFooter headingId="gamehub-footer-info-heading" />
      <GameManualModal game={manualGame} onClose={closeManual} />
    </div>
  );
};

export default GamesHub;

import { Link } from "react-router-dom";
import { BookOpen, ChevronLeft, KeyRound, PlusCircle, RefreshCw, Users } from "lucide-react";
import { GameMotionControls } from "../../game-motion/index.js";

export const GameLobbyShell = ({
  gameTitle,
  subtitle = "",
  tags = [],
  coverImage = "",
  onOpenRules,
  createRoomTitle = "방 만들기",
  createRoomSlot,
  waitingTitle = "대기 중인 방",
  roomCount = 0,
  onRefreshRooms,
  refreshing = false,
  joinCode = "",
  onJoinCodeChange,
  onJoinByCode,
  joinCodePlaceholder = "방코드",
  joinCodeSubmitLabel = "입장",
  joinCodePanelSmoke = "game-lobby-join-code",
  joinCodeInputSmoke = "game-lobby-join-code-input",
  joinCodeSubmitSmoke = "game-lobby-join-code-submit",
  emptyStateSmoke = "game-lobby-empty-state",
  emptyTitle = "대기방 없음",
  emptySubtitle = "왼쪽에서 새 방을 만들거나 초대 코드로 바로 입장하세요.",
  roomsSlot,
  errorBanner = null,
  routeArtworkSmoke,
}) => (
  <div className="space-y-4">
    {/* Ultra-Slim Unified Lobby Header */}
    <header className="surface-panel flex items-center justify-between gap-2.5 px-3.5 py-3 sm:px-5">
      <div className="flex min-w-0 flex-1 items-center gap-2.5 sm:gap-3">
        <Link
          to="/app/games"
          aria-label="게임 목록으로 이동"
          className="inline-flex h-10 w-10 shrink-0 items-center justify-center rounded-xl border border-line bg-control text-ink transition hover:bg-ink hover:text-ink-inverse touch-manipulation"
        >
          <ChevronLeft className="h-5 w-5" />
        </Link>
        {coverImage && (
          <div
            className="h-10 w-14 shrink-0 overflow-hidden rounded-xl border border-line bg-control shadow-sm sm:h-11 sm:w-16"
            data-smoke={routeArtworkSmoke || undefined}
          >
            <img
              src={coverImage}
              alt={`${gameTitle} 커버`}
              data-smoke="tabletop-game-artwork"
              className="h-full w-full object-cover"
            />
          </div>
        )}
        <div className="min-w-0 flex-1">
          <div className="flex flex-wrap items-center gap-1.5 sm:gap-2">
            <h1 className="truncate text-base font-black tracking-tight text-ink sm:text-xl">
              {gameTitle}
            </h1>
            {tags.slice(0, 2).map((tag) => (
              <span
                key={tag}
                className="hidden rounded-full border border-line bg-control px-2 py-0.5 text-[11px] font-bold text-ink-muted sm:inline-flex"
              >
                {tag}
              </span>
            ))}
          </div>
          {subtitle && (
            <p className="mt-0.5 truncate text-[11px] font-semibold text-ink-muted sm:text-xs">{subtitle}</p>
          )}
        </div>
      </div>

      <div className="flex shrink-0 items-center gap-1.5 sm:gap-2">
        {onOpenRules && (
          <button
            type="button"
            onClick={onOpenRules}
            data-smoke="game-lobby-rules-btn"
            className="inline-flex min-h-10 items-center gap-1.5 rounded-xl border border-line bg-control px-3 text-xs font-black text-ink transition hover:border-primary-400 hover:bg-surface touch-manipulation"
          >
            <BookOpen className="h-4 w-4 text-primary-600 dark:text-primary-400" />
            <span>규칙</span>
          </button>
        )}
        <div className="hidden sm:flex">
          <GameMotionControls />
        </div>
        <Link
          to="/app/games"
          className="hidden min-h-10 items-center justify-center rounded-xl border border-line bg-control px-3 text-xs font-black text-ink transition hover:bg-ink hover:text-ink-inverse md:inline-flex"
        >
          게임 목록
        </Link>
      </div>
    </header>

    {/* Focused 2-Column Workspace: Create Room | Join & Waiting Rooms */}
    <div className="grid gap-4 lg:grid-cols-[minmax(310px,0.92fr)_minmax(0,1.08fr)] lg:items-start">
      {/* Left: Create Room */}
      <section className="surface-panel p-4 sm:p-5">
        <div className="mb-3.5 flex items-center gap-2">
          <PlusCircle className="h-4 w-4 text-primary-600 dark:text-primary-400" />
          <h2 className="text-base font-black text-ink">{createRoomTitle}</h2>
        </div>
        {createRoomSlot}
      </section>

      {/* Right: Code Join + Waiting Rooms */}
      <section className="surface-panel p-4 sm:p-5">
        <div className="flex items-center justify-between gap-2">
          <div className="flex items-center gap-2">
            <Users className="h-4 w-4 text-emerald-600 dark:text-emerald-400" />
            <h2 className="text-base font-black text-ink">{waitingTitle}</h2>
            <span className="rounded-full bg-control px-2 py-0.5 text-xs font-black text-ink-muted">
              {roomCount}
            </span>
          </div>
          {onRefreshRooms && (
            <button
              type="button"
              onClick={onRefreshRooms}
              disabled={refreshing}
              className="inline-flex min-h-10 items-center gap-1.5 rounded-xl border border-line bg-control px-3 text-xs font-black text-ink transition hover:bg-surface touch-manipulation disabled:opacity-50"
            >
              <RefreshCw className={`h-3.5 w-3.5 ${refreshing ? "animate-spin" : ""}`} />
              새로고침
            </button>
          )}
        </div>

        {/* Error Banner if any */}
        {errorBanner}

        {/* Sleek 1-Line Invite Code Bar (Zero Decorative SVG Bloat) */}
        {onJoinByCode && (
          <form
            onSubmit={onJoinByCode}
            aria-label={`${gameTitle} 방 코드 입장`}
            data-smoke={joinCodePanelSmoke}
            className="mt-3 flex items-center gap-2 rounded-2xl border border-line bg-control/75 p-1.5"
          >
            <div className="flex min-w-0 flex-1 items-center gap-2 pl-2">
              <KeyRound className="h-4 w-4 shrink-0 text-amber-600 dark:text-amber-400" />
              <input
                aria-label="방 코드"
                className="min-h-10 w-full min-w-0 bg-transparent text-base font-black uppercase text-ink placeholder:text-ink-subtle focus:outline-none sm:text-sm"
                placeholder={joinCodePlaceholder}
                value={joinCode}
                maxLength={8}
                onChange={(e) =>
                  onJoinCodeChange?.(e.target.value.toUpperCase().replace(/[^A-Z0-9]/g, ""))
                }
                data-smoke={joinCodeInputSmoke}
              />
            </div>
            <button
              type="submit"
              data-smoke={joinCodeSubmitSmoke}
              className="min-h-10 shrink-0 rounded-xl bg-amber-500 px-4 text-xs font-black text-slate-950 transition hover:bg-amber-400 touch-manipulation"
            >
              {joinCodeSubmitLabel}
            </button>
          </form>
        )}

        {/* Room List or Minimalist Empty State */}
        <div className="mt-3.5 space-y-2.5">
          {roomCount > 0 ? (
            roomsSlot
          ) : (
            <div
              className="rounded-2xl border border-dashed border-line bg-control/50 px-4 py-7 text-center"
              data-smoke={emptyStateSmoke}
              data-loading={refreshing ? "true" : "false"}
              data-busy={refreshing ? "true" : "false"}
            >
              <div className="text-sm font-black text-ink">{emptyTitle}</div>
              <p className="mt-1 text-xs font-semibold text-ink-muted">{emptySubtitle}</p>
              {onRefreshRooms && (
                <button
                  type="button"
                  onClick={onRefreshRooms}
                  disabled={refreshing}
                  data-smoke={`${emptyStateSmoke}-refresh`}
                  className="mt-3 inline-flex min-h-10 items-center gap-1.5 rounded-xl border border-line bg-surface px-3.5 text-xs font-black text-ink transition hover:bg-control touch-manipulation"
                >
                  <RefreshCw className="h-3.5 w-3.5" />
                  목록 새로고침
                </button>
              )}
            </div>
          )}
        </div>
      </section>
    </div>
  </div>
);

export default GameLobbyShell;

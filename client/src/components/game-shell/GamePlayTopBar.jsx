import { useEffect, useRef, useState } from "react";
import { Link } from "react-router-dom";
import { BookOpen, ChevronLeft, LogOut, MessageSquare, RotateCcw, Settings2, WifiOff } from "lucide-react";
import { GameMotionControls } from "../../game-motion/index.js";

export const GamePlayTopBar = ({
  gameTitle,
  roomTitle,
  statusBadge = "",
  connectionStatus = "connected",
  onOpenRules,
  onOpenChat,
  chatUnreadCount = 0,
  onOpenRoomInfo,
  canRematch = false,
  rematchLabel = "한 판 더",
  onRematch,
  onLeave,
}) => {
  const [hiddenOnScroll, setHiddenOnScroll] = useState(false);
  const lastScrollYRef = useRef(0);

  useEffect(() => {
    if (typeof window === "undefined") return undefined;
    lastScrollYRef.current = window.scrollY || 0;
    const onScroll = () => {
      const y = window.scrollY || 0;
      const delta = y - lastScrollYRef.current;
      if (y < 24) {
        setHiddenOnScroll(false);
      } else if (delta > 6 && y > 48) {
        setHiddenOnScroll(true);
      } else if (delta < -6) {
        setHiddenOnScroll(false);
      }
      lastScrollYRef.current = y;
    };
    window.addEventListener("scroll", onScroll, { passive: true });
    return () => window.removeEventListener("scroll", onScroll);
  }, []);

  const isPinnedVisible = connectionStatus === "reconnecting" || Boolean(canRematch);
  const isHidden = hiddenOnScroll && !isPinnedVisible;

  return (
    <header
      data-smoke="game-play-top-bar"
      data-topbar-hidden={isHidden ? "true" : "false"}
      className={`sticky top-1 z-40 flex min-h-11 items-center justify-between gap-2 rounded-2xl border border-line/85 bg-surface/95 px-2 py-1 shadow-sm backdrop-blur-md transition-all duration-200 will-change-transform sm:px-3 ${
        isHidden ? "pointer-events-none -translate-y-[125%] opacity-0" : "translate-y-0 opacity-100"
      }`}
    >
      {/* Left: Back + Title + Status Pill */}
      <div className="flex min-w-0 items-center gap-2">
        <Link
          to="/app/games"
          aria-label="게임 목록으로 돌아가기"
          className="inline-flex h-8 w-8 sm:h-9 sm:w-9 shrink-0 items-center justify-center rounded-xl border border-line bg-control text-ink transition hover:bg-ink hover:text-ink-inverse touch-manipulation"
        >
          <ChevronLeft className="h-4 w-4" />
        </Link>
        <div className="flex min-w-0 items-center gap-2">
          <span className="hidden shrink-0 whitespace-nowrap rounded-lg bg-primary-500/15 px-2 py-0.5 text-[11px] font-black text-primary-700 dark:text-primary-300 md:inline-flex">
            {gameTitle}
          </span>
          <span className="truncate text-xs sm:text-sm font-black text-ink">
            {roomTitle || gameTitle}
          </span>
          {statusBadge && (
            <span className="hidden shrink-0 whitespace-nowrap rounded-full border border-line bg-control px-2 py-0.5 text-[10px] font-bold text-ink-muted sm:inline-flex">
              {statusBadge}
            </span>
          )}
          {connectionStatus === "reconnecting" && (
            <span
              role="status"
              className="inline-flex shrink-0 items-center gap-1 rounded-full border border-amber-500/35 bg-amber-500/15 px-2 py-0.5 text-[10px] font-black text-amber-800 dark:text-amber-300"
            >
              <WifiOff className="h-3 w-3" />
              <span>재연결 중</span>
            </span>
          )}
        </div>
      </div>

      {/* Right: Focused On-Demand Popups & Controls */}
      <div className="flex shrink-0 items-center gap-1 sm:gap-1.5">
        {canRematch && onRematch && (
          <button
            type="button"
            onClick={onRematch}
            className="inline-flex min-h-8 sm:min-h-9 items-center gap-1 rounded-xl bg-amber-500 px-2.5 text-xs font-black text-slate-950 shadow-sm transition hover:bg-amber-400 touch-manipulation"
          >
            <RotateCcw className="h-3.5 w-3.5" />
            <span>{rematchLabel}</span>
          </button>
        )}

        {onOpenRules && (
          <button
            type="button"
            onClick={onOpenRules}
            aria-label="규칙 보기"
            data-smoke="game-play-rules-btn"
            className="inline-flex min-h-8 min-w-8 sm:min-h-9 sm:min-w-9 items-center justify-center gap-1 rounded-xl border border-line bg-control px-2 text-xs font-black text-ink transition hover:bg-surface touch-manipulation sm:px-2.5"
          >
            <BookOpen className="h-4 w-4 text-primary-600 dark:text-primary-400" />
            <span className="hidden sm:inline">규칙</span>
          </button>
        )}

        {onOpenChat && (
          <button
            type="button"
            onClick={onOpenChat}
            aria-label="방 채팅 열기"
            data-smoke="game-play-chat-btn"
            className="relative inline-flex min-h-8 min-w-8 sm:min-h-9 sm:min-w-9 items-center justify-center gap-1 rounded-xl border border-line bg-control px-2 text-xs font-black text-ink transition hover:bg-surface touch-manipulation sm:px-2.5"
          >
            <MessageSquare className="h-4 w-4 text-emerald-600 dark:text-emerald-400" />
            <span className="hidden sm:inline">채팅</span>
            {chatUnreadCount > 0 && (
              <span className="absolute -right-1 -top-1 inline-flex h-4 min-w-4 items-center justify-center rounded-full bg-rose-500 px-1 text-[10px] font-black text-white">
                {chatUnreadCount > 9 ? "9+" : chatUnreadCount}
              </span>
            )}
          </button>
        )}

        {onOpenRoomInfo && (
          <button
            type="button"
            onClick={onOpenRoomInfo}
            aria-label="방 정보 및 관리"
            data-smoke="game-play-info-btn"
            className="inline-flex min-h-8 min-w-8 sm:min-h-9 sm:min-w-9 items-center justify-center gap-1 rounded-xl border border-line bg-control px-2 text-xs font-black text-ink transition hover:bg-surface touch-manipulation sm:px-2.5"
          >
            <Settings2 className="h-4 w-4 text-ink-muted" />
            <span className="hidden md:inline">방 정보</span>
          </button>
        )}

        <div className="hidden lg:flex">
          <GameMotionControls />
        </div>

        {onLeave && (
          <button
            type="button"
            onClick={onLeave}
            aria-label="방 퇴장"
            title="방 나가기"
            className="inline-flex min-h-8 min-w-8 sm:min-h-9 sm:min-w-9 shrink-0 items-center justify-center gap-1 whitespace-nowrap rounded-xl border border-rose-500/30 bg-rose-500/10 px-2 text-xs font-black text-rose-700 transition hover:bg-rose-500/20 dark:text-rose-300 touch-manipulation sm:px-2.5"
          >
            <LogOut className="h-4 w-4 shrink-0" />
            <span className="hidden sm:inline">나가기</span>
          </button>
        )}
      </div>
    </header>
  );
};

export default GamePlayTopBar;

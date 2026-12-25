import { useEffect } from "react";
import { Copy, Flag, Link2, RefreshCw, RotateCcw, Settings2, X } from "lucide-react";
import { GameMotionControls } from "../../game-motion/index.js";
import { notifySuccess } from "../../utils/toast.js";

export const GameRoomInfoModal = ({
  open,
  onClose,
  roomTitle = "",
  roomCode = "",
  onCopyCode,
  onResync,
  metaItems = [],
  canForceFinish = false,
  onForceFinish,
  canRematch = false,
  rematchLabel = "한 판 더 하기",
  onRematch,
  playersSlot = null,
}) => {
  const handleCopyInviteLink = async () => {
    if (!roomCode || typeof window === "undefined") return;
    const url = `${window.location.origin}${window.location.pathname}?code=${encodeURIComponent(roomCode)}`;
    try {
      await navigator.clipboard?.writeText?.(url);
      notifySuccess("초대 링크를 복사했습니다.");
    } catch {
      notifySuccess(`초대 링크: ${url}`);
    }
  };
  useEffect(() => {
    if (!open) return undefined;
    const onKeyDown = (event) => {
      if (event.key === "Escape") onClose?.();
    };
    const prevOverflow = document.body.style.overflow;
    document.body.style.overflow = "hidden";
    window.addEventListener("keydown", onKeyDown);
    return () => {
      window.removeEventListener("keydown", onKeyDown);
      document.body.style.overflow = prevOverflow;
    };
  }, [open, onClose]);

  if (!open) return null;

  return (
    <div
      className="fixed inset-0 z-[120] flex items-end justify-center bg-slate-950/60 backdrop-blur-sm md:items-center md:p-4"
      role="dialog"
      aria-modal="true"
      aria-label="방 정보"
      data-smoke="game-room-info-modal"
      onClick={(e) => {
        if (e.target === e.currentTarget) onClose?.();
      }}
    >
      <div className="flex max-h-[84dvh] w-full flex-col overflow-hidden rounded-t-[28px] border border-line bg-surface shadow-2xl md:max-w-lg md:rounded-[28px]">
        <div className="flex justify-center pt-2.5 md:hidden" aria-hidden="true">
          <span className="h-1.5 w-11 rounded-full bg-line" />
        </div>

        <div className="flex items-center justify-between gap-3 border-b border-line px-4 py-3.5 sm:px-5">
          <div className="flex min-w-0 items-center gap-2.5">
            <span className="flex h-9 w-9 shrink-0 items-center justify-center rounded-xl bg-control text-ink">
              <Settings2 className="h-4 w-4" />
            </span>
            <div className="min-w-0">
              <div className="truncate text-base font-black text-ink">{roomTitle || "방 정보"}</div>
              {roomCode && (
                <div className="text-xs font-bold text-ink-muted">방 코드 {roomCode}</div>
              )}
            </div>
          </div>
          <button
            type="button"
            onClick={onClose}
            aria-label="방 정보 닫기"
            className="inline-flex h-11 w-11 shrink-0 items-center justify-center rounded-xl border border-line bg-control text-ink transition hover:bg-ink hover:text-ink-inverse touch-manipulation"
          >
            <X className="h-5 w-5" />
          </button>
        </div>

        <div className="flex-1 space-y-4 overflow-y-auto overscroll-contain px-4 py-4 pb-[calc(env(safe-area-inset-bottom)+1.25rem)] sm:px-5">
          <div className="flex flex-wrap items-center justify-between gap-2 rounded-2xl border border-line bg-control/75 px-3.5 py-2.5">
            <span className="text-xs font-black text-ink-muted">소리 · 연출 설정</span>
            <GameMotionControls />
          </div>

          {onResync && (
            <button
              type="button"
              onClick={() => {
                onResync();
                onClose?.();
              }}
              className="flex min-h-11 w-full items-center justify-center gap-2 rounded-2xl border border-line bg-control px-4 py-2.5 text-sm font-black text-ink transition hover:bg-surface touch-manipulation"
            >
              <RefreshCw className="h-4 w-4 text-primary-600 dark:text-primary-400" />
              <span>게임 상태 다시 동기화</span>
            </button>
          )}

          {roomCode && (
            <div className="grid grid-cols-1 gap-2 sm:grid-cols-2">
              {onCopyCode && (
                <button
                  type="button"
                  onClick={onCopyCode}
                  className="flex min-h-11 w-full items-center justify-between rounded-2xl border border-amber-500/30 bg-amber-500/10 px-4 py-2.5 text-sm font-black text-amber-800 transition hover:bg-amber-500/20 dark:text-amber-300 touch-manipulation"
                >
                  <span>코드 · {roomCode}</span>
                  <span className="inline-flex items-center gap-1 text-xs">
                    <Copy className="h-4 w-4" />
                    복사
                  </span>
                </button>
              )}
              <button
                type="button"
                onClick={handleCopyInviteLink}
                className="flex min-h-11 w-full items-center justify-between rounded-2xl border border-primary-500/30 bg-primary-500/10 px-4 py-2.5 text-sm font-black text-primary-700 transition hover:bg-primary-500/20 dark:text-primary-300 touch-manipulation"
              >
                <span>초대 링크</span>
                <span className="inline-flex items-center gap-1 text-xs">
                  <Link2 className="h-4 w-4" />
                  링크 복사
                </span>
              </button>
            </div>
          )}

          {metaItems.length > 0 && (
            <div className="grid grid-cols-2 gap-2 sm:grid-cols-3">
              {metaItems.map((item) => (
                <div key={item.label} className="rounded-xl border border-line bg-control/75 px-3 py-2">
                  <div className="text-[11px] font-bold text-ink-muted">{item.label}</div>
                  <div className="mt-0.5 truncate text-sm font-black text-ink">{item.value}</div>
                </div>
              ))}
            </div>
          )}

          {playersSlot}

          {(canForceFinish || canRematch) && (
            <div className="flex flex-wrap gap-2 border-t border-line pt-3">
              {canRematch && (
                <button
                  type="button"
                  onClick={() => {
                    onClose?.();
                    onRematch?.();
                  }}
                  className="inline-flex min-h-11 flex-1 items-center justify-center gap-2 rounded-xl bg-amber-500 px-4 text-sm font-black text-slate-950 transition hover:bg-amber-400 touch-manipulation"
                >
                  <RotateCcw className="h-4 w-4" />
                  {rematchLabel}
                </button>
              )}
              {canForceFinish && (
                <button
                  type="button"
                  onClick={() => {
                    onClose?.();
                    onForceFinish?.();
                  }}
                  className="inline-flex min-h-11 flex-1 items-center justify-center gap-2 rounded-xl border border-amber-500/40 bg-amber-500/15 px-4 text-sm font-black text-amber-800 transition hover:bg-amber-500/25 dark:text-amber-300 touch-manipulation"
                >
                  <Flag className="h-4 w-4" />
                  강제 종료
                </button>
              )}
            </div>
          )}
        </div>
      </div>
    </div>
  );
};

export default GameRoomInfoModal;

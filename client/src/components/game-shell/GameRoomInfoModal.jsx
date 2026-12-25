import { useEffect, useState } from "react";
import { createPortal } from "react-dom";
import { Check, Copy, Flag, Link2, LogOut, RefreshCw, RotateCcw, Settings2, X } from "lucide-react";
import { GameMotionControls } from "../../game-motion/index.js";
import { notifySuccess } from "../../utils/toast.js";

const statusBadgeTone = (value = "") => {
  const text = String(value || "");
  if (text.includes("진행")) return "border-emerald-500/35 bg-emerald-500/15 text-emerald-700 dark:text-emerald-300";
  if (text.includes("종료")) return "border-amber-500/35 bg-amber-500/15 text-amber-800 dark:text-amber-300";
  return "border-line bg-control text-ink-muted";
};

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
  canFinishAndLeave = false,
  onFinishAndLeave,
  onLeave,
  leaveLabel = "방 나가기",
  canRematch = false,
  rematchLabel = "한 판 더 하기",
  onRematch,
  playersSlot = null,
}) => {
  const [codeCopied, setCodeCopied] = useState(false);
  const [linkCopied, setLinkCopied] = useState(false);

  const handleCopyCode = async () => {
    if (onCopyCode) {
      await onCopyCode();
      setCodeCopied(true);
      window.setTimeout(() => setCodeCopied(false), 1500);
    }
  };

  const handleCopyInviteLink = async () => {
    if (!roomCode || typeof window === "undefined") return;
    const url = `${window.location.origin}${window.location.pathname}?code=${encodeURIComponent(roomCode)}`;
    try {
      await navigator.clipboard?.writeText?.(url);
      setLinkCopied(true);
      notifySuccess("초대 링크를 복사했습니다.");
      window.setTimeout(() => setLinkCopied(false), 1500);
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

  if (!open || typeof document === "undefined") return null;

  const statusMeta = metaItems.find((item) => item.label === "상태");
  const detailMeta = metaItems.filter((item) => item.label !== "상태");
  const hasFooterActions = Boolean(
    (canRematch && onRematch) ||
    (canForceFinish && onForceFinish) ||
    (canFinishAndLeave && onFinishAndLeave) ||
    onLeave
  );

  return createPortal(
    <div
      className="fixed inset-0 z-[130] flex items-end justify-center bg-slate-950/60 backdrop-blur-sm md:items-center md:p-4"
      role="dialog"
      aria-modal="true"
      aria-label="방 정보"
      data-smoke="game-room-info-modal"
      onClick={(e) => {
        if (e.target === e.currentTarget) onClose?.();
      }}
    >
      <div className="flex max-h-[86dvh] w-full flex-col overflow-hidden rounded-t-[28px] border border-line/90 bg-surface shadow-2xl md:max-w-xl md:rounded-[26px]">
        {/* Mobile Grab Handle */}
        <div className="flex justify-center pt-2.5 md:hidden" aria-hidden="true">
          <span className="h-1.5 w-11 rounded-full bg-line" />
        </div>

        {/* Compact Hero Header with Inline Status & Meta Pills */}
        <header className="shrink-0 border-b border-line/80 px-4 py-3.5 sm:px-5">
          <div className="flex items-start justify-between gap-3">
            <div className="flex min-w-0 items-start gap-2.5">
              <span className="mt-0.5 flex h-9 w-9 shrink-0 items-center justify-center rounded-xl border border-line bg-control text-primary-600 dark:text-primary-400">
                <Settings2 className="h-4 w-4" />
              </span>
              <div className="min-w-0">
                <div className="flex flex-wrap items-center gap-1.5">
                  <h2 className="truncate text-base font-black tracking-tight text-ink">
                    {roomTitle || "방 정보"}
                  </h2>
                  {statusMeta && (
                    <span
                      className={`inline-flex shrink-0 whitespace-nowrap rounded-full border px-2 py-0.5 text-[10px] font-black ${statusBadgeTone(statusMeta.value)}`}
                    >
                      {statusMeta.value}
                    </span>
                  )}
                </div>
                <div className="mt-1 flex flex-wrap items-center gap-1.5 text-[11px] font-bold text-ink-muted">
                  {roomCode && (
                    <span className="inline-flex items-center whitespace-nowrap rounded-md bg-amber-500/12 px-1.5 py-0.5 font-mono text-[11px] font-black tracking-wider text-amber-800 dark:text-amber-300">
                      #{roomCode}
                    </span>
                  )}
                  {detailMeta.map((item) => (
                    <span
                      key={item.label}
                      className="inline-flex items-center gap-1 whitespace-nowrap rounded-md border border-line/70 bg-control/70 px-1.5 py-0.5 text-[11px] font-bold text-ink-muted"
                    >
                      <span className="text-ink-subtle">{item.label}</span>
                      <span className="font-black text-ink">{item.value}</span>
                    </span>
                  ))}
                </div>
              </div>
            </div>
            <button
              type="button"
              onClick={onClose}
              aria-label="방 정보 닫기"
              className="inline-flex h-9 w-9 shrink-0 items-center justify-center rounded-full border border-line bg-control text-ink-muted transition hover:bg-ink hover:text-ink-inverse touch-manipulation"
            >
              <X className="h-4 w-4" />
            </button>
          </div>

          {/* Single-Row Quick Utility Bar (Copy Code · Invite Link · Resync) */}
          {(roomCode || onResync) && (
            <div className="mt-3 grid grid-cols-3 gap-1.5">
              {roomCode && onCopyCode && (
                <button
                  type="button"
                  onClick={handleCopyCode}
                  className="inline-flex min-h-9 items-center justify-center gap-1.5 whitespace-nowrap rounded-xl border border-amber-500/30 bg-amber-500/10 px-2.5 text-xs font-black text-amber-800 transition hover:bg-amber-500/20 dark:text-amber-300 touch-manipulation"
                >
                  {codeCopied ? <Check className="h-3.5 w-3.5 shrink-0" /> : <Copy className="h-3.5 w-3.5 shrink-0" />}
                  <span>{codeCopied ? "복사됨" : "코드 복사"}</span>
                </button>
              )}
              {roomCode && (
                <button
                  type="button"
                  onClick={handleCopyInviteLink}
                  className="inline-flex min-h-9 items-center justify-center gap-1.5 whitespace-nowrap rounded-xl border border-primary-500/30 bg-primary-500/10 px-2.5 text-xs font-black text-primary-700 transition hover:bg-primary-500/20 dark:text-primary-300 touch-manipulation"
                >
                  {linkCopied ? <Check className="h-3.5 w-3.5 shrink-0" /> : <Link2 className="h-3.5 w-3.5 shrink-0" />}
                  <span>{linkCopied ? "복사됨" : "초대 링크"}</span>
                </button>
              )}
              {onResync && (
                <button
                  type="button"
                  onClick={() => {
                    onResync();
                    onClose?.();
                  }}
                  className="inline-flex min-h-9 items-center justify-center gap-1.5 whitespace-nowrap rounded-xl border border-line bg-control px-2.5 text-xs font-black text-ink transition hover:bg-surface touch-manipulation"
                >
                  <RefreshCw className="h-3.5 w-3.5 shrink-0 text-primary-600 dark:text-primary-400" />
                  <span>재동기화</span>
                </button>
              )}
            </div>
          )}
        </header>

        {/* Scrollable Middle Body: Slim Sound Strip + Compact 2-Column Players */}
        <div className="min-h-0 flex-1 space-y-3 overflow-y-auto overscroll-contain px-4 py-3 sm:px-5">
          <div className="flex items-center justify-between gap-2 rounded-xl border border-line/75 bg-control/60 px-3 py-2">
            <span className="whitespace-nowrap text-xs font-black text-ink-muted">소리 · 연출</span>
            <GameMotionControls />
          </div>

          {playersSlot}
        </div>

        {/* Sticky Bottom Action Footer — Always Visible Without Scrolling */}
        {hasFooterActions && (
          <footer className="shrink-0 border-t border-line/80 bg-surface/95 px-4 py-3 pb-[calc(env(safe-area-inset-bottom)+0.75rem)] sm:px-5">
            <div className="flex flex-wrap items-center gap-2">
              {canRematch && onRematch && (
                <button
                  type="button"
                  onClick={() => {
                    onClose?.();
                    onRematch?.();
                  }}
                  className="inline-flex min-h-10 flex-1 items-center justify-center gap-1.5 whitespace-nowrap rounded-xl bg-amber-500 px-3.5 text-xs font-black text-slate-950 shadow-sm transition hover:bg-amber-400 touch-manipulation sm:text-sm"
                >
                  <RotateCcw className="h-4 w-4 shrink-0" />
                  <span>{rematchLabel}</span>
                </button>
              )}

              {canForceFinish && onForceFinish && (
                <button
                  type="button"
                  onClick={() => {
                    onClose?.();
                    onForceFinish?.();
                  }}
                  className="inline-flex min-h-10 flex-1 items-center justify-center gap-1.5 whitespace-nowrap rounded-xl border border-amber-500/40 bg-amber-500/12 px-3.5 text-xs font-black text-amber-800 transition hover:bg-amber-500/22 dark:text-amber-300 touch-manipulation sm:text-sm"
                >
                  <Flag className="h-4 w-4 shrink-0" />
                  <span>대기방으로</span>
                </button>
              )}

              {canFinishAndLeave && onFinishAndLeave ? (
                <button
                  type="button"
                  onClick={() => {
                    onClose?.();
                    onFinishAndLeave?.();
                  }}
                  className="inline-flex min-h-10 flex-1 items-center justify-center gap-1.5 whitespace-nowrap rounded-xl bg-rose-600 px-3.5 text-xs font-black text-white shadow-sm transition hover:bg-rose-500 touch-manipulation sm:text-sm"
                >
                  <LogOut className="h-4 w-4 shrink-0" />
                  <span>종료 후 퇴장</span>
                </button>
              ) : onLeave ? (
                <button
                  type="button"
                  onClick={() => {
                    onClose?.();
                    onLeave?.();
                  }}
                  className="inline-flex min-h-10 flex-1 items-center justify-center gap-1.5 whitespace-nowrap rounded-xl border border-rose-500/35 bg-rose-500/12 px-3.5 text-xs font-black text-rose-700 transition hover:bg-rose-500/20 dark:text-rose-300 touch-manipulation sm:text-sm"
                >
                  <LogOut className="h-4 w-4 shrink-0" />
                  <span>{leaveLabel}</span>
                </button>
              ) : null}
            </div>
          </footer>
        )}
      </div>
    </div>,
    document.body
  );
};

export default GameRoomInfoModal;

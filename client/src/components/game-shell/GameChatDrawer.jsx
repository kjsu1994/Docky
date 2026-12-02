import { useEffect } from "react";
import { X } from "lucide-react";
import GameRoomChatPanel from "../../common/GameRoomChatPanel.jsx";

export const GameChatDrawer = ({
  open,
  onClose,
  gameCode,
  roomId,
  resetKey = "",
  title = "방 채팅",
  onMessageCountChange,
}) => {
  useEffect(() => {
    if (!open) return undefined;
    const onKeyDown = (event) => {
      if (event.key === "Escape") onClose?.();
    };
    window.addEventListener("keydown", onKeyDown);
    return () => window.removeEventListener("keydown", onKeyDown);
  }, [open, onClose]);

  return (
    <div
      className={`fixed inset-0 z-[115] transition-opacity duration-200 ${
        open ? "pointer-events-auto bg-slate-950/50 backdrop-blur-[2px] opacity-100" : "pointer-events-none opacity-0"
      }`}
      aria-hidden={!open}
      onClick={(e) => {
        if (e.target === e.currentTarget) onClose?.();
      }}
    >
      <div
        role="dialog"
        aria-modal={open ? "true" : undefined}
        aria-label={title}
        data-smoke="game-chat-drawer"
        className={`fixed inset-x-0 bottom-0 flex h-[76dvh] flex-col overflow-hidden rounded-t-[28px] border-t border-line bg-surface shadow-2xl transition-transform duration-250 md:inset-y-0 md:left-auto md:right-0 md:h-full md:w-[380px] md:rounded-none md:border-l md:border-t-0 ${
          open
            ? "translate-y-0 md:translate-x-0"
            : "translate-y-full md:translate-x-full md:translate-y-0"
        }`}
      >
        <div className="flex items-center justify-between border-b border-line px-4 py-3">
          <div className="flex items-center gap-2">
            <span className="h-1.5 w-8 rounded-full bg-line md:hidden" aria-hidden="true" />
            <span className="text-sm font-black text-ink">{title}</span>
          </div>
          <button
            type="button"
            onClick={onClose}
            aria-label="채팅 닫기"
            className="inline-flex h-10 w-10 items-center justify-center rounded-xl border border-line bg-control text-ink transition hover:bg-ink hover:text-ink-inverse touch-manipulation"
          >
            <X className="h-4 w-4" />
          </button>
        </div>

        <div className="min-h-0 flex-1 pb-[env(safe-area-inset-bottom)]">
          <GameRoomChatPanel
            gameCode={gameCode}
            roomId={roomId}
            resetKey={resetKey}
            title={title}
            drawer
            className="h-full border-0 shadow-none"
            onMessageCountChange={onMessageCountChange}
          />
        </div>
      </div>
    </div>
  );
};

export default GameChatDrawer;

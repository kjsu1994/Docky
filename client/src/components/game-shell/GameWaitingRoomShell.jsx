import { useState } from "react";
import { BookOpen, Bot, Check, ChevronDown, ChevronUp, Copy, Link2, LogOut, Minus, Play, Plus, Settings2 } from "lucide-react";
import { GameMotionControls } from "../../game-motion/index.js";
import { notifySuccess } from "../../utils/toast.js";

export const GameWaitingRoomShell = ({
  roomTitle,
  roomCode = "",
  summaryBadges = [],
  onOpenRules,
  onLeave,
  isHost = false,
  canStart = false,
  startLabel = "시작",
  startDisabledReason = "",
  onStart,
  isReady = false,
  onToggleReady,
  readyBusy = false,
  botCount = 0,
  botMin = 0,
  botMax = 0,
  botOptions = [],
  onBotCountChange,
  settingsSlot = null,
  playersSlot,
  chatSlot,
}) => {
  const [copied, setCopied] = useState(false);
  const [linkCopied, setLinkCopied] = useState(false);
  const [settingsOpen, setSettingsOpen] = useState(false);

  const handleCopyCode = async () => {
    if (!roomCode) return;
    try {
      await navigator.clipboard?.writeText?.(roomCode);
      setCopied(true);
      notifySuccess(`방 코드 ${roomCode} 복사 완료`);
      window.setTimeout(() => setCopied(false), 1600);
    } catch {
      notifySuccess(`방 코드: ${roomCode}`);
    }
  };

  const handleShareInviteLink = async () => {
    if (!roomCode || typeof window === "undefined") return;
    const url = `${window.location.origin}${window.location.pathname}?code=${encodeURIComponent(roomCode)}`;
    if (typeof navigator !== "undefined" && typeof navigator.share === "function") {
      try {
        await navigator.share({
          title: `${roomTitle || "Docky 게임"} 초대`,
          text: `방 코드 ${roomCode}로 바로 참가하세요!`,
          url,
        });
        return;
      } catch (err) {
        if (err?.name === "AbortError") return;
      }
    }
    try {
      await navigator.clipboard?.writeText?.(url);
      setLinkCopied(true);
      notifySuccess("초대 링크를 복사했습니다.");
      window.setTimeout(() => setLinkCopied(false), 1600);
    } catch {
      notifySuccess(`초대 링크: ${url}`);
    }
  };

  const canAdjustBots = isHost && botMax > 0 && typeof onBotCountChange === "function";

  return (
    <div className="space-y-3.5" data-smoke="game-waiting-room-shell">
      {/* Slim Unified Waiting Room Header */}
      <header className="surface-panel flex flex-wrap items-center justify-between gap-2.5 px-4 py-3 sm:px-5">
        <div className="min-w-0">
          <div className="flex flex-wrap items-center gap-2">
            <h2 className="truncate text-lg font-black tracking-tight text-ink">{roomTitle}</h2>
            {roomCode && (
              <>
                <button
                  type="button"
                  onClick={handleCopyCode}
                  aria-label="방 코드 복사"
                  className="inline-flex min-h-8 items-center gap-1.5 rounded-full border border-amber-500/35 bg-amber-500/12 px-2.5 py-0.5 text-xs font-black text-amber-800 transition hover:bg-amber-500/20 dark:text-amber-300 touch-manipulation"
                >
                  <span>방 코드 {roomCode}</span>
                  {copied ? <Check className="h-3.5 w-3.5" /> : <Copy className="h-3.5 w-3.5" />}
                </button>
                <button
                  type="button"
                  onClick={handleShareInviteLink}
                  aria-label="초대 링크 복사"
                  className="inline-flex min-h-8 items-center gap-1.5 rounded-full border border-primary-500/35 bg-primary-500/12 px-2.5 py-0.5 text-xs font-black text-primary-700 transition hover:bg-primary-500/20 dark:text-primary-300 touch-manipulation"
                >
                  {linkCopied ? <Check className="h-3.5 w-3.5" /> : <Link2 className="h-3.5 w-3.5" />}
                  <span>초대 링크</span>
                </button>
              </>
            )}
          </div>
          {summaryBadges.length > 0 && (
            <div className="mt-1 flex flex-wrap items-center gap-1.5">
              {summaryBadges.map((badge, idx) => (
                <span
                  key={`${badge}-${idx}`}
                  className="rounded-full border border-line bg-control px-2 py-0.5 text-[11px] font-bold text-ink-muted"
                >
                  {badge}
                </span>
              ))}
            </div>
          )}
        </div>

        <div className="flex items-center gap-1.5">
          {onOpenRules && (
            <button
              type="button"
              onClick={onOpenRules}
              className="inline-flex min-h-10 items-center gap-1.5 rounded-xl border border-line bg-control px-3 text-xs font-black text-ink transition hover:bg-surface touch-manipulation"
            >
              <BookOpen className="h-4 w-4 text-primary-600 dark:text-primary-400" />
              <span>규칙</span>
            </button>
          )}
          <div className="hidden sm:flex">
            <GameMotionControls />
          </div>
          {onLeave && (
            <button
              type="button"
              onClick={onLeave}
              className="inline-flex min-h-10 items-center gap-1.5 rounded-xl border border-rose-500/30 bg-rose-500/10 px-3 text-xs font-black text-rose-700 transition hover:bg-rose-500/20 dark:text-rose-300 touch-manipulation"
            >
              <LogOut className="h-4 w-4" />
              <span>퇴장</span>
            </button>
          )}
        </div>
      </header>

      {/* Focused 2-Column Waiting Workspace */}
      <div className="grid gap-3.5 lg:grid-cols-[minmax(0,1.15fr)_minmax(300px,0.85fr)] lg:items-start">
        {/* Left: Primary Action + AI Stepper + Roster + Collapsible Settings */}
        <div className="space-y-3.5">
          {/* Top-of-Flow Touch Action & AI Control Card (Zero Scroll on Mobile!) */}
          <div className="surface-panel p-3.5 sm:p-4">
            <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
              {canAdjustBots ? (
                <div className="flex items-center justify-between gap-2 rounded-2xl border border-violet-500/30 bg-violet-500/10 px-3 py-2 sm:justify-start">
                  <div className="flex items-center gap-2 text-xs font-black text-violet-800 dark:text-violet-200">
                    <Bot className="h-4 w-4" />
                    <span>추가 AI</span>
                  </div>
                  <div className="flex items-center gap-1.5">
                    <button
                      type="button"
                      onClick={() => onBotCountChange(Math.max(botMin, botCount - 1))}
                      disabled={botCount <= botMin}
                      aria-label="AI 1명 줄이기"
                      className="inline-flex h-10 w-10 items-center justify-center rounded-xl border border-line bg-surface text-ink transition hover:bg-control touch-manipulation disabled:opacity-40"
                    >
                      <Minus className="h-4 w-4" />
                    </button>
                    <select
                      aria-label="추가 AI 수"
                      value={botCount}
                      onChange={(e) => onBotCountChange(Number(e.target.value) || 0)}
                      className="min-h-10 rounded-xl border border-line bg-surface px-2.5 text-center text-sm font-black text-ink"
                    >
                      {(botOptions.length ? botOptions : Array.from({ length: botMax + 1 }, (_, i) => i)).map((n) => (
                        <option key={n} value={n}>
                          AI {n}명
                        </option>
                      ))}
                    </select>
                    <button
                      type="button"
                      onClick={() => onBotCountChange(Math.min(botMax, botCount + 1))}
                      disabled={botCount >= botMax}
                      aria-label="AI 1명 추가"
                      className="inline-flex h-10 w-10 items-center justify-center rounded-xl border border-line bg-surface text-ink transition hover:bg-control touch-manipulation disabled:opacity-40"
                    >
                      <Plus className="h-4 w-4" />
                    </button>
                  </div>
                </div>
              ) : (
                <div className="text-xs font-bold text-ink-muted">
                  {isHost
                    ? startDisabledReason || "모든 인원이 준비되면 바로 시작할 수 있습니다."
                    : isReady
                      ? "준비 완료! 방장이 게임을 시작하길 기다립니다."
                      : "준비하기를 눌러 방장에게 시작 신호를 보내세요."}
                </div>
              )}

              {/* Primary CTA */}
              {isHost ? (
                <button
                  type="button"
                  disabled={!canStart}
                  onClick={onStart}
                  className="inline-flex min-h-12 w-full items-center justify-center gap-2 rounded-2xl bg-emerald-600 px-5 text-sm font-black text-white shadow-md transition hover:bg-emerald-500 active:scale-[0.98] touch-manipulation disabled:cursor-not-allowed disabled:opacity-45 sm:w-auto sm:min-w-[168px]"
                >
                  <Play className="h-4 w-4 fill-current" />
                  <span>{startLabel}</span>
                </button>
              ) : (
                <button
                  type="button"
                  disabled={readyBusy}
                  onClick={onToggleReady}
                  className={`inline-flex min-h-12 w-full items-center justify-center gap-2 rounded-2xl px-5 text-sm font-black shadow-sm transition active:scale-[0.98] touch-manipulation sm:w-auto sm:min-w-[152px] ${
                    isReady
                      ? "border border-emerald-500/40 bg-emerald-500/15 text-emerald-700 dark:text-emerald-300"
                      : "bg-ink text-ink-inverse hover:bg-primary-600"
                  }`}
                >
                  <span className="sr-only">준비 토글</span>
                  <span>{isReady ? "준비 취소" : "준비하기"}</span>
                </button>
              )}
            </div>

            {isHost && !canStart && startDisabledReason && (
              <div className="mt-2 text-xs font-bold text-amber-700 dark:text-amber-300">
                {startDisabledReason}
              </div>
            )}

            {/* Host Settings Accordion (Expanded on Desktop, 1-tap toggle on Mobile) */}
            {isHost && settingsSlot && (
              <div className="mt-3 border-t border-line pt-3">
                <button
                  type="button"
                  onClick={() => setSettingsOpen((prev) => !prev)}
                  className="flex min-h-9 w-full items-center justify-between text-xs font-black text-ink-muted transition hover:text-ink md:hidden"
                >
                  <span className="inline-flex items-center gap-1.5">
                    <Settings2 className="h-3.5 w-3.5" />
                    방 규칙·옵션 변경
                  </span>
                  {settingsOpen ? <ChevronUp className="h-4 w-4" /> : <ChevronDown className="h-4 w-4" />}
                </button>
                <div className={`${settingsOpen ? "mt-2.5 block" : "hidden"} md:block`}>
                  {settingsSlot}
                </div>
              </div>
            )}
          </div>

          {playersSlot}
        </div>

        {/* Right: Compact Waiting Chat */}
        <div>{chatSlot}</div>
      </div>
    </div>
  );
};

export default GameWaitingRoomShell;

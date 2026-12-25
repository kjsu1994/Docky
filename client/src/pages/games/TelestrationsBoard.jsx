import { lazy, Suspense, useEffect, useRef, useState } from "react";
import { CheckCircle2, Clock, Dices, Maximize2, PenLine, RefreshCw, Send, Sparkles, X } from "lucide-react";
import UserAvatar from "../../common/UserAvatar.jsx";
import { confirmAction } from "../../common/confirmAction.jsx";
import { GamePhaseBanner, useGameFx } from "../../game-motion/index.js";
import { GameBottomActionDock, GameBottomDockSpacer } from "../../components/game-shell/index.js";
import { playFoleySound } from "../../hooks/useGameSound.js";
import { TelestrationsCanvasStudio } from "./telestrations/TelestrationsCanvasStudio.jsx";
import { TelestrationsEntryEmptyCard, TelestrationsRevealTheater } from "./telestrations/TelestrationsRevealTheater.jsx";
import { TelestrationsFxCanvas } from "./telestrations/TelestrationsFxCanvas.jsx";
import { useTelestrationsChoreography } from "./telestrations/useTelestrationsChoreography.js";
import { pickRandomIdeas } from "./telestrations/telestrationsPromptBank.js";
import { useReactiveTheme } from "./shared/useReactiveTheme.js";
import { GameBoardSkeleton } from "./shared/GameBoardSkeleton.jsx";
import { Game3DModeTogglePill, useGame3DMode } from "./shared/three3d/Game3DStageFrame.jsx";

const Telestrations3DStage = lazy(() => import("./telestrations/Telestrations3DStage.jsx"));

const get = (obj, snake, camel, fallback = undefined) => obj?.[camel] ?? obj?.[snake] ?? fallback;
const listOf = (value) => (Array.isArray(value) ? value : []);
const seatNoOf = (player) => Number(get(player, "seat_no", "seatNo", 0));
const safeObject = (value) => (value && typeof value === "object" && !Array.isArray(value) ? value : null);

const PHASE_LABELS = {
  PROMPT: "시작 문장",
  DRAW: "그림 그리기",
  GUESS: "문장 추측",
  REVEAL: "공개 리플레이",
  FINISHED: "종료",
};

const TelestrationsBoard = ({ gameState, players: roomPlayers = [], mySeatNo, isHost = false, onAction }) => {
  const safeState = safeObject(gameState) || {};
  const safePlayers = Array.isArray(roomPlayers) ? roomPlayers : [];
  const phase = String(get(safeState, "phase", "phase", "") || "").toUpperCase();
  const currentStep = Math.max(0, Number(get(safeState, "current_step", "currentStep", 0)) || 0);
  const totalSteps = Math.max(1, Number(get(safeState, "total_steps", "totalSteps", safePlayers.length || 1)) || 1);
  const playerCount = Math.max(1, Number(get(safeState, "player_count", "playerCount", safePlayers.length || 1)) || 1);
  const stepDeadlineAt = Number(get(safeState, "step_deadline_at", "stepDeadlineAt", 0)) || 0;
  const completedSeatNos = new Set(listOf(get(safeState, "completed_seat_nos", "completedSeatNos", [])).map(Number));
  const activeBook = safeObject(get(safeState, "active_book", "activeBook", null));
  const activeEntries = listOf(get(activeBook, "entries", "entries", [])).filter((e) => safeObject(e));
  const previousEntry =
    activeEntries.find((e) => Number(get(e, "step_no", "stepNo", -1)) === currentStep - 1) ||
    [...activeEntries].reverse().find((e) => Number(get(e, "step_no", "stepNo", -1)) < currentStep) ||
    activeEntries[activeEntries.length - 1] ||
    null;

  const mySubmitted = Boolean(get(safeState, "my_submitted", "mySubmitted", false)) || completedSeatNos.has(Number(mySeatNo));
  const books = listOf(get(safeState, "books", "books", [])).filter((b) => safeObject(b));
  const awards = safeObject(get(safeState, "awards", "awards", null));
  const currentTask = get(safeState, "current_task", "currentTask", "");

  const [text, setText] = useState("");
  const [hasInk, setHasInk] = useState(false);
  const [ideas, setIdeas] = useState(() => pickRandomIdeas(3));
  const [zoomImageSrc, setZoomImageSrc] = useState("");
  const fxRef = useRef(null);

  const { reducedMotion, haptic } = useGameFx();
  const tele3D = useGame3DMode("telestrations", { reducedMotion });
  const { secondsLeft, isUrgent } = useTelestrationsChoreography({
    phase,
    currentStep,
    stepDeadlineAt,
    fxRef,
  });

  useEffect(() => {
    setText("");
    setHasInk(false);
    setZoomImageSrc("");
  }, [phase, currentStep]);

  const playerNameBySeat = (seatNo) =>
    safePlayers.find((p) => seatNoOf(p) === Number(seatNo))?.nickname || `${seatNo}번`;

  const phaseLabel = PHASE_LABELS[phase] || phase || "대기";
  const awaitingPreviousEntry = (phase === "DRAW" || phase === "GUESS") && !previousEntry;
  const previousImageData = previousEntry ? get(previousEntry, "image_data", "imageData", "") : "";
  const previousText = previousEntry ? String(get(previousEntry, "text", "text", "") || "").trim() : "";
  const previousAuthorSeat = previousEntry ? Number(get(previousEntry, "author_seat_no", "authorSeatNo", 0)) : 0;

  const submitPrompt = async () => {
    const value = text.trim();
    if (!value || mySubmitted) return;
    playFoleySound("stampSubmit");
    haptic?.("tap");
    fxRef.current?.emitInkSplash?.("#0ea5e9");
    await onAction({ actionType: "SUBMIT_PROMPT", text: value });
  };

  const submitGuess = async () => {
    const value = text.trim();
    if (!value || mySubmitted || awaitingPreviousEntry) return;
    playFoleySound("stampSubmit");
    haptic?.("tap");
    fxRef.current?.emitInkSplash?.("#8b5cf6");
    await onAction({ actionType: "SUBMIT_GUESS", text: value });
  };

  const submitDrawing = async (imageData, accentColor) => {
    if (!imageData || mySubmitted || awaitingPreviousEntry) return;
    playFoleySound("stampSubmit");
    haptic?.("card");
    fxRef.current?.emitInkSplash?.(accentColor || "#f97316");
    await onAction({ actionType: "SUBMIT_DRAWING", imageData });
  };

  const handleReact = async (ownerSeatNo, stepNo, reactionCode) => {
    await onAction({
      actionType: "REACT_ENTRY",
      targetSeatNo: ownerSeatNo,
      anchorX: stepNo,
      pieceCode: reactionCode,
    });
  };

  const endGame = async () => {
    const confirmed = await confirmAction({
      title: "텔레스트레이션 종료",
      description: "공개 리플레이의 문장과 그림 데이터를 삭제하고 게임을 종료할까요?",
      confirmText: "삭제하고 종료",
      cancelText: "계속 보기",
      danger: true,
    });
    if (confirmed) {
      await onAction({ actionType: "END_GAME" });
    }
  };

  const teleBanner =
    phase === "REVEAL"
      ? { signal: `tele-reveal-${books.length}`, title: "스케치북 공개 극장!", subtitle: "책장을 넘겨 기상천외한 변화를 감상하세요", tone: "gold" }
      : phase
        ? { signal: `tele-${phase}-${currentStep}`, title: `${phaseLabel} · Step ${Math.min(currentStep + 1, totalSteps)}/${totalSteps}`, subtitle: currentTask || "입력을 완료해 다음 사람에게 넘기세요", tone: "phase" }
        : { signal: "", title: "", subtitle: "", tone: "phase" };

  const dark = useReactiveTheme();
  const atelierMatUrl = dark
    ? "/images/telestrations/atelier-dark.jpg"
    : "/images/telestrations/atelier-light.jpg";

  if (!gameState) {
    return <GameBoardSkeleton label="텔레스트레이션 아틀리에를 준비하는 중입니다" variant="cards" />;
  }

  return (
    <div
      className="relative space-y-3 overflow-hidden rounded-[26px] border border-amber-400/25 p-3 shadow-xl sm:p-4"
      data-smoke="telestrations-atelier-stage"
      style={{
        backgroundImage: `url(${atelierMatUrl})`,
        backgroundSize: "cover",
        backgroundPosition: "center",
      }}
    >
      <div
        aria-hidden="true"
        className="pointer-events-none absolute inset-0"
        style={{
          background: dark
            ? "linear-gradient(180deg, rgba(12,16,28,0.68), rgba(12,16,28,0.82))"
            : "linear-gradient(180deg, rgba(255,250,242,0.52), rgba(246,238,224,0.68))",
        }}
      />
      <TelestrationsFxCanvas ref={fxRef} reducedMotion={reducedMotion} />
      <div className="relative z-10 space-y-3">

      <GamePhaseBanner
        signal={teleBanner.signal}
        title={teleBanner.title}
        subtitle={teleBanner.subtitle}
        tone={teleBanner.tone}
      />

      {/* Slim Atelier HUD Strip: Step Progress + Live Timer + Compact Player Submission Pills */}
      <section className="surface-panel px-3.5 py-2.5 sm:px-4">
        <div className="flex flex-wrap items-center justify-between gap-2.5">
          <div className="flex min-w-0 items-center gap-2.5">
            <span className="inline-flex shrink-0 items-center gap-1.5 rounded-full bg-amber-500/15 px-3 py-1 text-[11px] font-black text-amber-800 dark:text-amber-300">
              <Sparkles className="h-3.5 w-3.5" />
              ATELIER · {Math.min(currentStep + 1, totalSteps)}/{totalSteps}
            </span>
            <h2 className="truncate text-base font-black text-ink sm:text-lg">{phaseLabel}</h2>
            {secondsLeft !== null && phase !== "REVEAL" && phase !== "FINISHED" && (
              <span
                className={`inline-flex shrink-0 items-center gap-1 rounded-full border px-2.5 py-0.5 text-xs font-black tabular-nums ${
                  isUrgent
                    ? "tele-timer-urgent border-rose-500/50 bg-rose-500/15 text-rose-700 dark:text-rose-300"
                    : "border-line bg-control text-ink"
                }`}
              >
                <Clock className="h-3.5 w-3.5" />
                {secondsLeft}초
              </span>
            )}
          </div>

          {/* Inline Submission Avatars (Replaces Bulky Right Sidebar!) */}
          <div className="flex flex-wrap items-center gap-1.5">
            {safePlayers.map((player) => {
              const sNo = seatNoOf(player);
              const done = phase === "REVEAL" || completedSeatNos.has(sNo);
              return (
                <div
                  key={sNo}
                  title={`${player.nickname} · ${done ? "제출 완료" : "작성 중"}`}
                  className={`inline-flex items-center gap-1 rounded-full border px-2 py-0.5 text-[11px] font-black transition ${
                    done
                      ? "border-emerald-500/35 bg-emerald-500/15 text-emerald-800 dark:text-emerald-300"
                      : "border-line bg-control text-ink-muted"
                  }`}
                >
                  <UserAvatar
                    name={player.nickname}
                    profileUrl={player.profileUrl}
                    level={player.level}
                    rewardTier={player.rewardTier}
                    frameCode={player.frameCode}
                    size="xs"
                  />
                  <span className="hidden max-w-[68px] truncate sm:inline">{player.nickname}</span>
                  {done && <CheckCircle2 className="h-3 w-3 shrink-0 text-emerald-600 dark:text-emerald-400" />}
                </div>
              );
            })}
            <span className="rounded-full bg-control px-2.5 py-1 text-[11px] font-black text-ink-muted">
              {phase === "REVEAL" ? `${books.length}권 공개` : `진행 현황 ${completedSeatNos.size}/${playerCount}`}
            </span>
            <Game3DModeTogglePill is3D={tele3D.is3D} onToggle={tele3D.setMode} disabled={!tele3D.webglOk} />
          </div>
        </div>
      </section>

      {/* 3D 아티스트 데스크 & 스케치북 (DRAW 작성 중에는 2D 드로잉 캔버스 정밀도 100% 보호) */}
      {tele3D.is3D && (phase !== "DRAW" || mySubmitted) && (
        <Suspense fallback={<div className="h-[240px] w-full animate-pulse rounded-3xl bg-slate-900/80" />}>
          <Telestrations3DStage
            phaseLabel={phaseLabel}
            stepNo={Math.min(currentStep + 1, totalSteps)}
            totalSteps={totalSteps}
            leftText={
              phase === "PROMPT"
                ? text.trim() || "시작 문장을 입력하세요"
                : phase === "GUESS"
                  ? text.trim() || "이전 그림을 보고 문장 추측"
                  : previousText || phaseLabel
            }
            rightText={phase === "REVEAL" ? `${books.length}권의 스케치북 리플레이` : mySubmitted ? "제출 완료 · 다음 턴 대기 중" : currentTask || "릴레이 진행 중"}
            imageData={previousImageData || ""}
            completedCount={completedSeatNos.size}
            totalPlayers={playerCount}
            onSwitchTo2D={tele3D.switchTo2D}
            onWebGLFallback={tele3D.handleWebGLFallback}
          />
        </Suspense>
      )}

      {/* Main Stage per Phase */}
      {phase === "PROMPT" && (
        <section id="telestrations-task-panel" className="overflow-hidden rounded-[24px] border border-amber-900/20 bg-[#f6efe1] shadow-panel dark:border-amber-400/20 dark:bg-slate-900/90">
          <div className="tele-spiral-binding h-3.5 w-full border-b border-amber-900/15 bg-amber-100/80 dark:border-amber-500/20 dark:bg-slate-800/90" aria-hidden="true" />
          <div className="space-y-3.5 p-4 sm:p-6">
            <div className="flex flex-wrap items-center justify-between gap-2">
              <div>
                <div className="inline-flex items-center gap-1.5 text-xs font-black text-amber-800 dark:text-amber-300">
                  <PenLine className="h-3.5 w-3.5" />
                  내 비밀 시작 문장을 입력하세요.
                </div>
                <p className="mt-0.5 text-xs font-semibold text-slate-600 dark:text-slate-300">
                  주인공·장소·행동이 담긴 구체적인 장면일수록 다음 사람의 그림이 훨씬 재미있어집니다.
                </p>
              </div>
              <button
                type="button"
                disabled={mySubmitted}
                onClick={() => {
                  playFoleySound("brushDip");
                  setIdeas(pickRandomIdeas(3, ideas));
                }}
                className="inline-flex min-h-9 items-center gap-1.5 rounded-xl border border-line bg-surface px-3 text-xs font-black text-ink transition hover:bg-control touch-manipulation disabled:opacity-45"
              >
                <RefreshCw className="h-3.5 w-3.5" />
                아이디어 새로고침
              </button>
            </div>

            {/* Quick Idea Dice Chips */}
            <div className="flex flex-wrap gap-1.5">
              {ideas.map((idea) => (
                <button
                  key={idea}
                  type="button"
                  disabled={mySubmitted}
                  onClick={() => {
                    playFoleySound("brushDip");
                    setText(idea);
                  }}
                  className="inline-flex min-h-9 items-center gap-1.5 rounded-full border border-amber-500/35 bg-surface/90 px-3 py-1 text-xs font-black text-ink transition hover:border-amber-500 hover:bg-amber-500/10 touch-manipulation disabled:opacity-45"
                >
                  <Dices className="h-3.5 w-3.5 text-amber-600 dark:text-amber-400" />
                  <span>{idea}</span>
                </button>
              ))}
            </div>

            <div className="relative">
              <textarea
                value={text}
                onChange={(e) => setText(e.target.value.slice(0, 120))}
                onKeyDown={(e) => {
                  if ((e.ctrlKey || e.metaKey) && e.key === "Enter" && !e.nativeEvent?.isComposing) {
                    e.preventDefault();
                    submitPrompt();
                  }
                }}
                disabled={mySubmitted}
                className="tele-paper-surface min-h-28 w-full resize-none rounded-2xl border border-amber-900/20 px-4 py-3.5 text-base font-black text-slate-900 placeholder:text-slate-400 focus:border-primary-500 focus:outline-none focus:ring-4 focus:ring-focus/20 sm:text-lg"
                placeholder="예: 달 위에서 라면을 먹는 고양이"
              />
              <span className="pointer-events-none absolute bottom-3 right-3.5 rounded-full bg-white/90 px-2 py-0.5 text-[11px] font-black text-slate-500">
                {text.trim().length}/120
              </span>
            </div>

            <button
              type="button"
              onClick={submitPrompt}
              disabled={mySubmitted || !text.trim()}
              className="inline-flex min-h-12 w-full items-center justify-center gap-2 rounded-2xl bg-emerald-600 px-5 text-sm font-black text-white shadow-md transition hover:bg-emerald-500 active:scale-[0.99] touch-manipulation disabled:opacity-45"
            >
              <Send className="h-4 w-4" />
              <span>{mySubmitted ? "제출 완료 · 다른 참가자 대기 중" : "시작 문장 제출"}</span>
            </button>
          </div>
        </section>
      )}

      {phase === "DRAW" && (
        <section id="telestrations-task-panel">
          <TelestrationsCanvasStudio
            promptText={previousText}
            promptAuthor={previousAuthorSeat ? playerNameBySeat(previousAuthorSeat) : ""}
            awaitingPreviousEntry={awaitingPreviousEntry}
            mySubmitted={mySubmitted}
            stepResetKey={`${phase}-${currentStep}`}
            onInkChange={setHasInk}
            onSubmitDrawing={submitDrawing}
          />
        </section>
      )}

      {phase === "GUESS" && (
        <section id="telestrations-task-panel" className="grid gap-3.5 lg:grid-cols-[minmax(0,1.2fr)_minmax(300px,0.8fr)] lg:items-start">
          {/* Framed Archival Drawing to Guess */}
          <div className="overflow-hidden rounded-[24px] border border-amber-900/20 bg-[#f6efe1] shadow-panel dark:border-amber-400/20 dark:bg-slate-900/90">
            <div className="tele-spiral-binding h-3.5 w-full border-b border-amber-900/15 bg-amber-100/80 dark:border-amber-500/20 dark:bg-slate-800/90" aria-hidden="true" />
            <div className="p-3 sm:p-4">
              <div className="mb-2 flex items-center justify-between gap-2">
                <div className="text-xs font-black text-amber-800 dark:text-amber-300">
                  보고 추측할 그림 {previousAuthorSeat ? `· ${playerNameBySeat(previousAuthorSeat)}` : ""}
                </div>
                {previousImageData && (
                  <button
                    type="button"
                    onClick={() => setZoomImageSrc(previousImageData)}
                    className="inline-flex min-h-8 items-center gap-1 rounded-lg border border-line bg-surface px-2.5 text-[11px] font-black text-ink transition hover:bg-control"
                  >
                    <Maximize2 className="h-3.5 w-3.5" />
                    확대
                  </button>
                )}
              </div>

              {previousImageData ? (
                <div
                  className="tele-paper-surface flex h-[40vh] max-h-[440px] min-h-[210px] w-full cursor-zoom-in items-center justify-center overflow-hidden rounded-2xl border border-amber-900/15 shadow-inner"
                  data-smoke="telestrations-entry-image-frame"
                  onClick={() => setZoomImageSrc(previousImageData)}
                >
                  <img
                    src={previousImageData}
                    alt={`${playerNameBySeat(previousAuthorSeat)} 그림`}
                    className="block h-full w-full object-contain"
                    data-smoke="telestrations-entry-image"
                  />
                </div>
              ) : (
                <TelestrationsEntryEmptyCard
                  phase={phase}
                  stepLabel={`${Math.min(currentStep + 1, totalSteps)}/${totalSteps}`}
                  bookLabel="그림 단서"
                  completedCount={completedSeatNos.size}
                  playerCount={playerCount}
                />
              )}
            </div>
          </div>

          {/* Guess Composer Card */}
          <div className="surface-panel space-y-3 p-4 sm:p-5">
            <div>
              <div className="text-sm font-black text-ink">이 그림은 무엇을 표현했을까요?</div>
              <p className="mt-0.5 text-xs font-semibold text-ink-muted">
                그림만 보고 떠오르는 장면을 한 문장으로 자유롭게 적어보세요.
              </p>
            </div>
            <div className="relative">
              <textarea
                value={text}
                onChange={(e) => setText(e.target.value.slice(0, 120))}
                onKeyDown={(e) => {
                  if ((e.ctrlKey || e.metaKey) && e.key === "Enter" && !e.nativeEvent?.isComposing) {
                    e.preventDefault();
                    submitGuess();
                  }
                }}
                disabled={mySubmitted || awaitingPreviousEntry}
                className="min-h-32 w-full resize-none rounded-2xl border border-line bg-control px-4 py-3 text-base font-bold text-ink placeholder:text-ink-subtle focus:border-primary-500 focus:bg-surface focus:outline-none focus:ring-4 focus:ring-focus/20"
                placeholder="그림만 보고 떠오르는 문장을 적으세요"
              />
              <span className="pointer-events-none absolute bottom-3 right-3 text-[11px] font-black text-ink-subtle">
                {text.trim().length}/120
              </span>
            </div>
            <button
              type="button"
              onClick={submitGuess}
              disabled={mySubmitted || !text.trim() || awaitingPreviousEntry}
              className="hidden min-h-12 w-full items-center justify-center gap-2 rounded-2xl bg-violet-600 px-5 text-sm font-black text-white shadow-md transition hover:bg-violet-500 active:scale-[0.99] touch-manipulation disabled:opacity-45 lg:inline-flex"
            >
              <Send className="h-4 w-4" />
              <span>{mySubmitted ? "추측 제출 완료" : "추측 제출"}</span>
            </button>
          </div>
          <GameBottomActionDock
            id="telestrations-mobile-dock"
            breakpoint="lg"
            visible={phase === "GUESS"}
            tone={!mySubmitted && text.trim() ? "turn" : "default"}
            dataSmoke="telestrations-mobile-action-dock"
            statusSlot={
              <span className="truncate text-xs font-black text-ink">
                {mySubmitted ? "추측 제출 완료 · 대기 중" : `문장 추측 (${text.trim().length}/120)`}
              </span>
            }
          >
            <button
              type="button"
              onClick={submitGuess}
              disabled={mySubmitted || !text.trim() || awaitingPreviousEntry}
              className="inline-flex min-h-12 w-full items-center justify-center gap-2 rounded-xl bg-violet-600 px-4 text-sm font-black text-white shadow-sm disabled:opacity-45 touch-manipulation"
            >
              <Send className="h-4 w-4" />
              <span>{mySubmitted ? "추측 제출 완료" : "추측 제출"}</span>
            </button>
          </GameBottomActionDock>
          <GameBottomDockSpacer breakpoint="lg" />
        </section>
      )}

      {phase === "REVEAL" && (
        <TelestrationsRevealTheater
          books={books}
          awards={awards}
          roomPlayers={safePlayers}
          mySeatNo={mySeatNo}
          isHost={isHost}
          totalSteps={totalSteps}
          playerNameBySeat={playerNameBySeat}
          onReact={handleReact}
          onEndGame={endGame}
          fxRef={fxRef}
        />
      )}

      {mySubmitted && phase !== "REVEAL" && phase !== "FINISHED" && (
        <div className="rounded-2xl border border-emerald-500/30 bg-emerald-500/12 px-4 py-3 text-center text-sm font-black text-emerald-800 dark:text-emerald-200">
          내 입력을 스케치북에 담았습니다! 다른 참가자가 완료하면 자동으로 다음 단계로 넘어갑니다.
        </div>
      )}

      {/* Compact Core Summary Strip (Preserves Smoke Contract without Visual Clutter) */}
      {phase !== "REVEAL" && (
        <div
          data-smoke="telestrations-support-panel"
          className="grid grid-cols-2 gap-2 rounded-2xl border border-line bg-surface/80 p-2.5 sm:grid-cols-4"
        >
          {[
            { key: "phase", label: "핵심 요약", value: `Step ${Math.min(currentStep + 1, totalSteps)}/${totalSteps} · ${phaseLabel}` },
            { key: "clue", label: "이전 단서", value: awaitingPreviousEntry ? "불러오는 중" : previousEntry ? "확인 완료" : "첫 문장" },
            { key: "input", label: "내 입력", value: mySubmitted ? "제출 완료" : phase === "DRAW" ? (hasInk ? "그림 있음" : "빈 캔버스") : text.trim() ? `${text.trim().length}자` : "입력 전" },
            { key: "submit", label: "제출 현황", value: `${completedSeatNos.size}/${playerCount}명 완료` },
          ].map((item) => (
            <div
              key={item.key}
              data-smoke="telestrations-compact-summary-item"
              className="rounded-xl border border-line/70 bg-control/60 px-2.5 py-1.5"
            >
              <div className="text-[10px] font-bold text-ink-muted">{item.label}</div>
              <div className="truncate text-xs font-black text-ink">{item.value}</div>
            </div>
          ))}
        </div>
      )}

      {/* Drawing Zoom Lightbox */}
      {zoomImageSrc && (
        <div
          className="fixed inset-0 z-[130] flex items-center justify-center bg-slate-950/80 p-4 backdrop-blur-sm"
          role="dialog"
          aria-modal="true"
          aria-label="그림 확대 보기"
          onClick={() => setZoomImageSrc("")}
        >
          <div className="relative max-h-[90dvh] max-w-4xl overflow-hidden rounded-3xl border border-line bg-[#fffdf7] p-2 shadow-2xl" onClick={(e) => e.stopPropagation()}>
            <button
              type="button"
              onClick={() => setZoomImageSrc("")}
              aria-label="확대 닫기"
              className="absolute right-3 top-3 inline-flex h-10 w-10 items-center justify-center rounded-full bg-slate-900/85 text-white shadow-lg"
            >
              <X className="h-5 w-5" />
            </button>
            <img src={zoomImageSrc} alt="확대된 그림" className="max-h-[84dvh] w-auto rounded-2xl object-contain" />
          </div>
        </div>
      )}
      </div>
    </div>
  );
};

export { TelestrationsBoard };
export default TelestrationsBoard;

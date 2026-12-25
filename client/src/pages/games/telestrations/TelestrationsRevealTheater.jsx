import { useEffect, useState } from "react";
import { Award, ChevronLeft, ChevronRight, FastForward, Maximize2, Pause, Play, Sparkles, Trash2 } from "lucide-react";
import UserAvatar from "../../../common/UserAvatar.jsx";
import { GameActionSheet } from "../shared/GameActionSheet.jsx";
import { TELESTRATIONS_REACTIONS } from "./telestrationsPromptBank.js";
import { playFoleySound } from "../../../hooks/useGameSound.js";

const get = (obj, snake, camel, fallback = undefined) => obj?.[camel] ?? obj?.[snake] ?? fallback;
const listOf = (value) => (Array.isArray(value) ? value : []);

const entryTextOf = (entry) => {
  if (!entry) return "";
  const type = String(get(entry, "type", "type", "") || "").toUpperCase();
  const text = String(get(entry, "text", "text", "") || "").replace(/\s+/g, " ").trim();
  if (text) return text;
  return type === "DRAW" && get(entry, "image_data", "imageData", "") ? "그림 단서" : "";
};

const entryTypeLabel = (type) => {
  const t = String(type || "").toUpperCase();
  if (t === "PROMPT") return "원문";
  if (t === "DRAW") return "그림";
  if (t === "GUESS") return "추측";
  return t || "입력";
};

const excerpt = (val, fallback = "대기") => {
  const s = String(val || "").replace(/\s+/g, " ").trim();
  if (!s) return fallback;
  return s.length > 44 ? `${s.slice(0, 43)}…` : s;
};

export const TelestrationsEntryEmptyCard = ({
  phase = "REVEAL",
  stepLabel = "항목 대기",
  bookLabel = "공개 대기 책",
  completedCount = 0,
  playerCount = 0,
}) => {
  const nodes = [
    { key: "book", label: "릴레이 위치", value: bookLabel || "공개 대기 책" },
    { key: "step", label: "현재 항목", value: stepLabel || "항목 대기" },
    { key: "submit", label: "진행 근거", value: playerCount ? `${completedCount}/${playerCount}명` : "제출 대기" },
    { key: "replay", label: "다음 표시", value: phase === "REVEAL" ? "공개 리플레이" : "단서 확인" },
  ];
  return (
    <div
      data-smoke="telestrations-entry-empty-state"
      data-entry-phase={phase || "REVEAL"}
      data-step-label={stepLabel || "항목 대기"}
      className="rounded-2xl border border-dashed border-line bg-control/60 p-4 text-center sm:p-5"
    >
      <div
        data-smoke="telestrations-entry-empty-art"
        className="mx-auto inline-flex items-center gap-1.5 rounded-full border border-line bg-surface px-3 py-1 text-[11px] font-black text-primary-700 dark:text-primary-300"
      >
        <Sparkles className="h-3.5 w-3.5" />
        <span>공개 내용 대기</span>
      </div>
      <div className="mt-2 text-base font-black text-ink">아직 공개된 내용이 없습니다</div>
      <p className="mt-1 text-xs font-semibold text-ink-muted">
        공개 리플레이 데이터가 도착하면 원문, 그림, 추측 순서대로 이 자리에 펼쳐집니다.
      </p>
      <div className="mt-3 grid grid-cols-2 gap-2 sm:grid-cols-4">
        {nodes.map((n) => (
          <div
            key={n.key}
            data-smoke="telestrations-entry-empty-item"
            data-entry-key={n.key}
            className="rounded-xl border border-line bg-surface px-2.5 py-2 text-left"
          >
            <div data-smoke="telestrations-entry-empty-node" className="text-[10px] font-bold text-ink-muted">
              {n.label}
            </div>
            <div className="mt-0.5 truncate text-xs font-black text-ink">{n.value}</div>
          </div>
        ))}
      </div>
    </div>
  );
};

export const TelestrationsRevealTheater = ({
  books = [],
  awards = null,
  roomPlayers = [],
  mySeatNo = 0,
  isHost = false,
  totalSteps = 1,
  playerNameBySeat,
  onReact,
  onEndGame,
  fxRef,
}) => {
  const [bookIdx, setBookIdx] = useState(0);
  const [entryIdx, setEntryIdx] = useState(0);
  const [autoPlay, setAutoPlay] = useState(false);
  const [fastSpeed, setFastSpeed] = useState(false);
  const [zoomOpen, setZoomOpen] = useState(false);

  const safeBookIdx = books.length ? Math.min(bookIdx, books.length - 1) : 0;
  const activeBook = books[safeBookIdx] || null;
  const entries = listOf(get(activeBook, "entries", "entries", [])).filter(Boolean);
  const safeEntryIdx = entries.length ? Math.min(entryIdx, entries.length - 1) : 0;
  const activeEntry = entries[safeEntryIdx] || null;

  const ownerSeatNo = Number(get(activeBook, "owner_seat_no", "ownerSeatNo", 0)) || 0;
  const ownerName = ownerSeatNo ? playerNameBySeat(ownerSeatNo) : "공개 대기";
  const bookLabel = ownerSeatNo ? `${ownerName}님의 스케치북` : "공개 대기 책";

  useEffect(() => {
    if (!autoPlay || entries.length <= 1) return undefined;
    const ms = fastSpeed ? 1300 : 2500;
    const timer = window.setInterval(() => {
      playFoleySound("paperFlip");
      setEntryIdx((prev) => {
        if (prev < entries.length - 1) return prev + 1;
        setAutoPlay(false);
        return prev;
      });
    }, ms);
    return () => window.clearInterval(timer);
  }, [autoPlay, fastSpeed, entries.length]);

  const promptEntry = entries.find((e) => String(get(e, "type", "type", "")).toUpperCase() === "PROMPT") || entries[0] || null;
  const textEntries = entries.filter((e) => String(get(e, "type", "type", "")).toUpperCase() !== "DRAW" && entryTextOf(e));
  const finalEntry = [...textEntries].reverse()[0] || entries[entries.length - 1] || null;
  const promptText = entryTextOf(promptEntry);
  const finalText = entryTextOf(finalEntry);
  const drawingCount = entries.filter((e) => String(get(e, "type", "type", "")).toUpperCase() === "DRAW").length;
  const changed = Boolean(promptText && finalText && promptText.toLowerCase() !== finalText.toLowerCase());
  const comparisonLabel = !promptText || !finalText ? "비교 대기" : changed ? "문구 변화" : "원문 유지";

  const activeType = String(get(activeEntry, "type", "type", "") || "").toUpperCase();
  const activeAuthorSeat = Number(get(activeEntry, "author_seat_no", "authorSeatNo", 0)) || 0;
  const activeImageData = activeEntry ? get(activeEntry, "image_data", "imageData", "") : "";
  const activeText = entryTextOf(activeEntry);
  const activeStepNo = Number(get(activeEntry, "step_no", "stepNo", safeEntryIdx));
  const reactionsMap = (activeEntry && get(activeEntry, "reactions", "reactions", null)) || {};

  const awardBadges = [
    awards?.bestArtistSeatNo || awards?.best_artist_seat_no
      ? { key: "artist", icon: "🎨", title: "최고의 화백", winner: playerNameBySeat(awards.bestArtistSeatNo || awards.best_artist_seat_no) }
      : null,
    awards?.funniestSeatNo || awards?.funniest_seat_no
      ? { key: "funny", icon: "😂", title: "폭소 유발상", winner: playerNameBySeat(awards.funniestSeatNo || awards.funniest_seat_no) }
      : null,
    awards?.wildestDriftOwnerSeatNo || awards?.wildest_drift_owner_seat_no
      ? { key: "drift", icon: "🤯", title: "최대 반전 책자", winner: `${playerNameBySeat(awards.wildestDriftOwnerSeatNo || awards.wildest_drift_owner_seat_no)}의 책` }
      : null,
    awards?.mostFaithfulOwnerSeatNo || awards?.most_faithful_owner_seat_no
      ? { key: "faithful", icon: "✨", title: "완벽 전달 책자", winner: `${playerNameBySeat(awards.mostFaithfulOwnerSeatNo || awards.most_faithful_owner_seat_no)}의 책` }
      : null,
  ].filter(Boolean);

  const playerObjBySeat = (seat) => roomPlayers.find((p) => Number(get(p, "seat_no", "seatNo", 0)) === Number(seat));

  const goEntry = (next) => {
    const clamped = Math.max(0, Math.min(entries.length - 1, next));
    if (clamped !== safeEntryIdx) {
      playFoleySound("paperFlip");
      setEntryIdx(clamped);
    }
  };

  return (
    <section id="telestrations-replay-panel" className="space-y-3" data-smoke="telestrations-reveal-theater">
      {/* Book Selector Tabs + Host End Button */}
      <div className="surface-panel flex flex-wrap items-center justify-between gap-2.5 px-3.5 py-3 sm:px-4">
        <div className="flex min-w-0 flex-1 flex-wrap items-center gap-1.5">
          {books.map((book, idx) => {
            const seat = Number(get(book, "owner_seat_no", "ownerSeatNo", idx + 1));
            const selected = idx === safeBookIdx;
            const pObj = playerObjBySeat(seat);
            return (
              <button
                key={seat}
                type="button"
                onClick={() => {
                  playFoleySound("paperFlip");
                  setBookIdx(idx);
                  setEntryIdx(0);
                  setAutoPlay(false);
                }}
                className={`inline-flex min-h-10 items-center gap-1.5 rounded-xl border px-3 py-1.5 text-xs font-black transition touch-manipulation ${
                  selected
                    ? "border-fuchsia-500/50 bg-fuchsia-500/15 text-fuchsia-800 shadow-sm dark:text-fuchsia-200"
                    : "border-line bg-control text-ink-muted hover:bg-surface hover:text-ink"
                }`}
              >
                <UserAvatar name={pObj?.nickname || playerNameBySeat(seat)} profileUrl={pObj?.profileUrl} size="xs" />
                <span className="max-w-[96px] truncate">{playerNameBySeat(seat)}</span>
              </button>
            );
          })}
        </div>

        <div className="flex shrink-0 items-center gap-1.5">
          <button
            type="button"
            onClick={() => setAutoPlay((v) => !v)}
            disabled={entries.length <= 1}
            className={`inline-flex min-h-10 items-center gap-1.5 rounded-xl border px-3 text-xs font-black transition touch-manipulation disabled:opacity-40 ${
              autoPlay
                ? "border-amber-500/40 bg-amber-500/15 text-amber-800 dark:text-amber-200"
                : "border-line bg-control text-ink hover:bg-surface"
            }`}
          >
            {autoPlay ? <Pause className="h-3.5 w-3.5" /> : <Play className="h-3.5 w-3.5" />}
            <span>{autoPlay ? "일시정지" : "자동 재생"}</span>
          </button>
          <button
            type="button"
            onClick={() => setFastSpeed((v) => !v)}
            className="inline-flex min-h-10 items-center gap-1 rounded-xl border border-line bg-control px-2.5 text-xs font-black text-ink-muted hover:bg-surface hover:text-ink touch-manipulation"
            title="재생 속도 전환"
          >
            <FastForward className="h-3.5 w-3.5" />
            <span>{fastSpeed ? "2x" : "1x"}</span>
          </button>
          {isHost && (
            <button
              type="button"
              onClick={onEndGame}
              className="inline-flex min-h-10 items-center gap-1.5 rounded-xl bg-rose-600 px-3.5 text-xs font-black text-white shadow-sm transition hover:bg-rose-500 touch-manipulation"
            >
              <Trash2 className="h-3.5 w-3.5" />
              <span>데이터 삭제 후 종료</span>
            </button>
          )}
        </div>
      </div>

      {/* Gallery Awards Strip (when present) */}
      {awardBadges.length > 0 && (
        <div className="grid grid-cols-2 gap-2 sm:grid-cols-4">
          {awardBadges.map((ab) => (
            <div
              key={ab.key}
              className="flex items-center gap-2 rounded-2xl border border-amber-500/25 bg-amber-500/10 px-3 py-2"
            >
              <span className="text-lg" aria-hidden="true">{ab.icon}</span>
              <div className="min-w-0">
                <div className="flex items-center gap-1 text-[10px] font-black text-amber-800 dark:text-amber-300">
                  <Award className="h-3 w-3 shrink-0" />
                  <span className="truncate">{ab.title}</span>
                </div>
                <div className="truncate text-xs font-black text-ink">{ab.winner}</div>
              </div>
            </div>
          ))}
        </div>
      )}

      {/* Main 3D Sketchbook Page-Turn Stage */}
      <div className="overflow-hidden rounded-[24px] border border-amber-900/20 bg-[#f6efe1] shadow-panel dark:border-amber-400/20 dark:bg-slate-900/90">
        <div className="tele-spiral-binding h-3.5 w-full border-b border-amber-900/15 bg-amber-100/80 dark:border-amber-500/20 dark:bg-slate-800/90" aria-hidden="true" />

        <div className="p-3 sm:p-5">
          {!activeEntry ? (
            <TelestrationsEntryEmptyCard
              phase="REVEAL"
              stepLabel="0/0"
              bookLabel={bookLabel}
              completedCount={0}
              playerCount={totalSteps}
            />
          ) : (
            <div key={`${safeBookIdx}-${safeEntryIdx}`} className="tele-page-flip space-y-3">
              {/* Page Header */}
              <div className="flex flex-wrap items-center justify-between gap-2">
                <div className="flex items-center gap-2">
                  <span
                    className={`rounded-full px-2.5 py-0.5 text-[11px] font-black ${
                      activeType === "DRAW"
                        ? "bg-orange-500/15 text-orange-700 dark:text-orange-300"
                        : activeType === "GUESS"
                          ? "bg-violet-500/15 text-violet-700 dark:text-violet-300"
                          : "bg-sky-500/15 text-sky-700 dark:text-sky-300"
                    }`}
                  >
                    #{safeEntryIdx + 1} · {entryTypeLabel(activeType)}
                  </span>
                  <span className="text-sm font-black text-slate-800 dark:text-slate-100">
                    {playerNameBySeat(activeAuthorSeat)}
                  </span>
                </div>
                <span className="rounded-full bg-surface/90 px-2.5 py-0.5 text-xs font-black text-ink-muted">
                  {safeEntryIdx + 1} / {entries.length}
                </span>
              </div>

              {/* Page Artwork or Typography Card */}
              {activeImageData ? (
                <button
                  type="button"
                  onClick={() => setZoomOpen(true)}
                  className="tele-paper-surface group relative flex h-[44vh] max-h-[460px] min-h-[220px] w-full cursor-zoom-in items-center justify-center overflow-hidden rounded-2xl border border-amber-900/15 shadow-inner"
                  data-smoke="telestrations-entry-image-frame"
                >
                  <img
                    src={activeImageData}
                    alt={`${playerNameBySeat(activeAuthorSeat)} 그림`}
                    className="block h-full w-full object-contain transition-transform duration-200 group-hover:scale-[1.02]"
                    data-smoke="telestrations-entry-image"
                  />
                  <span className="absolute bottom-2.5 right-2.5 inline-flex items-center gap-1 rounded-full bg-slate-950/75 px-2.5 py-1 text-[11px] font-black text-white shadow backdrop-blur-sm">
                    <Maximize2 className="h-3 w-3" />
                    크게 보기
                  </span>
                </button>
              ) : (
                <div className="tele-paper-surface flex min-h-[180px] flex-col items-center justify-center rounded-2xl border border-amber-900/15 px-5 py-8 text-center shadow-inner sm:min-h-[220px]">
                  <span className="mb-2 text-[11px] font-black uppercase tracking-[0.2em] text-amber-700">
                    {activeType === "PROMPT" ? "Original Prompt" : "Guessed Caption"}
                  </span>
                  <div className="max-w-xl break-keep text-2xl font-black leading-relaxed text-slate-900 sm:text-3xl">
                    “{activeText || "비공개"}”
                  </div>
                </div>
              )}

              {/* Live Emoji Reactions Bar */}
              <div className="flex flex-wrap items-center justify-between gap-2 rounded-2xl border border-line bg-surface/95 px-3 py-2">
                <div className="flex flex-wrap items-center gap-1.5">
                  {TELESTRATIONS_REACTIONS.map((r) => {
                    const seats = Array.isArray(reactionsMap?.[r.code]) ? reactionsMap[r.code] : [];
                    const reacted = seats.map(Number).includes(Number(mySeatNo));
                    return (
                      <button
                        key={r.code}
                        type="button"
                        onClick={() => {
                          playFoleySound("brushDip");
                          fxRef?.current?.emitReactionBurst?.(r.emoji);
                          onReact?.(ownerSeatNo, activeStepNo, r.code);
                        }}
                        className={`inline-flex min-h-9 items-center gap-1 rounded-full border px-3 py-1 text-xs font-black transition active:scale-95 touch-manipulation ${
                          reacted
                            ? "border-amber-500/50 bg-amber-500/20 text-amber-900 dark:text-amber-200"
                            : "border-line bg-control text-ink-muted hover:bg-surface hover:text-ink"
                        }`}
                      >
                        <span>{r.emoji}</span>
                        <span className="hidden sm:inline">{r.label}</span>
                        {seats.length > 0 && (
                          <span className="rounded-full bg-surface px-1.5 text-[10px] font-black text-ink">
                            {seats.length}
                          </span>
                        )}
                      </button>
                    );
                  })}
                </div>

                {/* Prev / Next Controls */}
                <div className="flex items-center gap-1.5">
                  <button
                    type="button"
                    disabled={safeEntryIdx <= 0}
                    onClick={() => goEntry(safeEntryIdx - 1)}
                    className="inline-flex h-10 items-center gap-1 rounded-xl border border-line bg-control px-3 text-xs font-black text-ink transition hover:bg-surface touch-manipulation disabled:opacity-35"
                  >
                    <ChevronLeft className="h-4 w-4" />
                    <span>이전</span>
                  </button>
                  <button
                    type="button"
                    disabled={safeEntryIdx >= entries.length - 1}
                    onClick={() => goEntry(safeEntryIdx + 1)}
                    className="inline-flex h-10 items-center gap-1 rounded-xl bg-ink px-3.5 text-xs font-black text-ink-inverse transition hover:bg-primary-600 touch-manipulation disabled:opacity-35"
                  >
                    <span>다음</span>
                    <ChevronRight className="h-4 w-4" />
                  </button>
                </div>
              </div>
            </div>
          )}

          {/* Horizontal Timeline Thumbnails */}
          {entries.length > 0 && (
            <div className="mt-3 grid grid-cols-2 gap-1.5 sm:grid-cols-4 md:grid-cols-5">
              {entries.map((e, idx) => {
                const t = String(get(e, "type", "type", "")).toUpperCase();
                const selected = idx === safeEntryIdx;
                return (
                  <button
                    key={`${get(e, "step_no", "stepNo", idx)}-${idx}`}
                    type="button"
                    onClick={() => goEntry(idx)}
                    className={`rounded-xl border px-2.5 py-2 text-left transition touch-manipulation ${
                      selected
                        ? "border-fuchsia-500/60 bg-fuchsia-500/15"
                        : "border-line bg-surface/85 hover:bg-surface"
                    }`}
                  >
                    <div className="text-[10px] font-black text-ink-muted">
                      #{idx + 1} · {entryTypeLabel(t)}
                    </div>
                    <div className="mt-0.5 truncate text-xs font-black text-ink">
                      {playerNameBySeat(get(e, "author_seat_no", "authorSeatNo", 0))}
                    </div>
                  </button>
                );
              })}
            </div>
          )}
        </div>
      </div>

      {/* Origin vs Final Comparison Spotlight (Preserves Reveal Insight Smoke Contract!) */}
      <section
        data-smoke="telestrations-reveal-insight-panel"
        className="surface-panel p-3.5 sm:p-4"
      >
        <div className="flex flex-wrap items-center justify-between gap-2">
          <div className="flex items-center gap-2">
            <span
              data-smoke="telestrations-reveal-arc-art"
              className="rounded-full bg-fuchsia-500/15 px-2.5 py-0.5 text-[11px] font-black text-fuchsia-700 dark:text-fuchsia-300"
            >
              공개 해석
            </span>
            <h3 className="text-sm font-black text-ink">{ownerName}님의 책 변화</h3>
          </div>
          <span
            data-smoke="telestrations-reveal-drift"
            className={`rounded-full px-2.5 py-0.5 text-[11px] font-black ${
              changed
                ? "bg-fuchsia-500/15 text-fuchsia-700 dark:text-fuchsia-300"
                : "bg-emerald-500/15 text-emerald-700 dark:text-emerald-300"
            }`}
          >
            {comparisonLabel}
          </span>
        </div>

        <div className="mt-2.5 grid grid-cols-2 gap-2 sm:grid-cols-4">
          {[
            { label: "시작 문장", value: excerpt(promptText, "원문 대기") },
            { label: "그림 전환", value: `${drawingCount}회` },
            { label: "최종 추측", value: excerpt(finalText, "추측 대기") },
            { label: "공개 진행", value: `${entries.length ? safeEntryIdx + 1 : 0}/${Math.max(1, entries.length)}` },
          ].map((item) => (
            <div
              key={item.label}
              data-smoke="telestrations-reveal-insight-item"
              className="rounded-xl border border-line bg-control/70 px-3 py-2"
            >
              <div className="text-[10px] font-bold text-ink-muted">{item.label}</div>
              <div className="mt-0.5 truncate text-xs font-black text-ink">{item.value}</div>
            </div>
          ))}
        </div>

        <div
          data-smoke="telestrations-reveal-current"
          className="mt-2.5 flex flex-wrap items-center justify-between gap-2 rounded-xl border border-line bg-control/50 px-3 py-2 text-xs"
        >
          <span className="font-bold text-ink-muted">현재 보고 있는 항목</span>
          <span className="truncate font-black text-ink">
            {entryTypeLabel(activeType)} · {playerNameBySeat(activeAuthorSeat)} · {excerpt(activeText, "내용 대기")}
          </span>
        </div>
      </section>

      <GameActionSheet
        open={Boolean(zoomOpen && activeImageData)}
        onClose={() => setZoomOpen(false)}
        title={`${playerNameBySeat(activeAuthorSeat)}님의 그림`}
        subtitle={`${bookLabel} · #${safeEntryIdx + 1}`}
        maxWidthClass="sm:max-w-3xl"
      >
        {activeImageData && (
          <div className="flex items-center justify-center rounded-2xl border border-amber-900/15 bg-[#fffdf7] p-2">
            <img
              src={activeImageData}
              alt={`${playerNameBySeat(activeAuthorSeat)} 확대 그림`}
              className="max-h-[70vh] w-auto rounded-xl object-contain"
            />
          </div>
        )}
      </GameActionSheet>
    </section>
  );
};

export default TelestrationsRevealTheater;

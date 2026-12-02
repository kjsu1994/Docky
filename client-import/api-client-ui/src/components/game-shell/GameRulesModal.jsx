import { useEffect, useRef, useState } from "react";
import { BookOpen, CheckCircle2, Sparkles, X } from "lucide-react";

export const GameRulesModal = ({
  open,
  onClose,
  gameCode,
  variantCode = "",
  gameTitle = "",
  coverImage = "",
}) => {
  const [guide, setGuide] = useState(null);
  const closeBtnRef = useRef(null);

  useEffect(() => {
    if (!open) return undefined;
    let alive = true;
    import("../../common/boardGameRules.js")
      .then((mod) => {
        if (!alive) return;
        const getter = mod.getBoardGameRuleGuide || mod.default;
        const resolved = typeof getter === "function" ? getter({ game: gameCode, variantCode }) : null;
        setGuide(resolved);
      })
      .catch(() => {
        if (alive) setGuide(null);
      });
    const onKeyDown = (event) => {
      if (event.key === "Escape") onClose?.();
    };
    const prevOverflow = document.body.style.overflow;
    document.body.style.overflow = "hidden";
    window.addEventListener("keydown", onKeyDown);
    const focusTimer = window.setTimeout(() => closeBtnRef.current?.focus?.(), 40);
    return () => {
      alive = false;
      window.clearTimeout(focusTimer);
      window.removeEventListener("keydown", onKeyDown);
      document.body.style.overflow = prevOverflow;
    };
  }, [open, gameCode, variantCode, onClose]);

  if (!open) return null;

  const title = guide?.title || gameTitle || "게임 규칙";
  const summary = guide?.summary || guide?.goal || "핵심 규칙과 진행 순서를 확인하세요.";
  const sections = Array.isArray(guide?.sections) ? guide.sections : [];
  const highlights = Array.isArray(guide?.highlights)
    ? guide.highlights
    : Array.isArray(guide?.quickTips)
      ? guide.quickTips
      : [];
  const steps = Array.isArray(guide?.flow)
    ? guide.flow
    : Array.isArray(guide?.steps)
      ? guide.steps
      : [];

  return (
    <div
      className="fixed inset-0 z-[120] flex items-end justify-center bg-slate-950/60 backdrop-blur-sm md:items-center md:p-4"
      role="dialog"
      aria-modal="true"
      aria-label={`${title} 규칙`}
      data-smoke="game-rules-modal"
      onClick={(e) => {
        if (e.target === e.currentTarget) onClose?.();
      }}
    >
      <div className="flex max-h-[85dvh] w-full flex-col overflow-hidden rounded-t-[28px] border border-line bg-surface shadow-2xl md:max-w-xl md:rounded-[28px]">
        {/* Mobile sheet drag handle */}
        <div className="flex justify-center pt-2.5 md:hidden" aria-hidden="true">
          <span className="h-1.5 w-11 rounded-full bg-line" />
        </div>

        {/* Header */}
        <div className="flex items-center justify-between gap-3 border-b border-line px-4 py-3.5 sm:px-5">
          <div className="flex min-w-0 items-center gap-3">
            {coverImage ? (
              <img
                src={coverImage}
                alt=""
                className="h-10 w-14 shrink-0 rounded-xl border border-line object-cover"
              />
            ) : (
              <span className="flex h-10 w-10 shrink-0 items-center justify-center rounded-xl bg-primary-500/15 text-primary-600 dark:text-primary-400">
                <BookOpen className="h-5 w-5" />
              </span>
            )}
            <div className="min-w-0">
              <div className="truncate text-base font-black text-ink">{title}</div>
              <div className="truncate text-xs font-bold text-ink-muted">공식 규칙 요약</div>
            </div>
          </div>
          <button
            ref={closeBtnRef}
            type="button"
            onClick={onClose}
            aria-label="규칙 닫기"
            className="inline-flex h-11 w-11 shrink-0 items-center justify-center rounded-xl border border-line bg-control text-ink transition hover:bg-ink hover:text-ink-inverse touch-manipulation"
          >
            <X className="h-5 w-5" />
          </button>
        </div>

        {/* Body */}
        <div className="flex-1 space-y-4 overflow-y-auto overscroll-contain px-4 py-4 pb-[calc(env(safe-area-inset-bottom)+1.25rem)] sm:px-5">
          <div className="rounded-2xl border border-primary-500/20 bg-primary-500/10 p-3.5 text-sm font-bold leading-relaxed text-ink">
            {summary}
          </div>

          {steps.length > 0 && (
            <div className="space-y-2">
              <div className="flex items-center gap-1.5 text-xs font-black uppercase tracking-wider text-ink-muted">
                <Sparkles className="h-3.5 w-3.5 text-amber-500" />
                진행 흐름
              </div>
              <ol className="space-y-2">
                {steps.map((step, idx) => (
                  <li
                    key={idx}
                    className="flex items-start gap-2.5 rounded-xl border border-line bg-control/70 px-3 py-2.5 text-xs font-bold leading-relaxed text-ink"
                  >
                    <span className="mt-0.5 inline-flex h-5 w-5 shrink-0 items-center justify-center rounded-full bg-ink text-[10px] font-black text-ink-inverse">
                      {idx + 1}
                    </span>
                    <span>{typeof step === "string" ? step : step?.text || step?.detail || step?.title}</span>
                  </li>
                ))}
              </ol>
            </div>
          )}

          {sections.length > 0 && (
            <div className="space-y-2.5">
              {sections.map((section, idx) => (
                <div key={idx} className="rounded-2xl border border-line bg-control/60 p-3.5">
                  <div className="text-xs font-black text-ink">{section.title || section.heading}</div>
                  {section.body && (
                    <p className="mt-1 text-xs font-bold leading-relaxed text-ink-muted">{section.body}</p>
                  )}
                  {Array.isArray(section.items) && section.items.length > 0 && (
                    <ul className="mt-2 space-y-1.5">
                      {section.items.map((item, i) => (
                        <li key={i} className="flex items-start gap-2 text-xs font-bold leading-relaxed text-ink-muted">
                          <CheckCircle2 className="mt-0.5 h-3.5 w-3.5 shrink-0 text-emerald-500" />
                          <span>{typeof item === "string" ? item : item?.text || item?.label}</span>
                        </li>
                      ))}
                    </ul>
                  )}
                </div>
              ))}
            </div>
          )}

          {highlights.length > 0 && (
            <div className="rounded-2xl border border-amber-500/25 bg-amber-500/10 p-3.5">
              <div className="text-xs font-black text-amber-800 dark:text-amber-300">핵심 팁</div>
              <ul className="mt-1.5 space-y-1">
                {highlights.map((tip, i) => (
                  <li key={i} className="text-xs font-bold leading-relaxed text-ink">
                    • {typeof tip === "string" ? tip : tip?.text || tip?.label}
                  </li>
                ))}
              </ul>
            </div>
          )}
        </div>
      </div>
    </div>
  );
};

export default GameRulesModal;

import { useEffect, useRef, useState } from "react";
import { BookOpen, Bot, CheckCircle2, Loader2, Send, Sparkles, X } from "lucide-react";
import { aiAdapter, aiErrorMessage } from "../../adapters/aiAdapter.js";
import { ChatMessageBody } from "../../common/ChatMessageBody.jsx";

export const GameRulesModal = ({
  open,
  onClose,
  gameCode,
  variantCode = "",
  gameTitle = "",
  coverImage = "",
}) => {
  const [guide, setGuide] = useState(null);
  const [activeTab, setActiveTab] = useState("rules");
  const [aiQuestion, setAiQuestion] = useState("");
  const [aiHistory, setAiHistory] = useState([]);
  const [aiLoading, setAiLoading] = useState(false);
  const [aiError, setAiError] = useState("");
  const closeBtnRef = useRef(null);

  useEffect(() => {
    if (!open) {
      setActiveTab("rules");
      setAiError("");
      return undefined;
    }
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

  const handleAskAi = async (event) => {
    event?.preventDefault?.();
    const trimmed = aiQuestion.trim();
    if (!trimmed || aiLoading) return;
    setAiLoading(true);
    setAiError("");
    setAiQuestion("");
    setAiHistory((prev) => [...prev, { role: "user", text: trimmed }]);
    try {
      const result = await aiAdapter.askGameRuleQuestion({
        gameTitle: title,
        gameCode,
        variantCode,
        summary,
        question: trimmed,
      });
      setAiHistory((prev) => [
        ...prev,
        { role: "assistant", text: result.reply || "관련 규칙 답변을 생성하지 못했습니다." },
      ]);
    } catch (error) {
      setAiError(aiErrorMessage(error, "AI 규칙 도우미에 연결하지 못했습니다."));
    } finally {
      setAiLoading(false);
    }
  };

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
        <div className="border-b border-line px-4 py-3.5 sm:px-5">
          <div className="flex items-center justify-between gap-3">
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
                <div className="truncate text-xs font-bold text-ink-muted">공식 규칙 요약 · AI 도우미</div>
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

          <div className="mt-3 grid grid-cols-2 gap-1 rounded-xl border border-line bg-control p-1" role="tablist" aria-label="규칙 모달 탭">
            <button
              type="button"
              role="tab"
              aria-selected={activeTab === "rules"}
              onClick={() => setActiveTab("rules")}
              className={`inline-flex min-h-9 items-center justify-center gap-1.5 rounded-lg text-xs font-black transition ${
                activeTab === "rules" ? "bg-surface text-ink shadow-sm" : "text-ink-muted hover:text-ink"
              }`}
            >
              <BookOpen className="h-3.5 w-3.5" />
              공식 규칙
            </button>
            <button
              type="button"
              role="tab"
              aria-selected={activeTab === "ai"}
              onClick={() => setActiveTab("ai")}
              className={`inline-flex min-h-9 items-center justify-center gap-1.5 rounded-lg text-xs font-black transition ${
                activeTab === "ai" ? "bg-surface text-ink shadow-sm" : "text-ink-muted hover:text-ink"
              }`}
            >
              <Bot className="h-3.5 w-3.5 text-primary-600 dark:text-primary-400" />
              AI 규칙 질문
            </button>
          </div>
        </div>

        {/* Body */}
        {activeTab === "ai" ? (
          <div className="flex flex-1 flex-col overflow-hidden px-4 py-4 pb-[calc(env(safe-area-inset-bottom)+1rem)] sm:px-5">
            <div className="flex-1 space-y-2.5 overflow-y-auto overscroll-contain pb-3">
              {aiHistory.length === 0 ? (
                <div className="rounded-2xl border border-dashed border-line bg-control/60 p-4 text-xs font-bold leading-relaxed text-ink-muted">
                  <p className="text-ink">진행 중 헷갈리는 규칙이나 예외 상황을 물어보세요.</p>
                  <div className="mt-2.5 flex flex-wrap gap-1.5">
                    {["승리 조건이 뭐야?", "초보자 핵심 팁 알려줘", "동점이면 어떻게 돼?"].map((sample) => (
                      <button
                        key={sample}
                        type="button"
                        onClick={() => setAiQuestion(sample)}
                        className="rounded-full border border-line bg-surface px-2.5 py-1 text-[11px] font-bold text-ink-muted transition hover:border-primary-400 hover:text-ink"
                      >
                        {sample}
                      </button>
                    ))}
                  </div>
                </div>
              ) : (
                aiHistory.map((item, idx) => (
                  <div
                    key={idx}
                    className={`rounded-2xl px-3.5 py-2.5 text-xs leading-relaxed ${
                      item.role === "user"
                        ? "ml-8 bg-primary-600 font-bold text-white"
                        : "mr-4 border border-line bg-control font-medium text-ink"
                    }`}
                  >
                    <ChatMessageBody text={item.text} isMe={item.role === "user"} enableMarkdown={item.role !== "user"} />
                  </div>
                ))
              )}
              {aiLoading && (
                <div className="inline-flex items-center gap-2 rounded-2xl border border-line bg-control px-3.5 py-2 text-xs font-bold text-ink-muted">
                  <Loader2 className="h-3.5 w-3.5 animate-spin text-primary-600" />
                  AI가 규칙을 확인하는 중입니다...
                </div>
              )}
              {aiError && (
                <div role="alert" className="rounded-xl border border-rose-500/30 bg-rose-500/10 px-3 py-2 text-xs font-bold text-rose-700 dark:text-rose-300">
                  {aiError}
                </div>
              )}
            </div>

            <form onSubmit={handleAskAi} className="mt-2 flex items-center gap-2 border-t border-line pt-3">
              <input
                type="text"
                value={aiQuestion}
                onChange={(e) => setAiQuestion(e.target.value.slice(0, 300))}
                onKeyDown={(e) => {
                  if (e.nativeEvent.isComposing || e.keyCode === 229) return;
                }}
                placeholder={`${title} 규칙 질문을 입력하세요`}
                className="input-base min-h-11 flex-1 py-2 text-sm"
                disabled={aiLoading}
              />
              <button
                type="submit"
                disabled={aiLoading || !aiQuestion.trim()}
                aria-label="AI에게 질문 보내기"
                className="inline-flex h-11 w-11 shrink-0 items-center justify-center rounded-xl bg-primary-600 text-white shadow-sm transition hover:bg-primary-500 disabled:opacity-45"
              >
                <Send className="h-4 w-4" />
              </button>
            </form>
          </div>
        ) : (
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
        )}
      </div>
    </div>
  );
};

export default GameRulesModal;

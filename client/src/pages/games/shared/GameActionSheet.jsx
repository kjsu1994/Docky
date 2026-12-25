import React, { useEffect } from "react";
import { createPortal } from "react-dom";
import { useReactiveTheme } from "./useReactiveTheme";

/**
 * 데스크톱 중앙 모달 + 모바일 하단 슬라이드업 바텀 시트 공용 프레임.
 */
export function GameActionSheet({
  open,
  onClose,
  title,
  subtitle,
  dismissible = true,
  maxWidthClass = "sm:max-w-lg",
  children,
}) {
  const dark = useReactiveTheme();

  useEffect(() => {
    if (!open || !dismissible) return undefined;
    const onKey = (e) => {
      if (e.key === "Escape") onClose?.();
    };
    window.addEventListener("keydown", onKey);
    return () => window.removeEventListener("keydown", onKey);
  }, [open, dismissible, onClose]);

  if (!open) return null;

  const sheetNode = (
    <div
      className="fixed inset-0 z-[70] flex items-end sm:items-center justify-center bg-slate-950/65 p-0 sm:p-4 backdrop-blur-sm animate-fade-in"
      role="dialog"
      aria-modal="true"
      aria-label={title}
      onClick={() => dismissible && onClose?.()}
    >
      <div
        onClick={(e) => e.stopPropagation()}
        className={`relative w-full ${maxWidthClass} max-h-[88vh] overflow-y-auto rounded-t-3xl sm:rounded-3xl border p-5 sm:p-6 pb-safe shadow-2xl animate-slide-up ${
          dark
            ? "border-amber-200/25 bg-slate-900/95 text-slate-100"
            : "border-stone-300 bg-white text-slate-900"
        }`}
      >
        <div className="mx-auto mb-4 h-1.5 w-12 rounded-full bg-slate-400/40 sm:hidden" />

        <div className="flex items-start justify-between gap-3">
          <div className="min-w-0">
            <h3 className="text-lg font-extrabold tracking-tight">{title}</h3>
            {subtitle && (
              <p className={`mt-0.5 text-xs ${dark ? "text-slate-300" : "text-slate-600"}`}>
                {subtitle}
              </p>
            )}
          </div>
          {dismissible && (
            <button
              type="button"
              onClick={onClose}
              aria-label="닫기"
              className={`shrink-0 rounded-xl px-2.5 py-1.5 text-xs font-bold transition ${
                dark
                  ? "bg-white/10 text-slate-200 hover:bg-white/20"
                  : "bg-slate-100 text-slate-700 hover:bg-slate-200"
              }`}
            >
              닫기
            </button>
          )}
        </div>

        <div className="mt-4">{children}</div>
      </div>
    </div>
  );

  if (typeof document !== "undefined" && document.body) {
    return createPortal(sheetNode, document.body);
  }
  return sheetNode;
}

export default GameActionSheet;

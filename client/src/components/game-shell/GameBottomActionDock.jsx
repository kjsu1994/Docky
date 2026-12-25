import { useState } from "react";
import { createPortal } from "react-dom";
import { Info } from "lucide-react";
import { GameActionSheet } from "../../pages/games/shared/GameActionSheet.jsx";

const TONE_BORDER = {
  default: "border-t-line/90",
  turn: "border-t-emerald-500/75 dark:border-t-emerald-400/70",
  amber: "border-t-amber-500/80 dark:border-t-amber-400/75",
  danger: "border-t-rose-500/80 dark:border-t-rose-400/75",
  sky: "border-t-sky-500/75 dark:border-t-sky-400/70",
};

/**
 * 전 보드게임 공용 모바일 하단 고정 엄지 독 (Zero-CLS).
 * - createPortal(..., document.body)로 렌더링해 overflow-hidden / transform 부모에 갇히지 않고
 *   뷰포트 최하단에 항상 동일한 Y 좌표로 고정된다.
 * - 상단 1줄 고정 높이 텔레메트리(h-7) + 하단 고정 높이 핵심 버튼 행으로 버튼 위치 점프를 0px로 차단한다.
 * - 긴 확률·업기·족보 설명은 `detailSlot`으로 전달해 온디맨드 바텀 시트로 분리한다.
 */
export const GameBottomActionDock = ({
  id,
  visible = true,
  tone = "default",
  statusSlot = null,
  detailTitle = "상세 정보",
  detailSubtitle = "",
  detailLabel = "상세",
  detailSlot = null,
  breakpoint = "xl",
  dataSmoke = "game-bottom-action-dock",
  children,
}) => {
  const [detailOpen, setDetailOpen] = useState(false);

  if (!visible || typeof document === "undefined") return null;

  const hideClass = breakpoint === "lg" ? "lg:hidden" : "xl:hidden";
  const borderClass = TONE_BORDER[tone] || TONE_BORDER.default;

  return (
    <>
      {createPortal(
        <div
          id={id}
          data-smoke={dataSmoke}
          className={`fixed inset-x-0 bottom-0 z-40 border-t-2 ${borderClass} bg-surface/95 shadow-[0_-14px_34px_-12px_rgba(15,23,42,0.28)] backdrop-blur-xl ${hideClass}`}
        >
          <div className="mx-auto max-w-3xl px-3 pt-2 pb-[max(0.65rem,env(safe-area-inset-bottom))]">
            {(statusSlot || detailSlot) && (
              <div className="mb-1.5 flex h-7 items-center justify-between gap-2 overflow-hidden">
                <div className="flex min-w-0 flex-1 items-center gap-1.5 overflow-hidden text-xs font-black text-ink">
                  {statusSlot}
                </div>
                {detailSlot && (
                  <button
                    type="button"
                    onClick={() => setDetailOpen(true)}
                    className="inline-flex h-7 shrink-0 items-center gap-1 whitespace-nowrap rounded-full border border-line bg-control px-2.5 text-[11px] font-black text-ink-muted transition hover:bg-surface hover:text-ink touch-manipulation"
                  >
                    <Info className="h-3.5 w-3.5 text-primary-600 dark:text-primary-400" />
                    <span>{detailLabel}</span>
                  </button>
                )}
              </div>
            )}
            <div className="min-h-[44px]">{children}</div>
          </div>
        </div>,
        document.body,
      )}

      {detailSlot && (
        <GameActionSheet
          open={detailOpen}
          onClose={() => setDetailOpen(false)}
          title={detailTitle}
          subtitle={detailSubtitle}
        >
          {detailSlot}
        </GameActionSheet>
      )}
    </>
  );
};

export const GameBottomDockSpacer = ({ breakpoint = "xl", className = "" }) => (
  <div
    aria-hidden="true"
    className={`h-28 w-full shrink-0 ${breakpoint === "lg" ? "lg:hidden" : "xl:hidden"} ${className}`}
  />
);

export default GameBottomActionDock;

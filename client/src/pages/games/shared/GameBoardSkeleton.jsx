import React from "react";
import { useReactiveTheme } from "./useReactiveTheme";

/**
 * 보드게임 초기 상태 로딩 시 빈 화면 대신 보여주는 부드러운 스켈레톤 UI.
 */
export function GameBoardSkeleton({ label = "보드를 불러오는 중입니다", variant = "cards" }) {
  const dark = useReactiveTheme();
  const block = dark ? "bg-slate-800/80" : "bg-stone-200/90";

  return (
    <div
      aria-busy="true"
      aria-label={label}
      className={`animate-pulse space-y-4 rounded-3xl border p-4 sm:p-6 ${
        dark ? "border-white/10 bg-slate-950/85" : "border-stone-200 bg-white/95"
      }`}
    >
      <div className={`h-11 w-full rounded-2xl ${block}`} />
      {variant === "board" ? (
        <div className="grid grid-cols-1 xl:grid-cols-12 gap-4">
          <div className={`xl:col-span-8 h-80 sm:h-96 rounded-2xl ${block}`} />
          <div className="xl:col-span-4 space-y-3">
            <div className={`h-28 rounded-2xl ${block}`} />
            <div className={`h-48 rounded-2xl ${block}`} />
          </div>
        </div>
      ) : variant === "table" ? (
        <>
          <div className={`h-56 sm:h-64 w-full rounded-3xl ${block}`} />
          <div className="grid grid-cols-2 sm:grid-cols-4 gap-3">
            {[0, 1, 2, 3].map((i) => (
              <div key={i} className={`h-24 rounded-2xl ${block}`} />
            ))}
          </div>
        </>
      ) : (
        <>
          <div className="grid grid-cols-2 sm:grid-cols-4 gap-3">
            {[0, 1, 2, 3].map((i) => (
              <div key={i} className={`h-20 rounded-2xl ${block}`} />
            ))}
          </div>
          <div className="grid grid-cols-2 sm:grid-cols-4 gap-3">
            {[0, 1, 2, 3].map((i) => (
              <div key={i} className={`h-36 rounded-2xl ${block}`} />
            ))}
          </div>
        </>
      )}
    </div>
  );
}

export default GameBoardSkeleton;

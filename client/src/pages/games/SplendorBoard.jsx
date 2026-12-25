import React, { useCallback, useMemo } from "react";
import { detectDarkTheme } from "../../game-motion/motionTokens";
import SplendorStage from "./splendor/SplendorStage";

/**
 * 스플렌더 최상위 보드 엔트리 컴포넌트.
 * 상태 로딩 중에는 빈 화면 대신 르네상스 스켈레톤 UI를 표시한다.
 */
function SplendorSkeleton() {
  const dark = detectDarkTheme();
  const block = dark ? "bg-slate-800/80" : "bg-stone-200/90";
  return (
    <div
      aria-busy="true"
      aria-label="스플렌더 보드를 불러오는 중입니다"
      className={`animate-pulse space-y-5 rounded-3xl border p-5 sm:p-6 ${
        dark ? "border-amber-200/15 bg-slate-950/90" : "border-stone-200 bg-white"
      }`}
    >
      <div className={`h-11 w-full rounded-2xl ${block}`} />
      <div className="grid grid-cols-2 lg:grid-cols-4 gap-3">
        {[0, 1, 2, 3].map((i) => (
          <div key={i} className={`h-24 rounded-2xl ${block}`} />
        ))}
      </div>
      <div className={`h-24 w-full rounded-2xl ${block}`} />
      <div className="grid grid-cols-1 xl:grid-cols-12 gap-5">
        <div className="xl:col-span-9 space-y-3">
          {[0, 1, 2].map((r) => (
            <div key={r} className="grid grid-cols-2 sm:grid-cols-5 gap-3">
              {[0, 1, 2, 3, 4].map((c) => (
                <div key={c} className={`h-36 rounded-2xl ${block}`} />
              ))}
            </div>
          ))}
        </div>
        <div className={`xl:col-span-3 h-72 rounded-2xl ${block}`} />
      </div>
    </div>
  );
}

export function SplendorBoard({ gameState, state, players = [], mySeatNo, seatLabel, busy = false, onAction }) {
  const resolvedState = gameState || state;

  const seatNameMap = useMemo(() => {
    const map = new Map();
    (Array.isArray(players) ? players : []).forEach((p) => {
      const seat = Number(p?.seatNo ?? p?.seat_no ?? 0);
      if (seat > 0) {
        map.set(seat, p?.nickname || `${seat}번 플레이어`);
      }
    });
    return map;
  }, [players]);

  const resolveSeatLabel = useCallback(
    (seatNo) => {
      if (typeof seatLabel === "function") return seatLabel(seatNo);
      return seatNameMap.get(Number(seatNo)) || `${seatNo}번 플레이어`;
    },
    [seatLabel, seatNameMap]
  );

  if (!resolvedState || !resolvedState.market) {
    return <SplendorSkeleton />;
  }

  return (
    <SplendorStage
      state={resolvedState}
      mySeatNo={mySeatNo}
      seatLabel={resolveSeatLabel}
      busy={busy}
      onAction={onAction}
    />
  );
}

export default SplendorBoard;

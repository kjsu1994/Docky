import { useState } from "react";
import { Ban, CheckCircle2, FlipHorizontal, RotateCw, Wand2 } from "lucide-react";
import { m } from "motion/react";
import { SPRING_PIECE_SNAP } from "../../../game-motion/index.js";

const FILTER_TABS = [
  { key: "ALL", label: "전체" },
  { key: "PLAYABLE", label: "가능만" },
  { key: "5", label: "5칸" },
  { key: "4", label: "4칸" },
  { key: "SMALL", label: "1~3칸" },
];

const BlokusPieceTray = ({
  myTurn = false,
  canPass = false,
  currentColor = "BLUE",
  rotation = 0,
  flipped = false,
  selectedPiece = null,
  selectedPieceCode = "",
  selectedPieceSize = 0,
  selectedPieceLegalCount = 0,
  selectedPieceBlocked = false,
  remainingPieceCodes = [],
  remainingSquares = 0,
  totalLegalPlacementCount = 0,
  pieceByCode = new Map(),
  legalPlacementCountsByPieceCode = new Map(),
  placeButtonEnabled = false,
  placeButtonHint = "",
  canAutoFit = false,
  onRotate = () => {},
  onFlip = () => {},
  onAutoFit = () => {},
  onSelectPieceCode = () => {},
  onSelectFirstPlayablePiece = () => {},
  onPlace = () => {},
  onPass = () => {},
  transformCells = () => [],
  renderPieceArt = () => null,
  renderEmptyRemainingPanel = () => null,
}) => {
  const [filterKey, setFilterKey] = useState("ALL");

  const filteredPieceCodes = remainingPieceCodes.filter((code) => {
    const piece = pieceByCode.get(code);
    const sz = Number(piece?.size || piece?.cells?.length || 0);
    const legal = Number(legalPlacementCountsByPieceCode.get(code) || 0);
    if (filterKey === "PLAYABLE") return legal > 0;
    if (filterKey === "5") return sz === 5;
    if (filterKey === "4") return sz === 4;
    if (filterKey === "SMALL") return sz <= 3;
    return true;
  });

  return (
    <div className="rounded-[1.5rem] border border-line bg-surface p-4 text-ink shadow-xl">
      <div className="flex items-center justify-between gap-2">
        <div>
          <div className="text-sm font-black text-ink">아크릴 조각 트레이</div>
          <div className="text-[11px] font-bold text-ink-muted">
            남은 {remainingPieceCodes.length}개 · {remainingSquares}칸
          </div>
        </div>
        <div className="flex gap-1.5">
          <button
            type="button"
            className="inline-flex h-10 w-10 items-center justify-center rounded-xl border border-line bg-control text-ink transition hover:bg-surface-strong disabled:opacity-40"
            onClick={onRotate}
            disabled={!myTurn}
            aria-label={`선택 조각을 90도 회전합니다. 현재 ${rotation}도`}
            title="회전 (R)"
          >
            <RotateCw className="h-4 w-4" />
          </button>
          <button
            type="button"
            className="inline-flex h-10 w-10 items-center justify-center rounded-xl border border-line bg-control text-ink transition hover:bg-surface-strong disabled:opacity-40"
            onClick={onFlip}
            disabled={!myTurn}
            aria-label={`선택 조각을 뒤집습니다. 현재 ${flipped ? "뒤집힌 상태" : "기본 방향"}`}
            title="뒤집기 (F)"
          >
            <FlipHorizontal className="h-4 w-4" />
          </button>
          <button
            type="button"
            className="inline-flex h-10 items-center justify-center gap-1 rounded-xl border border-amber-300/70 bg-amber-500/15 px-2.5 text-[11px] font-black text-amber-800 transition hover:bg-amber-500/25 disabled:opacity-40 dark:border-amber-400/40 dark:text-amber-200"
            onClick={onAutoFit}
            disabled={!canAutoFit}
            title="자동 각도 맞춤 (A)"
          >
            <Wand2 className="h-3.5 w-3.5" />
            자동 맞춤
          </button>
        </div>
      </div>

      {/* 3D 회전 페데스탈 */}
      <div className="mt-3 rounded-2xl border border-line bg-control p-3">
        <div className="mb-2 flex items-center justify-between gap-2 text-xs">
          <span className="font-black text-ink">{selectedPiece?.name || "조각"}</span>
          <span className="font-bold text-ink-muted">
            {selectedPiece ? `${selectedPieceSize}칸 · ${rotation}° · ${flipped ? "반전" : "기본"}` : "-"}
          </span>
        </div>
        <div className="relative flex min-h-[72px] items-center justify-center overflow-hidden rounded-xl border border-line bg-gradient-to-b from-slate-100 via-white to-slate-100 p-2 dark:from-slate-900 dark:via-slate-950 dark:to-slate-900">
          {selectedPiece ? (
            <m.div
              key={`${selectedPieceCode}-${rotation}-${flipped}`}
              initial={{ scale: 0.88, opacity: 0.6 }}
              animate={{ scale: 1, opacity: 1 }}
              transition={SPRING_PIECE_SNAP}
              className="flex items-center justify-center"
            >
              {renderPieceArt(
                { ...selectedPiece, cells: transformCells(selectedPiece, rotation, flipped, 0, 0) },
                currentColor || "BLUE",
                "h-14 max-w-full drop-shadow-md",
              )}
            </m.div>
          ) : null}
        </div>
      </div>

      <div
        className={`mt-2.5 rounded-xl border px-3 py-2 text-xs font-bold leading-relaxed ${
          selectedPieceLegalCount > 0
            ? "border-emerald-300/60 bg-emerald-500/10 text-emerald-800 dark:border-emerald-400/35 dark:text-emerald-200"
            : "border-rose-300/60 bg-rose-500/10 text-rose-800 dark:border-rose-400/35 dark:text-rose-200"
        }`}
      >
        {selectedPiece
          ? selectedPieceLegalCount > 0
            ? `현재 보드에서 이 조각을 둘 수 있는 위치가 ${selectedPieceLegalCount.toLocaleString("ko-KR")}곳 있습니다.`
            : "이 조각은 현재 둘 수 없습니다. 다른 조각을 고르거나 모든 조각이 막혔을 때 패스하세요."
          : "놓을 조각을 선택하세요."}
      </div>

      {selectedPieceBlocked && (
        <button
          type="button"
          className="mt-2 inline-flex min-h-10 w-full items-center justify-center rounded-xl border border-emerald-300/70 bg-emerald-500/15 px-3 py-2 text-xs font-black text-emerald-700 dark:text-emerald-200"
          onClick={onSelectFirstPlayablePiece}
        >
          둘 수 있는 조각 자동 선택
        </button>
      )}

      <button
        type="button"
        className={`mt-2.5 inline-flex min-h-12 w-full items-center justify-center gap-2 rounded-xl px-3 py-3 text-sm font-black text-white transition ${
          placeButtonEnabled
            ? "bg-gradient-to-r from-emerald-600 to-teal-600 shadow-lg shadow-emerald-500/25 hover:brightness-105"
            : "bg-slate-400 opacity-65 dark:bg-slate-700"
        }`}
        disabled={!placeButtonEnabled}
        onClick={onPlace}
      >
        <CheckCircle2 className="h-4 w-4" />
        선택 위치에 놓기
      </button>

      <div
        className={`mt-2 rounded-xl border px-3 py-2 text-[11px] font-bold leading-relaxed ${
          placeButtonEnabled
            ? "border-emerald-300/60 bg-emerald-500/10 text-emerald-800 dark:text-emerald-200"
            : "border-line bg-control text-ink-muted"
        }`}
      >
        {placeButtonHint}
      </div>

      {/* 크기/상태 필터 탭 */}
      {remainingPieceCodes.length > 0 && (
        <div className="mt-3 flex flex-wrap gap-1">
          {FILTER_TABS.map((tab) => (
            <button
              key={tab.key}
              type="button"
              onClick={() => setFilterKey(tab.key)}
              className={`rounded-full px-2.5 py-1 text-[10px] font-black transition ${
                filterKey === tab.key
                  ? "bg-slate-900 text-white dark:bg-amber-400 dark:text-zinc-950"
                  : "border border-line bg-control text-ink-muted hover:text-ink"
              }`}
            >
              {tab.label}
            </button>
          ))}
        </div>
      )}

      {/* 조각 갤러리 그리드 */}
      <div className="mt-2.5 grid max-h-[340px] grid-cols-2 gap-2 overflow-auto pr-1 sm:grid-cols-3 xl:grid-cols-2">
        {filteredPieceCodes.map((pieceCode) => {
          const piece = pieceByCode.get(pieceCode);
          const selected = pieceCode === selectedPieceCode;
          const legalCount = Number(legalPlacementCountsByPieceCode.get(pieceCode) || 0);
          return (
            <button
              key={pieceCode}
              type="button"
              className={`flex min-h-[82px] flex-col justify-between rounded-xl border p-2 text-left transition ${
                selected
                  ? "border-slate-900 bg-slate-900 text-white shadow-md dark:border-amber-400 dark:bg-amber-400/20 dark:text-amber-100"
                  : legalCount > 0
                    ? "border-emerald-300/50 bg-emerald-500/10 text-ink hover:border-emerald-400"
                    : "border-line bg-control text-ink-muted opacity-65 hover:opacity-100"
              }`}
              onClick={() => onSelectPieceCode(pieceCode)}
              disabled={!myTurn}
              aria-label={`${piece?.name || pieceCode} 조각 선택 · ${piece?.size || piece?.cells?.length || 0}칸 · 가능 위치 ${legalCount.toLocaleString("ko-KR")}곳${selected ? " · 현재 선택됨" : ""}`}
              aria-pressed={selected}
              title={`${piece?.name || pieceCode} · 가능 위치 ${legalCount.toLocaleString("ko-KR")}곳`}
            >
              <span className="flex items-center justify-between gap-1 text-[11px] font-black">
                <span className="min-w-0 truncate">{piece?.name || pieceCode}</span>
                <span
                  className={`shrink-0 rounded-full px-1.5 py-0.5 text-[9px] ${
                    selected
                      ? "bg-white/20 text-white"
                      : legalCount > 0
                        ? "bg-surface text-emerald-700 dark:text-emerald-300"
                        : "bg-surface text-ink-muted"
                  }`}
                >
                  {legalCount > 0 ? `${legalCount.toLocaleString("ko-KR")}곳` : "막힘"}
                </span>
              </span>
              {renderPieceArt(piece, currentColor || "BLUE", "mt-2 h-8 max-w-full")}
            </button>
          );
        })}

        {remainingPieceCodes.length > 0 && filteredPieceCodes.length === 0 && (
          <div className="col-span-2 rounded-xl border border-dashed border-line bg-control px-3 py-4 text-center text-xs font-bold text-ink-muted">
            이 필터에 해당하는 조각이 없습니다.
          </div>
        )}

        {!remainingPieceCodes.length && (
          <div className="col-span-2 sm:col-span-3 xl:col-span-2">
            {renderEmptyRemainingPanel(false)}
          </div>
        )}
      </div>

      <div className="mt-2.5 flex items-center justify-between rounded-xl border border-line bg-control px-3 py-1.5 text-[11px] font-black text-ink-muted">
        <span>전체 가능 위치</span>
        <span className="text-ink">{totalLegalPlacementCount.toLocaleString("ko-KR")}곳</span>
      </div>

      <button
        type="button"
        className="mt-2.5 inline-flex min-h-11 w-full items-center justify-center gap-2 rounded-xl border border-line bg-control px-3 py-2.5 text-sm font-black text-ink transition hover:bg-surface-strong disabled:opacity-40"
        onClick={onPass}
        disabled={!canPass}
      >
        <Ban className="h-4 w-4" />
        {canPass ? "둘 수 없음 · 패스" : "패스 불가"}
      </button>
      <div className="mt-2 rounded-xl border border-line bg-control px-3 py-2 text-[11px] font-bold leading-relaxed text-ink-muted">
        {canPass
          ? "남은 모든 조각이 막혔습니다. 서버 규칙상 패스가 승인됩니다."
          : "패스는 남은 모든 조각이 막혔을 때만 가능합니다. 선택 조각이 막혔다면 다른 조각도 확인하세요."}
      </div>
    </div>
  );
};

export default BlokusPieceTray;

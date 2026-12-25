import { Ban, CheckCircle2, Crown, FastForward, FlipHorizontal, Gem, RotateCw, Shield, Sparkles, Wand2 } from "lucide-react";
import { m } from "motion/react";
import { SPRING_PIECE_SNAP } from "../../../game-motion/index.js";
import { GameBottomActionDock, GameBottomDockSpacer } from "../../../components/game-shell/index.js";
import BlokusFxCanvas from "./BlokusFxCanvas.jsx";
import { getCrystalTheme } from "./blokusCrystalPalette.js";

const COLOR_LABELS = {
  BLUE: "파랑",
  YELLOW: "노랑",
  RED: "빨강",
  GREEN: "초록",
};

const BlokusAtelierStage = ({
  phase = "PLAYING",
  duoRule = false,
  boardSize = 20,
  boardCellSize = 24,
  boardCellSizes = [16, 20, 24, 30],
  onChangeBoardCellSize = () => {},
  currentColor = "BLUE",
  currentTurnLabel = "",
  myTurn = false,
  canPass = false,
  selectedPiece = null,
  selectedPieceCode = "",
  selectedPieceLegalCount = 0,
  totalLegalPlacementCount = 0,
  placementAnchor = null,
  placementStatus = { legal: false, reason: "" },
  anchorCell = null,
  occupied = new Map(),
  previewCells = new Set(),
  openCornerKeys = new Set(),
  slamCellKeys = new Set(),
  startPointByCell = new Map(),
  showBeacons = true,
  onToggleBeacons = () => {},
  speedMultiplier = 1,
  onToggleSpeed = () => {},
  cutInEvent = null,
  onSkipChoreography = () => {},
  invalidShake = false,
  fxCanvasRef = null,
  blokusTurnGuidance = "",
  blokusQuickFacts = [],
  winners = [],
  winnerText = "",
  winningScore = 0,
  variantNotice = "",
  currentColorShared = false,
  currentColorControllers = [],
  playerName = (s) => `${s}번`,
  onHoverCell = () => {},
  onLeaveBoard = () => {},
  onSelectCell = () => {},
  // Mobile action strip props
  rotation = 0,
  flipped = false,
  onRotate = () => {},
  onFlip = () => {},
  onAutoFit = () => {},
  canAutoFit = false,
  quickPieceCodes = [],
  pieceByCode = new Map(),
  legalPlacementCountsByPieceCode = new Map(),
  onSelectPieceCode = () => {},
  placeButtonEnabled = false,
  placeButtonHint = "",
  selectedPieceBlocked = false,
  onPlace = () => {},
  onPass = () => {},
  onSelectFirstPlayablePiece = () => {},
  renderPieceArt = () => null,
  renderEmptyRemainingPanel = () => null,
}) => {
  const activeTheme = getCrystalTheme(currentColor);
  const gridPx = boardSize * boardCellSize;

  return (
    <div
      id="blokus-board-panel"
      data-smoke="blokus-atelier-stage"
      className="relative scroll-mt-24 overflow-hidden rounded-[1.75rem] border border-line bg-surface p-3 shadow-2xl sm:p-5"
    >
      {/* 전용 스튜디오 테이블톱 매트 아트워크 (라이트 대리석 / 다크 옵시디언 자동 전환) */}
      <img
        src="/images/blokus/atelier-light.jpg"
        alt=""
        aria-hidden="true"
        className="pointer-events-none absolute inset-0 h-full w-full object-cover opacity-80 dark:hidden"
      />
      <img
        src="/images/blokus/atelier-dark.jpg"
        alt=""
        aria-hidden="true"
        className="pointer-events-none absolute inset-0 hidden h-full w-full object-cover opacity-90 dark:block"
      />
      {/* 가독성 글래스 베일 */}
      <div
        aria-hidden="true"
        className="pointer-events-none absolute inset-0 bg-white/55 dark:bg-slate-950/45"
      />

      <div className="relative z-10">
        {/* 상단 헤더 (모바일 360px 100% 폭 안전) */}
        <div className="mb-3 flex flex-col gap-2.5 sm:flex-row sm:items-start sm:justify-between">
          <div className="min-w-0 flex-1">
            <div className="flex flex-wrap items-center gap-1.5">
              <span className="inline-flex items-center gap-1 text-[11px] font-black uppercase tracking-[0.16em] text-ink-muted">
                <Gem className="h-3.5 w-3.5 text-blue-500 dark:text-sky-400" />
                PRISM ATELIER
              </span>
              {duoRule && (
                <span className="rounded-full border border-indigo-300/60 bg-indigo-500/15 px-2.5 py-0.5 text-[10px] font-black text-indigo-700 dark:text-indigo-200">
                  듀오 · 14×14 중앙 시작점
                </span>
              )}
              <span
                className={`rounded-full border px-2.5 py-0.5 text-[11px] font-black ${activeTheme.badgeCls}`}
                role="status"
                aria-live="polite"
                aria-atomic="true"
              >
                {currentTurnLabel}
              </span>
            </div>
            <h2 className="mt-1 flex items-center gap-2 text-lg font-black text-ink sm:text-xl">
              <Shield className="h-4 w-4 shrink-0 text-blue-600 dark:text-sky-400" />
              블로커스 보드
            </h2>
          </div>

          <div className="grid grid-cols-3 gap-1.5 sm:flex sm:shrink-0 sm:items-center">
            <button
              type="button"
              onClick={onToggleBeacons}
              aria-pressed={showBeacons}
              title="열린 대각선 코너 비콘 표시 전환"
              className={`inline-flex min-h-10 items-center justify-center gap-1 rounded-xl border px-2.5 py-1.5 text-[11px] font-black transition ${
                showBeacons
                  ? "border-amber-400/70 bg-amber-400/20 text-amber-900 dark:text-amber-200"
                  : "border-line bg-surface/85 text-ink-muted"
              }`}
            >
              <Sparkles className="h-3.5 w-3.5" />
              코너 힌트
            </button>
            <button
              type="button"
              onClick={onToggleSpeed}
              title="연출 속도 전환 (1x / 2x)"
              className="inline-flex min-h-10 items-center justify-center gap-1 rounded-xl border border-line bg-surface/85 px-2.5 py-1.5 text-[11px] font-black text-ink transition hover:bg-control"
            >
              <FastForward className="h-3.5 w-3.5 text-amber-500" />
              {speedMultiplier}x
            </button>
            <div className="inline-flex min-h-10 items-center justify-center rounded-xl border border-line bg-surface/85 px-2.5 py-1.5 text-[11px] font-black text-ink">
              {myTurn
                ? `${totalLegalPlacementCount.toLocaleString("ko-KR")}곳`
                : phase === "FINISHED"
                  ? "종료"
                  : "관전"}
            </div>
          </div>
        </div>

        {/* 시네마틱 컷인 배너 (5칸 펜토미노 / 패스) */}
        {cutInEvent && (
          <div
            onClick={onSkipChoreography}
            role="status"
            className="mb-3 flex cursor-pointer flex-wrap items-center justify-between gap-2 rounded-2xl border border-white/25 bg-slate-950/85 px-4 py-2.5 text-white shadow-xl backdrop-blur-md"
          >
            <div className="min-w-0">
              <div className="text-[10px] font-black uppercase tracking-[0.18em] text-amber-300">
                {cutInEvent.badge}
              </div>
              <div className="text-sm font-black sm:text-base">{cutInEvent.title}</div>
              <div className="text-[11px] font-bold text-white/75">{cutInEvent.subtitle}</div>
            </div>
            <span className="rounded-full bg-white/15 px-2.5 py-1 text-[10px] font-black text-white/80">
              탭하여 닫기
            </span>
          </div>
        )}

        {/* 상태 브리핑 & 4종 퀵 지표 */}
        <div
          className="mb-3 rounded-2xl border border-line bg-surface/90 p-3 shadow-sm backdrop-blur-md"
          role="status"
          aria-live="polite"
          aria-atomic="true"
        >
          <div className="flex items-start gap-3">
            <div
              className="mt-0.5 flex h-9 w-9 shrink-0 items-center justify-center rounded-xl border text-white shadow-md"
              style={activeTheme.tileStyle}
            >
              <Gem className="h-4 w-4" />
            </div>
            <div className="min-w-0 flex-1">
              <div className="flex flex-wrap items-center justify-between gap-1.5">
                <span className="text-[11px] font-black text-blue-600 dark:text-sky-300">지금 할 일</span>
                {myTurn && placementAnchor && (
                  <span className={`rounded-full px-2.5 py-0.5 text-[10px] font-black ${
                    placementStatus.legal
                      ? "bg-emerald-500/20 text-emerald-700 dark:text-emerald-200"
                      : "bg-rose-500/20 text-rose-700 dark:text-rose-200"
                  }`}>
                    {placementStatus.legal ? "배치 가능" : placementStatus.reason || "배치 불가"}
                  </span>
                )}
                {myTurn && selectedPiece && !placementAnchor && (
                  <span className={`rounded-full px-2.5 py-0.5 text-[10px] font-black ${
                    selectedPieceLegalCount > 0
                      ? "bg-emerald-500/20 text-emerald-700 dark:text-emerald-200"
                      : "bg-rose-500/20 text-rose-700 dark:text-rose-200"
                  }`}>
                    선택 조각 가능 위치 {selectedPieceLegalCount.toLocaleString("ko-KR")}곳
                  </span>
                )}
              </div>
              <div className="mt-0.5 text-sm font-black leading-relaxed text-ink">{blokusTurnGuidance}</div>
              <div className="mt-2 grid grid-cols-2 gap-1.5 sm:grid-cols-4">
                {blokusQuickFacts.map((item) => (
                  <div key={item.label} className="rounded-xl border border-line bg-control px-2.5 py-1.5">
                    <div className="text-[10px] font-bold text-ink-muted">{item.label}</div>
                    <div className="truncate text-[11px] font-black text-ink">{item.value}</div>
                  </div>
                ))}
              </div>
            </div>
          </div>
        </div>

        {phase === "FINISHED" && winners.length > 0 && (
          <div className="mb-3 flex flex-wrap items-center justify-between gap-2 rounded-2xl border border-amber-300/70 bg-amber-50/95 px-3.5 py-2.5 dark:border-amber-400/40 dark:bg-amber-950/60">
            <div className="flex items-center gap-2 text-sm font-black text-amber-900 dark:text-amber-100">
              <Crown className="h-4 w-4 text-amber-500" />
              최종 승자 · {winnerText}
            </div>
            <div className="text-xs font-black text-amber-700 dark:text-amber-300">최종 점수 {winningScore}</div>
          </div>
        )}

        {variantNotice && phase !== "FINISHED" && (
          <div className="mb-3 rounded-xl border border-sky-300/50 bg-sky-50/90 px-3 py-2 text-xs font-bold leading-relaxed text-sky-800 dark:border-sky-400/30 dark:bg-sky-950/45 dark:text-sky-200">
            {variantNotice}
            {currentColorShared && currentColorControllers.length > 0
              ? ` 현재 공유 색 담당 순서: ${currentColorControllers.map((seatNo) => playerName(seatNo)).join(" → ")}.`
              : ""}
          </div>
        )}

        {/* 보드 배율 & 단축키 힌트 바 */}
        <div className="mb-3 flex flex-col gap-2 rounded-xl border border-line bg-surface/85 px-3 py-2 backdrop-blur-sm sm:flex-row sm:flex-wrap sm:items-center sm:justify-between">
          <div className="grid grid-cols-4 gap-1.5 sm:flex sm:items-center">
            {boardCellSizes.map((size) => (
              <button
                key={size}
                type="button"
                className={`min-h-10 rounded-lg px-2.5 text-xs font-black transition ${
                  boardCellSize === size
                    ? "bg-slate-900 text-white shadow-sm dark:bg-amber-400 dark:text-zinc-950"
                    : "border border-line bg-control text-ink-muted hover:text-ink"
                }`}
                onClick={() => onChangeBoardCellSize(size)}
              >
                {size === 16 ? "모바일" : size === 20 ? "촘촘" : size === 24 ? "표준" : "확대"}
              </button>
            ))}
          </div>
          <div className="flex flex-wrap items-center justify-between gap-2 text-[11px] font-bold text-ink-muted">
            <span className="hidden lg:inline">단축키: R 회전 · F 뒤집기 · A 자동맞춤 · Enter 놓기</span>
            <span className="font-black text-ink">
              {anchorCell ? `선택 ${anchorCell.x + 1}, ${anchorCell.y + 1}` : "위치 미선택"}
            </span>
          </div>
        </div>

        {/* 3D 아크릴 보드 웰 (Architectural Recessed Frame + 60fps Canvas FX) */}
        <div className="tabletop-board-scroll overflow-auto rounded-2xl border-2 border-amber-300/45 bg-slate-900/10 p-2 shadow-[inset_0_2px_18px_rgba(15,23,42,0.18)] backdrop-blur-sm dark:border-amber-400/25 dark:bg-black/50 sm:p-3">
          <div className="mx-auto w-fit rounded-xl border border-slate-400/50 bg-gradient-to-br from-slate-200 via-slate-100 to-slate-300 p-1.5 shadow-inner dark:border-slate-700/80 dark:from-slate-900 dark:via-slate-950 dark:to-slate-900">
            <div
              className={`relative grid ${invalidShake ? "blokus-invalid-shake" : ""}`}
              aria-label="블로커스 보드"
              style={{
                gridTemplateColumns: `repeat(${boardSize}, ${boardCellSize}px)`,
                width: gridPx,
                height: gridPx,
              }}
              onMouseLeave={onLeaveBoard}
            >
              <BlokusFxCanvas ref={fxCanvasRef} boardSize={boardSize} />

              {Array.from({ length: boardSize * boardSize }, (_, index) => {
                const x = index % boardSize;
                const y = Math.floor(index / boardSize);
                const cellKey = `${x}:${y}`;
                const cell = occupied.get(cellKey);
                const color = cell?.color;
                const cellTheme = color ? getCrystalTheme(color) : null;
                const preview = previewCells.has(cellKey);
                const anchored = anchorCell?.x === x && anchorCell?.y === y;
                const startPoint = startPointByCell.get(cellKey);
                const startTheme = startPoint?.color ? getCrystalTheme(startPoint.color) : null;
                const isBeacon = !cell && myTurn && showBeacons && openCornerKeys.has(cellKey);
                const isSlam = slamCellKeys.has(cellKey);

                const cellLabelParts = [`${x + 1}열 ${y + 1}행`];
                if (cell) {
                  cellLabelParts.push(`${COLOR_LABELS[color] || color} 조각`);
                } else if (startPoint) {
                  cellLabelParts.push("시작점");
                } else {
                  cellLabelParts.push("빈 칸");
                }
                if (anchored) cellLabelParts.push("현재 선택 위치");
                if (preview && !cell) {
                  cellLabelParts.push(placementStatus.legal ? "배치 미리보기 가능" : placementStatus.reason || "배치 미리보기 불가");
                }
                if (preview && cell) cellLabelParts.push("이미 차지한 칸과 겹침");
                if (myTurn && selectedPiece) cellLabelParts.push(`${selectedPiece.name || selectedPieceCode} 배치 기준`);
                const cellLabel = cellLabelParts.join(" · ");

                let inlineStyle = { width: boardCellSize, height: boardCellSize };
                if (cell && cellTheme) {
                  inlineStyle = { ...inlineStyle, ...cellTheme.tileStyle };
                } else if (preview && !cell && placementStatus.legal) {
                  inlineStyle = { ...inlineStyle, ...activeTheme.ghostStyle };
                }

                return (
                  <button
                    key={cellKey}
                    type="button"
                    className={[
                      "relative rounded-[3px] border transition-transform duration-150 focus:outline-none",
                      cell
                        ? "z-[2]"
                        : "border-slate-300/70 bg-white/85 shadow-[inset_0_1px_2px_rgba(15,23,42,0.08)] hover:bg-slate-100 dark:border-slate-800/90 dark:bg-slate-900/90 dark:shadow-[inset_0_1px_3px_rgba(0,0,0,0.65)] dark:hover:bg-slate-800",
                      isSlam ? "blokus-crystal-slam z-20 ring-2 ring-white" : "",
                      preview && !cell && placementStatus.legal
                        ? "blokus-ghost-float z-20 border-white ring-1 ring-white/90"
                        : "",
                      preview && !cell && !placementStatus.legal
                        ? "z-20 scale-105 border-rose-200 bg-rose-500/80 shadow-[0_0_10px_rgba(244,63,94,0.65)] ring-1 ring-rose-300"
                        : "",
                      preview && cell ? "z-20 ring-2 ring-rose-400" : "",
                      anchored ? "z-30 ring-2 ring-amber-300 ring-offset-1 ring-offset-slate-950" : "",
                    ].join(" ")}
                    style={inlineStyle}
                    onMouseEnter={() => onHoverCell(x, y)}
                    onFocus={() => onHoverCell(x, y)}
                    onClick={() => onSelectCell(x, y)}
                    aria-label={cellLabel}
                    aria-pressed={anchored}
                    title={cellLabel}
                  >
                    {/* 3D 아크릴 내부 사선 광택 리지 */}
                    {cell && (
                      <span
                        aria-hidden="true"
                        className="pointer-events-none absolute inset-[14%] rounded-[2px] border border-white/40 bg-gradient-to-br from-white/35 via-transparent to-black/15"
                      />
                    )}
                    {/* 시작 코너 금속 메달리온 */}
                    {startPoint && !cell && !preview && (
                      <span
                        aria-hidden="true"
                        className="pointer-events-none absolute left-1/2 top-1/2 h-3 w-3 -translate-x-1/2 -translate-y-1/2 rounded-full border border-white/90 shadow-md"
                        style={{
                          background: startTheme
                            ? `radial-gradient(circle at 35% 35%, ${startTheme.lightHex}, ${startTheme.hex})`
                            : "radial-gradient(circle at 35% 35%, #fef08a, #f59e0b)",
                        }}
                      />
                    )}
                    {/* 내 차례 열린 대각선 코너 다이아몬드 비콘 */}
                    {isBeacon && !preview && !startPoint && (
                      <span
                        aria-hidden="true"
                        className={`blokus-beacon-pulse pointer-events-none absolute left-1/2 top-1/2 h-2 w-2 rounded-[2px] ring-2 ${activeTheme.beaconBg} ${activeTheme.beaconRing}`}
                      />
                    )}
                    {/* 고스트 프리뷰 내부 결정 하이라이트 */}
                    {preview && !cell && (
                      <span
                        aria-hidden="true"
                        className={`pointer-events-none absolute inset-[20%] rounded-[2px] border ${
                          placementStatus.legal ? "border-white/90 bg-white/30" : "border-rose-100/90 bg-rose-950/30"
                        }`}
                      />
                    )}
                  </button>
                );
              })}
            </div>
          </div>
        </div>

        {/* 모바일 인라인 빠른 조각 선택 스트립 (보드 바로 아래) */}
        <div className="mt-2.5 rounded-2xl border border-line bg-surface/95 p-2.5 text-ink xl:hidden">
          <div className="tabletop-scroll-rail flex min-w-0 gap-1.5 overflow-x-auto pb-0.5">
            {quickPieceCodes.map((pieceCode) => {
              const piece = pieceByCode.get(pieceCode);
              const selected = pieceCode === selectedPieceCode;
              const legalCount = Number(legalPlacementCountsByPieceCode.get(pieceCode) || 0);
              return (
                <button
                  key={`quick-${pieceCode}`}
                  type="button"
                  className={`flex h-14 min-w-[72px] flex-col items-center justify-between rounded-xl border px-2 py-1 text-[10px] font-black transition ${
                    selected
                      ? "border-slate-900 bg-slate-900 text-white dark:border-amber-400 dark:bg-amber-400/20 dark:text-amber-100"
                      : legalCount > 0
                        ? "border-emerald-300/60 bg-emerald-500/10 text-emerald-800 dark:border-emerald-400/35 dark:text-emerald-200"
                        : "border-line bg-control text-ink-muted"
                  }`}
                  onClick={() => onSelectPieceCode(pieceCode)}
                  disabled={!myTurn}
                  aria-pressed={selected}
                  aria-label={`${piece?.name || pieceCode} 조각 선택 · ${piece?.size || piece?.cells?.length || 0}칸 · 가능 위치 ${legalCount.toLocaleString("ko-KR")}곳${selected ? " · 현재 선택됨" : ""}`}
                >
                  <span className="max-w-full truncate">{piece?.name || pieceCode}</span>
                  <m.div
                    animate={selected ? { rotate: rotation, scaleX: flipped ? -1 : 1 } : { rotate: 0, scaleX: 1 }}
                    transition={SPRING_PIECE_SNAP}
                    className="flex items-center justify-center"
                  >
                    {renderPieceArt(piece, currentColor || "BLUE", "h-6 max-w-full")}
                  </m.div>
                </button>
              );
            })}
            {!quickPieceCodes.length && (
              <div className="min-w-[220px]">{renderEmptyRemainingPanel(true)}</div>
            )}
          </div>
        </div>

        {/* 모바일 전용 영구 하단 고정 블로커스 엄지 독 (회전·반전·자동맞춤·놓기·패스) */}
        <GameBottomActionDock
          id="blokus-action-strip"
          visible={phase !== "FINISHED"}
          tone={placeButtonEnabled ? "turn" : canPass ? "amber" : "default"}
          dataSmoke="blokus-mobile-action-dock"
          statusSlot={
            <div className="flex min-w-0 flex-1 items-center justify-between gap-2 text-[11px] font-black">
              <span className="truncate text-ink">{selectedPiece?.name || "조각 선택"}</span>
              <span className="shrink-0 whitespace-nowrap text-ink-muted">
                {anchorCell ? `(${anchorCell.x + 1},${anchorCell.y + 1})` : "칸 탭"} ·{" "}
                <span className={selectedPieceLegalCount > 0 ? "text-emerald-600 dark:text-emerald-300" : "text-rose-500"}>
                  {selectedPieceLegalCount}곳
                </span>
              </span>
            </div>
          }
          detailTitle="배치 안내"
          detailSlot={
            <div className="space-y-2 text-xs font-bold">
              <div className="rounded-xl border border-line bg-control px-3 py-2 text-ink">
                {canPass ? "남은 모든 조각이 막혀 패스할 수 있습니다." : placeButtonHint}
              </div>
              {selectedPieceBlocked && (
                <button
                  type="button"
                  className="inline-flex min-h-11 w-full items-center justify-center rounded-xl border border-emerald-300/70 bg-emerald-500/15 px-3 py-2 text-xs font-black text-emerald-700 dark:text-emerald-200"
                  onClick={onSelectFirstPlayablePiece}
                >
                  둘 수 있는 조각 자동 선택
                </button>
              )}
            </div>
          }
        >
          <div className="grid grid-cols-[auto_auto_auto_1fr_auto] gap-1.5">
            <button
              type="button"
              className="inline-flex h-12 w-11 items-center justify-center rounded-xl border border-line bg-control text-ink disabled:opacity-40 touch-manipulation"
              onClick={onRotate}
              disabled={!myTurn}
              aria-label={`선택 조각을 90도 회전합니다. 현재 ${rotation}도`}
              title="회전"
            >
              <RotateCw className="h-4 w-4" />
            </button>
            <button
              type="button"
              className="inline-flex h-12 w-11 items-center justify-center rounded-xl border border-line bg-control text-ink disabled:opacity-40 touch-manipulation"
              onClick={onFlip}
              disabled={!myTurn}
              aria-label={`선택 조각을 뒤집습니다. 현재 ${flipped ? "뒤집힌 상태" : "기본 방향"}`}
              title="뒤집기"
            >
              <FlipHorizontal className="h-4 w-4" />
            </button>
            <button
              type="button"
              className="inline-flex h-12 w-11 items-center justify-center rounded-xl border border-amber-300/70 bg-amber-500/15 text-amber-700 disabled:opacity-40 dark:border-amber-400/40 dark:text-amber-200 touch-manipulation"
              onClick={onAutoFit}
              disabled={!canAutoFit}
              aria-label="선택 조각의 합법 각도와 위치를 자동으로 맞춥니다"
              title="자동 각도 맞춤"
            >
              <Wand2 className="h-4 w-4" />
            </button>
            <button
              type="button"
              className={`inline-flex min-h-12 items-center justify-center gap-1.5 rounded-xl px-3 text-sm font-black text-white transition touch-manipulation ${
                placeButtonEnabled
                  ? "bg-gradient-to-r from-emerald-600 to-teal-600 shadow-md"
                  : "bg-slate-400 opacity-65 dark:bg-slate-700"
              }`}
              disabled={!placeButtonEnabled}
              onClick={onPlace}
            >
              <CheckCircle2 className="h-4 w-4 shrink-0" />
              <span>놓기</span>
            </button>
            <button
              type="button"
              className="inline-flex min-h-12 items-center justify-center rounded-xl border border-line bg-control px-3 text-xs font-black text-ink disabled:opacity-40 touch-manipulation"
              onClick={onPass}
              disabled={!canPass}
            >
              패스
            </button>
          </div>
        </GameBottomActionDock>
        <GameBottomDockSpacer />
      </div>
    </div>
  );
};

export default BlokusAtelierStage;
